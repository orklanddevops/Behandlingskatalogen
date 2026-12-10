package no.nav.data.polly.term.importer;

import no.nav.data.common.utils.JsonUtils;
import no.nav.data.polly.term.local.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;
import java.util.Optional;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ConceptImportServiceTest {
    private final FdkConceptClient client = mock(FdkConceptClient.class);
    private final ConceptRepository repository = mock(ConceptRepository.class);
    private final ConceptService concepts = mock(ConceptService.class);
    private final ConceptImportService service = new ConceptImportService(client, repository, concepts);
    private final RemoteConcept remote = FdkConceptClient.map(JsonUtils.toJsonNode(FdkConceptClientTest.fixture()), FdkConceptClientTest.ID);

    @Test void importsAsDraftWithSeparateProvenanceAndNoLocalApprovalOrReviewDate() {
        when(client.get(FdkConceptClientTest.ID)).thenReturn(remote);
        when(repository.findImported(remote.uri(), remote.id())).thenReturn(Optional.empty());
        service.importDraft(FdkConceptClientTest.ID);
        var data = ArgumentCaptor.forClass(ConceptData.class);
        var origin = ArgumentCaptor.forClass(ConceptOrigin.class);
        verify(concepts).createImported(data.capture(), origin.capture());
        assertThat(data.getValue().status()).isEqualTo(ConceptData.Status.DRAFT);
        assertThat(data.getValue().owner()).isEmpty();
        assertThat(data.getValue().lastRevised()).isNull();
        assertThat(data.getValue().relations()).isEmpty();
        assertThat(origin.getValue().sourceUri()).isEqualTo(remote.uri());
        assertThat(origin.getValue().sourceId()).isEqualTo(remote.id());
        assertThat(origin.getValue().publisher()).isEqualTo(remote.publisher());
        assertThat(origin.getValue().importedAt()).isNotNull();
        assertThat(origin.getValue().relations()).isEqualTo(remote.relations());
    }
    @Test void previewFindsAnExistingImportAndImportNeverOverwritesIt() {
        var existing = new Concept();
        existing.setId(UUID.randomUUID());
        when(client.get(FdkConceptClientTest.ID)).thenReturn(remote);
        when(repository.findImported(remote.uri(), remote.id())).thenReturn(Optional.of(existing));
        assertThat(service.preview(FdkConceptClientTest.ID).existingConceptId()).isEqualTo(existing.getId());
        assertThatThrownBy(() -> service.importDraft(FdkConceptClientTest.ID)).isInstanceOfSatisfying(
                ResponseStatusException.class, error -> assertThat(error.getStatusCode().value()).isEqualTo(409));
        verifyNoInteractions(concepts);
    }
}
