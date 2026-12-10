package no.nav.data.polly.term.importer;

import com.fasterxml.jackson.databind.JsonNode;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import no.nav.data.common.utils.JsonUtils;
import no.nav.data.common.exceptions.ValidationException;
import no.nav.data.polly.term.local.ConceptData;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

@Component
public class FdkConceptClient {
    private final HttpClient http;
    private final String searchUrl;
    private final String resourceUrl;
    private final Cache<String, RemoteConceptSearch> searches = Caffeine.newBuilder().maximumSize(200)
            .expireAfterWrite(Duration.ofMinutes(1)).build();
    private final Cache<String, RemoteConcept> concepts = Caffeine.newBuilder().maximumSize(500)
            .expireAfterWrite(Duration.ofMinutes(5)).build();

    @Autowired
    public FdkConceptClient(
            @Value("${client.fdk-concepts.search-url:https://search.api.fellesdatakatalog.digdir.no/search/concepts}") String searchUrl,
            @Value("${client.fdk-concepts.resource-url:https://resource.api.fellesdatakatalog.digdir.no/v1/concepts}") String resourceUrl) {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NEVER).build(),
                searchUrl, resourceUrl);
    }
    FdkConceptClient(HttpClient http, String searchUrl, String resourceUrl) {
        this.http = http;
        this.searchUrl = searchUrl;
        this.resourceUrl = resourceUrl.replaceAll("/+$", "");
    }

    public RemoteConceptSearch search(String query, int page) {
        String text = query == null ? "" : query.trim();
        if (text.length() < 3 || text.length() > 250 || page < 0 || page > 10000) {
            throw new ValidationException("Skriv mellom 3 og 250 tegn og bruk et gyldig sidenummer.");
        }
        return searches.get(text + "\n" + page, ignored -> {
            var payload = Map.of("query", text, "pagination", Map.of("size", 10, "page", page));
            var root = request(searchUrl, JsonUtils.toJson(payload));
            if (!root.path("hits").isArray() || !root.path("page").isObject()) throw invalid();
            var hits = new ArrayList<RemoteConceptSearch.Hit>();
            for (var hit : root.path("hits")) {
                String id = hit.path("id").asText("");
                if (!isUuid(id) || !"CONCEPT".equals(hit.path("searchType").asText())
                        || hit.path("metadata").path("deleted").asBoolean(false)) continue;
                hits.add(new RemoteConceptSearch.Hit(id, localized(hit.path("title"), "nb"),
                        localized(hit.path("description"), "nb"), publisher(hit.path("organization")),
                        "https://data.norge.no/concepts/" + id));
            }
            return new RemoteConceptSearch(List.copyOf(hits), root.path("page").path("currentPage").asInt(page),
                    root.path("page").path("totalPages").asInt(), root.path("page").path("totalElements").asLong());
        });
    }

    public RemoteConcept get(UUID id) {
        return concepts.get(id.toString(), ignored -> map(request(resourceUrl + "/" + id, null), id));
    }

    private JsonNode request(String url, String body) {
        var builder = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
                .header("Accept", "application/json");
        if (body != null) builder.header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        else builder.GET();
        try {
            var response = http.send(builder.build(), HttpResponse.BodyHandlers.ofInputStream());
            try (var input = response.body()) {
                if (response.statusCode() == 429) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "Data.norge.no har begrenset antall oppslag. Vent et minutt før du prøver igjen.");
                if (response.statusCode() == 404) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Begrepet finnes ikke hos data.norge.no.");
                if (response.statusCode() != 200) throw invalid();
                byte[] bytes = input.readNBytes(2_000_001);
                if (bytes.length > 2_000_000) throw invalid();
                try { return JsonUtils.toJsonNode(new String(bytes, StandardCharsets.UTF_8)); }
                catch (IllegalArgumentException exception) { throw invalid(); }
            }
        } catch (HttpTimeoutException exception) {
            throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT, "Data.norge.no svarte ikke i tide.");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw invalid();
        } catch (IOException exception) { throw invalid(); }
    }

    static RemoteConcept map(JsonNode root, UUID expectedId) {
        if (!expectedId.toString().equals(root.path("id").asText()) || !"concept".equalsIgnoreCase(root.path("type").asText())
                || root.path("isRemovedFromFDK").asBoolean(false)) throw invalid();
        String uri = root.path("uri").asText("");
        String language = "nb";
        JsonNode definition = root.path("definition");
        if (definition.isMissingNode() || definition.isNull()) definition = root.path("definitions").path(0);
        for (String candidate : List.of("nb", "no", "nn", "en")) {
            if (!root.path("prefLabel").path(candidate).asText("").isBlank()
                    && !definition.path("text").path(candidate).asText("").isBlank()) {
                language = candidate;
                break;
            }
        }
        String name = localized(root.path("prefLabel"), language);
        String text = localized(definition.path("text"), language);
        var sources = new ArrayList<String>();
        for (var source : definition.path("sources")) {
            String label = localized(source.path("text"), language);
            String link = source.path("uri").asText("");
            sources.add(label.isBlank() ? link : link.isBlank() ? label : label + " – " + link);
        }
        String url = "https://data.norge.no/concepts/" + expectedId;
        sources.add("data.norge.no: " + url);
        String publisher = publisher(root.path("publisher"));
        if (publisher.isBlank()) publisher = publisher(root.path("collection").path("publisher"));
        if (!publisher.isBlank()) sources.add("Opprinnelig utgiver: " + publisher);
        String domain = localized(root.path("subject").path(0).path("label"), language);
        var data = new ConceptData(name, text, localized(root.path("remark"), language),
                localized(root.path("example"), language), String.join("\n", sources), List.of(),
                null, domain, "", ConceptData.Status.DRAFT);
        var problems = new ArrayList<String>();
        if (uri.isBlank() || uri.length() > 2000) problems.add("Begrepet mangler en gyldig kildeidentifikator.");
        if (name.isBlank() || name.length() > 250) problems.add("Navnet mangler eller er for langt.");
        if (text.isBlank() || text.length() > 10000) problems.add("Definisjonen mangler eller er for lang.");
        if (data.explanation().length() > 20000 || data.examples().length() > 10000
                || data.sources().length() > 10000 || domain.length() > 250) problems.add("Et metadatafelt er for langt til å importeres.");
        var relations = new LinkedHashSet<ConceptOrigin.SourceRelation>();
        for (String field : List.of("associativeRelation", "genericRelation", "partitiveRelation",
                "seeAlso", "exactMatch", "closeMatch", "isReplacedBy", "replaces")) {
            collectRelations(root.path(field), field, relations);
        }
        return new RemoteConcept(expectedId.toString(), uri, url, publisher,
                root.path("harvest").path("modified").asText(""), root.path("status").asText(""),
                language, data, List.copyOf(relations), List.copyOf(problems), null);
    }

    private static void collectRelations(JsonNode node, String type, Set<ConceptOrigin.SourceRelation> result) {
        if (node.isTextual()) {
            String value = node.asText();
            if (value.startsWith("http://") || value.startsWith("https://")) result.add(new ConceptOrigin.SourceRelation(type, value));
        } else if (node.isArray()) node.forEach(child -> collectRelations(child, type, result));
        else if (node.isObject()) {
            if (node.path("uri").isTextual()) collectRelations(node.path("uri"), type, result);
            else node.fields().forEachRemaining(field -> {
                if (!List.of("label", "prefLabel", "description", "divisionCriterion").contains(field.getKey()))
                    collectRelations(field.getValue(), type, result);
            });
        }
    }
    private static String publisher(JsonNode node) {
        String label = localized(node.path("prefLabel"), "nb");
        return label.isBlank() ? node.path("name").asText("") : label;
    }
    static String localized(JsonNode node, String preferred) {
        if (node.isTextual()) return node.asText().trim();
        if (node.isArray()) {
            var values = new ArrayList<String>();
            node.forEach(value -> { var text = localized(value, preferred); if (!text.isBlank()) values.add(text); });
            return String.join("\n", values);
        }
        for (String language : new LinkedHashSet<>(List.of(preferred, "nb", "no", "nn", "en"))) {
            String text = node.path(language).asText("").trim();
            if (!text.isBlank()) return text;
        }
        return "";
    }
    private static boolean isUuid(String value) {
        try { return UUID.fromString(value).toString().equalsIgnoreCase(value); }
        catch (IllegalArgumentException exception) { return false; }
    }
    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Kunne ikke hente gyldige begrepsdata fra data.norge.no. Prøv igjen senere.");
    }
}
