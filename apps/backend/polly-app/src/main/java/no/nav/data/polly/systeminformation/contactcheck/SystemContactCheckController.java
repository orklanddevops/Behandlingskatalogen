package no.nav.data.polly.systeminformation.contactcheck;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequiredArgsConstructor
public class SystemContactCheckController {
    private final SystemContactCheckService service;
    private final SystemContactCheckJob job;
    public record Response(SystemContactCheckService.Overview overview, boolean queued) {}

    @GetMapping("/admin/system-contact-checks")
    public Response overview() { return new Response(service.overview(null), job.queued()); }

    @PostMapping("/admin/system-contact-checks/run")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Response run() {
        if (!service.enabled()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Entra-kontroll er deaktivert.");
        job.request();
        return overview();
    }
    @GetMapping("/system-information/responsibility-status")
    public SystemContactCheckService.ResponsibilityOverview responsibilityStatus() { return service.responsibilityOverview(); }

    @GetMapping("/system-information/{code}/contact-checks")
    public SystemContactCheckService.Overview system(@PathVariable String code) { return service.overview(code); }
}
