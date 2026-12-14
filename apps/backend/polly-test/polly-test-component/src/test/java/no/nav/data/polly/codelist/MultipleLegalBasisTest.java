package no.nav.data.polly.codelist;

import no.nav.data.common.utils.JsonUtils;
import no.nav.data.polly.codelist.domain.ListName;
import no.nav.data.polly.legalbasis.domain.LegalBasis;
import no.nav.data.polly.legalbasis.dto.LegalBasisRequest;
import no.nav.data.polly.legalbasis.dto.SupplementaryLawRequest;
import org.junit.jupiter.api.*;
import java.util.*;
import static no.nav.data.polly.codelist.CodelistUtils.createCodelist;
import static org.assertj.core.api.Assertions.*;

class MultipleLegalBasisTest {
    @BeforeEach void codes() {
        CodelistCache.init(cache -> List.of(
                createCodelist(ListName.GDPR_ARTICLE, "ART61C"),
                createCodelist(ListName.GDPR_ARTICLE, "ART92G"),
                createCodelist(ListName.NATIONAL_LAW, "FIRST"),
                createCodelist(ListName.NATIONAL_LAW, "SECOND")).forEach(cache::setCode));
    }
    @AfterEach void reset() { CodelistCache.init(); }

    @Test void legacyJsonKeepsItsCodeAndDescriptionAndExposesOneSupplementaryLaw() {
        var legacy = JsonUtils.toObject("""
                {"gdpr":"ART61C","nationalLaw":"FIRST","description":"§ 1 Opprinnelig tekst"}
                """, LegalBasis.class);
        var response = legacy.convertToResponse();
        assertThat(response.getNationalLaw().getCode()).isEqualTo("FIRST");
        assertThat(response.getSupplementaryLaws()).hasSize(1);
        assertThat(response.getSupplementaryLaws().getFirst().description()).isEqualTo("§ 1 Opprinnelig tekst");
        var roundTrip = JsonUtils.toObject(JsonUtils.toJson(legacy), LegalBasis.class);
        assertThat(roundTrip.getNationalLaw()).isEqualTo("FIRST");
        assertThat(roundTrip.getDescription()).isEqualTo("§ 1 Opprinnelig tekst");
    }
    @Test void newRequestValidatesAndRoundTripsEveryLawAndDescription() {
        var request = LegalBasisRequest.builder().gdpr("art92g").supplementaryLaws(List.of(
                new SupplementaryLawRequest(" first ", "§ 1 Første hjemmel"),
                new SupplementaryLawRequest("SECOND", "§ 2 Andre hjemmel"))).build();
        assertThat(request.validateFields()).isEmpty();
        var saved = JsonUtils.toObject(JsonUtils.toJson(request.convertToDomain()), LegalBasis.class);
        assertThat(saved.getNationalLaw()).isNull();
        assertThat(saved.getEffectiveSupplementaryLaws()).extracting(law -> law.getNationalLaw()).containsExactly("FIRST", "SECOND");
        assertThat(saved.convertToResponse().getSupplementaryLaws()).extracting(law -> law.description()).containsExactly("§ 1 Første hjemmel", "§ 2 Andre hjemmel");
        assertThat(JsonUtils.toJson(saved)).doesNotContain("effectiveSupplementaryLaws");
    }
    @Test void invalidCodeMissingDescriptionNullItemsAndEmptyRequiredListAreRejected() {
        var request = LegalBasisRequest.builder().gdpr("ART61C").supplementaryLaws(List.of(
                new SupplementaryLawRequest("UNKNOWN", "§ 1"), new SupplementaryLawRequest("FIRST", ""))).build();
        assertThat(request.validateFields()).hasSize(2);
        request.setSupplementaryLaws(Arrays.asList((SupplementaryLawRequest) null));
        assertThat(request.validateFields()).hasSize(1);
        request.setSupplementaryLaws(List.of());
        assertThat(request.validateFields()).hasSize(1);
    }
    @Test void mixedInputIsRejectedInsteadOfSilentlyDroppingALegacyReference() {
        var request = LegalBasisRequest.builder().gdpr("ART61C").nationalLaw("FIRST").supplementaryLaws(List.of(
                new SupplementaryLawRequest("SECOND", "§ 2"))).build();
        assertThat(request.validateFields()).hasSize(1);
    }
}
