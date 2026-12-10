package no.nav.data.polly.term.local;

import java.time.LocalDateTime;
import java.util.UUID;

public record ConceptResponse(UUID id, Long version, ConceptData data, LocalDateTime updatedAt, String updatedBy, no.nav.data.polly.term.importer.ConceptOrigin origin) {
    public static ConceptResponse from(Concept entity) {
        return new ConceptResponse(entity.getId(), entity.getVersion(), entity.getData(),
                entity.getLastModifiedDate(), entity.getLastModifiedBy(), entity.getOrigin());
    }
}
