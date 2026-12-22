package no.nav.data.polly.systeminformation.contactcheck;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import no.nav.data.polly.systeminformation.SystemInformationData;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

@Repository
@RequiredArgsConstructor
public class SystemContactCheckStore {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public record Binding(String systemCode, String systemName, String role, SystemInformationData.Contact contact) {}
    public record Run(Instant lastAttempt, Instant lastCompleted, Instant lastSuccess, boolean failed, boolean running) {}

    public List<Binding> bindings(String systemCode) {
        var bindings = new ArrayList<Binding>();
        String sql = """
                select s.system_code, c.short_name, s.data::text
                from system_information s join codelist c on c.list_name = 'SYSTEM' and c.code = s.system_code
                """ + (systemCode == null ? "" : " where s.system_code = ?");
        jdbc.query(sql, rs -> {
            SystemInformationData data;
            try { data = mapper.readValue(rs.getString(3), SystemInformationData.class); }
            catch (Exception error) { throw new IllegalStateException("Could not read saved system responsibilities"); }
            String code = rs.getString(1), name = rs.getString(2);
            add(bindings, code, name, "Systemeier", data.systemOwner());
            addAll(bindings, code, name, "Systemadministrator", data.administrators());
            addAll(bindings, code, name, "Superbruker", data.superUsers());
            addAll(bindings, code, name, "Ressursperson på IT", data.itResponsibles());
            if (data.technical() != null) add(bindings, code, name, "Teknisk drifter (eldre registrering)", data.technical().technicalOperator());
        }, systemCode == null ? new Object[]{} : new Object[]{systemCode});
        return bindings.stream().distinct().toList();
    }

    public record ResponsibilityCategories(List<String> withoutOwner, List<String> withoutAdministrator, List<String> ownerNeedsFollowUp) {}

    public ResponsibilityCategories responsibilityCategories() {
        var withoutOwner = new ArrayList<String>();
        var withoutAdministrator = new ArrayList<String>();
        var ownerNeedsFollowUp = new ArrayList<String>();
        // Start with CODELIST so systems without a SYSTEM_INFORMATION row are included.
        jdbc.query("""
                select c.code,
                       nullif(btrim(s.data #>> '{systemOwner,id}'), '') is null as missing_owner,
                       not exists (
                           select 1 from jsonb_array_elements(
                               case when jsonb_typeof(s.data->'administrators') = 'array'
                                    then s.data->'administrators' else '[]'::jsonb end) administrator
                           where nullif(btrim(administrator->>'id'), '') is not null
                       ) as missing_administrator,
                       ch.status in ('DISABLED', 'MISSING') as owner_needs_follow_up
                from codelist c
                left join system_information s on s.system_code = c.code
                left join system_contact_check ch on ch.person_id = lower(btrim(s.data #>> '{systemOwner,id}'))
                where c.list_name = 'SYSTEM'
                order by c.code
                """, rs -> {
            String code = rs.getString("code");
            if (rs.getBoolean("missing_owner")) withoutOwner.add(code);
            if (rs.getBoolean("missing_administrator")) withoutAdministrator.add(code);
            if (rs.getBoolean("owner_needs_follow_up")) ownerNeedsFollowUp.add(code);
        });
        return new ResponsibilityCategories(List.copyOf(withoutOwner), List.copyOf(withoutAdministrator), List.copyOf(ownerNeedsFollowUp));
    }

    private static void addAll(List<Binding> bindings, String code, String name, String role, List<SystemInformationData.Contact> contacts) {
        if (contacts != null) contacts.forEach(contact -> add(bindings, code, name, role, contact));
    }
    private static void add(List<Binding> bindings, String code, String name, String role, SystemInformationData.Contact contact) {
        if (contact != null) bindings.add(new Binding(code, name, role, contact));
    }
    public static String key(String id) {
        return id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
    }

    public Map<String, ContactCheckState> states() {
        var values = new HashMap<String, ContactCheckState>();
        jdbc.query("select * from system_contact_check", rs -> {
            String id = rs.getString("person_id");
            values.put(id, new ContactCheckState(id, ContactCheckState.Status.valueOf(rs.getString("status")),
                    instant(rs, "last_attempt"), instant(rs, "last_success"), instant(rs, "first_missing"), rs.getBoolean("lookup_failed")));
        });
        return values;
    }

    public void save(ContactCheckState state) {
        jdbc.update("""
                insert into system_contact_check (person_id, status, last_attempt, last_success, first_missing, lookup_failed)
                values (?, ?, ?, ?, ?, ?)
                on conflict (person_id) do update set status=excluded.status, last_attempt=excluded.last_attempt,
                last_success=excluded.last_success, first_missing=excluded.first_missing, lookup_failed=excluded.lookup_failed
                """, state.personId(), state.status().name(), Timestamp.from(state.lastAttempt()),
                timestamp(state.lastSuccess()), timestamp(state.firstMissing()), state.lookupFailed());
    }
    public Run run() {
        return jdbc.queryForObject("""
                select *, exists(select 1 from pg_locks where locktype='advisory' and classid=0
                and objid=764831902 and objsubid=1 and granted) as running from system_contact_check_run where id=1
                """, (rs, row) -> new Run(instant(rs, "last_attempt"), instant(rs, "last_completed"),
                instant(rs, "last_success"), rs.getBoolean("failed"), rs.getBoolean("running")));
    }
    public void started() { jdbc.update("update system_contact_check_run set last_attempt=now() where id=1"); }
    public void completed(boolean failed) {
        jdbc.update("""
                update system_contact_check_run set last_completed=now(), failed=?,
                last_success=case when ? then last_success else now() end where id=1
                """, failed, failed);
    }
    // Discard cached IDs once no system references them; never change the saved system data.
    public void prune(Set<String> currentIds) {
        for (String id : states().keySet()) {
            if (!currentIds.contains(id)) jdbc.update("delete from system_contact_check where person_id=?", id);
        }
    }
    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp timestamp = rs.getTimestamp(column);
        return timestamp == null ? null : timestamp.toInstant();
    }
    private static Timestamp timestamp(Instant value) { return value == null ? null : Timestamp.from(value); }
}
