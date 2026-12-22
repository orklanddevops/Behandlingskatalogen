package no.nav.data.polly.systeminformation.contactcheck;

import no.nav.data.polly.teams.entra.EntraGraphClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.time.Instant;
import java.util.*;
import static no.nav.data.polly.systeminformation.contactcheck.ContactCheckState.*;

@Service
public class SystemContactCheckService {
    private final SystemContactCheckStore store;
    private final EntraGraphClient graph;
    private final boolean enabled;

    public SystemContactCheckService(SystemContactCheckStore store, ObjectProvider<EntraGraphClient> graph,
            @Value("${client.entra-directory.contact-check.enabled:true}") boolean enabled) {
        this.store = store; this.graph = graph.getIfAvailable(); this.enabled = enabled && this.graph != null;
    }

    public record Finding(String systemCode, String systemName, String role, String personId, String name,
                          String email, String status, Instant lastAttempt, Instant lastSuccess, boolean lookupFailed) {}
    public record Overview(boolean enabled, SystemContactCheckStore.Run run, int totalBindings, List<Finding> findings) {}
    public record ResponsibilityOverview(boolean enabled, SystemContactCheckStore.Run run,
                                List<String> withoutOwner, List<String> withoutAdministrator, List<String> ownerNeedsFollowUp) {}

    public ResponsibilityOverview responsibilityOverview() {
        var categories = store.responsibilityCategories();
        return new ResponsibilityOverview(enabled, store.run(), categories.withoutOwner(),
                categories.withoutAdministrator(), categories.ownerNeedsFollowUp());
    }

    public boolean enabled() { return enabled; }

    public Overview overview(String systemCode) {
        var bindings = store.bindings(systemCode);
        var states = store.states();
        var findings = bindings.stream().map(binding -> {
            var contact = binding.contact();
            var state = states.get(SystemContactCheckStore.key(contact.id()));
            return new Finding(binding.systemCode(), binding.systemName(), binding.role(), contact.id(), contact.name(),
                    contact.email(), state == null ? "NOT_CHECKED" : state.status().name(),
                    state == null ? null : state.lastAttempt(), state == null ? null : state.lastSuccess(),
                    state != null && state.lookupFailed());
        }).filter(finding -> !finding.status().equals("ACTIVE") || finding.lookupFailed())
                .sorted(Comparator.comparing(Finding::systemName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                        .thenComparing(Finding::role)).toList();
        return new Overview(enabled, store.run(), bindings.size(), findings);
    }

    Result lookup(String id) {
        try {
            if (!UUID.fromString(id).toString().equals(id)) return Result.UNVERIFIABLE;
        } catch (IllegalArgumentException error) { return Result.UNVERIFIABLE; }
        var user = graph.get(graph.uri("users/" + id, Map.of("$select", "id,accountEnabled")));
        if (user.isEmpty()) return Result.MISSING;
        var value = user.get();
        if (!id.equalsIgnoreCase(value.path("id").asText()) || !value.path("accountEnabled").isBoolean()) {
            return Result.ERROR;
        }
        return value.path("accountEnabled").booleanValue() ? Result.ACTIVE : Result.DISABLED;
    }

    // Called only while holding the cross-instance advisory lock.
    void check() {
        store.started();
        boolean failed = false;
        int consecutiveErrors = 0;
        Instant deadline = Instant.now().plusSeconds(7200);
        try {
            var ids = new LinkedHashSet<String>();
            store.bindings(null).forEach(binding -> ids.add(SystemContactCheckStore.key(binding.contact().id())));
            var states = store.states();
            for (String id : ids) {
                if (Thread.currentThread().isInterrupted() || Instant.now().isAfter(deadline)) {
                    failed = true;
                    break;
                }
                Result result;
                try { result = lookup(id); }
                catch (Exception error) { result = Result.ERROR; }
                store.save(ContactCheckState.next(id, states.get(id), result, Instant.now()));
                if (result == Result.ERROR) { failed = true; consecutiveErrors++; }
                else if (result != Result.UNVERIFIABLE) consecutiveErrors = 0;
                // Stop retrying the same unavailable directory; retain all previous account states.
                if (consecutiveErrors >= 3) break;
            }
            store.prune(ids);
        } catch (Exception error) {
            failed = true;
            throw error;
        } finally { store.completed(failed); }
    }
}
