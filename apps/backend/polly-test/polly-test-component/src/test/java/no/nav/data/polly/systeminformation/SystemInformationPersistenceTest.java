package no.nav.data.polly.systeminformation;

import jakarta.persistence.OptimisticLockException;
import no.nav.data.common.auditing.AuditVersionListener;
import no.nav.data.common.auditing.domain.AuditVersionRepository;
import org.hibernate.SessionFactory;
import org.hibernate.StaleObjectStateException;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.sql.DriverManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

// Use an isolated PostgreSQL database, never the application's database.
@EnabledIfEnvironmentVariable(named = "BK_SYSTEM_INFORMATION_TEST_DB", matches = ".+")
class SystemInformationPersistenceTest {
    private static final UUID SUPPLIER_ID = UUID.fromString("b340c9b4-3b1b-4b79-894a-d54cbdc87177");
    private static SessionFactory factory;
    private static AuditVersionRepository previousAuditRepository;
    private static AuditVersionRepository auditRepository;

    @BeforeAll
    static void start() throws Exception {
        String url = System.getenv("BK_SYSTEM_INFORMATION_TEST_DB");
        try (var connection = DriverManager.getConnection(url, "bk_test", ""); var statement = connection.createStatement();
             var migration = SystemInformationPersistenceTest.class.getResourceAsStream("/db/migration/V1.39__system_information.sql")) {
            statement.execute(new String(migration.readAllBytes(), StandardCharsets.UTF_8)
                    .replace("CREATE TABLE SYSTEM_INFORMATION", "CREATE TABLE IF NOT EXISTS SYSTEM_INFORMATION"));
        }
        previousAuditRepository = (AuditVersionRepository) ReflectionTestUtils.getField(AuditVersionListener.class, "repository");
        auditRepository = mock(AuditVersionRepository.class);
        AuditVersionListener.setRepo(auditRepository);
        factory = new Configuration().addAnnotatedClass(SystemInformation.class)
                .setProperty("hibernate.connection.url", url)
                .setProperty("hibernate.connection.username", "bk_test")
                .setProperty("hibernate.connection.password", "")
                .setProperty("hibernate.hbm2ddl.auto", "validate").buildSessionFactory();
    }

    @AfterAll
    static void stop() {
        if (factory != null) factory.close();
        AuditVersionListener.setRepo(previousAuditRepository);
    }

    private SystemInformation create(String code) {
        var entity = new SystemInformation();
        entity.setSystemCode(code + UUID.randomUUID());
        entity.setId(SystemInformationService.idFor(entity.getSystemCode()));
        entity.setCreatedBy("Test employee");
        entity.setCreatedDate(LocalDateTime.now());
        entity.setData(new SystemInformationData(new SystemInformationData.Contact("person", "Ada Hansen", "ada@example.org"),
                List.of(), List.of(), new SystemInformationData.TeamReference("team", "IT"), "IT", "", "", "Original", null, null, "", "", "", "",
                new SystemInformationData.Contact("it", "IT contact", "it@example.org"),
                new SystemInformationData.Technical(new SystemInformationData.Contact("operator", "Operator", "operator@example.org"), 0, "HIGH"),
                new SystemInformationData.Economy(java.math.BigDecimal.ZERO, new java.math.BigDecimal("12345.67"), "https://example.org/agreement", java.time.LocalDate.of(2026, 11, 17), "Three months"),
                new SystemInformationData.Accessibility("RELEVANT", "web", java.util.Map.of("1.1.1", "YES"), java.util.Map.of("1.1.1", "NO")), List.of(SUPPLIER_ID),
                List.of(new SystemInformationData.SystemDocument("ROS", "Risk", "https://example.org/risk"))));
        try (var session = factory.openSession()) {
            var transaction = session.beginTransaction();
            session.persist(entity);
            transaction.commit();
        }
        return entity;
    }

