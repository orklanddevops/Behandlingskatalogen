package no.nav.data.polly.term.importer;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;

public record ConceptOrigin(String sourceId, String sourceUri, String sourceUrl, String publisher,
        String sourceModified, String sourceStatus, String language, Instant importedAt,
        List<SourceRelation> relations) implements Serializable {
    public record SourceRelation(String type, String uri) implements Serializable {}
}
