package no.nav.data.polly.systeminformation;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import no.nav.data.common.security.SecurityProperties;
import no.nav.data.common.security.WebSecurityConfig;
import no.nav.data.common.security.azure.AADStatelessAuthenticationFilter;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class SystemInformationSecurityTest {
    @Test
    void readRequiresAuthenticationAndWritesRequireWriteSuperOrAdmin() throws Exception {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(TestConfig.class);
            context.refresh();
            var mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(context.getBean(FilterChainProxy.class)).build();
            assertThat(mvc.perform(get("/system-information/SIGNINAPP")).andReturn().getResponse().getStatus()).isIn(401, 403);
            assertThat(mvc.perform(get("/system-information/SIGNINAPP").header("Test-Role", "READ")).andReturn().getResponse().getStatus()).isEqualTo(200);
            assertThat(mvc.perform(put("/system-information/SIGNINAPP").header("Test-Role", "READ").contentType(MediaType.APPLICATION_JSON).content("{\"markVerified\":false}"))
                    .andReturn().getResponse().getStatus()).isEqualTo(403);
            for (String role : new String[]{"WRITE", "SUPER", "ADMIN"}) {
                assertThat(mvc.perform(put("/system-information/SIGNINAPP").header("Test-Role", role).contentType(MediaType.APPLICATION_JSON).content("{\"markVerified\":false}"))
                        .andReturn().getResponse().getStatus()).isEqualTo(200);
            }
            assertThat(mvc.perform(put("/system-information/SIGNINAPP").header("Test-Role", "WRITE").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"supportEmail\":\"invalid\",\"markVerified\":false}")).andReturn().getResponse().getStatus()).isEqualTo(400);
        }
    }

    @Test
    void mainCrudBlocksAnonymousAndReadOnlyUsersAndAllowsWriters() throws Exception {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(TestConfig.class);
            context.refresh();
            var mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(context.getBean(FilterChainProxy.class)).build();
            for (String path : new String[]{"/process", "/policy", "/document", "/informationtype", "/processor", "/dpprocess", "/disclosure"}) {
                for (var method : new org.springframework.http.HttpMethod[]{org.springframework.http.HttpMethod.POST, org.springframework.http.HttpMethod.PUT, org.springframework.http.HttpMethod.DELETE}) {
                    assertThat(mvc.perform(request(method, path)).andReturn().getResponse().getStatus()).isIn(401, 403);
                    assertThat(mvc.perform(request(method, path).header("Test-Role", "READ")).andReturn().getResponse().getStatus()).isEqualTo(403);
                    for (String role : new String[]{"WRITE", "SUPER", "ADMIN"}) {
                        assertThat(mvc.perform(request(method, path).header("Test-Role", role)).andReturn().getResponse().getStatus()).isEqualTo(200);
                    }
                }
            }
        }
    }


    @Test
    void conceptCatalogRequiresLoginAndWritersAndValidatesMetadata() throws Exception {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(TestConfig.class);
            context.refresh();
            var mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(context.getBean(FilterChainProxy.class)).build();
            assertThat(mvc.perform(get("/concepts")).andReturn().getResponse().getStatus()).isIn(401, 403);
            assertThat(mvc.perform(get("/term/search/name")).andReturn().getResponse().getStatus()).isIn(401, 403);
            assertThat(mvc.perform(get("/concepts").header("Test-Role", "READ")).andReturn().getResponse().getStatus()).isEqualTo(200);
            assertThat(mvc.perform(get("/concepts/suggestions").param("query", "hel")).andReturn().getResponse().getStatus()).isIn(401, 403);
            assertThat(mvc.perform(get("/concepts/suggestions").param("query", "hel").param("field", "DOMAIN")
                    .header("Test-Role", "READ")).andReturn().getResponse().getStatus()).isEqualTo(200);
            String request = """
                    {"data":{"name":"Begrep","definition":"Definisjon","relations":[],"status":"DRAFT"}}
                    """;
            assertThat(mvc.perform(post("/concepts").header("Test-Role", "READ").contentType(MediaType.APPLICATION_JSON).content(request))
                    .andReturn().getResponse().getStatus()).isEqualTo(403);
            for (String role : new String[]{"WRITE", "SUPER", "ADMIN"}) {
                assertThat(mvc.perform(post("/concepts").header("Test-Role", role).contentType(MediaType.APPLICATION_JSON).content(request))
                        .andReturn().getResponse().getStatus()).isEqualTo(201);
                assertThat(mvc.perform(put("/concepts/65baf342-406b-4ea9-8c45-08c71ed526e2").header("Test-Role", role).contentType(MediaType.APPLICATION_JSON).content(request))
                        .andReturn().getResponse().getStatus()).isEqualTo(200);
            }
            assertThat(mvc.perform(post("/concepts").header("Test-Role", "WRITE").contentType(MediaType.APPLICATION_JSON).content("{ }"))
                    .andReturn().getResponse().getStatus()).isEqualTo(400);
            assertThat(mvc.perform(post("/concepts").header("Test-Role", "WRITE").contentType(MediaType.APPLICATION_JSON)
                    .content(request.replace("Definisjon", ""))).andReturn().getResponse().getStatus()).isEqualTo(400);
        }
    }


    @Test
    void externalConceptSearchPreviewAndImportAreAdministratorOnly() throws Exception {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(TestConfig.class);
            context.refresh();
            var mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(context.getBean(FilterChainProxy.class)).build();
            String id = "349d37e1-7d0b-315e-bf4f-8cc5fe0d4946";
            for (String role : new String[]{"READ", "WRITE", "SUPER"}) {
                assertThat(mvc.perform(get("/admin/concept-import/search").param("query", "ansatt").header("Test-Role", role))
                        .andReturn().getResponse().getStatus()).isEqualTo(403);
                assertThat(mvc.perform(get("/admin/concept-import/" + id).header("Test-Role", role))
                        .andReturn().getResponse().getStatus()).isEqualTo(403);
                assertThat(mvc.perform(post("/admin/concept-import/" + id).header("Test-Role", role))
                        .andReturn().getResponse().getStatus()).isEqualTo(403);
            }
            assertThat(mvc.perform(get("/admin/concept-import/search").param("query", "ansatt")).andReturn().getResponse().getStatus()).isIn(401, 403);
            assertThat(mvc.perform(get("/admin/concept-import/search").param("query", "ansatt").header("Test-Role", "ADMIN")).andReturn().getResponse().getStatus()).isEqualTo(200);
            assertThat(mvc.perform(get("/admin/concept-import/" + id).header("Test-Role", "ADMIN")).andReturn().getResponse().getStatus()).isEqualTo(200);
            assertThat(mvc.perform(post("/admin/concept-import/" + id).header("Test-Role", "ADMIN")).andReturn().getResponse().getStatus()).isEqualTo(201);
            assertThat(mvc.perform(get("/admin/concept-import/not-an-id").header("Test-Role", "ADMIN")).andReturn().getResponse().getStatus()).isEqualTo(400);
        }
    }

    @org.springframework.web.bind.annotation.RestController
    static class CrudProbe {
        @org.springframework.web.bind.annotation.RequestMapping(value = {"/process", "/policy", "/document", "/informationtype", "/processor", "/dpprocess", "/disclosure"},
                method = {org.springframework.web.bind.annotation.RequestMethod.POST, org.springframework.web.bind.annotation.RequestMethod.PUT, org.springframework.web.bind.annotation.RequestMethod.DELETE})
        String write() { return "ok"; }
    }

    @Configuration
    @EnableWebSecurity
    @EnableWebMvc
    static class TestConfig extends WebSecurityConfig {
        TestConfig() throws Exception { super(authenticationFilter(), securityProperties()); }
        private static SecurityProperties securityProperties() {
            var properties = new SecurityProperties();
            properties.setEnabled(true);
            return properties;
        }
        private static AADStatelessAuthenticationFilter authenticationFilter() throws Exception {
            var filter = mock(AADStatelessAuthenticationFilter.class);
            doAnswer(invocation -> {
                HttpServletRequest request = invocation.getArgument(0);
                String role = request.getHeader("Test-Role");
                if (role != null) SecurityContextHolder.getContext().setAuthentication(
                        new UsernamePasswordAuthenticationToken("employee", "", AuthorityUtils.createAuthorityList("ROLE_" + role)));
                try { ((FilterChain) invocation.getArgument(2)).doFilter(invocation.getArgument(0), invocation.getArgument(1)); }
                finally { SecurityContextHolder.clearContext(); }
                return null;
            }).when(filter).doFilter(any(ServletRequest.class), any(ServletResponse.class), any(FilterChain.class));
            return filter;
        }
        @Bean no.nav.data.polly.term.local.ConceptService conceptService() {
            return mock(no.nav.data.polly.term.local.ConceptService.class);
        }
        @Bean no.nav.data.polly.term.local.ConceptController conceptController(no.nav.data.polly.term.local.ConceptService service) {
            return new no.nav.data.polly.term.local.ConceptController(service);
        }
        @Bean no.nav.data.polly.term.importer.ConceptImportService importService() {
            return mock(no.nav.data.polly.term.importer.ConceptImportService.class);
        }
        @Bean no.nav.data.polly.term.importer.ConceptImportController importController(no.nav.data.polly.term.importer.ConceptImportService service) {
            return new no.nav.data.polly.term.importer.ConceptImportController(service);
        }
        @Bean CrudProbe crudProbe() { return new CrudProbe(); }
        @Bean SystemInformationService service() { return mock(SystemInformationService.class); }
        @Bean SystemInformationController controller(SystemInformationService service) { return new SystemInformationController(service); }
    }
}
