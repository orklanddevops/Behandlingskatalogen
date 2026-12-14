package no.nav.data.polly.codelist.lovdata;

import jakarta.servlet.*;
import no.nav.data.polly.codelist.NationalLawCleanupService;
import no.nav.data.polly.codelist.NationalLawCleanupController;
import jakarta.servlet.http.HttpServletRequest;
import no.nav.data.common.security.*;
import no.nav.data.common.security.azure.AADStatelessAuthenticationFilter;
import no.nav.data.polly.codelist.domain.ListName;
import no.nav.data.polly.codelist.dto.CodelistResponse;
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

class LawImportSecurityTest {
    @Test void allSearchPreviewStatusSyncAndImportEndpointsAreAdminOnly() throws Exception {
        try (var context=new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());context.register(TestConfig.class);context.refresh();
            var mvc=MockMvcBuilders.webAppContextSetup(context).addFilters(context.getBean(FilterChainProxy.class)).build();
            var service=context.getBean(LawImportService.class);
            var repository=context.getBean(LawRepository.class);
            var sync=context.getBean(LawSyncCoordinator.class);
            var cleanup=context.getBean(NationalLawCleanupService.class);
            for (String path:List.of("/admin/law-cleanup/preview","/admin/law-import/status","/admin/law-import/search?query=example","/admin/law-import/documents/LOV-2020-01-01-1")) {
                assertThat(mvc.perform(get(path)).andReturn().getResponse().getStatus()).isIn(401,403);
                for (String role:List.of("READ","WRITE","SUPER"))
                    assertThat(mvc.perform(get(path).header("Test-Role",role)).andReturn().getResponse().getStatus()).isEqualTo(403);
            }
            for (String path:List.of("/admin/law-cleanup/delete","/admin/law-import/sync","/admin/law-import/documents/LOV-2020-01-01-1")) {
                assertThat(mvc.perform(post(path)).andReturn().getResponse().getStatus()).isIn(401,403);
                for (String role:List.of("READ","WRITE","SUPER"))
                    assertThat(mvc.perform(post(path).header("Test-Role",role)).andReturn().getResponse().getStatus()).isEqualTo(403);
            }
            verifyNoInteractions(service,repository,sync,cleanup);
            when(cleanup.preview()).thenReturn(new NationalLawCleanupService.Preview(0,List.of(),"token"));
            when(cleanup.delete("token")).thenReturn(new NationalLawCleanupService.Deleted(0));
            assertThat(mvc.perform(get("/admin/law-cleanup/preview").header("Test-Role","ADMIN")).andReturn().getResponse().getStatus()).isEqualTo(200);
            assertThat(mvc.perform(post("/admin/law-cleanup/delete").header("Test-Role","ADMIN").contentType("application/json").content("{\"token\":\"token\"}")).andReturn().getResponse().getStatus()).isEqualTo(200);
            verify(cleanup).delete("token");
            when(service.search(anyString(),anyString(),anyInt())).thenReturn(new LawImportService.Search(List.of(),0,0,0));
            when(service.preview(anyString())).thenReturn(new LawImportService.Preview(LawImportServiceTest.LAW,List.of()));
            when(repository.status()).thenReturn(new LawRepository.Status(null,null,false,null,0,0,0));
            when(sync.enabled()).thenReturn(true);
            var response=new CodelistResponse(ListName.NATIONAL_LAW,"LOV_2020_01_01_1","Title","Description");
            when(service.importLaw(anyString())).thenReturn(new LawImportService.Imported(true,response))
                    .thenReturn(new LawImportService.Imported(false,response));
            assertThat(mvc.perform(get("/admin/law-import/status").header("Test-Role","ADMIN")).andReturn().getResponse().getStatus()).isEqualTo(200);
            assertThat(mvc.perform(get("/admin/law-import/search").param("query","example").header("Test-Role","ADMIN")).andReturn().getResponse().getStatus()).isEqualTo(200);
            assertThat(mvc.perform(get("/admin/law-import/documents/LOV-2020-01-01-1").header("Test-Role","ADMIN")).andReturn().getResponse().getStatus()).isEqualTo(200);
            assertThat(mvc.perform(post("/admin/law-import/documents/LOV-2020-01-01-1").header("Test-Role","ADMIN")).andReturn().getResponse().getStatus()).isEqualTo(201);
            assertThat(mvc.perform(post("/admin/law-import/documents/LOV-2020-01-01-1").header("Test-Role","ADMIN")).andReturn().getResponse().getStatus()).isEqualTo(200);
            assertThat(mvc.perform(post("/admin/law-import/sync").header("Test-Role","ADMIN")).andReturn().getResponse().getStatus()).isEqualTo(202);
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
        @Bean jakarta.persistence.EntityManagerFactory entityManagerFactory() { return mock(jakarta.persistence.EntityManagerFactory.class); }
        @Bean NationalLawCleanupService cleanupService() { return mock(NationalLawCleanupService.class); }
        @Bean NationalLawCleanupController cleanupController(NationalLawCleanupService service) { return new NationalLawCleanupController(service); }
        @Bean LawRepository repository() { return mock(LawRepository.class); }
        @Bean LawSyncCoordinator sync() { return mock(LawSyncCoordinator.class); }
        @Bean LawImportService service() { return mock(LawImportService.class); }
        @Bean LawImportController controller(LawImportService service,LawRepository repository,LawSyncCoordinator sync) {
            return new LawImportController(service,repository,sync);
        }
    }
}
