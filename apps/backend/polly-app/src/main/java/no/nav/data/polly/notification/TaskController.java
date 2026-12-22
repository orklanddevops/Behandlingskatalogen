package no.nav.data.polly.notification;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import no.nav.data.polly.mysystems.MySystemsOverview.Role;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequiredArgsConstructor
public class TaskController {
    private final TaskService tasks;
    private final TaskSettingsService settings;
    private final PersonalNotificationService preferences;
    private final NotificationStore store;
    public record Subscription(@NotNull Boolean subscribed) {}
    public record Confirmation(@NotNull UUID testId) {}
    public record Enable(@NotNull Boolean enabled) {}
    private static <T> ResponseEntity<T> privateResponse(T value) { return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(value); }

    @GetMapping("/my-tasks") public ResponseEntity<TaskService.Overview> mine(@RequestParam(defaultValue="ALL") Role role) {
        return privateResponse(tasks.forPerson(CurrentPerson.id(),role));
    }
    @GetMapping("/my-notifications") public ResponseEntity<PersonalNotificationService.View> preference() {
        return privateResponse(preferences.get(CurrentPerson.id()));
    }
    @PutMapping("/my-notifications") public ResponseEntity<PersonalNotificationService.View> preference(@Valid @RequestBody Subscription body) {
        return privateResponse(preferences.update(CurrentPerson.id(),body.subscribed()));
    }
    @GetMapping("/admin/task-settings") public ResponseEntity<TaskSettingsService.View> settings() {
        return privateResponse(settings.view(CurrentPerson.id()));
    }
    @PostMapping("/admin/task-settings") public ResponseEntity<TaskSettingsService.View> save(@RequestBody TaskSettingsService.Save body) {
        return privateResponse(settings.save(body,CurrentPerson.id()));
    }
    @PostMapping("/admin/task-settings/mail/test") public ResponseEntity<TaskSettingsService.View> test() {
        return privateResponse(settings.test(CurrentPerson.id()));
    }
    @PostMapping("/admin/task-settings/mail/confirm") public ResponseEntity<TaskSettingsService.View> confirm(@Valid @RequestBody Confirmation body) {
        return privateResponse(settings.confirm(body.testId(),CurrentPerson.id()));
    }
    @PostMapping("/admin/task-settings/mail/enabled") public ResponseEntity<TaskSettingsService.View> enabled(@Valid @RequestBody Enable body) {
        return privateResponse(settings.enable(body.enabled(),CurrentPerson.id()));
    }
    @GetMapping("/admin/task-settings/unassigned") public ResponseEntity<List<TaskService.Task>> unassigned() {
        return privateResponse(tasks.unassigned());
    }
    @GetMapping("/privacy-contact") public Map<String,String> privacyContact() {
        return Map.of("address",store.state().data().privacyAddress());
    }
}
