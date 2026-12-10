package no.nav.data.polly.term.importer;

import java.util.List;
public record RemoteConceptSearch(List<Hit> hits, int page, int pages, long total) {
    public record Hit(String id, String name, String definition, String publisher, String url) {}
}
