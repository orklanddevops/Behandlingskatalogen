package no.nav.data.polly.codelist.lovdata;

import lombok.RequiredArgsConstructor;
import no.nav.data.polly.codelist.*;
import no.nav.data.polly.codelist.domain.*;
import no.nav.data.polly.codelist.dto.CodelistResponse;
import no.nav.data.polly.codelist.dto.CodelistRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;

@Service
@RequiredArgsConstructor
public class LawImportService {
    private final LawRepository repository;
    private final CodelistRepository codes;
    private final CodelistService codelists;

    public record Preview(LawDocument document,List<CodelistResponse> existing) {}
    public record Search(List<Preview> hits,long total,int page,int pages) {}
    public record Imported(boolean created,CodelistResponse entry) {}

    @Transactional(readOnly=true)
    public Search search(String query,String kind,int page) {
        String text=query==null ? "" : query.trim();
        if (text.length()<3 || text.length()>250 || page<0 || page>10000 || !List.of("ALL","LAW","REGULATION").contains(kind))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Skriv mellom 3 og 250 tegn og velg gyldig dokumenttype.");
        var found=repository.search(text,kind,page);
        var existing=localCodes();
        var bindings=repository.bindings();
        return new Search(found.hits().stream().map(doc -> preview(doc,existing,bindings)).toList(),
                found.total(),page,(int)Math.ceil(found.total()/20.0));
    }

    @Transactional(readOnly=true)
    public Preview preview(String id) { return preview(document(id),localCodes(),repository.bindings()); }

    @Transactional
    public Imported importLaw(String id) {
        repository.lockImports();
        var doc=document(id);
        if (!doc.available()) throw new ResponseStatusException(HttpStatus.CONFLICT,"Oppføringen finnes ikke i siste datasett. Kontroller kilden hos Lovdata.");
        var matches=matches(doc,localCodes(),repository.bindings());
        if (matches.size()>1) throw new ResponseStatusException(HttpStatus.CONFLICT,"Flere eksisterende oppføringer samsvarer. Ingen oppføringer er endret.");
        if (matches.size()==1) {
            var existing=matches.getFirst();
            repository.bind(doc.id(),existing.getCode());
            return new Imported(false,CodelistResponse.buildFrom(existing));
        }
        // Source metadata is read from the trusted server-side snapshot, never the browser.
        var entry=codelists.createImportedLaw(CodelistRequest.builder().code(doc.code())
                .shortName(doc.shortTitle().isBlank() ? doc.title() : doc.shortTitle()).description(doc.title()).build());
        repository.bind(doc.id(),entry.getCode());
        return new Imported(true,CodelistResponse.buildFrom(entry));
    }

    private LawDocument document(String id) {
        return repository.find(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Oppføringen finnes ikke i søkegrunnlaget."));
    }
    private List<Codelist> localCodes() { return codes.findAll().stream().filter(code -> code.getList()==ListName.NATIONAL_LAW).toList(); }
    private Preview preview(LawDocument doc,List<Codelist> local,Map<String,String> bindings) {
        return new Preview(doc,matches(doc,local,bindings).stream().map(CodelistResponse::buildFrom).toList());
    }

    static List<Codelist> matches(LawDocument doc,List<Codelist> local,Map<String,String> bindings) {
        String bound=bindings.get(doc.id());
        if (bound!=null) return local.stream().filter(code -> code.getCode().equals(bound)).toList();
        return local.stream().filter(code -> {
            boolean regulation=code.getCode().toUpperCase(Locale.ROOT).matches("^(FOR[_-]|FORSKRIFT).*");
            String id=LawIdentity.normalize(code.getCode(),regulation);
            if (id==null) id=LawIdentity.normalize(code.getDescription(),regulation);
            if (id!=null) return id.equals(doc.id());
            String name=LawIdentity.nameKey(code.getShortName());
            return !name.isBlank() && (name.equals(LawIdentity.nameKey(doc.title())) || name.equals(LawIdentity.nameKey(doc.shortTitle())));
        }).toList();
    }
}
