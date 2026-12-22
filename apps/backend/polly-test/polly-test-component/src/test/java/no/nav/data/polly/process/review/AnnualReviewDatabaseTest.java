package no.nav.data.polly.process.review;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="BK_ANNUAL_REVIEW_TEST_DB", matches=".+")
class AnnualReviewDatabaseTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final LocalDate today = LocalDate.of(2026, 12, 22);
    private JdbcTemplate root, jdbc;
    private DriverManagerDataSource source;
    private AnnualReviewService service;
    private String schema;
    @BeforeEach void setup() throws Exception {
        String url = System.getenv("BK_ANNUAL_REVIEW_TEST_DB");
        root = new JdbcTemplate(new DriverManagerDataSource(url, "bk_test", ""));
        schema = "annual_review_" + UUID.randomUUID().toString().replace("-", "");
        root.execute("create schema " + schema);
        source = new DriverManagerDataSource(url + "?currentSchema=" + schema, "bk_test", "");
        jdbc = new JdbcTemplate(source);
        jdbc.execute("""
                create table process (process_id uuid primary key, data jsonb not null,
                created_by text, created_date timestamp, last_modified_by text, last_modified_date timestamp)
                """);
        jdbc.execute("create table policy (policy_id uuid primary key, process_id uuid not null references process(process_id))");
        migration("V1.12__audit.sql"); migration("V1.13__audit_timestamp.sql"); migration("V1.16__audit_user.sql");
        service = new AnnualReviewService(jdbc);
    }
    @AfterEach void cleanup() { if (root != null) root.execute("drop schema " + schema + " cascade"); }
    private void migration(String name) throws Exception {
        try (var file = getClass().getResourceAsStream("/db/migration/" + name)) {
            jdbc.execute(new String(file.readAllBytes(), StandardCharsets.UTF_8));
        }
    }
    private UUID insert(Map<String,Object> changes) throws Exception {
        var data = new LinkedHashMap<String,Object>();
        data.put("name","Behandling æøå"); data.put("status","COMPLETED");
        data.put("start","0001-01-01"); data.put("end","9999-12-31");
        data.put("nextReviewDate",today.minusDays(1).toString());
        data.put("lastReviewedDate","2025-12-21");
        data.put("legalBases",List.of(Map.of("gdpr","ART6_1_C","nationalLaw","LAW-1")));
        data.put("affiliation",Map.of("products",List.of("SYSTEM-143")));
        data.put("additionalDescription","Alt annet skal beholdes");
        data.putAll(changes);
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into process values (?,?::jsonb,'Test editor',timestamp '2020-01-01',
                'Test editor',timestamp '2026-01-01')
                """,id,mapper.writeValueAsString(data));
        return id;
    }
    private JsonNode data(UUID id) throws Exception {
        return mapper.readTree(jdbc.queryForObject("select data::text from process where process_id=?",String.class,id));
    }
    @Test void migrationKeepsExistingDataAndAddsOnlyMissingDeadlines() throws Exception {
        var unknownDates = new HashMap<String,Object>();
        unknownDates.put("lastReviewedDate",null); unknownDates.put("nextReviewDate",null);
        UUID unknown = insert(unknownDates);
        UUID known = insert(Map.of("lastReviewedDate","2024-02-29","nextReviewDate",""));
        UUID preserved = insert(Map.of("nextReviewDate","2030-01-01","revisionText","Behold meg"));
        var before = data(preserved);
        var unknownBefore = data(unknown).deepCopy(); ((com.fasterxml.jackson.databind.node.ObjectNode)unknownBefore).remove("nextReviewDate");
        migration("V1.55__annual_process_review.sql");
        var serverToday = jdbc.queryForObject("select (current_timestamp at time zone 'Europe/Oslo')::date",java.sql.Date.class).toLocalDate();
        assertThat(data(unknown).path("nextReviewDate").asText()).isEqualTo(serverToday.plusYears(1).toString());
        assertThat(data(unknown).path("lastReviewedDate").isNull()).isTrue();
        var unknownAfter = data(unknown).deepCopy(); ((com.fasterxml.jackson.databind.node.ObjectNode)unknownAfter).remove("nextReviewDate");
        assertThat(unknownAfter).isEqualTo(unknownBefore);
        assertThat(data(known).path("nextReviewDate").asText()).isEqualTo("2025-02-28");
        assertThat(data(preserved)).isEqualTo(before);
        assertThat(jdbc.queryForObject("select last_modified_by from process where process_id=?",String.class,unknown)).isEqualTo("Test editor");
    }
    @Test void onlyExpiredActiveProcessesAreFlaggedAndAllOtherFieldsAndHistorySurvive() throws Exception {
        UUID overdue = insert(Map.of());
        UUID dueToday = insert(Map.of("nextReviewDate",today.toString()));
        UUID future = insert(Map.of("nextReviewDate",today.plusDays(1).toString()));
        UUID ended = insert(Map.of("end",today.minusDays(1).toString()));
        UUID notStarted = insert(Map.of("start",today.plusDays(1).toString()));
        UUID already = insert(Map.of("status","NEEDS_REVISION","revisionText","Manuell begrunnelse"));
        UUID unfinished = insert(Map.of("status","IN_PROGRESS"));
        UUID policyId = UUID.randomUUID();
        jdbc.update("insert into policy values (?,?)",policyId,overdue);
        var before = data(overdue);
        assertThat(service.flagOverdue(today)).isEqualTo(2);
        var expected = ((com.fasterxml.jackson.databind.node.ObjectNode)before).deepCopy();
        expected.put("status","NEEDS_REVISION");
        expected.put("revisionText","Årlig gjennomgang: Revisjonsfristen 2026-12-21 er passert.");
        assertThat(data(overdue)).isEqualTo(expected);
        assertThat(data(unfinished).path("status").asText()).isEqualTo("NEEDS_REVISION");
        for (UUID id : List.of(dueToday,future,ended,notStarted)) assertThat(data(id).path("status").asText()).isEqualTo("COMPLETED");
        assertThat(data(already).path("revisionText").asText()).isEqualTo("Manuell begrunnelse");
        assertThat(jdbc.queryForObject("select count(*) from audit_version",Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select data->'data' = ?::jsonb from audit_version where table_id=?",Boolean.class,mapper.writeValueAsString(expected),overdue.toString())).isTrue();
        assertThat(jdbc.queryForObject("select user_id from audit_version where table_id=?",String.class,overdue.toString())).isEqualTo("Automatisk årlig gjennomgang");
        assertThat(jdbc.queryForObject("select last_modified_by from process where process_id=?",String.class,overdue)).isEqualTo("Test editor");
        assertThat(jdbc.queryForObject("select data->'policies'->0->>'id' from audit_version where table_id=?",String.class,overdue.toString())).isEqualTo(policyId.toString());
        assertThat(jdbc.queryForObject("select process_id from policy where policy_id=?",UUID.class,policyId)).isEqualTo(overdue);
        assertThat(service.flagOverdue(today)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from audit_version",Integer.class)).isEqualTo(2);
    }
    @Test void anExistingReasonIsNotOverwrittenAndAnAuditFailureRollsBackTheStatus() throws Exception {
        UUID id = insert(Map.of("revisionText","Eksisterende begrunnelse"));
        jdbc.execute("alter table audit_version add constraint reject_test_actor check (user_id <> 'Automatisk årlig gjennomgang')");
        assertThatThrownBy(() -> service.flagOverdue(today)).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThat(data(id).path("status").asText()).isEqualTo("COMPLETED");
        jdbc.execute("alter table audit_version drop constraint reject_test_actor");
        service.flagOverdue(today);
        assertThat(data(id).path("revisionText").asText()).isEqualTo("Eksisterende begrunnelse");
    }
    @Test void aConcurrentConfirmedReviewCannotBeOverwrittenByTheDeadlineJob() throws Exception {
        UUID id = insert(Map.of());
        try (var connection = source.getConnection(); var statement = connection.prepareStatement(
                "update process set data=jsonb_set(data,'{nextReviewDate}',to_jsonb(?::text)) where process_id=?")) {
            connection.setAutoCommit(false);
            statement.setString(1,today.plusYears(1).toString()); statement.setObject(2,id); statement.executeUpdate();
            try (var executor = Executors.newSingleThreadExecutor()) {
                var running = executor.submit(() -> service.flagOverdue(today));
                assertThatThrownBy(() -> running.get(100,TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                connection.commit();
                assertThat(running.get(5,TimeUnit.SECONDS)).isZero();
            }
        }
        assertThat(data(id).path("status").asText()).isEqualTo("COMPLETED");
        assertThat(jdbc.queryForObject("select count(*) from audit_version",Integer.class)).isZero();
    }
}
