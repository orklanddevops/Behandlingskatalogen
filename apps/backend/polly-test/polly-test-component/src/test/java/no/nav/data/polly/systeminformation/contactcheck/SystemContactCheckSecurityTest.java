package no.nav.data.polly.systeminformation.contactcheck;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import no.nav.data.common.security.*;
import no.nav.data.common.security.azure.AADStatelessAuthenticationFilter;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.*;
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
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class SystemContactCheckSecurityTest {
    @Test void overviewAndManualRunRequireAdminWhileSystemWarningsRequireSignIn() throws Exception {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext()); context.register(TestConfig.class); context.refresh();
            var mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(context.getBean(FilterChainProxy.class)).build();
            var service = context.getBean(SystemContactCheckService.class);
            var job = context.getBean(SystemContactCheckJob.class);
            for (String role : List.of("", "READ", "WRITE", "SUPER")) {
                assertThat(mvc.perform(get("/admin/system-contact-checks").header("Test-Role",role)).andReturn().getResponse().getStatus()).isIn(401,403);
                assertThat(mvc.perform(post("/admin/system-contact-checks/run").header("Test-Role",role)).andReturn().getResponse().getStatus()).isIn(401,403);
            }
            assertThat(mvc.perform(get("/system-information/SYSTEM-1/contact-checks")).andReturn().getResponse().getStatus()).isIn(401,403);
            assertThat(mvc.perform(get("/system-information/responsibility-status")).andReturn().getResponse().getStatus()).isIn(401,403);
            verifyNoInteractions(service, job);
            when(service.enabled()).thenReturn(true);
            var overview = new SystemContactCheckService.Overview(true, new SystemContactCheckStore.Run(null,null,null,false,false), 0,List.of());
            when(service.overview(any())).thenReturn(overview);
            when(service.responsibilityOverview()).thenReturn(new SystemContactCheckService.ResponsibilityOverview(
                    true,overview.run(),List.of("SYSTEM-1"),List.of("SYSTEM-2"),List.of("SYSTEM-3")));
            for (String role : List.of("READ","WRITE","SUPER","ADMIN")) {
                var response = mvc.perform(get("/system-information/responsibility-status").header("Test-Role",role)).andReturn().getResponse();
                assertThat(response.getStatus()).isEqualTo(200);
                assertThat(response.getContentAsString()).contains("SYSTEM-1","SYSTEM-2","SYSTEM-3");
            }
            assertThat(mvc.perform(get("/admin/system-contact-checks").header("Test-Role","ADMIN")).andReturn().getResponse().getStatus()).isEqualTo(200);
            assertThat(mvc.perform(post("/admin/system-contact-checks/run").header("Test-Role","ADMIN")).andReturn().getResponse().getStatus()).isEqualTo(202);
            verify(job).request();
            assertThat(mvc.perform(get("/system-information/SYSTEM-1/contact-checks").header("Test-Role","READ")).andReturn().getResponse().getStatus()).isEqualTo(200);
            verify(service).overview("SYSTEM-1");
            when(service.enabled()).thenReturn(false);
            assertThat(mvc.perform(post("/admin/system-contact-checks/run").header("Test-Role","ADMIN")).andReturn().getResponse().getStatus()).isEqualTo(409);
        }
    }
    @Configuration @EnableWebSecurity @EnableWebMvc
    static class TestConfig extends WebSecurityConfig {
        TestConfig() throws Exception { super(authenticationFilter(),properties()); }
        static SecurityProperties properties() { var p=new SecurityProperties();p.setEnabled(true);return p; }
        static AADStatelessAuthenticationFilter authenticationFilter() throws Exception {
            var filter=mock(AADStatelessAuthenticationFilter.class);
            doAnswer(call -> {
                HttpServletRequest request=call.getArgument(0);
                String role=request.getHeader("Test-Role");
                if (role!=null) SecurityContextHolder.getContext().setAuthentication(
                        new UsernamePasswordAuthenticationToken("employee","",AuthorityUtils.createAuthorityList("ROLE_"+role)));
                try { ((FilterChain)call.getArgument(2)).doFilter(call.getArgument(0),call.getArgument(1)); }
                finally { SecurityContextHolder.clearContext(); }
                return null;
            }).when(filter).doFilter(any(ServletRequest.class),any(ServletResponse.class),any(FilterChain.class));
            return filter;
        }
        @Bean SystemContactCheckService service() { return mock(SystemContactCheckService.class); }
        @Bean SystemContactCheckJob job() { return mock(SystemContactCheckJob.class); }
        @Bean SystemContactCheckController controller(SystemContactCheckService service, SystemContactCheckJob job) {
            return new SystemContactCheckController(service,job);
        }
    }
}
