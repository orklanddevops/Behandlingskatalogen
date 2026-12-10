package no.nav.data.polly.term.local;

import lombok.RequiredArgsConstructor;
import no.nav.data.polly.term.TermService;
import no.nav.data.polly.term.domain.PollyTerm;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@ConditionalOnProperty(name = "client.term-catalog.enabled", havingValue = "false", matchIfMissing = true)
public class LocalTermService implements TermService {
    private final ConceptRepository repository;
    private final ConceptService concepts;

    @Override
    public List<PollyTerm> searchTerms(String searchString) {
        return concepts.search(searchString, ConceptData.Status.APPROVED, "", 0, 50).getContent().stream()
                .map(term -> convert(term.id(), term.data())).toList();
    }
    @Override
    public Optional<PollyTerm> getTerm(String termId) {
        return find(termId).map(term -> convert(term.getId(), term.getData()));
    }
    @Override
    public boolean isSelectable(String termId) {
        return find(termId).map(term -> term.getData().status() == ConceptData.Status.APPROVED).orElse(false);
    }
    private Optional<Concept> find(String id) {
        try { return repository.findById(UUID.fromString(id)); }
        catch (IllegalArgumentException exception) { return Optional.empty(); }
    }
    private PollyTerm convert(UUID id, ConceptData data) {
        return new PollyTerm(id.toString(), data.name(), data.definition());
    }
}
