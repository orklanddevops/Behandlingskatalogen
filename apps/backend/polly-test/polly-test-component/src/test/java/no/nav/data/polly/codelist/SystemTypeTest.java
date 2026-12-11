package no.nav.data.polly.codelist;

import no.nav.data.common.exceptions.ValidationException;
import no.nav.data.integration.eadm.OrganisationChartStore;
import no.nav.data.polly.codelist.domain.Codelist;
import no.nav.data.polly.codelist.domain.ListName;
import no.nav.data.polly.codelist.domain.SystemType;
import no.nav.data.polly.codelist.dto.CodelistRequest;
import no.nav.data.polly.codelist.dto.CodelistRequestValidator;
import no.nav.data.polly.codelist.dto.CodelistResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

class SystemTypeTest {
    private final CodelistRepository repository = mock(CodelistRepository.class);
    private final CodelistRequestValidator validator = new CodelistRequestValidator(null, repository);
    private final CodelistService service = new CodelistService(repository, mock(OrganisationChartStore.class), validator);

    @AfterEach
    void cleanup() {
        CodelistCache.remove(ListName.SYSTEM, "SYSTEM-1");
    }

    private CodelistRequest request(String list, String type) {
        return CodelistRequest.builder().list(list).code("EXAMPLE").systemType(type)
                .shortName("Name").description("Description").build();
    }

    @ParameterizedTest
    @EnumSource(SystemType.class)
    void createsAndReturnsEachType(SystemType type) {
        var request = request("SYSTEM", " " + type.name().toLowerCase() + " ");
        validator.validateRequest(List.of(request), false);
        Codelist entity = request.convertToCodelist();
        assertThat(entity.getSystemType()).isEqualTo(type);
        assertThat(CodelistResponse.buildFrom(entity).getSystemType()).isEqualTo(type);
    }

    @Test
    void rejectsInvalidTypesAndTypesOnOtherLists() {
        assertThrows(ValidationException.class, () ->
                validator.validateRequest(List.of(request("SYSTEM", "UNKNOWN")), false));
        assertThrows(ValidationException.class, () ->
                validator.validateRequest(List.of(request("TEAM", "SERVICE")), false));
    }

    @Test
    void existingUnclassifiedRecordsRemainUnclassified() {
        var request = request("SYSTEM", null);
        validator.validateRequest(List.of(request), false);
        assertThat(request.convertToCodelist().getSystemType()).isNull();
    }

    @Test
    void changesTypeWithoutChangingCodeAndOlderClientsPreserveIt() {
        var existing = Codelist.builder().list(ListName.SYSTEM).code("SYSTEM-1")
                .shortName("Name").description("Description").systemType(SystemType.SYSTEM).build();
        when(repository.findByListAndCode(ListName.SYSTEM, "SYSTEM-1")).thenReturn(Optional.of(existing));
        when(repository.saveAll(anyList())).thenAnswer(call -> call.getArgument(0));

        var request = request("SYSTEM", "SERVICE");
        request.setCode("SYSTEM-1");
        validator.validateRequest(List.of(request), true);
        var result = service.update(List.of(request)).getFirst();
        assertThat(result.getCode()).isEqualTo("SYSTEM-1");
        assertThat(result.getSystemType()).isEqualTo(SystemType.SERVICE);

        request.setSystemType(null);
        request.setShortName("New name");
        validator.validateRequest(List.of(request), true);
        var legacyUpdate = service.update(List.of(request)).getFirst();
        assertThat(legacyUpdate.getShortName()).isEqualTo("New name");
        assertThat(legacyUpdate.getSystemType()).isEqualTo(SystemType.SERVICE);
        assertThat(CodelistCache.getCodelist(ListName.SYSTEM, "SYSTEM-1").getSystemType())
                .isEqualTo(SystemType.SERVICE);
    }
}
