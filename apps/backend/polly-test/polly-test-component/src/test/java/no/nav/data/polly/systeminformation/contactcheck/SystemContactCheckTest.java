package no.nav.data.polly.systeminformation.contactcheck;

import com.fasterxml.jackson.databind.ObjectMapper;
import no.nav.data.polly.teams.entra.EntraGraphClient;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static no.nav.data.polly.systeminformation.contactcheck.ContactCheckState.*;

@EnabledIfEnvironmentVariable(named="BK_CONTACT_CHECK_TEST_DB", matches=".+")
class SystemContactCheckTest {
    private final String id = "a1000000-0000-4000-8000-000000000001";
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    private JdbcTemplate jdbc, root;
    private String schema;
    private DriverManagerDataSource source;
    private EntraGraphClient graph;
    private SystemContactCheckStore store;
    private SystemContactCheckService service;

    @BeforeEach @SuppressWarnings("unchecked")
    void setup() throws Exception {
        String url = System.getenv("BK_CONTACT_CHECK_TEST_DB");
        root = new JdbcTemplate(new DriverManagerDataSource(url, "bk_test", ""));
        schema = "contact_test_" + UUID.randomUUID().toString().replace("-", "");
        root.execute("create schema " + schema);
        source = new DriverManagerDataSource(url + "?currentSchema=" + schema, "bk_test", "");
        jdbc = new JdbcTemplate(source);
        jdbc.execute("create table codelist (list_name text, code text, short_name text, primary key (list_name,code))");
        jdbc.execute("create table system_information (id uuid primary key, system_code text unique, data jsonb)");
        try (var migration = getClass().getResourceAsStream("/db/migration/V1.54__system_contact_checks.sql")) {
            jdbc.execute(new String(migration.readAllBytes(), StandardCharsets.UTF_8));
        }
        store = new SystemContactCheckStore(jdbc, mapper);
        graph = mock(EntraGraphClient.class);
        ObjectProvider<EntraGraphClient> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(graph);
        service = new SystemContactCheckService(store, provider, true);
        when(graph.uri(anyString(), anyMap())).thenAnswer(call -> URI.create("https://graph.microsoft.com/v1.0/" + call.getArgument(0)));
    }
    @AfterEach void cleanup() { if (root != null) root.execute("drop schema " + schema + " cascade"); }

    private void system(String code, String data) {
        jdbc.update("insert into codelist values ('SYSTEM',?,?)", code, "Test " + code);
        // Deliberately unrelated UUID: references must be loaded by system code after ID normalization.
        jdbc.update("insert into system_information values (?, ?, ?::jsonb)", UUID.randomUUID(), code, data);
    }
    private String data(String person) {
        return """
                {"systemOwner":{"id":"%s","name":"Test person","email":"test@example.org"},
                 "administrators":[{"id":"%s","name":"Test person","email":"test@example.org"}],
                 "itResponsible":{"id":"legacy-id","name":"Legacy person","email":""},
                 "notes":"Behold æøå og alle tidligere opplysninger"}
                """.formatted(person, person.toUpperCase(Locale.ROOT));
    }
    private void result(boolean enabled) throws Exception {
        when(graph.get(any())).thenReturn(Optional.of(mapper.readTree("{\"id\":\"" + id + "\",\"accountEnabled\":" + enabled + "}")));
    }

