package no.nav.data.polly.mysystems;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static no.nav.data.polly.mysystems.MySystemsOverview.*;

@EnabledIfEnvironmentVariable(named="BK_MY_SYSTEMS_TEST_DB", matches=".+")
class MySystemsDatabaseTest {
    private final UUID me = UUID.fromString("a1000000-0000-4000-8000-000000000001");
    private final UUID other = UUID.fromString("b2000000-0000-4000-8000-000000000002");
    private final ObjectMapper mapper = new ObjectMapper();
    private JdbcTemplate root, jdbc;
    private MySystemsRepository repository;
    private String schema;

    @BeforeEach void setup() {
        String url = System.getenv("BK_MY_SYSTEMS_TEST_DB");
        root = new JdbcTemplate(new DriverManagerDataSource(url,"bk_test",""));
        schema = "my_systems_" + UUID.randomUUID().toString().replace("-","");
        root.execute("create schema " + schema);
        var source = new DriverManagerDataSource(url + "?currentSchema=" + schema,"bk_test","");
        jdbc = new JdbcTemplate(source);
        jdbc.execute("create table codelist (list_name text, code text, short_name text, primary key(list_name,code))");
        jdbc.execute("create table system_information (id uuid primary key, system_code text unique, data jsonb)");
        jdbc.execute("create table process (process_id uuid primary key, data jsonb)");
        jdbc.execute("create table processor (processor_id uuid primary key, data jsonb)");
        repository = new MySystemsRepository(new NamedParameterJdbcTemplate(source));
    }
    @AfterEach void cleanup() { if (root != null) root.execute("drop schema " + schema + " cascade"); }
    private Map<String,String> contact(UUID id) { return Map.of("id",id.toString(),"name","Samme navn","email","same@example.invalid"); }
    private void system(String code, Map<String,Object> data) throws Exception {
        jdbc.update("insert into codelist values ('SYSTEM',?,?)",code,"Navn " + code);
        // Lookup must use the system code even if the internal row UUID predates renumbering.
        jdbc.update("insert into system_information values (?,?,?::jsonb)",UUID.randomUUID(),code,mapper.writeValueAsString(data));
    }
    private UUID party(String name) throws Exception {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into processor values (?,?::jsonb)",id,mapper.writeValueAsString(Map.of("name",name)));
        return id;
    }
    private UUID process(int number, List<String> systems, String status, boolean usesProcessor, List<UUID> processors) throws Exception {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into process values (?,?::jsonb)",id,mapper.writeValueAsString(Map.of(
                "number",number,"name","Behandling " + number,"status",status,
                "affiliation",Map.of("products",systems),
                "dataProcessing",Map.of("dataProcessor",usesProcessor,"processors",processors))));
        return id;
    }

    @Test void findsExactlyTheFourPersonalRolesByObjectIdAndSupportsLegacyItContacts() throws Exception {
        system("SYSTEM-1",Map.of("systemOwner",Map.of("id",me.toString().toUpperCase(Locale.ROOT)),
                "administrators",List.of(contact(me),contact(me))));
        system("SYSTEM-2",Map.of("superUsers",List.of(contact(me))));
        system("SYSTEM-3",Map.of("itResponsibles",List.of(contact(me))));
        system("SYSTEM-4",Map.of("itResponsible",contact(me)));
        system("SYSTEM-OTHER",Map.of("systemOwner",contact(other)));
        system("SYSTEM-EMPTY",Map.of("itResponsibles",List.of(),"itResponsible",contact(me)));
        system("SYSTEM-TECHNICAL",Map.of("technical",Map.of("technicalOperator",contact(me))));
        jdbc.update("insert into codelist values ('SYSTEM','SYSTEM-NO-INFO','Uten informasjon')");
        var all = repository.load(me,Role.ALL);
        assertThat(all.systems()).extracting(MySystem::code).containsExactly("SYSTEM-1","SYSTEM-2","SYSTEM-3","SYSTEM-4");
        assertThat(all.systems().getFirst().roles()).containsExactly(Role.OWNER,Role.ADMINISTRATOR);
        assertThat(repository.load(me,Role.OWNER).systems()).extracting(MySystem::code).containsExactly("SYSTEM-1");
        assertThat(repository.load(me,Role.ADMINISTRATOR).systems()).extracting(MySystem::code).containsExactly("SYSTEM-1");
        assertThat(repository.load(me,Role.SUPERUSER).systems()).extracting(MySystem::code).containsExactly("SYSTEM-2");
        assertThat(repository.load(me,Role.IT_RESOURCE).systems()).extracting(MySystem::code).containsExactly("SYSTEM-3","SYSTEM-4");
        assertThat(repository.load(other,Role.ALL).systems()).extracting(MySystem::code).containsExactly("SYSTEM-OTHER");
    }

    @Test void followsOnlyMySystemLinksDeduplicatesAndKeepsTheReasonForEachConnection() throws Exception {
        UUID both = party("Begge funksjoner"), direct = party("Direkte leverandør"),
                processor = party("Kun databehandler"), unrelated = party("Annen leverandør"),
                unused = party("Ikke brukt");
        system("SYSTEM-1",Map.of("systemOwner",contact(me),"supplierIds",List.of(both,direct,both)));
        system("SYSTEM-2",Map.of("administrators",List.of(contact(me)),"supplierIds",List.of(both)));
        system("SYSTEM-3",Map.of("systemOwner",contact(other),"supplierIds",List.of(unrelated)));
        UUID shared = process(1,List.of("SYSTEM-1","SYSTEM-2","SYSTEM-3","SYSTEM-1"),"NEEDS_REVISION",true,List.of(both,processor,processor));
        UUID noProcessor = process(2,List.of("SYSTEM-1"),"IN_PROGRESS",false,List.of(unused));
        process(3,List.of("SYSTEM-3"),"COMPLETED",true,List.of(unrelated));
        var before = jdbc.queryForList("select data::text from system_information order by system_code");
        var all = repository.load(me,Role.ALL);
        assertThat(all.systems()).hasSize(2);
        assertThat(all.processes()).extracting(MyProcess::id).containsExactly(shared,noProcessor);
        var p = all.processes().getFirst();
        assertThat(p.status()).isEqualTo("NEEDS_REVISION");
        assertThat(p.systems()).extracting(SystemRef::code).containsExactly("SYSTEM-1","SYSTEM-2");
        assertThat(all.parties()).extracting(MyParty::id).containsExactlyInAnyOrder(both,direct,processor);
        var company = all.parties().stream().filter(item -> item.id().equals(both)).findFirst().orElseThrow();
        assertThat(company.supplierFor()).extracting(SystemRef::code).containsExactly("SYSTEM-1","SYSTEM-2");
        assertThat(company.dataProcessorFor()).extracting(ProcessRef::id).containsExactly(shared);

        var admin = repository.load(me,Role.ADMINISTRATOR);
        assertThat(admin.systems()).extracting(MySystem::code).containsExactly("SYSTEM-2");
        assertThat(admin.processes()).extracting(MyProcess::id).containsExactly(shared);
        assertThat(admin.processes().getFirst().systems()).extracting(SystemRef::code).containsExactly("SYSTEM-2");
        assertThat(admin.parties()).extracting(MyParty::id).containsExactlyInAnyOrder(both,processor);
        assertThat(admin.parties().stream().filter(item -> item.id().equals(both)).findFirst().orElseThrow().supplierFor())
                .extracting(SystemRef::code).containsExactly("SYSTEM-2");
        assertThat(jdbc.queryForList("select data::text from system_information order by system_code")).isEqualTo(before);
    }

    @Test void usesCurrentAssignmentsAndDoesNotTreatDispatchersOrOtherCodelistsAsMySystems() throws Exception {
        system("SYSTEM-1",Map.of("systemOwner",contact(me)));
        UUID p = process(1,List.of("SYSTEM-1"),"COMPLETED",false,List.of());
        UUID dispatcherOnly = process(2,List.of(),"COMPLETED",false,List.of());
        jdbc.update("update process set data=jsonb_set(data,'{affiliation,disclosureDispatchers}','[\"SYSTEM-1\"]'::jsonb) where process_id=?",dispatcherOnly);
        assertThat(repository.load(me,Role.ALL).processes()).extracting(MyProcess::id).containsExactly(p);
        jdbc.update("update system_information set data=jsonb_set(data,'{systemOwner,id}',to_jsonb(?::text))",other.toString());
        var empty = repository.load(me,Role.ALL);
        assertThat(empty.systems()).isEmpty();
        assertThat(empty.processes()).isEmpty();
        assertThat(empty.parties()).isEmpty();
        jdbc.update("update codelist set list_name='PURPOSE'");
        assertThat(repository.load(other,Role.ALL).systems()).isEmpty();
    }

    @Test void noAssignmentsReturnsEmptyListsAndMalformedOptionalListsDoNotMatch() throws Exception {
        system("SYSTEM-1",new HashMap<>() {{ put("administrators",null); put("superUsers","not-a-list"); }});
        var result = repository.load(me,Role.ALL);
        assertThat(result).isEqualTo(new MySystemsOverview(List.of(),List.of(),List.of()));
    }
}
