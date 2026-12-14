package no.nav.data.polly.codelist;

import jakarta.persistence.EntityManager;
import no.nav.data.common.auditing.AuditVersionListener;
import no.nav.data.common.auditing.domain.Action;
import no.nav.data.common.auditing.domain.AuditVersionRepository;
import no.nav.data.integration.eadm.OrganisationChartStore;
import no.nav.data.integration.eadm.OrganisationChart;
import no.nav.data.polly.codelist.domain.*;
import no.nav.data.polly.codelist.dto.CodelistRequestValidator;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import no.nav.data.polly.process.domain.repo.ProcessRepositoryImpl;
import no.nav.data.polly.process.domain.repo.ProcessRepository;
import no.nav.data.polly.policy.domain.PolicyRepositoryImpl;
import no.nav.data.polly.policy.domain.PolicyRepository;
import no.nav.data.polly.disclosure.domain.DisclosureRepositoryImpl;
import no.nav.data.polly.disclosure.domain.DisclosureRepository;
import org.springframework.orm.jpa.*;
import org.springframework.orm.jpa.vendor.HibernateJpaDialect;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named = "BK_LOVDATA_TEST_DB", matches = ".+")
class NationalLawCleanupDatabaseTest {
    private PGSimpleDataSource dataSource;
    private JdbcTemplate jdbc;
    private TransactionTemplate transaction;
    private SessionFactory factory;
    private String schema;
    private AuditVersionRepository previousAudit;
    private AuditVersionRepository audit;
    private NationalLawCleanupService service;
    private CodelistService codelists;

    @BeforeEach void start() throws Exception {
        schema = "lawcleanup_" + UUID.randomUUID().toString().replace("-", "");
        dataSource = new PGSimpleDataSource();
        dataSource.setURL(System.getenv("BK_LOVDATA_TEST_DB"));
        dataSource.setUser("bk_test");
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("create schema " + schema);
        dataSource.setCurrentSchema(schema);
        jdbc.execute("""
                create table codelist (
                  list_name text not null, code text not null, short_name text, description text,
                  system_type text, organization_number text, created_by text, created_date timestamp,
                  last_modified_by text, last_modified_date timestamp, primary key(list_name,code));
                create table process (id text primary key, data jsonb);
                create table policy (id text primary key, data jsonb);
                create table disclosure (id text primary key, data jsonb);
                """);
        for (String file : List.of("V1.51__lovdata_search_and_import.sql", "V1.52__national_law_reference_guard.sql", "V1.53__multiple_supplementary_laws.sql")) {
            jdbc.execute(Files.readString(Path.of("../../polly-app/src/main/resources/db/migration/" + file)));
        }
        previousAudit = (AuditVersionRepository) ReflectionTestUtils.getField(AuditVersionListener.class, "repository");
        audit = mock(AuditVersionRepository.class);
        AuditVersionListener.setRepo(audit);
        var configuration = new Configuration().addAnnotatedClass(Codelist.class).setProperty("hibernate.hbm2ddl.auto", "validate");
        configuration.getProperties().put("hibernate.connection.datasource", dataSource);
        factory = configuration.buildSessionFactory();
        var manager = new JpaTransactionManager(factory);
        manager.setDataSource(dataSource);
        manager.setJpaDialect(new HibernateJpaDialect());
        transaction = new TransactionTemplate(manager);
        EntityManager em = SharedEntityManagerCreator.createSharedEntityManager(factory);
        var repository = mock(CodelistRepository.class);
        when(repository.findAll()).thenAnswer(call -> em.createQuery("from Codelist", Codelist.class).getResultList());
        var chart = mock(OrganisationChartStore.class);
        when(chart.get()).thenReturn(new OrganisationChart());
        codelists = new CodelistService(repository, chart, new CodelistRequestValidator(null, repository));
        ReflectionTestUtils.setField(codelists, "entityManager", em);
        service = new NationalLawCleanupService(codelists);
        ReflectionTestUtils.setField(service, "entityManager", em);
    }

    @AfterEach void stop() {
        if (factory != null) factory.close();
        AuditVersionListener.setRepo(previousAudit);
        if (jdbc != null) jdbc.execute("drop schema " + schema + " cascade");
    }

    private void law(String code) {
        jdbc.update("insert into codelist(list_name,code,short_name,description) values('NATIONAL_LAW',?,?,?)",
                code, "Navn " + code, "Kommunens beskrivelse " + code);
    }
    private void reference(String table, String id, String code) {
        jdbc.update("insert into " + table + "(id,data) values (?,jsonb_build_object('legalBases',jsonb_build_array(jsonb_build_object('nationalLaw',?::text))))", id, code);
    }
    private NationalLawCleanupService.Preview preview() {
        return transaction.execute(status -> service.preview());
    }
    private NationalLawCleanupService.Deleted delete(String token) {
        return transaction.execute(status -> service.delete(token));
    }
    private int count() { return jdbc.queryForObject("select count(*) from codelist where list_name='NATIONAL_LAW'", Integer.class); }