    @Test void checksUniquePeopleRetainsEveryRoleAndNeverRewritesResponsibilities() throws Exception {
        system("SYSTEM-143", data(id)); system("SYSTEM-176", data(id));
        var before = jdbc.queryForList("select data::text from system_information order by system_code");
        result(false);
        service.check();
        verify(graph, times(1)).get(any());
        var overview = service.overview(null);
        assertThat(overview.totalBindings()).isEqualTo(6);
        assertThat(overview.findings()).filteredOn(f -> f.status().equals("DISABLED")).hasSize(4);
        assertThat(overview.findings()).filteredOn(f -> f.status().equals("UNVERIFIABLE")).hasSize(2);
        assertThat(jdbc.queryForList("select data::text from system_information order by system_code")).isEqualTo(before);
        assertThat(store.run().failed()).isFalse();
        assertThat(store.run().lastSuccess()).isNotNull();
    }
    @Test void replacedRolesDisappearImmediatelyAndRecoveryClearsWarning() throws Exception {
        system("SYSTEM-1", data(id)); result(false); service.check();
        assertThat(service.overview("SYSTEM-1").findings()).hasSize(3);
        result(true); service.check();
        assertThat(service.overview("SYSTEM-1").findings()).allMatch(f -> f.status().equals("UNVERIFIABLE"));
        jdbc.update("update system_information set data='{}'::jsonb where system_code='SYSTEM-1'");
        assertThat(service.overview(null).findings()).isEmpty();
        service.check();
        assertThat(store.states()).isEmpty();
    }
    @Test void missingAccountNeedsConfirmationAndCannotBeInferredFromPermissionFailure() throws Exception {
        system("SYSTEM-1", data(id));
        when(graph.get(any())).thenReturn(Optional.empty()); service.check();
        assertThat(store.states().get(id).status()).isEqualTo(Status.PENDING_MISSING);
        var old = store.states().get(id);
        store.save(new ContactCheckState(id, old.status(), old.lastAttempt(), old.lastSuccess(), Instant.now().minusSeconds(50000), false));
        service.check();
        assertThat(store.states().get(id).status()).isEqualTo(Status.MISSING);
        when(graph.get(any())).thenThrow(new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN));
        service.check();
        assertThat(store.states().get(id).status()).isEqualTo(Status.MISSING);
        assertThat(store.states().get(id).lookupFailed()).isTrue();
        assertThat(store.run().failed()).isTrue();
    }
    @Test void missingAccountEnabledAndMismatchedIdAreLookupFailuresNotDisabledAccounts() throws Exception {
        system("SYSTEM-1", data(id));
        when(graph.get(any())).thenReturn(Optional.of(mapper.readTree("{\"id\":\"" + id + "\"}")));
        service.check();
        assertThat(store.states().get(id).lookupFailed()).isTrue();
        assertThat(store.states().get(id).status()).isEqualTo(Status.UNVERIFIABLE);
        when(graph.get(any())).thenReturn(Optional.of(mapper.readTree("{\"id\":\"" + UUID.randomUUID() + "\",\"accountEnabled\":false}")));
        service.check();
        assertThat(store.states().get(id).status()).isEqualTo(Status.UNVERIFIABLE);
    }
    @Test void perSystemResultDoesNotExposeOtherSystemsAndRemovedSystemsDisappear() throws Exception {
        system("SYSTEM-1", data(id)); system("SYSTEM-2", data(id));
        assertThat(service.overview("SYSTEM-1").findings()).allMatch(f -> f.systemCode().equals("SYSTEM-1"));
        jdbc.update("delete from codelist where code='SYSTEM-2'");
        assertThat(service.overview(null).findings()).allMatch(f -> f.systemCode().equals("SYSTEM-1"));
    }
    @Test void sharedDatabaseLockPreventsAnotherInstanceFromChecking() throws Exception {
        var mockService = mock(SystemContactCheckService.class);
        var job = new SystemContactCheckJob(mockService, source, store);
        try (var connection = source.getConnection(); var statement = connection.createStatement()) {
            statement.execute("select pg_advisory_lock(764831902)");
            try { job.run(); verify(mockService, never()).check(); assertThat(store.run().running()).isTrue(); }
            finally { statement.execute("select pg_advisory_unlock(764831902)"); job.destroy(); }
        }
        assertThat(store.run().running()).isFalse();
    }
    @Test @SuppressWarnings("unchecked") void missingDirectoryClientDisablesControl() {
        ObjectProvider<EntraGraphClient> provider = mock(ObjectProvider.class);
        var disabled = new SystemContactCheckService(store, provider, true);
        assertThat(disabled.enabled()).isFalse();
        var job = new SystemContactCheckJob(disabled, source, store);
        try { assertThat(job.request()).isFalse(); assertThat(job.queued()).isFalse(); }
        finally { job.destroy(); }
    }
    @Test void consecutiveFailuresStopAnUnavailableDirectoryWithoutInventingStatuses() {
        for (int i = 1; i <= 5; i++) {
            String contact = "a1000000-0000-4000-8000-00000000000" + i;
            system("SYSTEM-" + i, data(contact));
        }
        when(graph.get(any())).thenThrow(new IllegalStateException("unavailable"));
        service.check();
        verify(graph, times(3)).get(any());
        assertThat(store.run().failed()).isTrue();
        assertThat(service.overview(null).findings()).noneMatch(f -> f.status().equals("MISSING") || f.status().equals("DISABLED"));
    }
    @Test void missingResponsibilitiesIncludeUnregisteredSystemsAndIgnoreOtherCodelists() {
        jdbc.update("insert into codelist values ('SYSTEM','SYSTEM-NONE','No information')");
        jdbc.update("insert into codelist values ('THIRD_PARTY','OTHER','Not a system')");
        system("SYSTEM-NULL", "{\"systemOwner\":null,\"administrators\":null}");
        system("SYSTEM-EMPTY", "{\"systemOwner\":{},\"administrators\":[]}");
        system("SYSTEM-BLANK", "{\"systemOwner\":{\"id\":\"  \"},\"administrators\":[{\"id\":\" \"},{\"name\":\"No ID\"}]}");
        system("SYSTEM-OWNED", "{\"systemOwner\":{\"id\":\"owner\"}}");
        system("SYSTEM-ADMIN", "{\"administrators\":[{\"id\":\"\"},{\"id\":\"administrator\"}]}");
        var before = jdbc.queryForList("select data::text from system_information order by system_code");
        var result = service.responsibilityOverview();
        assertThat(result.withoutOwner()).containsExactly("SYSTEM-ADMIN","SYSTEM-BLANK","SYSTEM-EMPTY","SYSTEM-NONE","SYSTEM-NULL");
        assertThat(result.withoutAdministrator()).containsExactly("SYSTEM-BLANK","SYSTEM-EMPTY","SYSTEM-NONE","SYSTEM-NULL","SYSTEM-OWNED");
        assertThat(result.ownerNeedsFollowUp()).isEmpty();
        assertThat(jdbc.queryForList("select data::text from system_information order by system_code")).isEqualTo(before);
        verify(graph, never()).get(any());
    }

    @Test void onlyTheCurrentOwnersConfirmedDisabledOrMissingStateTriggersFollowUp() {
        var now = Instant.now();
        for (Status status : Status.values()) {
            String person = UUID.randomUUID().toString();
            system("SYSTEM-" + status.name(), data("  " + person.toUpperCase(Locale.ROOT) + "  "));
            store.save(new ContactCheckState(person,status,now,now,null,false));
        }
        String failedPerson = UUID.randomUUID().toString();
        system("SYSTEM-ERROR", data(failedPerson));
        store.save(new ContactCheckState(failedPerson,Status.ACTIVE,now,now,null,true));
        String oldDisabledPerson = UUID.randomUUID().toString();
        system("SYSTEM-PREVIOUS-DISABLED", data(oldDisabledPerson));
        store.save(new ContactCheckState(oldDisabledPerson,Status.DISABLED,now,now,null,true));
        // A disabled administrator must not be mistaken for a disabled system owner.
        String administrator = UUID.randomUUID().toString();
        system("SYSTEM-ADMIN-ONLY","{\"administrators\":[{\"id\":\"" + administrator + "\"}]}");
        store.save(new ContactCheckState(administrator,Status.DISABLED,now,now,null,false));
        assertThat(service.responsibilityOverview().ownerNeedsFollowUp())
                .containsExactly("SYSTEM-DISABLED","SYSTEM-MISSING","SYSTEM-PREVIOUS-DISABLED");
        jdbc.update("update system_information set data=jsonb_set(data,'{systemOwner,id}',to_jsonb(?::text)) where system_code='SYSTEM-DISABLED'",UUID.randomUUID().toString());
        jdbc.update("delete from codelist where code='SYSTEM-MISSING'");
        assertThat(service.responsibilityOverview().ownerNeedsFollowUp()).containsExactly("SYSTEM-PREVIOUS-DISABLED");
    }

    @Test void anUnavailableDirectoryDoesNotPreventMissingResponsibilityFilters() {
        system("SYSTEM-EMPTY", "{}");
        org.springframework.beans.factory.ObjectProvider<EntraGraphClient> provider = mock(org.springframework.beans.factory.ObjectProvider.class);
        var disabled = new SystemContactCheckService(store,provider,true);
        var result = disabled.responsibilityOverview();
        assertThat(result.enabled()).isFalse();
        assertThat(result.withoutOwner()).containsExactly("SYSTEM-EMPTY");
        assertThat(result.withoutAdministrator()).containsExactly("SYSTEM-EMPTY");
        assertThat(result.ownerNeedsFollowUp()).isEmpty();
    }

}
