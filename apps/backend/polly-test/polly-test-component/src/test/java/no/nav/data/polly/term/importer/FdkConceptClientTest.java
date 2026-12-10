package no.nav.data.polly.term.importer;

import com.sun.net.httpserver.HttpServer;
import no.nav.data.common.utils.JsonUtils;
import no.nav.data.polly.term.local.ConceptData;
import org.junit.jupiter.api.*;
import org.springframework.web.server.ResponseStatusException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import static org.assertj.core.api.Assertions.*;

class FdkConceptClientTest {
    static final UUID ID = UUID.fromString("349d37e1-7d0b-315e-bf4f-8cc5fe0d4946");
    static final String URI = "https://example.org/concepts/employee";
    static String fixture() {
        return """
            {"id":"%s","uri":"%s","type":"concept",
             "prefLabel":{"nb":"Ansatt","en":"Employee"},
             "definition":{"text":{"nb":"En person som arbeider i virksomheten."},
                 "sources":[{"text":{"nb":"Faglig kilde"},"uri":"https://example.org/source"}]},
             "remark":{"nb":"Utfyllende forklaring med æ, ø og å."},
             "example":[{"nb":"Et eksempel"}],
             "subject":[{"label":{"nb":"HR"}}],
             "publisher":{"prefLabel":{"nb":"Eksempelkommune"}},
             "harvest":{"modified":"2026-01-10T00:00:00Z"},"status":"APPROVED",
             "associativeRelation":[{"uri":"https://example.org/concepts/employer"}]}
            """.formatted(ID, URI);
    }
    private HttpServer server;
    @AfterEach void stop() { if (server != null) server.stop(0); }

    @Test void mapsRealResourceShapeAndLeavesApprovalOwnerAndRevisionForLocalReview() {
        var concept = FdkConceptClient.map(JsonUtils.toJsonNode(fixture()), ID);
        assertThat(concept.data().name()).isEqualTo("Ansatt");
        assertThat(concept.data().definition()).isEqualTo("En person som arbeider i virksomheten.");
        assertThat(concept.data().explanation()).contains("æ, ø og å");
        assertThat(concept.data().examples()).isEqualTo("Et eksempel");
        assertThat(concept.data().sources()).contains("Faglig kilde", "https://example.org/source", "Eksempelkommune");
        assertThat(concept.data().status()).isEqualTo(ConceptData.Status.DRAFT);
        assertThat(concept.data().owner()).isEmpty();
        assertThat(concept.data().lastRevised()).isNull();
        assertThat(concept.data().domain()).isEqualTo("HR");
        assertThat(concept.sourceStatus()).isEqualTo("APPROVED");
        assertThat(concept.relations()).containsExactly(new ConceptOrigin.SourceRelation("associativeRelation",
                "https://example.org/concepts/employer"));
        assertThat(concept.problems()).isEmpty();
    }

    @Test void incompleteOrRemovedResourcesCannotBeImportedAndOtherLanguagesAreSupported() {
        var missing = JsonUtils.toJsonNode(fixture().replace("En person som arbeider i virksomheten.", ""));
        assertThat(FdkConceptClient.map(missing, ID).problems()).isNotEmpty();
        assertThatThrownBy(() -> FdkConceptClient.map(JsonUtils.toJsonNode(fixture()), UUID.randomUUID()))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> FdkConceptClient.map(JsonUtils.toJsonNode(fixture().replace("\"type\":\"concept\"",
                "\"type\":\"concept\",\"isRemovedFromFDK\":true")), ID)).isInstanceOf(ResponseStatusException.class);
        var english = FdkConceptClient.map(JsonUtils.toJsonNode(fixture().replace("\"nb\"", "\"en\"")), ID);
        assertThat(english.language()).isEqualTo("en");
    }

    @Test void sendsUtf8JsonAndCachesSearchesAndPreviewsWithoutFollowingTheSourceUri() throws Exception {
        var searches = new AtomicInteger();
        var previews = new AtomicInteger();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/search/concepts", exchange -> {
            searches.incrementAndGet();
            assertThat(exchange.getRequestMethod()).isEqualTo("POST");
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            assertThat(JsonUtils.toJsonNode(body).path("query").asText()).isEqualTo("fødselsnummer");
            assertThat(JsonUtils.toJsonNode(body).path("pagination").path("size").asInt()).isEqualTo(10);
            byte[] result = ("""
                    {"hits":[{"id":"%s","searchType":"CONCEPT","title":{"nb":"Ansatt"},
                      "organization":{"prefLabel":{"nb":"Eksempelkommune"}},"description":{"nb":"Definisjon"}}],
                     "page":{"currentPage":0,"totalPages":1,"totalElements":1}}
                    """.formatted(ID)).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, result.length);
            exchange.getResponseBody().write(result);
            exchange.close();
        });
        server.createContext("/v1/concepts/", exchange -> {
            previews.incrementAndGet();
            byte[] result = fixture().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, result.length);
            exchange.getResponseBody().write(result);
            exchange.close();
        });
        server.start();
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        var client = new FdkConceptClient(HttpClient.newHttpClient(), base + "/search/concepts", base + "/v1/concepts");
        assertThat(client.search("fødselsnummer", 0).hits()).hasSize(1);
        client.search("fødselsnummer", 0);
        assertThat(client.get(ID).data().name()).isEqualTo("Ansatt");
        client.get(ID);
        assertThat(searches).hasValue(1);
        assertThat(previews).hasValue(1);
    }

    @Test void reportsRateLimitingAndInvalidJsonAsFailuresRatherThanEmptyResults() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/rate", exchange -> { exchange.sendResponseHeaders(429, -1); exchange.close(); });
        server.createContext("/invalid", exchange -> {
            byte[] body = "<html>Unavailable</html>".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length); exchange.getResponseBody().write(body); exchange.close();
        });
        server.start();
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        var client = new FdkConceptClient(HttpClient.newHttpClient(), base + "/rate", base + "/invalid");
        assertThatThrownBy(() -> client.search("ansatt", 0)).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> assertThat(error.getStatusCode().value()).isEqualTo(429));
        assertThatThrownBy(() -> client.get(ID)).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> assertThat(error.getStatusCode().value()).isEqualTo(502));
    }
}
