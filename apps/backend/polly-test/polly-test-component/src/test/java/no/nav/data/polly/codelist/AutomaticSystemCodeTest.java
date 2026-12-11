package no.nav.data.polly.codelist;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import no.nav.data.common.exceptions.ValidationException;
import no.nav.data.integration.eadm.OrganisationChartStore;
import no.nav.data.polly.codelist.domain.Codelist;
import no.nav.data.polly.codelist.domain.ListName;
import no.nav.data.polly.codelist.domain.SystemType;
import no.nav.data.polly.codelist.dto.CodelistRequest;
import no.nav.data.polly.codelist.dto.CodelistRequestValidator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

class AutomaticSystemCodeTest {
    private final CodelistRepository repository = mock(CodelistRepository.class);
    private final EntityManager entityManager = mock(EntityManager.class);
    private final CodelistRequestValidator validator = new CodelistRequestValidator(null, repository);
    private final CodelistService service = new CodelistService(repository, mock(OrganisationChartStore.class), validator);
    private final Query query = mock(Query.class);

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(service, "entityManager", entityManager);
        when(entityManager.createNativeQuery("select nextval('system_code_sequence')")).thenReturn(query);
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void cleanup() {
        TransactionSynchronizationManager.clearSynchronization();
        CodelistCache.remove(ListName.SYSTEM, "SYSTEM-42");
    }

    @Test
    void skipsExistingCodesAndPublishesOnlyAfterCommit() {
        var existing = Codelist.builder().list(ListName.SYSTEM).code("SYSTEM-41")
                .shortName("Existing").description("Keep me").build();
        when(query.getSingleResult()).thenReturn(41L, 42L);
        when(repository.findByListAndCode(ListName.SYSTEM, "SYSTEM-41")).thenReturn(Optional.of(existing));
        var request = CodelistRequest.builder().list("TEAM").code("USER_INPUT")
                .shortName("  New system  ").description(" Description ").systemType("SERVICE").build();

        Codelist result = service.createSystem(request);

        assertThat(result.getCode()).isEqualTo("SYSTEM-42");
        assertThat(result.getSystemType()).isEqualTo(SystemType.SERVICE);
        assertThat(result.getList()).isEqualTo(ListName.SYSTEM);
        assertThat(result.getShortName()).isEqualTo("New system");
        assertThat(existing.getShortName()).isEqualTo("Existing");
        verify(entityManager).persist(result);
        verify(entityManager).flush();
        verify(repository, never()).saveAll(anyList());
        assertThat(CodelistCache.getCodelist(ListName.SYSTEM, "SYSTEM-42")).isNull();
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        assertThat(CodelistCache.getCodelist(ListName.SYSTEM, "SYSTEM-42")).isEqualTo(result);
    }

    @Test
    void invalidInputIsNotPersistedOrCached() {
        when(query.getSingleResult()).thenReturn(42L);
        assertThrows(ValidationException.class, () -> service.createSystem(
                CodelistRequest.builder().shortName(" ").description("Description").build()));
        verify(entityManager, never()).persist(any());
        assertThat(TransactionSynchronizationManager.getSynchronizations()).isEmpty();
    }

    @Test
    void failedInsertNeverPublishesToCache() {
        when(query.getSingleResult()).thenReturn(42L);
        doThrow(new jakarta.persistence.EntityExistsException()).when(entityManager).flush();
        assertThrows(jakarta.persistence.EntityExistsException.class, () -> service.createSystem(
                CodelistRequest.builder().shortName("Name").description("Description").build()));
        assertThat(TransactionSynchronizationManager.getSynchronizations()).isEmpty();
    }

    @Test
    void generatedIdsCanBeUpdatedButHyphensAreNotAllowedForOtherLists() {
        var request = CodelistRequest.builder().list("SYSTEM").code("SYSTEM-42")
                .shortName("Name").description("Description").build();
        when(repository.findByListAndCode(ListName.SYSTEM, "SYSTEM-42"))
                .thenReturn(Optional.of(request.convertToCodelist()));
        validator.validateRequest(List.of(request), true);
        request.setList("TEAM");
        assertThrows(ValidationException.class, () -> validator.validateRequest(List.of(request), false));
    }
}
