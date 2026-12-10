package no.nav.data.polly.term.importer;

import no.nav.data.polly.term.local.ConceptData;
import java.util.List;
import java.util.UUID;

public record RemoteConcept(String id, String uri, String url, String publisher, String modified,
        String sourceStatus, String language, ConceptData data, List<ConceptOrigin.SourceRelation> relations,
        List<String> problems, UUID existingConceptId) {
    public RemoteConcept withExisting(UUID localId) {
        return new RemoteConcept(id, uri, url, publisher, modified, sourceStatus, language, data, relations, problems, localId);
    }
}
