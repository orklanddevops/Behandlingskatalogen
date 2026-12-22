package no.nav.data.polly.mysystems;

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

class MySystemsSecurityTest {
    private static final UUID ME = UUID.fromString("a1000000-0000-4000-8000-000000000001");
    private static final UUID OTHER = UUID.fromString("b2000000-0000-4000-8000-000000000002");

    @Test void allSignedInRolesGetOnlyTheirOwnIdentityAndTheResponseCannotBePubliclyCached() throws Exception {
        try (var context = context(TestConfig.class)) {
            var mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(context.getBean(FilterChainProxy.class)).build();
            var repo = context.getBean(MySystemsRepository.class);
            when(repo.load(any(),any())).thenReturn(new MySystemsOverview(List.of(),List.of(),List.of()));
            assertThat(mvc.perform(get("/my-systems")).andReturn().getResponse().getStatus()).isIn(401,403);
            verifyNoInteractions(repo);
            for (String role : List.of("READ","WRITE","SUPER","ADMIN")) {
                var response = mvc.perform(get("/my-systems").header("Test-Role",role)
                        .param("userId",OTHER.toString()).param("person",OTHER.toString())).andReturn().getResponse();
                assertThat(response.getStatus()).isEqualTo(200);
                assertThat(response.getHeader("Cache-Control")).contains("no-store");
                assertThat(mvc.perform(post("/my-systems").header("Test-Role",role)).andReturn().getResponse().getStatus()).isEqualTo(403);
            }
            verify(repo,times(4)).load(ME,Role.ALL);
            verify(repo,never()).load(eq(OTHER),any());
            assertThat(mvc.perform(get("/my-systems").header("Test-Role","READ").header("Test-Object",OTHER.toString())
                    .param("role","OWNER")).andReturn().getResponse().getStatus()).isEqualTo(200);
            verify(repo).load(OTHER,Role.OWNER);
        }
    }
    @Test void invalidRoleOrMissingEntraObjectIdNeverFallsBackToNameEmailOrNavIdent() throws Exception {
        try (var context = context(TestConfig.class)) {
            var mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(context.getBean(FilterChainProxy.class)).build();
            var repo = context.getBean(MySystemsRepository.class);
            assertThat(mvc.perform(get("/my-systems").header("Test-Role","ADMIN").param("role","UNKNOWN"))
                    .andReturn().getResponse().getStatus()).isEqualTo(400);
            for (String id : List.of("missing","invalid","1-1-1-1-1")) {
                assertThat(mvc.perform(get("/my-systems").header("Test-Role","ADMIN").header("Test-Object",id))
                        .andReturn().getResponse().getStatus()).isEqualTo(403);
            }
            verifyNoInteractions(repo);
        }
    }
    @Test void anonymousPersonalOverviewIsAlsoBlockedWhenLocalSecurityIsDisabled() throws Exception {
        try (var context = context(LocalTestConfig.class)) {
            var mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(context.getBean(FilterChainProxy.class)).build();
            assertThat(mvc.perform(get("/my-systems")).andReturn().getResponse().getStatus()).isIn(401,403);
            verifyNoInteractions(context.getBean(MySystemsRepository.class));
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
        @Bean MySystemsRepository repository() { return mock(MySystemsRepository.class); }
        @Bean MySystemsService service(MySystemsRepository repo) { return new MySystemsService(repo); }
        @Bean MySystemsController controller(MySystemsService service) { return new MySystemsController(service); }
    }
    @Configuration @EnableWebSecurity @EnableWebMvc
    static class LocalTestConfig extends WebSecurityConfig {
        LocalTestConfig() { super(null, TestConfig.properties(false)); }
        @Bean MySystemsRepository repository() { return mock(MySystemsRepository.class); }
        @Bean MySystemsService service(MySystemsRepository repo) { return new MySystemsService(repo); }
        @Bean MySystemsController controller(MySystemsService service) { return new MySystemsController(service); }
    }
}
