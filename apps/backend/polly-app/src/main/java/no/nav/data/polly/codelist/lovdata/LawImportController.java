package no.nav.data.polly.codelist.lovdata;

import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/admin/law-import")
@RequiredArgsConstructor
public class LawImportController {
    private final LawImportService service;
    private final LawRepository repository;
    private final LawSyncCoordinator sync;
    public record Status(LawRepository.Status synchronization,boolean enabled,boolean queued) {}
    @GetMapping("/status") public Status status() { return new Status(repository.status(),sync.enabled(),sync.queued()); }
    @GetMapping("/search") public LawImportService.Search search(@RequestParam String query,
            @RequestParam(defaultValue="ALL") String kind,@RequestParam(defaultValue="0") int page) {
        return service.search(query,kind,page);
    }
    @GetMapping("/documents/{id}") public LawImportService.Preview preview(@PathVariable String id) { return service.preview(id); }
    @PostMapping("/documents/{id}") public ResponseEntity<LawImportService.Imported> importLaw(@PathVariable String id) {
        var result=service.importLaw(id); return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result);
    }
    @PostMapping("/sync") public ResponseEntity<Status> synchronize() {
        if (!sync.enabled()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Lovdata-oppdatering er deaktivert.");
        sync.requestSync(); return ResponseEntity.accepted().body(status());
    }
}
