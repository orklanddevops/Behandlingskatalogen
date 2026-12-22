package no.nav.data.polly.mysystems;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.*;
import static no.nav.data.polly.mysystems.MySystemsOverview.*;

@Repository
@RequiredArgsConstructor
public class MySystemsRepository {
    private final NamedParameterJdbcTemplate jdbc;

    // Use only explicitly saved person IDs. Names, emails, team membership and global application
    // roles do not confer a personal system relationship.
    private static final String SCOPE = """
            with roles as (
                select c.code, coalesce(nullif(c.short_name, ''), c.code) as name, r.role
                from codelist c join system_information s on s.system_code = c.code
                cross join lateral (
                    select 'OWNER' as role where lower(btrim(s.data #>> '{systemOwner,id}')) = :person
                    union all
                    select 'ADMINISTRATOR' where exists (
                        select 1 from jsonb_array_elements(case when jsonb_typeof(s.data->'administrators')='array'
                            then s.data->'administrators' else '[]'::jsonb end) contact
                        where lower(btrim(contact->>'id')) = :person)
                    union all
                    select 'SUPERUSER' where exists (
                        select 1 from jsonb_array_elements(case when jsonb_typeof(s.data->'superUsers')='array'
                            then s.data->'superUsers' else '[]'::jsonb end) contact
                        where lower(btrim(contact->>'id')) = :person)
                    union all
                    select 'IT_RESOURCE' where exists (
                        select 1 from jsonb_array_elements(
                            case when jsonb_typeof(s.data->'itResponsibles')='array' then s.data->'itResponsibles'
                            when jsonb_typeof(s.data->'itResponsible')='object' then jsonb_build_array(s.data->'itResponsible')
                            else '[]'::jsonb end) contact
                        where lower(btrim(contact->>'id')) = :person)
                ) r
                where c.list_name = 'SYSTEM'
            ), mine as (
                select distinct code, name from roles where :role = 'ALL' or role = :role
            ), linked_process as (
                select p.process_id, p.data from process p
                where exists (select 1 from mine m where jsonb_exists(p.data #> '{affiliation,products}', m.code))
            )
            """;

    public MySystemsOverview load(UUID person, Role role) {
        var params = Map.of("person", person.toString(), "role", role.name());
        var systems = new LinkedHashMap<String, SystemRow>();
        jdbc.query(SCOPE + """
                select m.code, m.name, r.role from mine m join roles r on r.code=m.code
                order by lower(m.name), m.code, r.role
                """, params, rs -> {
            var row = systems.computeIfAbsent(rs.getString("code"), code -> new SystemRow(code, readName(rs, "name")));
            row.roles.add(Role.valueOf(rs.getString("role")));
        });
        if (systems.isEmpty()) return new MySystemsOverview(List.of(), List.of(), List.of());

        var processes = new LinkedHashMap<UUID, ProcessRow>();
        jdbc.query(SCOPE + """
                select p.process_id, coalesce((p.data->>'number')::integer, 0) as number,
                       coalesce(nullif(p.data->>'name', ''), p.process_id::text) as name,
                       coalesce(p.data->>'status', 'IN_PROGRESS') as status, m.code, m.name as system_name
                from linked_process p join mine m on jsonb_exists(p.data #> '{affiliation,products}', m.code)
                order by lower(p.data->>'name'), p.process_id, lower(m.name), m.code
                """, params, rs -> {
            UUID id = rs.getObject("process_id", UUID.class);
            ProcessRow row = processes.get(id);
            if (row == null) {
                row = new ProcessRow(id, rs.getInt("number"), rs.getString("name"), rs.getString("status"));
                processes.put(id, row);
            }
            row.systems.putIfAbsent(rs.getString("code"), new SystemRef(rs.getString("code"), rs.getString("system_name")));
        });

        var parties = new LinkedHashMap<UUID, PartyRow>();
        jdbc.query(SCOPE + """
                , connections as (
                    select v.processor_id, coalesce(nullif(v.data->>'name', ''),v.processor_id::text) as name,
                           'SUPPLIER' as kind, m.code, m.name as system_name,
                           null::uuid as process_id, null::integer as process_number, null::text as process_name
                    from processor v join system_information s on jsonb_exists(s.data->'supplierIds', v.processor_id::text)
                    join mine m on m.code=s.system_code
                    union all
                    select v.processor_id, coalesce(nullif(v.data->>'name', ''),v.processor_id::text),
                           'DATA_PROCESSOR', null, null, p.process_id,
                           coalesce((p.data->>'number')::integer,0), p.data->>'name'
                    from processor v join linked_process p
                      on jsonb_exists(p.data #> '{dataProcessing,processors}',v.processor_id::text)
                    where p.data #>> '{dataProcessing,dataProcessor}' = 'true'
                )
                select * from connections
                order by lower(name), processor_id, kind, system_name, process_number, process_id
                """, params, rs -> {
            UUID id = rs.getObject("processor_id", UUID.class);
            var row = parties.computeIfAbsent(id, key -> new PartyRow(key, readName(rs, "name")));
            if ("SUPPLIER".equals(rs.getString("kind"))) {
                String code = rs.getString("code");
                row.systems.putIfAbsent(code, new SystemRef(code, rs.getString("system_name")));
            } else {
                UUID process = rs.getObject("process_id", UUID.class);
                row.processes.putIfAbsent(process, new ProcessRef(process, rs.getInt("process_number"), rs.getString("process_name")));
            }
        });
        return new MySystemsOverview(
                systems.values().stream().map(row -> new MySystem(row.code, row.name, List.copyOf(row.roles))).toList(),
                processes.values().stream().map(row -> new MyProcess(row.id, row.number, row.name, row.status, List.copyOf(row.systems.values()))).toList(),
                parties.values().stream().map(row -> new MyParty(row.id, row.name, List.copyOf(row.systems.values()), List.copyOf(row.processes.values()))).toList());
    }

    private static String readName(java.sql.ResultSet rs, String column) {
        try { return rs.getString(column); }
        catch (java.sql.SQLException error) { throw new IllegalStateException("Could not read personal overview", error); }
    }
    private static class SystemRow {
        final String code, name;
        final Set<Role> roles = EnumSet.noneOf(Role.class);
        SystemRow(String code, String name) { this.code=code; this.name=name; }
    }
    private static class ProcessRow {
        final UUID id; final int number; final String name, status;
        final Map<String,SystemRef> systems = new LinkedHashMap<>();
        ProcessRow(UUID id, int number, String name, String status) {
            this.id=id; this.number=number; this.name=name; this.status=status;
        }
    }
    private static class PartyRow {
        final UUID id; final String name;
        final Map<String,SystemRef> systems = new LinkedHashMap<>();
        final Map<UUID,ProcessRef> processes = new LinkedHashMap<>();
        PartyRow(UUID id, String name) { this.id=id; this.name=name; }
    }
}