    @Test
    void migrationAndJsonRecordPersistWithAnAuditEntry() {
        var original = create("PERSISTENCE");
        try (var session = factory.openSession()) {
            var loaded = session.find(SystemInformation.class, original.getId());
            assertThat(loaded.getVersion()).isZero();
            assertThat(loaded.getData().systemOwner().name()).isEqualTo("Ada Hansen");
            assertThat(loaded.getData().responsibleTeam().name()).isEqualTo("IT");
            assertThat(loaded.getData().administrators()).isEmpty();
            assertThat(loaded.getData().supplierIds()).containsExactly(SUPPLIER_ID);
            assertThat(loaded.getData().documents()).containsExactly(
                    new SystemInformationData.SystemDocument("ROS", "Risk", "https://example.org/risk"));
            assertThat(loaded.getData().itResponsible().name()).isEqualTo("IT contact");
            assertThat(loaded.getData().technical().technicalOperator().name()).isEqualTo("Operator");
            assertThat(loaded.getData().technical().userCount()).isZero();
            assertThat(loaded.getData().economy().annualCost()).isEqualByComparingTo(java.math.BigDecimal.ZERO);
            assertThat(loaded.getData().economy().purchaseDate()).isEqualTo(java.time.LocalDate.of(2026, 11, 17));
            assertThat(loaded.getData().accessibility().webAnswers()).containsEntry("1.1.1", "YES");
            assertThat(loaded.getData().accessibility().appAnswers()).containsEntry("1.1.1", "NO");
        }
        verify(auditRepository, atLeastOnce()).save(argThat(audit -> audit.getTable().equals("SYSTEM_INFORMATION")
                && audit.getTableId().equals(original.getId().toString())));
    }

    @Test
    void unitUsageQueryAndReplacementPersistWithoutLosingContactData() {
        var original = create("UNIT_REFERENCE");
        try (var session = factory.openSession()) {
            var repository = new org.springframework.data.jpa.repository.support.JpaRepositoryFactory(session)
                    .getRepository(SystemInformationRepository.class);
            var matches = repository.findByOrganisationalUnit("IT");
            var entity = matches.stream().filter(record -> record.getId().equals(original.getId())).findFirst().orElseThrow();
            var before = entity.getData();
            var transaction = session.beginTransaction();
            entity.setData(before.withOrganisationalUnit("NEW_UNIT"));
            transaction.commit();
        }
        try (var session = factory.openSession()) {
            var repository = new org.springframework.data.jpa.repository.support.JpaRepositoryFactory(session)
                    .getRepository(SystemInformationRepository.class);
            assertThat(repository.findByOrganisationalUnit("NEW_UNIT")).anySatisfy(entity -> {
                assertThat(entity.getId()).isEqualTo(original.getId());
                assertThat(entity.getData()).isEqualTo(original.getData().withOrganisationalUnit("NEW_UNIT"));
            });
            assertThat(repository.findByOrganisationalUnit("IT")).noneMatch(entity -> entity.getId().equals(original.getId()));
        }
    }

    @Test
    void supplierUsageQueryFindsTheSavedUuidReferences() {
        var original = create("SUPPLIER_REFERENCE");
        try (var session = factory.openSession()) {
            var repository = new org.springframework.data.jpa.repository.support.JpaRepositoryFactory(session)
                    .getRepository(SystemInformationRepository.class);
            assertThat(repository.findBySupplierId(SUPPLIER_ID)).anyMatch(record -> record.getId().equals(original.getId()));
            assertThat(repository.findBySupplierId(UUID.randomUUID())).isEmpty();
        }
    }

