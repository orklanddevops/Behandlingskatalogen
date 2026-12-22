package no.nav.data.polly.process.review;

import no.nav.data.polly.process.domain.ProcessData;
import java.time.LocalDate;
import java.time.ZoneId;

public final class AnnualReview {
    private AnnualReview() {}
    public static LocalDate today() { return LocalDate.now(ZoneId.of("Europe/Oslo")); }

    public static void initialize(ProcessData data, LocalDate today) { initialize(data,today,12); }
    public static void complete(ProcessData data, LocalDate today) { complete(data,today,12); }
    public static void initialize(ProcessData data, LocalDate today,int months) {
        if (data.getNextReviewDate() == null) {
            data.setNextReviewDate((data.getLastReviewedDate() == null ? today : data.getLastReviewedDate()).plusMonths(months));
        }
    }
    public static void complete(ProcessData data, LocalDate today,int months) {
        data.setLastReviewedDate(today);
        data.setNextReviewDate(today.plusMonths(months));
    }
}
