package no.nav.data.polly.notification;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import no.nav.data.common.security.*;
import no.nav.data.common.security.azure.AADStatelessAuthenticationFilter;
import no.nav.data.common.security.dto.UserInfo;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import java.util.List;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static no.nav.data.polly.mysystems.MySystemsOverview.*;

class TaskSecurityTest {
    private static final UUID ME = UUID.fromString("a1000000-0000-4000-8000-000000000001");
    private static final UUID OTHER = UUID.fromString("b2000000-0000-4000-8000-000000000002");

    @Test void personalDataUsesTheAuthenticatedObjectIdAndOwnConsentOnly() throws Exception {
        try(var context=context(TestConfig.class)) {
            var mvc=MockMvcBuilders.webAppContextSetup(context).addFilters(context.getBean(FilterChainProxy.class)).build();
            var tasks=context.getBean(TaskService.class);
            var prefs=context.getBean(PersonalNotificationService.class);
            when(tasks.forPerson(any(),any())).thenReturn(new TaskService.Overview(List.of(),""));
            when(prefs.update(any(),anyBoolean())).thenReturn(new PersonalNotificationService.View(false,false,"",""));
            assertThat(mvc.perform(get("/my-tasks")).andReturn().getResponse().getStatus()).isIn(401,403);
            for(String role:List.of("READ","WRITE","SUPER","ADMIN")) {
                var response=mvc.perform(get("/my-tasks").header("Test-Role",role).param("userId",OTHER.toString())).andReturn().getResponse();
                assertThat(response.getStatus()).isEqualTo(200);
                assertThat(response.getHeader("Cache-Control")).contains("no-store");
                assertThat(mvc.perform(put("/my-notifications").header("Test-Role",role).contentType("application/json")
                    .content("{\"subscribed\":false,\"personId\":\""+OTHER+"\",\"email\":\"other@example.invalid\"}"))
                    .andReturn().getResponse().getStatus()).isEqualTo(200);
            }
            verify(tasks,times(4)).forPerson(ME,Role.ALL);
            verify(prefs,times(4)).update(ME,false);
            verify(prefs,never()).update(eq(OTHER),anyBoolean());
            for(String id:List.of("missing","invalid","1-1-1-1-1"))
                assertThat(mvc.perform(get("/my-tasks").header("Test-Role","ADMIN").header("Test-Object",id)).andReturn().getResponse().getStatus()).isEqualTo(403);
        }
    }
    @Test void privateSettingsAreAdminOnlyAndAnonymousPublicContactIsSanitized() throws Exception {
        for(Class<?> config:List.of(TestConfig.class,LocalTestConfig.class)) try(var context=context(config)) {
            var mvc=MockMvcBuilders.webAppContextSetup(context).addFilters(context.getBean(FilterChainProxy.class)).build();
            for(String path:List.of("/admin/task-settings","/admin/task-settings/unassigned")) {
                assertThat(mvc.perform(get(path)).andReturn().getResponse().getStatus()).isIn(401,403);
                if(config==TestConfig.class) for(String role:List.of("READ","WRITE","SUPER"))
                    assertThat(mvc.perform(get(path).header("Test-Role",role)).andReturn().getResponse().getStatus()).isEqualTo(403);
            }
            for(String path:List.of("/my-tasks","/my-notifications"))
                assertThat(mvc.perform(get(path)).andReturn().getResponse().getStatus()).isIn(401,403);
            assertThat(mvc.perform(get("/privacy-contact")).andReturn().getResponse().getContentAsString()).isEqualTo("{\"address\":\"\"}");
            if(config==TestConfig.class) {
                assertThat(mvc.perform(get("/admin/task-settings").header("Test-Role","ADMIN")).andReturn().getResponse().getStatus()).isEqualTo(200);
                for(String path:List.of("/admin/task-settings/mail/test","/admin/task-settings/mail/confirm","/admin/task-settings/mail/enabled"))
                    assertThat(mvc.perform(post(path).header("Test-Role","SUPER").contentType("application/json").content("{}")).andReturn().getResponse().getStatus()).isEqualTo(403);
            }
        }
    }

    private AnnotationConfigWebApplicationContext context(Class<?> config) {
        var context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext()); context.register(config); context.refresh();
        return context;
    }
    @Configuration @EnableWebSecurity @EnableWebMvc
    static class TestConfig extends WebSecurityConfig {
        TestConfig() throws Exception { super(filter(), properties(true)); }
        static SecurityProperties properties(boolean enabled) { var properties=new SecurityProperties();properties.setEnabled(enabled);return properties; }
        static AADStatelessAuthenticationFilter filter() throws Exception {
            var filter = mock(AADStatelessAuthenticationFilter.class);
            doAnswer(call -> {
                HttpServletRequest request=call.getArgument(0);
                String role=request.getHeader("Test-Role");
                if (role != null) {
                    var info = mock(UserInfo.class);
                    String id = request.getHeader("Test-Object");
                    when(info.getUserId()).thenReturn("missing".equals(id) ? null : id == null ? ME.toString() : id);
                    when(info.getIdent()).thenReturn(ME.toString());
                    when(info.getEmail()).thenReturn("matching-name@example.invalid");
                    var auth = new UsernamePasswordAuthenticationToken("employee","",AuthorityUtils.createAuthorityList("ROLE_"+role));
                    auth.setDetails(info); SecurityContextHolder.getContext().setAuthentication(auth);
                }
                try { ((FilterChain)call.getArgument(2)).doFilter(call.getArgument(0),call.getArgument(1)); }
                finally { SecurityContextHolder.clearContext(); }
                return null;
            }).when(filter).doFilter(any(ServletRequest.class),any(ServletResponse.class),any(FilterChain.class));
            return filter;
        }
        @Bean TaskService tasks() { return mock(TaskService.class); }
        @Bean TaskSettingsService settings() { return mock(TaskSettingsService.class); }
        @Bean PersonalNotificationService preferences() { return mock(PersonalNotificationService.class); }
        @Bean NotificationStore store() {
            var store=mock(NotificationStore.class);
            when(store.state()).thenReturn(new NotificationStore.State(TaskConfiguration.defaults(),0,0,false,null,null,null,null,null,null,null,null,false));
            return store;
        }
        @Bean TaskController controller(TaskService tasks,TaskSettingsService settings,PersonalNotificationService prefs,NotificationStore store) {
            return new TaskController(tasks,settings,prefs,store);
        }
    }
    @Configuration @EnableWebSecurity @EnableWebMvc
    static class LocalTestConfig extends WebSecurityConfig {
        LocalTestConfig() { super(null, TestConfig.properties(false)); }
        @Bean TaskService tasks() { return mock(TaskService.class); }
        @Bean TaskSettingsService settings() { return mock(TaskSettingsService.class); }
        @Bean PersonalNotificationService preferences() { return mock(PersonalNotificationService.class); }
        @Bean NotificationStore store() {
            var store=mock(NotificationStore.class);
            when(store.state()).thenReturn(new NotificationStore.State(TaskConfiguration.defaults(),0,0,false,null,null,null,null,null,null,null,null,false));
            return store;
        }
        @Bean TaskController controller(TaskService tasks,TaskSettingsService settings,PersonalNotificationService prefs,NotificationStore store) {
            return new TaskController(tasks,settings,prefs,store);
        }
    }
}
