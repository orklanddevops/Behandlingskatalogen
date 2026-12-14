package no.nav.data.polly.legalbasis.domain;

import lombok.*;
import java.io.Serializable;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SupplementaryLaw implements Serializable {
    private String nationalLaw;
    private String description;
}
