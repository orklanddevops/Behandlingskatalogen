package no.nav.data.polly.term.local;

import lombok.RequiredArgsConstructor;
import no.nav.data.common.exceptions.NotFoundException;
import no.nav.data.common.exceptions.ValidationException;
import no.nav.data.common.rest.RestResponsePage;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.stream.Stream;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ConceptService {
    private final ConceptRepository repository;

    public RestResponsePage<ConceptResponse> search(String query, ConceptData.Status status, String domain, int page, int size) {
        if (page < 0 || size < 1 || size > 100 || text(query).length() > 250 || text(domain).length() > 250) {
            throw new ValidationException("Ugyldig søk. Bruk inntil 250 tegn og mellom 1 og 100 treff per side.");
        }
        return new RestResponsePage<>(repository.search(pattern(query), status == null ? "" : status.name(),
                text(domain).toLowerCase(Locale.ROOT), PageRequest.of(page, size)).map(ConceptResponse::from));
    }

    public List<String> suggest(String query, ConceptSuggestionField field, ConceptData.Status status, String domain) {
        if (text(query).length() > 250 || text(domain).length() > 250) {
            throw new ValidationException("Bruk inntil 250 tegn i søkefeltene.");
        }
        if (text(query).length() < 3) return List.of();
        return repository.suggest(field == ConceptSuggestionField.DOMAIN ? "domain" : "name", pattern(query),
                status == null ? "" : status.name(),
                field == ConceptSuggestionField.DOMAIN ? "" : text(domain).toLowerCase(Locale.ROOT));
    }

    public ConceptResponse get(UUID id) { return ConceptResponse.from(find(id)); }

    @Transactional
    public ConceptResponse create(ConceptRequest request) {
        if (request.version() != null) throw new ValidationException("Et nytt begrep kan ikke ha et versjonsnummer.");
        var entity = new Concept();
        entity.setId(UUID.randomUUID());
        return store(entity, request);
    }

    @Transactional
    public ConceptResponse createImported(ConceptData data, no.nav.data.polly.term.importer.ConceptOrigin origin) {
        var entity = new Concept();
        entity.setId(UUID.randomUUID());
        entity.setSourceUri(origin.sourceUri());
        entity.setOrigin(origin);
        return store(entity, new ConceptRequest(null, data));
    }

    @Transactional
    public ConceptResponse update(UUID id, ConceptRequest request) {
        var entity = find(id);
        if (!Objects.equals(entity.getVersion(), request.version())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Begrepet er endret. Last inn siste versjon før du lagrer.");
        }
        return store(entity, request);
    }

    private ConceptResponse store(Concept entity, ConceptRequest request) {
        var data = request.data();
        if (text(data.name()).isBlank() || text(data.definition()).isBlank()) {
            throw new ValidationException("Fyll inn navn og definisjon.");
        }
        if (data.lastRevised() != null && data.lastRevised().isAfter(LocalDate.now(ZoneId.of("Europe/Oslo")))) {
            throw new ValidationException("Sist revidert kan ikke være en fremtidig dato.");
        }
        if (data.status() == ConceptData.Status.APPROVED
                && (text(data.owner()).isBlank() || text(data.domain()).isBlank() || data.lastRevised() == null)) {
            throw new ValidationException("Godkjente begreper må ha begrepseier, fagområde og dato for sist revidert.");
        }
        var relations = data.relations();
        if (relations.stream().distinct().count() != relations.size()) {
            throw new ValidationException("Samme relasjon kan ikke legges til flere ganger.");
        }
        for (var relation : relations) {
            if (entity.getId().equals(relation.targetId()) || !repository.existsById(relation.targetId())) {
                throw new ValidationException("En relasjon må vise til et annet eksisterende begrep.");
            }
        }
        var oldRelations = entity.getData() == null ? List.<ConceptData.Relation>of() : entity.getData().relations();
        var affected = Stream.concat(oldRelations.stream(), relations.stream())
                .map(ConceptData.Relation::targetId).distinct().sorted().toList();
        var lockIds = new java.util.ArrayList<>(affected);
        lockIds.add(entity.getId());
        repository.lockRelations(lockIds);
        entity.setData(new ConceptData(text(data.name()), text(data.definition()), text(data.explanation()),
                text(data.examples()), text(data.sources()), java.util.List.copyOf(relations), data.lastRevised(),
                text(data.domain()), text(data.owner()), data.status()));
        var saved = repository.save(entity);
        synchronizeRelations(entity.getId(), oldRelations, relations, affected);
        repository.flush();
        return ConceptResponse.from(saved);
    }

    private void synchronizeRelations(UUID sourceId, List<ConceptData.Relation> oldRelations,
            List<ConceptData.Relation> relations, List<UUID> affected) {
        for (var targetId : affected) {
            var target = find(targetId);
            var original = target.getData();
            var updated = new LinkedHashSet<>(original.relations());
            oldRelations.stream().filter(relation -> relation.targetId().equals(targetId) && !relations.contains(relation))
                    .forEach(relation -> updated.remove(new ConceptData.Relation(sourceId, inverse(relation.type()))));
            relations.stream().filter(relation -> relation.targetId().equals(targetId))
                    .forEach(relation -> updated.add(new ConceptData.Relation(sourceId, inverse(relation.type()))));
            if (!List.copyOf(updated).equals(original.relations())) {
                if (updated.size() > 100) {
                    throw new ValidationException("Et relatert begrep har nådd grensen på 100 relasjoner.");
                }
                target.setData(original.withRelations(List.copyOf(updated)));
                repository.save(target);
            }
        }
    }

    private static ConceptData.RelationType inverse(ConceptData.RelationType type) {
        return switch (type) {
            case RELATED -> ConceptData.RelationType.RELATED;
            case BROADER -> ConceptData.RelationType.NARROWER;
            case NARROWER -> ConceptData.RelationType.BROADER;
        };
    }

    private Concept find(UUID id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Begrepet finnes ikke."));
    }
    private static String text(String value) { return value == null ? "" : value.trim(); }
    static String pattern(String value) {
        return "%" + text(value).toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }
}
