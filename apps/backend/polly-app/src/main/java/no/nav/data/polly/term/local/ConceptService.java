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

    public ConceptResponse get(UUID id) { return ConceptResponse.from(find(id)); }

    @Transactional
    public ConceptResponse create(ConceptRequest request) {
        if (request.version() != null) throw new ValidationException("Et nytt begrep kan ikke ha et versjonsnummer.");
        var entity = new Concept();
        entity.setId(UUID.randomUUID());
        return store(entity, request);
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
        entity.setData(new ConceptData(text(data.name()), text(data.definition()), text(data.explanation()),
                text(data.examples()), text(data.sources()), java.util.List.copyOf(relations), data.lastRevised(),
                text(data.domain()), text(data.owner()), data.status()));
        return ConceptResponse.from(repository.saveAndFlush(entity));
    }

    private Concept find(UUID id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Begrepet finnes ikke."));
    }
    private static String text(String value) { return value == null ? "" : value.trim(); }
    static String pattern(String value) {
        return "%" + text(value).toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }
}
