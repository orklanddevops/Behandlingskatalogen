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
            try (var origin = ConceptPersistenceTest.class.getResourceAsStream("/db/migration/V1.47__concept_import_origin.sql")) {
                statement.execute(new String(origin.readAllBytes(), StandardCharsets.UTF_8));
            }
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

    private Concept fixture() {
        var entity = ConceptServiceTest.entity(UUID.randomUUID(), ConceptData.Status.APPROVED);
        entity.setVersion(null);
        entity.setCreatedBy("Test");
        entity.setCreatedDate(LocalDateTime.now());
        try (var session = factory.openSession()) {
            var transaction = session.beginTransaction();
            session.persist(entity);
            transaction.commit();
        }
        return entity;
    }

    private ConceptResponse update(Concept entity, ConceptData data, Long version) {
        var manager = new org.springframework.orm.jpa.JpaTransactionManager(factory);
        return new org.springframework.transaction.support.TransactionTemplate(manager).execute(transaction -> {
            var em = org.springframework.orm.jpa.SharedEntityManagerCreator.createSharedEntityManager(factory);
            var repository = new JpaRepositoryFactory(em).getRepository(ConceptRepository.class);
            return new ConceptService(repository).update(entity.getId(), new ConceptRequest(version, data));
        });
    }

    @Test void serviceStoresAndRemovesBothDirectionsAtomicallyAndRejectsStaleTargetEdits() {
        var first = fixture();
        var second = fixture();
        var original = second.getData();
        update(first, first.getData().withRelations(List.of(
                new ConceptData.Relation(second.getId(), ConceptData.RelationType.BROADER))), first.getVersion());
        Concept refreshed;
        try (var session = factory.openSession()) {
            refreshed = session.find(Concept.class, second.getId());
            assertThat(refreshed.getData()).isEqualTo(original.withRelations(List.of(
                    new ConceptData.Relation(first.getId(), ConceptData.RelationType.NARROWER))));
            assertThat(refreshed.getVersion()).isGreaterThan(second.getVersion());
        }
        assertThatThrownBy(() -> update(second, original, second.getVersion()))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        update(refreshed, refreshed.getData().withRelations(List.of()), refreshed.getVersion());
        try (var session = factory.openSession()) {
            assertThat(session.find(Concept.class, first.getId()).getData().relations()).isEmpty();
            assertThat(session.find(Concept.class, second.getId()).getData().relations()).isEmpty();
        }
        verify(audit, atLeastOnce()).save(argThat(entry ->
                second.getId().toString().equals(entry.getTableId())
                && entry.getAction() == no.nav.data.common.auditing.domain.Action.UPDATE));
    }

    @Test void migrationBackfillsExistingRelationsWithoutDuplicatesOrMetadataLoss() throws Exception {
        var untouched = fixture();
        for (var type : ConceptData.RelationType.values()) {
            var first = fixture();
            var second = fixture();
            try (var session = factory.openSession()) {
                var transaction = session.beginTransaction();
                var entity = session.find(Concept.class, first.getId());
                entity.setData(entity.getData().withRelations(List.of(new ConceptData.Relation(second.getId(), type))));
                transaction.commit();
            }
            executeRelationMigration();
            ConceptData.RelationType reverse = switch (type) {
                case RELATED -> ConceptData.RelationType.RELATED;
                case BROADER -> ConceptData.RelationType.NARROWER;
                case NARROWER -> ConceptData.RelationType.BROADER;
            };
            Long version;
            try (var session = factory.openSession()) {
                var loaded = session.find(Concept.class, second.getId());
                assertThat(loaded.getData()).isEqualTo(second.getData().withRelations(List.of(
                        new ConceptData.Relation(first.getId(), reverse))));
                version = loaded.getVersion();
                assertThat(version).isEqualTo(second.getVersion() + 1);
            }
            executeRelationMigration();
            try (var session = factory.openSession()) {
                assertThat(session.find(Concept.class, second.getId()).getVersion()).isEqualTo(version);
                assertThat(session.find(Concept.class, untouched.getId()).getVersion()).isEqualTo(untouched.getVersion());
            }
        }
    }


    @Test void suggestionsAreDistinctBoundedAndSearchAllMatchingConcepts() {
        for (int index = 0; index < 13; index++) {
            var entity = fixture();
            try (var session = factory.openSession()) {
                var transaction = session.beginTransaction();
                var stored = session.find(Concept.class, entity.getId());
                var old = stored.getData();
                stored.setData(new ConceptData(" Forslag " + index + " ", old.definition(), old.explanation(),
                        old.examples(), old.sources(), old.relations(), old.lastRevised(), "Helse", old.owner(),
                        index == 12 ? ConceptData.Status.DEPRECATED : ConceptData.Status.APPROVED));
                transaction.commit();
            }
        }
        try (var session = factory.openSession()) {
            var repository = new JpaRepositoryFactory(session).getRepository(ConceptRepository.class);
            assertThat(repository.suggest("name", "%forslag%", "APPROVED", "helse")).hasSize(10)
                    .doesNotContain("Forslag 12").allMatch(value -> value.equals(value.trim()));
            assertThat(repository.suggest("domain", "%hel%", "APPROVED", "")).containsExactly("Helse");
            assertThat(repository.suggest("name", "%forslag 12%", "APPROVED", "")).isEmpty();
            assertThat(repository.suggest("name", "%forslag 12%", "DEPRECATED", "")).containsExactly("Forslag 12");
            assertThat(repository.suggest("name", ConceptService.pattern("forslag%"), "", "")).isEmpty();
        }
    }


    @Test void importOriginSurvivesEditsAndBothIdentifiersPreventDuplicateImports() {
        var first = fixture();
        var origin = new no.nav.data.polly.term.importer.ConceptOrigin(UUID.randomUUID().toString(),
                "https://example.org/concepts/" + UUID.randomUUID(), "https://data.norge.no/concepts/example",
                "Utgiver", "2026-01-01", "APPROVED", "nb", java.time.Instant.parse("2026-12-10T00:00:00Z"), List.of());
        try (var session = factory.openSession()) {
            var tx = session.beginTransaction();
            var entity = session.find(Concept.class, first.getId());
            entity.setSourceUri(origin.sourceUri());
            entity.setOrigin(origin);
            tx.commit();
        }
        Concept current;
        try (var session = factory.openSession()) {
            var repository = new JpaRepositoryFactory(session).getRepository(ConceptRepository.class);
            assertThat(repository.findImported(origin.sourceUri(), "other")).isPresent();
            assertThat(repository.findImported("https://different.example", origin.sourceId())).isPresent();
            current = session.find(Concept.class, first.getId());
            assertThat(current.getOrigin()).isEqualTo(origin);
        }
        update(current, current.getData().withRelations(List.of()), current.getVersion());
        try (var session = factory.openSession()) {
            assertThat(session.find(Concept.class, first.getId()).getOrigin()).isEqualTo(origin);
        }
        for (boolean sameUri : new boolean[]{true, false}) {
            var duplicate = fixture();
            try (var session = factory.openSession()) {
                var tx = session.beginTransaction();
                var entity = session.find(Concept.class, duplicate.getId());
                entity.setSourceUri(sameUri ? origin.sourceUri() : "https://other.example/" + UUID.randomUUID());
                entity.setOrigin(new no.nav.data.polly.term.importer.ConceptOrigin(
                        sameUri ? UUID.randomUUID().toString() : origin.sourceId(), entity.getSourceUri(),
                        origin.sourceUrl(), origin.publisher(), "", "", "nb", origin.importedAt(), List.of()));
                assertThatThrownBy(tx::commit).hasRootCauseInstanceOf(org.postgresql.util.PSQLException.class);
                if (tx.isActive()) tx.rollback();
            }
        }
    }

    private void executeRelationMigration() throws Exception {
        try (var connection = DriverManager.getConnection(System.getenv("BK_CONCEPT_TEST_DB"), "bk_test", "");
             var statement = connection.createStatement();
             var migration = getClass().getResourceAsStream("/db/migration/V1.46__bidirectional_concept_relations.sql")) {
            statement.execute(new String(migration.readAllBytes(), StandardCharsets.UTF_8));
        }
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
