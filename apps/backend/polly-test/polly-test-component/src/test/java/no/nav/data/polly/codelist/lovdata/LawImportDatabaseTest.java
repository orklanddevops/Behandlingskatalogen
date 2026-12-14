package no.nav.data.polly.codelist.lovdata;

import jakarta.persistence.EntityManager;
import no.nav.data.common.auditing.AuditVersionListener;
import no.nav.data.common.auditing.domain.AuditVersionRepository;
import no.nav.data.integration.eadm.OrganisationChartStore;
import no.nav.data.polly.codelist.*;
import no.nav.data.polly.codelist.domain.*;
import no.nav.data.polly.codelist.dto.CodelistRequestValidator;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.jpa.*;
import org.springframework.orm.jpa.vendor.HibernateJpaDialect;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@EnabledIfEnvironmentVariable(named="BK_LOVDATA_TEST_DB",matches=".+")
class LawImportDatabaseTest {
    private PGSimpleDataSource dataSource;
    private JdbcTemplate jdbc;
    private LawRepository repository;
    private LawImportService service;
    private TransactionTemplate transaction;
    private SessionFactory factory;
    private String schema;
    private AuditVersionRepository previousAudit;
    private AuditVersionRepository audit;
    static LawDocument law(String suffix) {
        return new LawDocument("LOV-2020-01-01-"+suffix,"LAW","Lov om eksempel "+suffix,"Eksempelloven "+suffix,
                "https://lovdata.no/lov/2020-01-01-"+suffix,"Departement","Forvaltning","","","",true);
    }
    static LawDocument regulation() {
        return new LawDocument("FOR-2020-01-01-1","REGULATION","Forskrift om eksempel","Eksempelforskriften",
                "https://lovdata.no/forskrift/2020-01-01-1","","","","","",true);
    }
    private List<LawDocument> snapshot() { return List.of(law("1"),law("2"),law("3"),law("4"),regulation()); }

    @BeforeEach void start() throws Exception {
        schema="lovdata_"+UUID.randomUUID().toString().replace("-","");
        dataSource=new PGSimpleDataSource();
        dataSource.setURL(System.getenv("BK_LOVDATA_TEST_DB")); dataSource.setUser("bk_test");
        jdbc=new JdbcTemplate(dataSource); jdbc.execute("create schema "+schema);
        dataSource.setCurrentSchema(schema);
        jdbc.execute("""
            create table codelist (
             list_name text not null, code text not null, short_name text, description text, system_type text, organization_number text,
             created_by text,created_date timestamp,last_modified_by text,last_modified_date timestamp, primary key(list_name,code));
            create table process (id text primary key,data jsonb);
            """);
        jdbc.execute(Files.readString(Path.of("../../polly-app/src/main/resources/db/migration/V1.51__lovdata_search_and_import.sql")));
        previousAudit=(AuditVersionRepository) ReflectionTestUtils.getField(AuditVersionListener.class,"repository");
        audit=mock(AuditVersionRepository.class); AuditVersionListener.setRepo(audit);
        Configuration configuration=new Configuration().addAnnotatedClass(Codelist.class)
                .setProperty("hibernate.hbm2ddl.auto","validate");
        configuration.getProperties().put("hibernate.connection.datasource",dataSource);
        factory=configuration.buildSessionFactory();
        var manager=new JpaTransactionManager(factory);
        manager.setDataSource(dataSource); manager.setJpaDialect(new HibernateJpaDialect());
        transaction=new TransactionTemplate(manager);
        EntityManager entityManager=SharedEntityManagerCreator.createSharedEntityManager(factory);
        repository=new LawRepository(jdbc);
        var codes=mock(CodelistRepository.class);
        when(codes.findAll()).thenAnswer(call -> entityManager.createQuery("from Codelist",Codelist.class).getResultList());
        when(codes.findByListAndCode(any(),anyString())).thenAnswer(call -> entityManager.createQuery(
                "from Codelist where list=:list and code=:code",Codelist.class).setParameter("list",call.getArgument(0))
                .setParameter("code",call.getArgument(1)).getResultStream().findFirst());
        var validator=new CodelistRequestValidator(null,codes);
        var codelists=new CodelistService(codes,mock(OrganisationChartStore.class),validator);
        ReflectionTestUtils.setField(codelists,"entityManager",entityManager);
        service=new LawImportService(repository,codes,codelists);
        transaction.executeWithoutResult(status -> repository.publish(snapshot(),1,1));
    }
    @AfterEach void stop() {
        if (factory!=null) factory.close();
        AuditVersionListener.setRepo(previousAudit);
        if (jdbc!=null) jdbc.execute("drop schema "+schema+" cascade");
    }
    private LawImportService.Imported importId(String id) { return transaction.execute(status -> service.importLaw(id)); }

