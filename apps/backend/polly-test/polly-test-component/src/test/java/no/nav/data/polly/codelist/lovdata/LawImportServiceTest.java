package no.nav.data.polly.codelist.lovdata;

import no.nav.data.polly.codelist.*;
import no.nav.data.polly.codelist.domain.*;
import no.nav.data.polly.codelist.dto.CodelistRequest;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class LawImportServiceTest {
    static final LawDocument LAW=new LawDocument("LOV-2018-06-22-83","LAW","Lov om kommuner og fylkeskommuner","Kommuneloven","https://lovdata.no/lov/2018-06-22-83","Departement","Forvaltningsrett","","","",true);
    @Test void detectsCodeUrlDescriptionAndNameAliasesWithoutUpdatingAnything() {
        var candidates=List.of(
            Codelist.builder().list(ListName.NATIONAL_LAW).code("LOV_2018_06_22_83").shortName("Local title").description("Keep").build(),
            Codelist.builder().list(ListName.NATIONAL_LAW).code("KOMMUNE").description("https://lovdata.no/lov/2018-06-22-83").build(),
            Codelist.builder().list(ListName.NATIONAL_LAW).code("LEGACY").shortName("Kommuneloven").description("Keep").build());
        assertThat(LawImportService.matches(LAW,candidates,Map.of())).hasSize(3);
        assertThat(LawImportService.matches(LAW,candidates,Map.of(LAW.id(),"LEGACY"))).containsExactly(candidates.get(2));
        assertThat(candidates.get(2).getDescription()).isEqualTo("Keep");
        var different=Codelist.builder().list(ListName.NATIONAL_LAW).code("LOV_2020_01_01_1").shortName("Kommuneloven").build();
        assertThat(LawImportService.matches(LAW,List.of(different),Map.of())).isEmpty();
    }
    @Test void preservesExistingEntriesAndMakesRepeatedImportIdempotent() {
        var repository=mock(LawRepository.class);
        var codes=mock(CodelistRepository.class);
        var codelists=mock(CodelistService.class);
        var service=new LawImportService(repository,codes,codelists);
        var old=Codelist.builder().list(ListName.NATIONAL_LAW).code("LEGACY").shortName("Kommuneloven").description("Vår egen forklaring").build();
        when(repository.find(LAW.id())).thenReturn(Optional.of(LAW));
        when(repository.bindings()).thenReturn(Map.of());
        when(codes.findAll()).thenReturn(List.of(old));
        var result=service.importLaw(LAW.id());
        assertThat(result.created()).isFalse();
        assertThat(result.entry().getCode()).isEqualTo("LEGACY");
        assertThat(result.entry().getDescription()).isEqualTo("Vår egen forklaring");
        verifyNoInteractions(codelists);
        verify(repository).bind(LAW.id(),"LEGACY");
    }
    @Test void importsOnlyServerSideMetadataAndRejectsAmbiguity() {
        var repository=mock(LawRepository.class);var codes=mock(CodelistRepository.class);var codelists=mock(CodelistService.class);
        var service=new LawImportService(repository,codes,codelists);
        when(repository.find(LAW.id())).thenReturn(Optional.of(LAW));when(repository.bindings()).thenReturn(Map.of());
        when(codes.findAll()).thenReturn(List.of());
        when(codelists.createImportedLaw(any())).thenAnswer(call -> {
            CodelistRequest request=call.getArgument(0);
            assertThat(request.getCode()).isEqualTo("LOV_2018_06_22_83");
            assertThat(request.getDescription()).isEqualTo(LAW.title());
            return Codelist.builder().list(ListName.NATIONAL_LAW).code(request.getCode()).shortName(request.getShortName()).description(request.getDescription()).build();
        });
        assertThat(service.importLaw(LAW.id()).created()).isTrue();
        when(codes.findAll()).thenReturn(List.of(
                Codelist.builder().list(ListName.NATIONAL_LAW).code("A").shortName("Kommuneloven").build(),
                Codelist.builder().list(ListName.NATIONAL_LAW).code("B").shortName("Kommuneloven").build()));
        assertThatThrownBy(() -> service.importLaw(LAW.id())).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }
    @Test void validatesSearchInputsAndReportsMissingDocuments() {
        var service=new LawImportService(mock(LawRepository.class),mock(CodelistRepository.class),mock(CodelistService.class));
        for (String text:List.of("","ab","x".repeat(251))) assertThatThrownBy(() -> service.search(text,"ALL",0)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThatThrownBy(() -> service.search("kommune","UNKNOWN",0)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThatThrownBy(() -> service.search("kommune","ALL",-1)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThatThrownBy(() -> service.preview("LOV-9999-01-01-1")).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }
}
