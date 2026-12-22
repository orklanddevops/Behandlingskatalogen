package no.nav.data.polly.process.review;

import no.nav.data.common.validator.FieldValidator;
import no.nav.data.polly.process.domain.Process;
import no.nav.data.polly.process.domain.ProcessData;
import no.nav.data.polly.process.domain.ProcessStatus;
import no.nav.data.polly.process.dto.ProcessRequest;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

class AnnualReviewTest {
    private ProcessRequest request(ProcessStatus status, boolean update) {
        var request = ProcessRequest.builder().id(update ? UUID.randomUUID().toString() : null)
                .name("Behold beskrivelsen").purposes(List.of()).legalBases(List.of())
                .status(status).update(update).build();
        request.format();
        return request;
    }
    @Test void newDraftGetsADeadlineWithoutInventingAReview() {
        var process = new Process().convertFromRequest(request(ProcessStatus.IN_PROGRESS, false));
        assertThat(process.getData().getLastReviewedDate()).isNull();
        assertThat(process.getData().getNextReviewDate()).isEqualTo(AnnualReview.today().plusYears(1));
    }
    @Test void completionAndExplicitReviewStartANewAnnualPeriod() {
        var process = new Process().convertFromRequest(request(ProcessStatus.COMPLETED, false));
        assertThat(process.getData().getLastReviewedDate()).isEqualTo(AnnualReview.today());
        process.getData().setLastReviewedDate(LocalDate.of(2020, 1, 1));
        process.getData().setNextReviewDate(LocalDate.of(2021, 1, 1));
        var update = request(ProcessStatus.COMPLETED, true);
        update.setMarkReviewed(true);
        process.convertFromRequest(update);
        assertThat(process.getData().getLastReviewedDate()).isEqualTo(AnnualReview.today());
        assertThat(process.getData().getNextReviewDate()).isEqualTo(AnnualReview.today().plusYears(1));
    }
    @Test void ordinaryEditsKeepDatesAndAnExistingRevisionReason() {
        var process = new Process();
        process.getData().setStatus(ProcessStatus.NEEDS_REVISION);
        process.getData().setLastReviewedDate(LocalDate.of(2024, 1, 2));
        process.getData().setNextReviewDate(LocalDate.of(2025, 1, 2));
        process.getData().setRevisionText("Manuell begrunnelse skal beholdes");
        process.convertFromRequest(request(ProcessStatus.NEEDS_REVISION, true));
        assertThat(process.getData().getRevisionText()).isEqualTo("Manuell begrunnelse skal beholdes");
        assertThat(process.getData().getLastReviewedDate()).isEqualTo(LocalDate.of(2024, 1, 2));
        assertThat(process.getData().getNextReviewDate()).isEqualTo(LocalDate.of(2025, 1, 2));
        process.getData().setStatus(ProcessStatus.COMPLETED);
        process.convertFromRequest(request(ProcessStatus.COMPLETED, true));
        assertThat(process.getData().getLastReviewedDate()).isEqualTo(LocalDate.of(2024, 1, 2));
        assertThat(process.getData().getNextReviewDate()).isEqualTo(LocalDate.of(2025, 1, 2));
    }
    @Test void completingARequestedRevisionClearsTheReasonAndResetsDates() {
        var process = new Process();
        process.getData().setStatus(ProcessStatus.NEEDS_REVISION);
        process.getData().setRevisionText("Fristen er passert");
        process.convertFromRequest(request(ProcessStatus.COMPLETED, true));
        assertThat(process.getData().getStatus()).isEqualTo(ProcessStatus.COMPLETED);
        assertThat(process.getData().getRevisionText()).isNull();
        assertThat(process.getData().getLastReviewedDate()).isEqualTo(AnnualReview.today());
        assertThat(process.getData().getNextReviewDate()).isEqualTo(AnnualReview.today().plusYears(1));
        var response = process.convertToResponse();
        assertThat(response.getLastReviewedDate()).isEqualTo(process.getData().getLastReviewedDate());
        assertThat(response.getNextReviewDate()).isEqualTo(process.getData().getNextReviewDate());
    }
    @Test void leapDayUsesACalendarYearAndInitializationPreservesKnownDates() {
        var data = new ProcessData();
        AnnualReview.complete(data, LocalDate.of(2024, 2, 29));
        assertThat(data.getNextReviewDate()).isEqualTo(LocalDate.of(2025, 2, 28));
        AnnualReview.initialize(data, LocalDate.of(2030, 1, 1));
        assertThat(data.getNextReviewDate()).isEqualTo(LocalDate.of(2025, 2, 28));
        data.setNextReviewDate(null);
        AnnualReview.initialize(data, LocalDate.of(2030, 1, 1));
        assertThat(data.getNextReviewDate()).isEqualTo(LocalDate.of(2025, 2, 28));
    }
    @Test void configuredIntervalsApplyOnlyToNewOrExplicitlyReviewedDates() {
        var data=new ProcessData();
        AnnualReview.initialize(data,LocalDate.of(2026,1,31),6);
        assertThat(data.getNextReviewDate()).isEqualTo(LocalDate.of(2026,7,31));
        AnnualReview.initialize(data,LocalDate.of(2026,2,1),24);
        assertThat(data.getNextReviewDate()).isEqualTo(LocalDate.of(2026,7,31));
        AnnualReview.complete(data,LocalDate.of(2026,2,28),24);
        assertThat(data.getNextReviewDate()).isEqualTo(LocalDate.of(2028,2,28));
    }
    @Test void reviewingAnUnfinishedProcessIsRejectedByTheApiValidator() {
        var request = request(ProcessStatus.IN_PROGRESS, false);
        request.setMarkReviewed(true);
        var validator = new FieldValidator("test");
        request.validate(validator);
        assertThat(validator.getErrors()).anyMatch(error -> error.getErrorType().equals("invalidReviewStatus"));
    }
}
