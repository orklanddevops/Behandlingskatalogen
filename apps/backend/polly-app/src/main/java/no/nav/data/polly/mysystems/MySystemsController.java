package no.nav.data.polly.mysystems;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;

@RestController
@RequiredArgsConstructor
@RequestMapping("/my-systems")
public class MySystemsController {
    private final MySystemsService service;

    @GetMapping
    public ResponseEntity<MySystemsOverview> get(@RequestParam(defaultValue="ALL") MySystemsOverview.Role role) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.get(role));
    }
}
