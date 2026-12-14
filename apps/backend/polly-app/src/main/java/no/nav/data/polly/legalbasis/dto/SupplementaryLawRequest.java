package no.nav.data.polly.legalbasis.dto;

import lombok.*;
import no.nav.data.common.validator.FieldValidator;
import no.nav.data.common.validator.Validated;
import no.nav.data.polly.codelist.domain.ListName;
import no.nav.data.polly.legalbasis.domain.SupplementaryLaw;
import static no.nav.data.common.utils.StringUtils.toUpperCaseAndTrim;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SupplementaryLawRequest implements Validated {
    private String nationalLaw;
    private String description;

    public void format() { nationalLaw = toUpperCaseAndTrim(nationalLaw); }

    public void validate(FieldValidator validator) {
        validator.checkRequiredCodelist("nationalLaw", nationalLaw, ListName.NATIONAL_LAW);
        validator.checkBlank("description", description);
    }

    public SupplementaryLaw convertToDomain() {
        return new SupplementaryLaw(nationalLaw, description);
    }
}
