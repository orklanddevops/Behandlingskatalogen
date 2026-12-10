package no.nav.data.polly.term.local;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ConceptData(
        @NotBlank @Size(max = 250) String name,
        @NotBlank @Size(max = 10000) String definition,
        @Size(max = 20000) String explanation,
        @Size(max = 10000) String examples,
        @Size(max = 10000) String sources,
        @NotNull @Size(max = 100) List<@NotNull @Valid Relation> relations,
        @PastOrPresent LocalDate lastRevised,
        @Size(max = 250) String domain,
        @Size(max = 250) String owner,
        @NotNull Status status) implements Serializable {
    public enum Status { DRAFT, IN_REVIEW, APPROVED, DEPRECATED }
    public enum RelationType { RELATED, BROADER, NARROWER }
    public ConceptData withRelations(List<Relation> value) {
        return new ConceptData(name, definition, explanation, examples, sources, value,
                lastRevised, domain, owner, status);
    }
    public record Relation(@NotNull UUID targetId, @NotNull RelationType type) implements Serializable {}
}
