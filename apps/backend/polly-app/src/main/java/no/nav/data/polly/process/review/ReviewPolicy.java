package no.nav.data.polly.process.review;
import lombok.RequiredArgsConstructor;
import no.nav.data.polly.notification.NotificationStore;
import org.springframework.stereotype.Component;
@Component
@RequiredArgsConstructor
public class ReviewPolicy {
    private final NotificationStore store;
    public int months() { return store.state().data().revisionIntervalMonths(); }
}
