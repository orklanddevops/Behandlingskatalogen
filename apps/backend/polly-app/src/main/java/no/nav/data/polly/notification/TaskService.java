package no.nav.data.polly.notification;

import lombok.RequiredArgsConstructor;
import no.nav.data.polly.mysystems.*;
import no.nav.data.polly.mysystems.MySystemsOverview.*;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;
import org.springframework.web.util.UriUtils;
import java.nio.charset.StandardCharsets;

@Service
@RequiredArgsConstructor
public class TaskService {
    private final MySystemsRepository systems;
    private final NotificationStore settings;
    private final NamedParameterJdbcTemplate jdbc;
    public record Task(String key,String type,String title,String target,String href,LocalDate dueDate,
                       String priority,boolean responsible,boolean overdue,List<SystemRef> systems) {}
    public record Overview(List<Task> tasks,String privacyAddress) {}

    @Transactional(readOnly=true)
    public Overview forPerson(UUID person,Role role) {
        return calculate(systems.load(person,role),LocalDate.now(ZoneId.of("Europe/Oslo")),settings.state().data());
    }
    Overview calculate(MySystemsOverview overview,LocalDate today,TaskConfiguration config) {
        var tasks=new ArrayList<Task>();
        var byCode=new HashMap<String,MySystem>();
        overview.systems().forEach(system->byCode.put(system.code(),system));
        if(!overview.processes().isEmpty()) {
            var visible=new HashMap<UUID,MyProcess>();
            overview.processes().forEach(p->visible.put(p.id(),p));
            jdbc.query("""
              select process_id,data->>'nextReviewDate' as due,data->>'status' as status,
              coalesce(nullif(data->>'start','')::date,date '0001-01-01')<=:today
              and coalesce(nullif(data->>'end','')::date,date '9999-12-31')>=:today as active
              from process where process_id in (:ids)
              """,Map.of("ids",visible.keySet(),"today",java.sql.Date.valueOf(today)),rs->{
                if(!rs.getBoolean("active")) return;
                var process=visible.get(rs.getObject("process_id",UUID.class));
                LocalDate due=rs.getString("due")==null?null:LocalDate.parse(rs.getString("due"));
                boolean overdue=due!=null && due.isBefore(today);
                boolean review="NEEDS_REVISION".equals(rs.getString("status")) || overdue;
                boolean soon=due!=null && !due.isBefore(today) && !due.isAfter(today.plusDays(config.reminderDays()));
                if(!review && !soon) return;
                boolean responsible=process.systems().stream().map(ref->byCode.get(ref.code()))
                    .anyMatch(system->system.roles().contains(Role.OWNER)||system.roles().contains(Role.ADMINISTRATOR));
                tasks.add(new Task("process:"+process.id(),review?"REVIEW":"REVIEW_SOON",
                    review?"Revider behandling":"Revisjonsfrist nærmer seg","B"+process.number()+" – "+process.name(),
                    "/process/"+process.id(),due,review?"HIGH":"MEDIUM",responsible,overdue,process.systems()));
            });
        }
        if(!byCode.isEmpty()) {
            jdbc.query("""
              select s.system_code,
                nullif(btrim(s.data#>>'{systemOwner,id}'),'') is null as no_owner,
                not exists(select 1 from jsonb_array_elements(case when jsonb_typeof(s.data->'administrators')='array'
                  then s.data->'administrators' else '[]'::jsonb end) a where nullif(btrim(a->>'id'),'') is not null) as no_admin,
                exists(select 1 from system_contact_check ch where ch.status in ('DISABLED','MISSING') and
                  (ch.person_id=lower(btrim(s.data#>>'{systemOwner,id}')) or
                   exists(select 1 from jsonb_array_elements(
                     (case when jsonb_typeof(s.data->'administrators')='array' then s.data->'administrators' else '[]'::jsonb end) ||
                     (case when jsonb_typeof(s.data->'superUsers')='array' then s.data->'superUsers' else '[]'::jsonb end) ||
                     (case when jsonb_typeof(s.data->'itResponsibles')='array' then s.data->'itResponsibles'
                       when jsonb_typeof(s.data->'itResponsible')='object' then jsonb_build_array(s.data->'itResponsible') else '[]'::jsonb end)
                   ) c where lower(btrim(c->>'id'))=ch.person_id))) as invalid_contact
              from system_information s where s.system_code in (:codes)
              """,Map.of("codes",byCode.keySet()),rs->{
                var system=byCode.get(rs.getString("system_code"));
                String href="/system/"+UriUtils.encodePathSegment(system.code(),StandardCharsets.UTF_8)+"?tab=responsibilities";
                var refs=List.of(new SystemRef(system.code(),system.name()));
                boolean owner=system.roles().contains(Role.OWNER),admin=system.roles().contains(Role.ADMINISTRATOR);
                if(rs.getBoolean("no_owner")) tasks.add(new Task("owner:"+system.code(),"MISSING_OWNER","Registrer systemeier",system.name(),href,null,"HIGH",admin,false,refs));
                if(rs.getBoolean("no_admin")) tasks.add(new Task("admin:"+system.code(),"MISSING_ADMINISTRATOR","Registrer systemadministrator",system.name(),href,null,"MEDIUM",owner,false,refs));
                if(rs.getBoolean("invalid_contact")) tasks.add(new Task("contact:"+system.code(),"INVALID_CONTACT","Oppdater personkobling",system.name(),href,null,"HIGH",owner||admin,false,refs));
            });
        }
        tasks.sort(Comparator.comparing((Task t)->!"HIGH".equals(t.priority()))
            .thenComparing(Task::dueDate,Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(Task::key));
        return new Overview(List.copyOf(tasks),config.privacyAddress());
    }
    public List<Task> unassigned() {
        return jdbc.query("""
          select c.code,c.short_name from codelist c left join system_information s on s.system_code=c.code
          where c.list_name='SYSTEM' and not exists(
            select 1 from jsonb_array_elements(
              (case when jsonb_typeof(s.data->'systemOwner')='object' then jsonb_build_array(s.data->'systemOwner') else '[]'::jsonb end) ||
              (case when jsonb_typeof(s.data->'administrators')='array' then s.data->'administrators' else '[]'::jsonb end)
            ) contact
            where btrim(contact->>'id') ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
            and not exists(select 1 from system_contact_check ch
              where ch.person_id=lower(btrim(contact->>'id')) and ch.status in ('DISABLED','MISSING'))
          )
          order by lower(c.short_name),c.code
          """,(rs,n)->new Task("assign:"+rs.getString(1),"ASSIGN_RESPONSIBILITY","Registrer eller oppdater ansvarlig",
            rs.getString(2),"/system/"+UriUtils.encodePathSegment(rs.getString(1),StandardCharsets.UTF_8)+"?tab=responsibilities",
            null,"HIGH",true,false,List.of(new SystemRef(rs.getString(1),rs.getString(2)))));
    }
}
