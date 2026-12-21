package no.nav.data.polly.systeminformation.contactcheck;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import static no.nav.data.polly.systeminformation.contactcheck.ContactCheckState.*;
import static org.assertj.core.api.Assertions.*;

class ContactCheckStateTest {
    private final Instant now = Instant.parse("2026-12-22T02:30:00Z");
    @Test void absenceRequiresTwoSeparatedAuthoritativeResponses() {
        var first = next("id", null, Result.MISSING, now);
        assertThat(first.status()).isEqualTo(Status.PENDING_MISSING);
        assertThat(next("id", first, Result.MISSING, now.plusSeconds(60)).status()).isEqualTo(Status.PENDING_MISSING);
        assertThat(next("id", first, Result.MISSING, now.plusSeconds(43200)).status()).isEqualTo(Status.MISSING);
    }
    @Test void lookupFailuresPreserveKnownStateButCannotConfirmAbsence() {
        var disabled = next("id", null, Result.DISABLED, now);
        var failed = next("id", disabled, Result.ERROR, now.plusSeconds(86400));
        assertThat(failed.status()).isEqualTo(Status.DISABLED);
        assertThat(failed.lastSuccess()).isEqualTo(now);
        assertThat(failed.lookupFailed()).isTrue();
        var first = next("id", null, Result.MISSING, now);
        var error = next("id", first, Result.ERROR, now.plusSeconds(86400));
        assertThat(next("id", error, Result.MISSING, now.plusSeconds(172800)).status()).isEqualTo(Status.PENDING_MISSING);
    }
    @Test void reactivationClearsWarningsAndMissingHistory() {
        var missing = next("id", next("id", null, Result.MISSING, now), Result.MISSING, now.plusSeconds(86400));
        var active = next("id", missing, Result.ACTIVE, now.plusSeconds(172800));
        assertThat(active.status()).isEqualTo(Status.ACTIVE);
        assertThat(active.firstMissing()).isNull();
        assertThat(active.lookupFailed()).isFalse();
    }
}
