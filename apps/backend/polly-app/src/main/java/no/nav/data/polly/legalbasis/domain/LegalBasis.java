package no.nav.data.polly.legalbasis.domain;

import jakarta.validation.constraints.NotNull;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import no.nav.data.polly.codelist.CodelistStaticService;
import no.nav.data.polly.codelist.domain.ListName;
import no.nav.data.polly.codelist.dto.CodelistResponse;
import no.nav.data.polly.legalbasis.dto.LegalBasisResponse;

import java.io.Serializable;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class LegalBasis implements Serializable {

    @NotNull
    private String gdpr;
    private String nationalLaw;
    private String description;

    private List<SupplementaryLaw> supplementaryLaws;

    @JsonIgnore
    public List<SupplementaryLaw> getEffectiveSupplementaryLaws() {
        if (supplementaryLaws != null) return supplementaryLaws;
        return nationalLaw == null || nationalLaw.isBlank() ? List.of()
                : List.of(new SupplementaryLaw(nationalLaw, description));
    }

    public LegalBasisResponse convertToResponse() {
        return LegalBasisResponse.builder()
                .gdpr(gdprCodelistResponse())
                .nationalLaw(nationalLawCodelistResponse())
                .description(description)
                .supplementaryLaws(getEffectiveSupplementaryLaws().stream()
                        .map(law -> new LegalBasisResponse.SupplementaryLawResponse(
                                CodelistStaticService.getCodelistResponse(ListName.NATIONAL_LAW, law.getNationalLaw()),
                                law.getDescription())).toList())
                .build();
    }

    private CodelistResponse gdprCodelistResponse() {
        return CodelistStaticService.getCodelistResponse(ListName.GDPR_ARTICLE, gdpr);
    }

    private CodelistResponse nationalLawCodelistResponse() {
        return CodelistStaticService.getCodelistResponse(ListName.NATIONAL_LAW, nationalLaw);
    }

}