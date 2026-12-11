package no.nav.data.polly.codelist;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import no.nav.data.common.exceptions.ValidationException;
import no.nav.data.common.utils.JsonUtils;
import no.nav.data.integration.eadm.OrganisationChartStore;
import no.nav.data.polly.codelist.domain.Codelist;
import no.nav.data.polly.codelist.domain.ListName;
import no.nav.data.polly.codelist.dto.CodelistRequest;
import no.nav.data.polly.codelist.dto.CodelistRequestValidator;
import no.nav.data.polly.codelist.dto.CodelistResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

class AutomaticCodelistCodeTest {
    private final CodelistRepository repository = mock(CodelistRepository.class);
    private final EntityManager entityManager = mock(EntityManager.class);
    private final CodelistRequestValidator validator = new CodelistRequestValidator(null, repository);
    private final CodelistService service = new CodelistService(repository, mock(OrganisationChartStore.class), validator);

    @ParameterizedTest
    @EnumSource(value = ListName.class, names = {"PURPOSE", "INFORMASJONSIKKERHET_CATEGORY", "CATEGORY",
            "THIRD_PARTY", "SUBJECT_CATEGORY", "TEAM", "SYSTEM", "TRANSFER_GROUNDS_OUTSIDE_EU", "DATA_ACCESS_CLASS"})
    void generatesOwnPrefixAndSkipsExistingWithoutOverwriting(ListName list) {
        Query query = mock(Query.class);
        ReflectionTestUtils.setField(service, "entityManager", entityManager);
        String sql = "select nextval('" + list.getAutomaticCodeSequence() + "')";
        when(entityManager.createNativeQuery(sql)).thenReturn(query);
        when(query.getSingleResult()).thenReturn(41L, 42L);
        String prefix = list.getAutomaticCodePrefix();
        var existing = Codelist.builder().list(list).code(prefix + "-41").shortName("Keep me").build();
        when(repository.findByListAndCode(list, prefix + "-41")).thenReturn(Optional.of(existing));
        var request = CodelistRequest.builder().list("NATIONAL_LAW").code("CLIENT_CODE")
                .shortName(" Name ").description(" Description ").build();
        TransactionSynchronizationManager.initSynchronization();
        try {
            var result = service.createAutomatic(list, request);
            assertThat(result.getList()).isEqualTo(list);
            assertThat(result.getCode()).isEqualTo(prefix + "-42");
            assertThat(result.getShortName()).isEqualTo("Name");
            assertThat(existing.getShortName()).isEqualTo("Keep me");
            verify(entityManager).persist(result);
            verify(repository, never()).saveAll(anyList());
            assertThat(CodelistCache.getCodelist(list, result.getCode())).isNull();
            TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
            assertThat(CodelistCache.getCodelist(list, result.getCode())).isEqualTo(result);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
            CodelistCache.remove(list, prefix + "-42");
        }
    }

    @ParameterizedTest
    @EnumSource(value = ListName.class, names = {"NATIONAL_LAW", "SENSITIVITY", "GDPR_ARTICLE",
            "DEPARTMENT", "SEKSJON", "SUB_DEPARTMENT"})
    void doesNotGenerateFixedOrExternalCodes(ListName list) {
        ReflectionTestUtils.setField(service, "entityManager", entityManager);
        assertThrows(ResponseStatusException.class, () -> service.createAutomatic(list, new CodelistRequest()));
        verifyNoInteractions(entityManager);
    }

    @Test
    void organizationNumberRoundTripsAndCanBeClearedWithoutChangingCode() {
        var existing = Codelist.builder().list(ListName.THIRD_PARTY).code("LEGACY_PARTY")
                .shortName("Name").description("Description").organizationNumber("921233418").build();
        when(repository.findByListAndCode(ListName.THIRD_PARTY, "LEGACY_PARTY")).thenReturn(Optional.of(existing));
        when(repository.saveAll(anyList())).thenAnswer(call -> call.getArgument(0));
        String base = "{\"list\":\"THIRD_PARTY\",\"code\":\"LEGACY_PARTY\",\"shortName\":\"New name\",\"description\":\"Description\"";
        try {
            var oldClient = JsonUtils.toObject(base + "}", CodelistRequest.class);
            validator.validateRequest(List.of(oldClient), true);
            service.update(List.of(oldClient));
            assertThat(existing.getOrganizationNumber()).isEqualTo("921233418");

            var edit = JsonUtils.toObject(base + ",\"organizationNumber\":\" 921 233 418 \"}", CodelistRequest.class);
            validator.validateRequest(List.of(edit), true);
            service.update(List.of(edit));
            assertThat(CodelistResponse.buildFrom(existing).getOrganizationNumber()).isEqualTo("921233418");

            for (String empty : List.of("\"\"", "null")) {
                existing.setOrganizationNumber("921233418");
                var clear = JsonUtils.toObject(base + ",\"organizationNumber\":" + empty + "}", CodelistRequest.class);
                validator.validateRequest(List.of(clear), true);
                service.update(List.of(clear));
                assertThat(existing.getOrganizationNumber()).isNull();
            }
            assertThat(existing.getCode()).isEqualTo("LEGACY_PARTY");
        } finally {
            CodelistCache.remove(ListName.THIRD_PARTY, "LEGACY_PARTY");
        }
    }

    @Test
    void validatesOrganizationNumberAndKeepsFixedCodes() {
        for (String number : List.of("123", "92123341A", "1234567890")) {
            var request = CodelistRequest.builder().list("THIRD_PARTY").code("EP-1")
                    .shortName("Name").description("Description").organizationNumber(number).build();
            assertThrows(ValidationException.class, () -> validator.validateRequest(List.of(request), false));
        }
        var wrongList = CodelistRequest.builder().list("TEAM").code("TEAM-1")
                .shortName("Name").description("Description").organizationNumber("921233418").build();
        assertThrows(ValidationException.class, () -> validator.validateRequest(List.of(wrongList), false));
        for (var value : List.of(
                CodelistRequest.builder().list("SENSITIVITY").code("SAERLIGE").shortName("Name").description("Description").build(),
                CodelistRequest.builder().list("NATIONAL_LAW").code("LOV_2018_06_22_83").shortName("Name").description("Description").build(),
                CodelistRequest.builder().list("TRANSFER_GROUNDS_OUTSIDE_EU").code("OTHER").shortName("Name").description("Description").build(),
                CodelistRequest.builder().list("PURPOSE").code("OBA-034").shortName("Name").description("Description").build())) {
            validator.validateRequest(List.of(value), false);
            assertThat(value.convertToCodelist().getCode()).isEqualTo(value.getCode());
        }
    }
}
