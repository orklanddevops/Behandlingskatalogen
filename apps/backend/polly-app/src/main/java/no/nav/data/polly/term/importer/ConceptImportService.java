package no.nav.data.polly.term.importer;

import lombok.RequiredArgsConstructor;
import no.nav.data.common.exceptions.ValidationException;
import no.nav.data.polly.term.local.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ConceptImportService {
    private final FdkConceptClient client;
    private final ConceptRepository repository;
    private final ConceptService concepts;

    public RemoteConceptSearch search(String query, int page) { return client.search(query, page); }

    @Transactional(readOnly = true)
    public RemoteConcept preview(UUID id) {
        var concept = client.get(id);
        var existing = repository.findImported(concept.uri(), id.toString());
        return concept.withExisting(existing.map(Concept::getId).orElse(null));
    }

    @Transactional
    public ConceptResponse importDraft(UUID id) {
        var remote = client.get(id);
        var existing = repository.findImported(remote.uri(), id.toString());
        if (existing.isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Begrepet er allerede importert.");
        if (!remote.problems().isEmpty()) throw new ValidationException(String.join(" ", remote.problems()));
        // Fetch by ID on the server; never accept browser-supplied source data or approval state.
        var source = remote.data();
        var draft = new ConceptData(source.name(), source.definition(), source.explanation(), source.examples(),
                source.sources(), java.util.List.of(), null, source.domain(), "", ConceptData.Status.DRAFT);
        var origin = new ConceptOrigin(remote.id(), remote.uri(), remote.url(), remote.publisher(),
                remote.modified(), remote.sourceStatus(), remote.language(), Instant.now(), remote.relations());
        return concepts.createImported(draft, origin);
    }
}
