package no.nav.data.polly.term.local;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record ConceptRequest(@PositiveOrZero Long version, @NotNull @Valid ConceptData data) {}
