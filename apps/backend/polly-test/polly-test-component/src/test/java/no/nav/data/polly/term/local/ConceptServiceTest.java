package no.nav.data.polly.term.local;

import no.nav.data.common.exceptions.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.data.domain.PageImpl;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ConceptServiceTest {
    private final ConceptRepository repository = mock(ConceptRepository.class);
    private final ConceptService service = new ConceptService(repository);
    private static final LocalDate REVISED = LocalDate.of(2026, 1, 1);
    @BeforeEach void setup() {
        when(repository.saveAndFlush(any())).thenAnswer(invocation -> {
            Concept entity = invocation.getArgument(0);
            if (entity.getVersion() == null) entity.setVersion(0L);
            return entity;
        });
    }
    static ConceptData data(ConceptData.Status status, String owner, String domain, LocalDate date,
                            List<ConceptData.Relation> relations) {
        return new ConceptData(" Navn ", " Definisjon ", " Forklaring ", " Eksempel ", " Kilde ",
                relations, date, domain, owner, status);
    }
    @Test void savesAllMetadataAndDoesNotReplaceTheRevisionDateWithTheSaveDate() {
        var related = UUID.randomUUID();
        when(repository.existsById(related)).thenReturn(true);
        var relations = List.of(new ConceptData.Relation(related, ConceptData.RelationType.BROADER));
        var saved = service.create(new ConceptRequest(null, data(ConceptData.Status.APPROVED, " Fageier ", " Helse ", REVISED, relations)));
        assertThat(saved.id()).isNotNull();
        assertThat(saved.version()).isZero();
        assertThat(saved.data()).isEqualTo(new ConceptData("Navn", "Definisjon", "Forklaring", "Eksempel",
                "Kilde", relations, REVISED, "Helse", "Fageier", ConceptData.Status.APPROVED));
    }
    @Test void approvalRequiresOwnerDomainAndRevisionDateButDraftsDoNot() {
        for (var invalid : List.of(
                data(ConceptData.Status.APPROVED, "", "Helse", REVISED, List.of()),
                data(ConceptData.Status.APPROVED, "Eier", "", REVISED, List.of()),
                data(ConceptData.Status.APPROVED, "Eier", "Helse", null, List.of()))) {
            assertThatThrownBy(() -> service.create(new ConceptRequest(null, invalid))).isInstanceOf(ValidationException.class);
        }
        var draft = service.create(new ConceptRequest(null, data(ConceptData.Status.DRAFT, "", "", null, List.of())));
        assertThat(draft.data().status()).isEqualTo(ConceptData.Status.DRAFT);
    }
    @Test void rejectsFutureRevisionDateMissingRelationsAndSelfRelations() {
        assertThatThrownBy(() -> service.create(new ConceptRequest(null,
                data(ConceptData.Status.DRAFT, "", "", LocalDate.of(2999, 1, 1), List.of()))))
                .isInstanceOf(ValidationException.class);
        var target = UUID.randomUUID();
        var relation = new ConceptData.Relation(target, ConceptData.RelationType.RELATED);
        assertThatThrownBy(() -> service.create(new ConceptRequest(null,
                data(ConceptData.Status.DRAFT, "", "", null, List.of(relation)))))
                .isInstanceOf(ValidationException.class);
        var existing = entity(target, ConceptData.Status.DRAFT);
        when(repository.findById(target)).thenReturn(Optional.of(existing));
        assertThatThrownBy(() -> service.update(target, new ConceptRequest(2L,
                data(ConceptData.Status.DRAFT, "", "", null, List.of(relation)))))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.create(new ConceptRequest(null,
                data(ConceptData.Status.DRAFT, "", "", null, List.of(relation, relation)))))
                .isInstanceOf(ValidationException.class);
    }
    @Test void staleUpdatesCannotOverwriteNewerData() {
        var id = UUID.randomUUID();
        var existing = entity(id, ConceptData.Status.APPROVED);
        when(repository.findById(id)).thenReturn(Optional.of(existing));
        assertThatThrownBy(() -> service.update(id, new ConceptRequest(1L, existing.getData())))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception -> assertThat(exception.getStatusCode().value()).isEqualTo(409));
        verify(repository, never()).saveAndFlush(any());
    }
    @Test void onlyApprovedConceptsAreSelectableButRetiredConceptsCanStillBeResolved() {
        var local = new LocalTermService(repository, service);
        var id = UUID.randomUUID();
        var existing = entity(id, ConceptData.Status.DEPRECATED);
        when(repository.findById(id)).thenReturn(Optional.of(existing));
        assertThat(local.getTerm(id.toString())).isPresent();
        assertThat(local.isSelectable(id.toString())).isFalse();
        existing.setData(data(ConceptData.Status.APPROVED, "Eier", "Helse", REVISED, List.of()));
        assertThat(local.isSelectable(id.toString())).isTrue();
        existing.setData(data(ConceptData.Status.IN_REVIEW, "Eier", "Helse", REVISED, List.of()));
        assertThat(local.isSelectable(id.toString())).isFalse();
        assertThat(local.getTerm("BEGREP-LEGACY")).isEmpty();
    }
    @Test void termSearchOnlyRequestsApprovedConceptsAndEscapesWildcards() {
        when(repository.search(anyString(), anyString(), anyString(), any())).thenReturn(new PageImpl<>(List.of()));
        new LocalTermService(repository, service).searchTerms("A_%!");
        verify(repository).search(eq("%a!_!%!!%"), eq("APPROVED"), eq(""), any());
        assertThatThrownBy(() -> service.search("", null, "", 0, 101)).isInstanceOf(ValidationException.class);
    }
    static Concept entity(UUID id, ConceptData.Status status) {
        var entity = new Concept();
        entity.setId(id);
        entity.setVersion(2L);
        entity.setData(data(status, "Eier", "Helse", REVISED, List.of()));
        return entity;
    }
}
