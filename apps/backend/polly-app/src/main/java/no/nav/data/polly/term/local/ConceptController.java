package no.nav.data.polly.term.local;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import no.nav.data.common.rest.RestResponsePage;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/concepts")
public class ConceptController {
    private final ConceptService service;
    @GetMapping
    public RestResponsePage<ConceptResponse> search(@RequestParam(defaultValue = "") String query,
            @RequestParam(required = false) ConceptData.Status status,
            @RequestParam(defaultValue = "") String domain,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.search(query, status, domain, page, size);
    }
    @GetMapping("/suggestions")
    public java.util.List<String> suggest(@RequestParam String query,
            @RequestParam(defaultValue = "NAME") ConceptSuggestionField field,
            @RequestParam(required = false) ConceptData.Status status,
            @RequestParam(defaultValue = "") String domain) {
        return service.suggest(query, field, status, domain);
    }
    @GetMapping("/{id}")
    public ConceptResponse get(@PathVariable UUID id) { return service.get(id); }
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ConceptResponse create(@Valid @RequestBody ConceptRequest request) { return service.create(request); }
    @PutMapping("/{id}")
    public ConceptResponse update(@PathVariable UUID id, @Valid @RequestBody ConceptRequest request) {
        return service.update(id, request);
    }
    @ExceptionHandler({ObjectOptimisticLockingFailureException.class, org.springframework.dao.PessimisticLockingFailureException.class})
    public ResponseEntity<Map<String, String>> conflict() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message",
                "Begrepet er endret av en annen bruker. Last inn på nytt før du lagrer."));
    }
}
