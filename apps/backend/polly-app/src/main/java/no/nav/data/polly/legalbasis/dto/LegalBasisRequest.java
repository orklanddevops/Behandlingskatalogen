package no.nav.data.polly.legalbasis.dto;


import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldNameConstants;
import no.nav.data.common.validator.FieldValidator;
import no.nav.data.common.validator.Validated;
import no.nav.data.polly.codelist.domain.ListName;
import no.nav.data.polly.legalbasis.domain.LegalBasis;

import static no.nav.data.common.utils.StringUtils.toUpperCaseAndTrim;

@Data
@Builder
@FieldNameConstants
@NoArgsConstructor
@AllArgsConstructor
public class LegalBasisRequest implements Validated {

    @Schema(description = "Codelist GDPR")
    private String gdpr;
    @Schema(description = "Codelist NATIONAL_LAW")
    private String nationalLaw;
    private String description;
    private List<SupplementaryLawRequest> supplementaryLaws;

    public LegalBasis convertToDomain() {
        return LegalBasis.builder()
                .gdpr(gdpr)
                .nationalLaw(supplementaryLaws == null ? nationalLaw : null)
                .supplementaryLaws(supplementaryLaws == null ? null : supplementaryLaws.stream().map(SupplementaryLawRequest::convertToDomain).toList())
                .description(description)
                .build();
    }

    @Override
    public void format() {
        setGdpr(toUpperCaseAndTrim(getGdpr()));
        setNationalLaw(toUpperCaseAndTrim(getNationalLaw()));
    }

    @Override
    public void validate(FieldValidator validator) {
        validator.checkRequiredCodelist(Fields.gdpr, gdpr, ListName.GDPR_ARTICLE);
        if (supplementaryLaws == null) {
            validator.checkCodelist(Fields.nationalLaw, nationalLaw, ListName.NATIONAL_LAW);
        } else {
            // Reject ambiguous input instead of silently dropping a legacy reference.
            if (nationalLaw != null && !nationalLaw.isBlank()) {
                validator.addError("nationalLaw", nationalLaw, "ambiguousLawFormat",
                        "Use supplementaryLaws without nationalLaw");
            }
            if (List.of("ART61C", "ART61E").contains(gdpr == null ? "" : gdpr) && supplementaryLaws.isEmpty()) {
                validator.addError("supplementaryLaws", "", "missingNationalLaw", "Artikkelen krever nasjonal lov");
            }
            for (int i = 0; i < supplementaryLaws.size(); i++) {
                var law = supplementaryLaws.get(i);
                if (law == null) validator.checkNull("supplementaryLaws[" + i + "]", null);
                else validator.validateType("supplementaryLaws[" + i + "]", law);
            }
        }
    }
}
