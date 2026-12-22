package no.nav.data.polly.process.review;

import no.nav.data.common.mail.EmailService;
import no.nav.data.common.template.TemplateService;
import no.nav.data.polly.alert.AlertService;
import no.nav.data.polly.codelist.codeusage.CodeUsageService;
import no.nav.data.polly.disclosure.domain.DisclosureRepository;
import no.nav.data.polly.policy.domain.PolicyRepository;
import no.nav.data.polly.process.ProcessService;
import no.nav.data.polly.process.domain.Process;
import no.nav.data.polly.process.domain.ProcessStatus;
import no.nav.data.polly.process.domain.repo.ProcessRepository;
import no.nav.data.polly.process.dto.ProcessRequest;
import no.nav.data.polly.teams.ResourceService;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ConfiguredReviewIntervalTest {
    @Test void serviceUsesConfiguredIntervalForNewAndReviewedProcessesAndKeepsOrdinaryEdits() {
        var policy=mock(ReviewPolicy.class);when(policy.months()).thenReturn(6);
        var repository=mock(ProcessRepository.class);
        when(repository.save(any(Process.class))).thenAnswer(call->call.getArgument(0));
        var service=new ProcessService(policy,repository,mock(DisclosureRepository.class),mock(ResourceService.class),
            mock(AlertService.class),mock(CodeUsageService.class),mock(TemplateService.class),mock(EmailService.class),mock(PolicyRepository.class));
        var request=ProcessRequest.builder().name("Eksempel").status(ProcessStatus.IN_PROGRESS)
            .purposes(List.of()).legalBases(List.of()).build();
        request.format();
        var process=service.create(request);
        assertThat(process.getData().getNextReviewDate()).isEqualTo(AnnualReview.today().plusMonths(6));
        assertThat(process.getData().getLastReviewedDate()).isNull();
        process.setId(UUID.randomUUID());
        var originalDate=LocalDate.of(2020,1,1);
        process.getData().setNextReviewDate(originalDate);
        request.setId(process.getId().toString());request.setUpdate(true);
        when(repository.findByIdForUpdate(process.getId())).thenReturn(Optional.of(process));
        service.update(request);
        assertThat(process.getData().getNextReviewDate()).isEqualTo(originalDate);
        request.setStatus(ProcessStatus.COMPLETED);
        when(policy.months()).thenReturn(24);
        service.update(request);
        assertThat(process.getData().getNextReviewDate()).isEqualTo(AnnualReview.today().plusMonths(24));
        assertThat(process.getData().getLastReviewedDate()).isEqualTo(AnnualReview.today());
        when(policy.months()).thenReturn(3);
        service.update(request);
        assertThat(process.getData().getNextReviewDate()).isEqualTo(AnnualReview.today().plusMonths(24));
        request.setMarkReviewed(true);service.update(request);
        assertThat(process.getData().getNextReviewDate()).isEqualTo(AnnualReview.today().plusMonths(3));
    }
}
