package no.nav.data.polly.term.local;

import jakarta.persistence.OptimisticLockException;
import no.nav.data.common.auditing.AuditVersionListener;
import no.nav.data.common.auditing.domain.AuditVersionRepository;
import org.hibernate.SessionFactory;
import org.hibernate.StaleObjectStateException;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;
import java.nio.charset.StandardCharsets;
import java.sql.DriverManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named = "BK_CONCEPT_TEST_DB", matches = ".+")
class ConceptPersistenceTest {
    private static SessionFactory factory;
    private static AuditVersionRepository previous;
    private static final AuditVersionRepository audit = mock(AuditVersionRepository.class);
    @BeforeAll static void start() throws Exception {
        String url = System.getenv("BK_CONCEPT_TEST_DB");
        try (var connection = DriverManager.getConnection(url, "bk_test", "");
             var statement = connection.createStatement();
             var migration = ConceptPersistenceTest.class.getResourceAsStream("/db/migration/V1.45__local_concepts.sql")) {
            statement.execute(new String(migration.readAllBytes(), StandardCharsets.UTF_8));
        }
        previous = (AuditVersionRepository) ReflectionTestUtils.getField(AuditVersionListener.class, "repository");
        AuditVersionListener.setRepo(audit);
        factory = new Configuration().addAnnotatedClass(Concept.class)
                .setProperty("hibernate.connection.url", url)
                .setProperty("hibernate.connection.username", "bk_test")
                .setProperty("hibernate.connection.password", "")
                .setProperty("hibernate.hbm2ddl.auto", "validate").buildSessionFactory();
    }
    @AfterAll static void stop() {
        if (factory != null) factory.close();
        AuditVersionListener.setRepo(previous);
    }
    @Test void migrationPersistsMetadataAuditsAndQueriesTheRealDatabase() {
        var id = UUID.randomUUID();
        var entity = ConceptServiceTest.entity(id, ConceptData.Status.APPROVED);
        entity.setVersion(null);
        entity.setCreatedBy("Test");
        entity.setCreatedDate(LocalDateTime.now());
        try (var session = factory.openSession()) {
            var tx = session.beginTransaction();
            session.persist(entity);
            tx.commit();
        }
        try (var session = factory.openSession()) {
            var repository = new JpaRepositoryFactory(session).getRepository(ConceptRepository.class);
            var matches = repository.search("%forklaring%", "APPROVED", "helse", PageRequest.of(0, 20));
            assertThat(matches.getContent()).anySatisfy(loaded -> {
                assertThat(loaded.getId()).isEqualTo(id);
                assertThat(loaded.getData()).isEqualTo(entity.getData());
                assertThat(loaded.getVersion()).isZero();
            });
            assertThat(repository.search("%", "DRAFT", "", PageRequest.of(0, 20))).isEmpty();
            assertThat(repository.search("%", "", "annet", PageRequest.of(0, 20))).isEmpty();
        }
        verify(audit, atLeastOnce()).save(argThat(entry -> "LOCAL_CONCEPT".equals(entry.getTable()) && id.toString().equals(entry.getTableId())));
        try (var first = factory.openSession(); var second = factory.openSession()) {
            var tx1 = first.beginTransaction();
            var tx2 = second.beginTransaction();
            var one = first.find(Concept.class, id);
            var two = second.find(Concept.class, id);
            one.setData(ConceptServiceTest.data(ConceptData.Status.DEPRECATED, "Eier", "Helse", null, List.of()));
            tx1.commit();
            two.setData(ConceptServiceTest.data(ConceptData.Status.IN_REVIEW, "Eier", "Helse", null, List.of()));
            assertThatThrownBy(tx2::commit).isInstanceOfAny(OptimisticLockException.class, StaleObjectStateException.class);
            if (tx2.isActive()) tx2.rollback();
        }
    }
}