    @Test void preservesEveryKindOfReferenceAndOtherCodebooksAndAuditsDeletion() {
        for (String code : List.of("PROCESS", "POLICY", "DISCLOSURE", "ENDED", "UNUSED")) law(code);
        reference("process", "p", "PROCESS");
        reference("policy", "p", "POLICY");
        reference("disclosure", "d", "DISCLOSURE");
        reference("process", "ended", "ENDED");
        jdbc.execute("update process set data=data || '{\"end\":\"2020-01-01\"}' where id='ended'");
        jdbc.execute("insert into codelist(list_name,code,short_name,description) values('PURPOSE','UNUSED','Behold','Behold')");
        transaction.executeWithoutResult(status -> codelists.refreshCache());
        var before = jdbc.queryForList("select data::text from process union all select data::text from policy union all select data::text from disclosure", String.class);
        var plan = preview();
        assertThat(plan.total()).isEqualTo(5);
        assertThat(plan.candidates()).extracting(NationalLawCleanupService.Entry::code).containsExactly("UNUSED");
        assertThat(count()).isEqualTo(5);
        assertThat(delete(plan.token()).deleted()).isEqualTo(1);
        assertThat(count()).isEqualTo(4);
        assertThat(jdbc.queryForObject("select count(*) from codelist where list_name='PURPOSE'", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForList("select data::text from process union all select data::text from policy union all select data::text from disclosure", String.class)).containsExactlyInAnyOrderElementsOf(before);
        assertThat(CodelistStaticService.getCodelist(ListName.NATIONAL_LAW, "UNUSED")).isNull();
        verify(audit).save(argThat(event -> event.getAction() == Action.DELETE && event.getTableId().equals("NATIONAL_LAW-UNUSED")));
    }

    @Test void changedUsageOrDescriptionsRequireNewPreviewAndNothingIsDeleted() {
        law("A"); law("B");
        var plan = preview();
        reference("policy", "new", "A");
        assertThatThrownBy(() -> delete(plan.token())).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode().value()).isEqualTo(409));
        assertThat(count()).isEqualTo(2);
        var updated = preview();
        jdbc.update("update codelist set description='Endret' where code='B'");
        assertThatThrownBy(() -> delete(updated.token())).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(audit);
    }

    @Test void rollbackPreservesEntriesAndCache() {
        law("ROLLBACK");
        transaction.executeWithoutResult(status -> codelists.refreshCache());
        String token = preview().token();
        transaction.executeWithoutResult(status -> {
            service.delete(token);
            status.setRollbackOnly();
        });
        assertThat(count()).isEqualTo(1);
        assertThat(CodelistStaticService.getCodelist(ListName.NATIONAL_LAW, "ROLLBACK")).isNotNull();
    }

    @Test void malformedReferencesFailClosed() {
        law("A");
        // Simulate legacy malformed data predating the guard.
        jdbc.execute("alter table process disable trigger process_national_law_guard");
        jdbc.execute("insert into process values ('invalid','{\"legalBases\":{\"nationalLaw\":\"A\"}}')");
        assertThatThrownBy(this::preview).isInstanceOf(RuntimeException.class);
        assertThat(count()).isEqualTo(1);
        verifyNoInteractions(audit);
    }

    @Test void deletingImportedEntryKeepsLovdataIndexAndRemovesOnlyItsBinding() {
        law("IMPORTED");
        jdbc.execute("""
                insert into lovdata_document values('LOV-1','LAW','Tittel','Kort','https://lovdata.no/lov/1','','','','','',true,now());
                insert into lovdata_import(document_id,code) values('LOV-1','IMPORTED');
                """);
        assertThat(delete(preview().token()).deleted()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from lovdata_import", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from lovdata_document", Integer.class)).isEqualTo(1);
        assertThat(delete(preview().token()).deleted()).isZero();
    }

    @Test void staleWritersCannotAddDeletedLawsButExistingOrphansAllowUnrelatedEdits() {
        law("A");
        delete(preview().token());
        for (String table : List.of("process", "policy", "disclosure")) {
            assertThatThrownBy(() -> reference(table, "stale", "A")).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        }
        jdbc.execute("alter table process disable trigger process_national_law_guard");
        reference("process", "old", "LEGACY_ORPHAN");
        jdbc.execute("alter table process enable trigger process_national_law_guard");
        jdbc.execute("update process set data=data || '{\"name\":\"New name\"}'");
        assertThat(jdbc.queryForObject("select data->>'name' from process", String.class)).isEqualTo("New name");
    }

    @Test void waitsForConcurrentWriterAndThenRejectsStalePlan() throws Exception {
        law("CONCURRENT");
        String token = preview().token();
        try (var connection = dataSource.getConnection(); var executor = Executors.newSingleThreadExecutor()) {
            connection.setAutoCommit(false);
            try (var statement = connection.prepareStatement("insert into process values('writer','{\"legalBases\":[{\"nationalLaw\":\"CONCURRENT\"}]}')")) {
                statement.executeUpdate();
            }
            var started = new CountDownLatch(1);
            var removal = executor.submit(() -> {
                started.countDown();
                return delete(token);
            });
            assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
            connection.commit();
            assertThatThrownBy(() -> removal.get(10, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(ResponseStatusException.class);
        }
        assertThat(count()).isEqualTo(1);
        verifyNoInteractions(audit);
    }
    @Test void cleanupAndAllUsageQueriesFindEverySupplementaryLawWithoutChangingLegacyData() {
        for (String code : List.of("LEGACY", "FIRST", "SECOND", "UNUSED")) law(code);
        reference("process", "legacy", "LEGACY");
        String original = jdbc.queryForObject("select data::text from process where id='legacy'", String.class);
        for (String table : List.of("process", "policy", "disclosure")) {
            jdbc.update("insert into " + table + "(id,data) values ('multi',?::jsonb)", """
                    {"legalBases":[{"gdpr":"ART61C","supplementaryLaws":[
                        {"nationalLaw":"FIRST","description":"§ 1 Første"},
                        {"nationalLaw":"SECOND","description":"§ 2 Andre"}]}]}
                    """);
            // Real repository SQL is exercised against UUID IDs as in production.
            jdbc.execute("alter table " + table + " add column " + table + "_id uuid");
            jdbc.update("update " + table + " set " + table + "_id=? where id='multi'", UUID.fromString("00000000-0000-0000-0000-000000000001"));
        }
        var named = new NamedParameterJdbcTemplate(dataSource);
        var processes = mock(ProcessRepository.class);
        var policies = mock(PolicyRepository.class);
        var disclosures = mock(DisclosureRepository.class);
        new ProcessRepositoryImpl(named, processes).findByNationalLaw("SECOND");
        new PolicyRepositoryImpl(named, policies).findByNationalLaw("SECOND");
        new DisclosureRepositoryImpl(named, disclosures).findByNationalLaw("SECOND");
        List<UUID> ids = List.of(UUID.fromString("00000000-0000-0000-0000-000000000001"));
        verify(processes).findAllById(ids);
        verify(policies).findAllById(ids);
        verify(disclosures).findAllById(ids);
        var plan = preview();
        assertThat(plan.candidates()).extracting(NationalLawCleanupService.Entry::code).containsExactly("UNUSED");
        assertThat(delete(plan.token()).deleted()).isEqualTo(1);
        assertThat(count()).isEqualTo(3);
        assertThat(jdbc.queryForObject("select data::text from process where id='legacy'", String.class)).isEqualTo(original);
    }

    @Test void newReferenceInSecondSupplementaryLawInvalidatesPreviewAndStaleWritersAreRejected() {
        law("FIRST"); law("SECOND");
        String token = preview().token();
        jdbc.update("insert into policy values ('multi',?::jsonb)", """
                {"legalBases":[{"supplementaryLaws":[{"nationalLaw":"FIRST"},{"nationalLaw":"SECOND"}]}]}
                """);
        assertThatThrownBy(() -> delete(token)).isInstanceOf(ResponseStatusException.class);
        jdbc.execute("delete from policy");
        assertThat(delete(preview().token()).deleted()).isEqualTo(2);
        for (String table : List.of("process", "policy", "disclosure")) {
            assertThatThrownBy(() -> jdbc.update("insert into " + table + " values ('stale',?::jsonb)", """
                    {"legalBases":[{"supplementaryLaws":[{"nationalLaw":"SECOND"}]}]}
                    """)).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        }
    }

    @Test void malformedSupplementaryLawFieldsStopCleanup() {
        law("A");
        jdbc.execute("alter table process disable trigger process_national_law_guard");
        for (String json : List.of(
                "{\"legalBases\":[{\"supplementaryLaws\":{\"nationalLaw\":\"A\"}}]}",
                "{\"legalBases\":[{\"supplementaryLaws\":[null]}]}",
                "{\"legalBases\":[{\"supplementaryLaws\":[{\"nationalLaw\":123}]}]}")) {
            jdbc.execute("delete from process");
            jdbc.update("insert into process values ('bad',?::jsonb)", json);
            assertThatThrownBy(this::preview).isInstanceOf(RuntimeException.class);
            assertThat(count()).isEqualTo(1);
        }
    }

}
