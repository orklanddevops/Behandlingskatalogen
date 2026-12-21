package no.nav.data.polly.systeminformation.contactcheck;

import java.time.Duration;
import java.time.Instant;

public record ContactCheckState(String personId, Status status, Instant lastAttempt,
                                Instant lastSuccess, Instant firstMissing, boolean lookupFailed) {
    public enum Status { ACTIVE, DISABLED, PENDING_MISSING, MISSING, UNVERIFIABLE }
    public enum Result { ACTIVE, DISABLED, MISSING, ERROR, UNVERIFIABLE }

    // A second authoritative 404 on a later check confirms absence; it does not prove why the account disappeared.
    public static ContactCheckState next(String id, ContactCheckState old, Result result, Instant now) {
        if (result == Result.ERROR) {
            return new ContactCheckState(id, old == null ? Status.UNVERIFIABLE : old.status,
                    now, old == null ? null : old.lastSuccess, null, true);
        }
        if (result == Result.MISSING) {
            Instant first = old != null && old.firstMissing != null ? old.firstMissing : now;
            boolean confirmed = old != null && (old.status == Status.MISSING
                    || Duration.between(first, now).compareTo(Duration.ofHours(12)) >= 0);
            return new ContactCheckState(id, confirmed ? Status.MISSING : Status.PENDING_MISSING, now, now, first, false);
        }
        return new ContactCheckState(id, Status.valueOf(result.name()), now,
                result == Result.UNVERIFIABLE ? null : now, null, false);
    }
}
