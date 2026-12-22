package no.nav.data.polly.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;
import java.sql.*;
import java.util.*;

@Repository
@RequiredArgsConstructor
public class NotificationStore {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    public record State(TaskConfiguration data, long version, long mailVersion, boolean enabled, UUID testId,
                        UUID testUser, Long testVersion, String testFingerprint, Instant testSentAt,
                        Long confirmedVersion, String confirmedFingerprint, Instant confirmedAt, boolean failed) {}
    public record Preference(boolean subscribed, String email) {}

    public void lock() { jdbc.queryForObject("select id from task_configuration where id=1 for update",Integer.class); }
    public void lockPreference(UUID person) { jdbc.query("select person_id from personal_notification where person_id=? for update",rs->{},person); }
    public State state() {
        return jdbc.queryForObject("select * from task_configuration where id=1", (rs,n) -> {
            try {
                return new State(mapper.readValue(rs.getString("data"),TaskConfiguration.class),
                    rs.getLong("version"),rs.getLong("mail_version"),rs.getBoolean("enabled"),
                    rs.getObject("test_id",UUID.class),rs.getObject("test_user",UUID.class),
                    (Long)rs.getObject("test_version"),rs.getString("test_fingerprint"),instant(rs,"test_sent_at"),
                    (Long)rs.getObject("confirmed_version"),rs.getString("confirmed_fingerprint"),instant(rs,"confirmed_at"),rs.getBoolean("failed"));
            } catch (com.fasterxml.jackson.core.JsonProcessingException error) { throw new IllegalStateException("Invalid task configuration"); }
        });
    }
    public void save(TaskConfiguration data, long expectedVersion, String actor) {
        State old=state();
        if (old.version()!=expectedVersion) throw conflict();
        boolean changed=!data.sameTransport(old.data());
        int count=jdbc.update("""
            update task_configuration set data=?::jsonb,version=version+1,mail_version=mail_version+?,
            enabled=case when ? then false else enabled end,
            confirmed_version=case when ? then null else confirmed_version end,
            test_id=case when ? then null else test_id end,updated_by=?,updated_at=now()
            where id=1 and version=?
            """,json(data),changed?1:0,changed,changed,changed,actor,expectedVersion);
        if(count!=1) throw conflict();
        audit(data,"SAVE",actor);
    }
    @Transactional
    public void recordTest(State tested, UUID testId, UUID actor, String fingerprint) {
        if(jdbc.update("""
          update task_configuration set test_id=?,test_user=?,test_version=?,test_fingerprint=?,test_sent_at=now()
          where id=1 and mail_version=?
          """,testId,actor,tested.mailVersion(),fingerprint,tested.mailVersion())!=1) throw conflict();
        audit(tested.data(),"TEST_ACCEPTED",actor.toString());
    }
    public void confirm(UUID testId, UUID actor, String fingerprint) {
        if(jdbc.update("""
          update task_configuration set confirmed_version=mail_version,confirmed_fingerprint=?,confirmed_at=now(),
          enabled=true,failed=false where id=1 and test_id=? and test_user=? and test_version=mail_version
          and test_fingerprint=? and test_sent_at>now()-interval '24 hours'
          """,fingerprint,testId,actor,fingerprint)!=1) throw conflict();
        audit(state().data(),"CONFIRM_AND_ENABLE",actor.toString());
    }
    public void enable(boolean enabled, String actor) {
        jdbc.update("update task_configuration set enabled=? where id=1",enabled);
        audit(state().data(),enabled?"ENABLE":"DISABLE",actor);
    }
    @org.springframework.transaction.annotation.Transactional(propagation=org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public void pause() { jdbc.update("update task_configuration set failed=true,test_id=null where id=1"); }
    public Preference preference(UUID person) {
        var rows=jdbc.query("select subscribed,email from personal_notification where person_id=?",
                (rs,n)->new Preference(rs.getBoolean(1),rs.getString(2)),person);
        return rows.isEmpty()?new Preference(false,""):rows.getFirst();
    }
    public void preference(UUID person, boolean enabled, String email) {
        jdbc.update("""
          insert into personal_notification(person_id,subscribed,email) values(?,?,?)
          on conflict(person_id) do update set subscribed=excluded.subscribed,email=excluded.email,updated_at=now()
          """,person,enabled,email);
    }
    public List<UUID> subscribers() {
        return jdbc.query("select person_id from personal_notification where subscribed=true order by person_id",(rs,n)->rs.getObject(1,UUID.class));
    }
    public boolean claim(UUID person, LocalDate week, int count) {
        return jdbc.update("insert into weekly_notification_log(person_id,week_date,status,task_count) values(?,?,'STARTED',?) on conflict do nothing",
                person,java.sql.Date.valueOf(week),count)==1;
    }
    public void outcome(UUID person, LocalDate week, String status) {
        jdbc.update("update weekly_notification_log set status=? where person_id=? and week_date=?",status,person,java.sql.Date.valueOf(week));
    }
    private void audit(TaskConfiguration data,String action,String actor) {
        jdbc.update("insert into task_configuration_audit(data,action,changed_by) values(?::jsonb,?,?)",json(data),action,actor);
    }
    private String json(Object value) {
        try { return mapper.writeValueAsString(value); }
        catch(Exception error) { throw new IllegalStateException("Could not serialize configuration"); }
    }
    private static Instant instant(ResultSet rs,String field) throws SQLException {
        var value=rs.getTimestamp(field); return value==null?null:value.toInstant();
    }
    public static ResponseStatusException conflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT,"Oppsettet er endret eller testen er utløpt. Last inn på nytt og test gjeldende oppsett.");
    }
}