    @Test void atomicSnapshotPublicationPreservesLocalDescriptionsIdsAndReferences() {
        jdbc.update("insert into codelist(list_name,code,short_name,description,created_by,created_date) values ('NATIONAL_LAW','LEGACY','Eksempelloven 1','Kommunens egen forklaring','Original',?)",LocalDateTime.of(2020,1,1,0,0));
        jdbc.execute("insert into process values ('p','{\"legalBases\":[{\"nationalLaw\":\"LEGACY\"}]}')");
        String before=jdbc.queryForObject("select to_jsonb(c)::text from codelist c where code='LEGACY'",String.class);
        var result=importId(law("1").id());
        assertThat(result.created()).isFalse();
        assertThat(result.entry().getCode()).isEqualTo("LEGACY");
        var changed=law("1");
        var renamed=new LawDocument(changed.id(),changed.kind(),"New official title","New short title",changed.url(),"","","","","",true);
        transaction.executeWithoutResult(status -> repository.publish(List.of(renamed,law("2"),law("3"),law("4"),regulation()),1,1));
        assertThat(importId(changed.id()).entry().getDescription()).isEqualTo("Kommunens egen forklaring");
        assertThat(jdbc.queryForObject("select to_jsonb(c)::text from codelist c where code='LEGACY'",String.class)).isEqualTo(before);
        assertThat(jdbc.queryForObject("select data#>>'{legalBases,0,nationalLaw}' from process",String.class)).isEqualTo("LEGACY");
        assertThat(repository.find(changed.id()).orElseThrow().title()).isEqualTo("New official title");
        assertThat(jdbc.queryForObject("select count(*) from codelist",Integer.class)).isEqualTo(1);
    }

    @Test void concurrentImportsCreateOnlyOneAuditedEntryAndBinding() throws Exception {
        try (var executor=Executors.newFixedThreadPool(2)) {
            var first=executor.submit(() -> importId(law("1").id()));
            var second=executor.submit(() -> importId(law("1").id()));
            assertThat(List.of(first.get(20,TimeUnit.SECONDS).created(),second.get(20,TimeUnit.SECONDS).created()))
                    .containsExactlyInAnyOrder(true,false);
        }
        assertThat(jdbc.queryForObject("select count(*) from codelist",Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from lovdata_import",Integer.class)).isEqualTo(1);
        verify(audit,times(1)).save(argThat(event -> event.getTable().equals("CODELIST") && event.getTableId().equals("NATIONAL_LAW-LOV_2020_01_01_1")));
        assertThat(importId(regulation().id()).entry().getCode()).isEqualTo("FORSKRIFT_2020_01_01_1");
    }

    @Test void failedOrSuspiciousSnapshotKeepsPreviousIndexAndSuccessTimestamp() {
        String before=jdbc.queryForObject("select jsonb_agg(to_jsonb(d) order by document_id)::text from lovdata_document d",String.class);
        var success=repository.status().lastSuccess();
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> repository.publish(List.of(law("1"),regulation()),1,1)))
                .isInstanceOf(IllegalArgumentException.class);
        var invalid=new LawDocument("INVALID","BROKEN","Title","","","","","","","",true);
        var broken=new ArrayList<>(snapshot());broken.add(invalid);
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> repository.publish(broken,1,1))).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThat(jdbc.queryForObject("select jsonb_agg(to_jsonb(d) order by document_id)::text from lovdata_document d",String.class)).isEqualTo(before);
        assertThat(repository.status().lastSuccess()).isEqualTo(success);
        assertThat(jdbc.queryForObject("select count(*) from codelist",Integer.class)).isZero();
    }

    @Test void missingSourceDocumentDoesNotDeleteImportedEntryAndCannotBeImportedAgain() {
        var imported=importId(law("1").id());
        transaction.executeWithoutResult(status -> repository.publish(List.of(law("2"),law("3"),law("4"),regulation()),1,1));
        assertThat(repository.find(law("1").id()).orElseThrow().available()).isFalse();
        assertThat(repository.status().missing()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select description from codelist where code=?",String.class,imported.entry().getCode())).isEqualTo(law("1").title());
        assertThatThrownBy(() -> importId(law("1").id())).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }

    @Test void searchHandlesUnicodeLiteralWildcardsFiltersAndStablePaging() {
        assertThat(repository.search("eksempel","ALL",0).total()).isEqualTo(5);
        assertThat(repository.search("eksempel","REGULATION",0).hits()).extracting(LawDocument::id).containsExactly(regulation().id());
        assertThat(repository.search("LOV_2020_01_01_1","LAW",0).hits()).hasSize(1);
        assertThat(repository.search("%' OR 1=1 --","ALL",0).total()).isZero();
        assertThat(repository.search("eksempel","ALL",1).hits()).isEmpty();
    }
}
