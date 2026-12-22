package no.nav.data.polly.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import no.nav.data.polly.mysystems.*;
import no.nav.data.polly.mysystems.MySystemsOverview.Role;
import no.nav.data.common.security.SecurityProperties;
import no.nav.data.polly.systeminformation.SystemInformationData.Contact;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named="BK_TASKS_TEST_DB",matches=".+")
class NotificationDatabaseTest {
    private final UUID me=UUID.fromString("a1000000-0000-4000-8000-000000000001");
    private final UUID other=UUID.fromString("b2000000-0000-4000-8000-000000000002");
    private final ObjectMapper mapper=new ObjectMapper().findAndRegisterModules();
    private JdbcTemplate root,jdbc; private String schema;
    private DriverManagerDataSource source;
    private NotificationStore store; private GraphNotificationClient graph;
    private TaskSettingsService settings; private PersonalNotificationService preferences; private TaskService tasks;
    @BeforeEach void setup() throws Exception {
        String url=System.getenv("BK_TASKS_TEST_DB");
        root=new JdbcTemplate(new DriverManagerDataSource(url,"bk_test",""));
        schema="tasks_"+UUID.randomUUID().toString().replace("-","");
        root.execute("create schema "+schema);
        source=new DriverManagerDataSource(url+"?currentSchema="+schema,"bk_test","");
        jdbc=new JdbcTemplate(source);
        jdbc.execute("create table codelist(list_name text,code text,short_name text,primary key(list_name,code))");
        jdbc.execute("create table system_information(id uuid primary key,system_code text unique,data jsonb)");
        jdbc.execute("create table process(process_id uuid primary key,data jsonb)");
        jdbc.execute("create table processor(processor_id uuid primary key,data jsonb)");
        migration("V1.54__system_contact_checks.sql");migration("V1.56__tasks_and_personal_notifications.sql");
        store=new NotificationStore(jdbc,mapper);
        graph=mock(GraphNotificationClient.class);
        when(graph.configured()).thenReturn(true);when(graph.fingerprint()).thenReturn("credential-A");
        when(graph.person(me)).thenReturn(Optional.of(new Contact(me.toString(),"Test person","person@orkland.kommune.no")));
        when(graph.person(other)).thenReturn(Optional.of(new Contact(other.toString(),"Other person","other@orkland.kommune.no")));
        settings=new TaskSettingsService(store,graph);
        preferences=new PersonalNotificationService(store,settings,graph);
        var named=new NamedParameterJdbcTemplate(source);
        tasks=new TaskService(new MySystemsRepository(named),store,named);
    }
    @AfterEach void cleanup() { if(root!=null) root.execute("drop schema "+schema+" cascade"); }
    private void migration(String file) throws Exception {
        try(var in=getClass().getResourceAsStream("/db/migration/"+file)) { jdbc.execute(new String(in.readAllBytes(),StandardCharsets.UTF_8)); }
    }
    private TaskSettingsService.Save saveRequest(int months,String sender) {
        return new TaskSettingsService.Save(store.state().version(),null,"privacy@orkland.kommune.no",
            months,30,sender,"Behandlingskatalogen","");
    }
    private TaskSettingsService.View ready() {
        settings.save(saveRequest(12,"notifications@orkland.kommune.no"),me);
        var test=settings.test(me);
        assertThat(test.available()).isFalse();
        assertThat(test.canConfirm()).isTrue();
        return settings.confirm(test.testId(),me);
    }
    private void system(String code,Map<String,Object> data) throws Exception {
        jdbc.update("insert into codelist values('SYSTEM',?,?)",code,code);
        jdbc.update("insert into system_information values(?,?,?::jsonb)",UUID.randomUUID(),code,mapper.writeValueAsString(data));
    }
    private Map<String,String> person(UUID id) { return Map.of("id",id.toString(),"name","Test"); }
    private UUID process(String status,LocalDate due,List<String> codes) throws Exception {
        UUID id=UUID.randomUUID();
        var data=new LinkedHashMap<String,Object>();
        data.put("name","Behandling <test>");data.put("number",103);data.put("status",status);
        data.put("nextReviewDate",due==null?null:due.toString());data.put("affiliation",Map.of("products",codes));
        jdbc.update("insert into process values(?,?::jsonb)",id,mapper.writeValueAsString(data));
        return id;
    }
    @Test void settingsDefaultsVersioningAndTransportVerificationPreserveExistingData() throws Exception {
        assertThat(store.state().data().revisionIntervalMonths()).isEqualTo(12);
        assertThat(store.preference(me).subscribed()).isFalse();
        assertThat(settings.availability().available()).isFalse();
        assertThat(ready().available()).isTrue();
        var old=store.state();
        settings.save(saveRequest(6,old.data().senderAddress()),me);
        assertThat(settings.availability().available()).isTrue();
        assertThat(store.state().mailVersion()).isEqualTo(old.mailVersion());
        assertThatThrownBy(()->settings.save(new TaskSettingsService.Save(0,null,"",12,30,"","",""),me))
            .isInstanceOf(ResponseStatusException.class);
        settings.save(saveRequest(6,"other-sender@orkland.kommune.no"),me);
        assertThat(settings.availability().available()).isFalse();
        assertThat(store.state().enabled()).isFalse();
        assertThatThrownBy(()->settings.confirm(old.testId(),me)).isInstanceOf(ResponseStatusException.class);
        assertThat(jdbc.queryForObject("select count(*) from task_configuration_audit",Integer.class)).isGreaterThanOrEqualTo(4);
    }
    @Test void receiptConfirmationBelongsToTestAdminExpiresAndDetectsCredentialRotation() {
        settings.save(saveRequest(12,"notifications@orkland.kommune.no"),me);
        var sent=settings.test(me);
        assertThatThrownBy(()->settings.confirm(sent.testId(),other)).isInstanceOf(ResponseStatusException.class);
        when(graph.fingerprint()).thenReturn("credential-B");
        assertThatThrownBy(()->settings.confirm(sent.testId(),me)).isInstanceOf(ResponseStatusException.class);
        when(graph.fingerprint()).thenReturn("credential-A");
        jdbc.update("update task_configuration set test_sent_at=now()-interval '25 hours'");
        assertThatThrownBy(()->settings.confirm(sent.testId(),me)).isInstanceOf(ResponseStatusException.class);
        var fresh=settings.test(me);settings.confirm(fresh.testId(),me);
        when(graph.fingerprint()).thenReturn("credential-C");
        assertThat(settings.availability().available()).isFalse();
    }
    @Test void userOptInRequiresReadyTransportAndActiveDirectoryAddressButOptOutAlwaysWorks() {
        assertThatThrownBy(()->preferences.update(me,true)).isInstanceOf(ResponseStatusException.class);
        ready();preferences.update(me,true);
        assertThat(store.preference(me).email()).isEqualTo("person@orkland.kommune.no");
        assertThat(store.preference(other).subscribed()).isFalse();
        store.pause();
        assertThat(store.preference(me).subscribed()).isTrue();
        clearInvocations(graph);
        preferences.update(me,false);
        verify(graph,never()).person(any());
        assertThat(store.preference(me).subscribed()).isFalse();
        assertThat(settings.view(me).canConfirm()).isFalse();
    }
    @Test void tasksAreDerivedDeduplicatedRoleFilteredAndRemovedWhenCorrected() throws Exception {
        system("SYSTEM-1",Map.of("systemOwner",person(me),"administrators",List.of(person(other))));
        system("SYSTEM-2",Map.of("systemOwner",person(other),"superUsers",List.of(person(me))));
        UUID shared=process("NEEDS_REVISION",LocalDate.now().minusDays(2),List.of("SYSTEM-1","SYSTEM-2"));
        UUID soon=process("COMPLETED",LocalDate.now().plusDays(10),List.of("SYSTEM-1"));
        var all=tasks.forPerson(me,Role.ALL).tasks();
        assertThat(all).filteredOn(t->t.key().equals("process:"+shared)).hasSize(1);
        assertThat(all.stream().filter(t->t.key().equals("process:"+shared)).findFirst().orElseThrow().responsible()).isTrue();
        assertThat(all).anyMatch(t->t.key().equals("process:"+soon)&&t.type().equals("REVIEW_SOON"));
        assertThat(tasks.forPerson(me,Role.SUPERUSER).tasks()).allMatch(t->!t.responsible());
        jdbc.update("update process set data=jsonb_set(jsonb_set(data,'{status}','\"COMPLETED\"'::jsonb),'{nextReviewDate}',to_jsonb(?::text)) where process_id=?",LocalDate.now().plusYears(1).toString(),shared);
        assertThat(tasks.forPerson(me,Role.OWNER).tasks()).noneMatch(t->t.key().equals("process:"+shared));
        jdbc.update("update system_information set data='{}'::jsonb where system_code='SYSTEM-1'");
        assertThat(tasks.forPerson(me,Role.OWNER).tasks()).isEmpty();
        jdbc.update("insert into codelist values('SYSTEM','SYSTEM-NO-INFO','No info')");
        assertThat(tasks.unassigned()).anyMatch(t->t.target().equals("No info"));
    }
    @Test void taskMissingRolesAndConfirmedAccountProblemsDoNotTreatLookupErrorsAsDeletion() throws Exception {
        system("SYSTEM-1",Map.of("administrators",List.of(person(me)),"superUsers",List.of(person(other))));
        system("SYSTEM-2",Map.of("systemOwner",person(me)));
        assertThat(tasks.forPerson(me,Role.ALL).tasks()).anyMatch(t->t.type().equals("MISSING_OWNER"));
        assertThat(tasks.forPerson(me,Role.ALL).tasks()).anyMatch(t->t.type().equals("MISSING_ADMINISTRATOR"));
        jdbc.update("insert into system_contact_check(person_id,status,last_attempt,lookup_failed) values(?,'ACTIVE',now(),true)",other.toString());
        assertThat(tasks.forPerson(me,Role.ALL).tasks()).noneMatch(t->t.type().equals("INVALID_CONTACT"));
        jdbc.update("update system_contact_check set status='MISSING'");
        assertThat(tasks.forPerson(me,Role.ALL).tasks()).anyMatch(t->t.type().equals("INVALID_CONTACT"));
    }
    @Test void unassignedIncludesNoInformationAndInactiveSoleResponsibleButNotLookupFailures() throws Exception {
        system("SYSTEM-1",Map.of("systemOwner",person(other)));
        system("SYSTEM-2",Map.of("systemOwner",person(other),"administrators",List.of(person(me))));
        system("SYSTEM-3",Map.of("systemOwner",Map.of("id","legacy-name")));
        jdbc.update("insert into codelist values('SYSTEM','SYSTEM-4','No information')");
        jdbc.update("insert into system_contact_check(person_id,status,last_attempt,lookup_failed) values(?,'ACTIVE',now(),true)",other.toString());
        assertThat(tasks.unassigned()).noneMatch(t->t.target().equals("SYSTEM-1"));
        jdbc.update("update system_contact_check set status='DISABLED'");
        assertThat(tasks.unassigned()).extracting(TaskService.Task::target).contains("SYSTEM-1","SYSTEM-3","No information").doesNotContain("SYSTEM-2");
    }
    private WeeklyDigestService digest() {
        var security=mock(SecurityProperties.class);when(security.findBaseUrl()).thenReturn("https://catalog.example.invalid");
        return new WeeklyDigestService(store,settings,tasks,graph,security,new DataSourceTransactionManager(source));
    }
    @Test void weeklyDigestRequiresConsentHasOnlyResponsibleTasksAndDoesNotSendDuplicates() throws Exception {
        system("SYSTEM-1",Map.of("systemOwner",person(me),"administrators",List.of(person(other))));
        process("NEEDS_REVISION",LocalDate.now().minusDays(1),List.of("SYSTEM-1"));
        ready();clearInvocations(graph);
        var worker=digest();worker.run();
        verify(graph,never()).send(any(),anyString(),anyString(),anyString());
        preferences.update(me,true);worker.run();worker.run();
        verify(graph,times(1)).send(any(),eq("person@orkland.kommune.no"),anyString(),contains("Behandling &lt;test&gt;"));
        assertThat(jdbc.queryForObject("select status from weekly_notification_log",String.class)).isEqualTo("ACCEPTED");
    }
    @Test void emptyTasksAndInformationalRolesDoNotProduceMail() throws Exception {
        system("SYSTEM-1",Map.of("systemOwner",person(other),"administrators",List.of(person(other)),"superUsers",List.of(person(me))));
        process("NEEDS_REVISION",LocalDate.now(),List.of("SYSTEM-1"));
        ready();preferences.update(me,true);clearInvocations(graph);
        digest().run();
        verify(graph,never()).send(any(),anyString(),anyString(),anyString());
        assertThat(jdbc.queryForObject("select count(*) from weekly_notification_log",Integer.class)).isZero();
    }
    @Test void uncertainDeliveryPausesMailAndCannotRetryTheSameWeekAfterReconfirmation() throws Exception {
        system("SYSTEM-1",Map.of("systemOwner",person(me)));
        process("NEEDS_REVISION",LocalDate.now(),List.of("SYSTEM-1"));
        ready();preferences.update(me,true);clearInvocations(graph);
        doThrow(new GraphNotificationClient.MailFailure(true)).when(graph).send(any(),anyString(),anyString(),anyString());
        digest().run();
        assertThat(settings.availability().available()).isFalse();
        assertThat(jdbc.queryForObject("select status from weekly_notification_log",String.class)).isEqualTo("UNCERTAIN");
        doNothing().when(graph).send(any(),anyString(),anyString(),anyString());
        var test=settings.test(me);settings.confirm(test.testId(),me);clearInvocations(graph);
        digest().run();
        verify(graph,never()).send(any(),anyString(),anyString(),anyString());
    }
}
