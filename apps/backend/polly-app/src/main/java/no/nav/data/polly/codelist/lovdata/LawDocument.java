package no.nav.data.polly.codelist.lovdata;

public record LawDocument(String id, String kind, String title, String shortTitle, String url,
                          String ministry, String legalArea, String dateInForce,
                          String lastChanged, String lastCorrected, boolean available) {
    public String code() { return id.replace("FOR-", "FORSKRIFT-").replace('-', '_'); }
}
