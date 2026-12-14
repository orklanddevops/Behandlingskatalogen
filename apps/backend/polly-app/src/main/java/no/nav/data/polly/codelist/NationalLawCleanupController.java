package no.nav.data.polly.codelist;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/law-cleanup")
@RequiredArgsConstructor
public class NationalLawCleanupController {
    private final NationalLawCleanupService service;
    public record DeleteRequest(String token) {}

    @GetMapping("/preview")
    public NationalLawCleanupService.Preview preview() {
        return service.preview();
    }

    @PostMapping("/delete")
    public NationalLawCleanupService.Deleted delete(@RequestBody DeleteRequest request) {
        return service.delete(request.token());
    }
}
