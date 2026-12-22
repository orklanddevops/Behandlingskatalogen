package no.nav.data.polly.process.review;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class AnnualReviewJob {
    private final AnnualReviewService service;
    @Value("${polly.annual-review.enabled:true}")
    private boolean enabled;

    @Scheduled(cron="${polly.annual-review.cron:0 15 3 * * *}", zone="Europe/Oslo")
    public void nightly() { check(); }

    @Scheduled(initialDelayString="${polly.annual-review.initial-delay:PT2M}", fixedDelayString="PT24H")
    public void afterStartup() { check(); }

    private void check() {
        if (!enabled) return;
        try {
            int count = service.flagOverdue(AnnualReview.today());
            if (count > 0) log.info("Annual review: {} processes marked for revision", count);
        } catch (Exception error) {
            log.warn("Annual review check failed; no partial changes committed", error);
        }
    }
}