    @Test
    void simultaneousUpdatesCannotSilentlyOverwriteEachOther() {
        var original = create("CONCURRENCY");
        try (var first = factory.openSession(); var second = factory.openSession()) {
            var firstTx = first.beginTransaction();
            var secondTx = second.beginTransaction();
            var one = first.find(SystemInformation.class, original.getId());
            var two = second.find(SystemInformation.class, original.getId());
            one.setData(SystemInformationData.empty());
            firstTx.commit();
            two.setData(SystemInformationData.empty());
            assertThatThrownBy(secondTx::commit).isInstanceOfAny(OptimisticLockException.class, StaleObjectStateException.class);
            if (secondTx.isActive()) secondTx.rollback();
        }
    }
    @Test void multipleItPeopleSurviveDatabaseRoundTripsAndOrganisationChanges() {
        var original = create("MULTI_IT");
        var first = new SystemInformationData.Contact("it-one", "Ada Hansen", "ada@example.org");
        var second = new SystemInformationData.Contact("it-two", "Kari Olsen", "kari@example.org");
        try (var session = factory.openSession()) {
            var tx = session.beginTransaction();
            var entity = session.find(SystemInformation.class, original.getId());
            entity.setData(entity.getData().withItResponsibles(List.of(first, second)).withOrganisationalUnit("NEW"));
            tx.commit();
        }
        try (var session = factory.openSession()) {
            var loaded = session.find(SystemInformation.class, original.getId());
            assertThat(loaded.getData().itResponsibles()).containsExactly(first, second);
            assertThat(loaded.getData().itResponsible()).isEqualTo(first);
            assertThat(loaded.getData().organisationalUnit()).isEqualTo("NEW");
            assertThat(loaded.getData().documents()).isEqualTo(original.getData().documents());
        }
    }

    @Test
    void renamedCodeReadsAndUpdatesTheExistingRowAndPreservesItsIdAndAllSections() {
        var original = create("OLD_SYSTEM_");
        String previousCode = original.getSystemCode();
        String currentCode = "SYSTEM-" + UUID.randomUUID();
        try (var session = factory.openSession()) {
            var tx = session.beginTransaction();
            var stored = session.find(SystemInformation.class, original.getId());
            stored.setSystemCode(currentCode);
            tx.commit();
        }
        assertThat(original.getId()).isNotEqualTo(SystemInformationService.idFor(currentCode));
        var codes = mock(no.nav.data.polly.codelist.CodelistRepository.class);
        when(codes.findByListAndCode(no.nav.data.polly.codelist.domain.ListName.SYSTEM, currentCode))
                .thenReturn(java.util.Optional.of(new no.nav.data.polly.codelist.domain.Codelist()));
        var employees = mock(no.nav.data.polly.teams.ResourceService.class);
        var processors = mock(no.nav.data.polly.processor.domain.repo.ProcessorRepository.class);
        when(processors.existsById(SUPPLIER_ID)).thenReturn(true);
        Long expectedVersion;
        try (var session = factory.openSession()) {
            var tx = session.beginTransaction();
            var repository = new org.springframework.data.jpa.repository.support.JpaRepositoryFactory(session)
                    .getRepository(SystemInformationRepository.class);
            var service = new SystemInformationService(repository, codes, employees, processors);
            var result = service.get(currentCode);
            assertThat(result.data()).isEqualTo(original.getData());
            assertThat(result.version()).isNotNull();
            var saved = service.save(currentCode, new SystemInformationRequest(
                    result.version(), "person", List.of(), List.of(), "IT",
                    "", "", result.data().notes(), false, "", "", "", ""));
            expectedVersion = saved.version();
            assertThat(saved.data()).isEqualTo(original.getData());
            assertThat(repository.findBySystemCode(previousCode)).isEmpty();
            assertThat(repository.findBySystemCode(currentCode).orElseThrow().getId()).isEqualTo(original.getId());
            tx.commit();
        }
        try (var session = factory.openSession()) {
            var repository = new org.springframework.data.jpa.repository.support.JpaRepositoryFactory(session)
                    .getRepository(SystemInformationRepository.class);
            assertThat(repository.findBySystemCode(currentCode).orElseThrow()).satisfies(saved -> {
                assertThat(saved.getId()).isEqualTo(original.getId());
                assertThat(saved.getData()).isEqualTo(original.getData());
                assertThat(saved.getVersion()).isEqualTo(expectedVersion);
            });
            assertThat(session.createQuery("select count(s) from SystemInformation s where s.systemCode = :code", Long.class)
                    .setParameter("code", currentCode).getSingleResult()).isEqualTo(1);
        }
        verifyNoInteractions(employees);
    }

}
