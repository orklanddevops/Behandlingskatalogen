package no.nav.data.polly.term.importer;

import lombok.RequiredArgsConstructor;
import no.nav.data.polly.term.local.ConceptResponse;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/admin/concept-import")
public class ConceptImportController {
    private final ConceptImportService service;

    @GetMapping("/search")
    public RemoteConceptSearch search(@RequestParam String query, @RequestParam(defaultValue = "0") int page) {
        return service.search(query, page);
    }
    @GetMapping("/{id}")
    public RemoteConcept preview(@PathVariable UUID id) { return service.preview(id); }
    @PostMapping("/{id}")
    @ResponseStatus(HttpStatus.CREATED)
    public ConceptResponse importDraft(@PathVariable UUID id) { return service.importDraft(id); }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> conflict() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message",
                "Begrepet er allerede importert. Søk etter det i den interne katalogen."));
    }
}
