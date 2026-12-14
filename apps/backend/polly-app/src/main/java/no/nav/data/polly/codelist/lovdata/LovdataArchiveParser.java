package no.nav.data.polly.codelist.lovdata;

import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Component
public class LovdataArchiveParser {
    private record Parsed(LawDocument document,String language) {}

    public List<LawDocument> parse(byte[] archive, String expectedKind) throws IOException {
        var result = new LinkedHashMap<String, Parsed>();
        long expanded = 0;
        int entries = 0;
        try (var tar = new TarArchiveInputStream(new BZip2CompressorInputStream(new ByteArrayInputStream(archive)))) {
            org.apache.commons.compress.archivers.tar.TarArchiveEntry entry;
            while ((entry = tar.getNextEntry()) != null) {
                if (++entries > 20000) throw new IOException("Too many archive entries");
                expanded = Math.addExact(expanded, entry.getSize());
                if (entry.getSize() < 0 || entry.getSize() > 64_000_000 || expanded > 1_000_000_000L)
                    throw new IOException("Archive exceeds limits");
                if (entry.isDirectory()) continue;
                if (!entry.isFile() || entry.getName().startsWith("/") || Arrays.asList(entry.getName().split("[/\\\\]")).contains(".."))
                    throw new IOException("Unsupported archive entry");
                if (!entry.getName().endsWith(".xml") && !entry.getName().endsWith(".html")) throw new IOException("Unexpected archive file");
                if (entry.getSize() < 1 || result.size() >= 15000)
                    throw new IOException("Archive exceeds limits");
                // Metadata precedes the document body. Never retain or render remote HTML/full text.
                byte[] header = tar.readNBytes((int) Math.min(entry.getSize(), 512_000));
                Parsed parsed = parseHeader(new String(header, StandardCharsets.UTF_8), expectedKind);
                Parsed previous = result.get(parsed.document().id());
                if (previous != null && (previous.language().isBlank() || previous.language().equals(parsed.language())))
                    throw new IOException("Duplicate document identity");
                // The Constitution is published in both Bokmaal and Nynorsk under the same legal ID.
                if (previous == null || languageRank(parsed.language()) < languageRank(previous.language()))
                    result.put(parsed.document().id(), parsed);
            }
        } catch (IllegalArgumentException | ArithmeticException error) { throw new IOException("Invalid Lovdata archive", error); }
        if (result.isEmpty()) throw new IOException("Empty archive");
        return result.values().stream().map(Parsed::document).toList();
    }

    private Parsed parseHeader(String html, String kind) throws IOException {
        var page = Jsoup.parse(html);
        Element header = page.selectFirst("header.documentHeader");
        if (header == null) throw new IOException("Missing document header");
        String id = LawIdentity.normalize(field(header, "legacyID"), kind.equals("REGULATION"));
        String ref = LawIdentity.normalize(field(header, "refid"), kind.equals("REGULATION"));
        String title = field(header, "title");
        if (id == null || !id.equals(ref) || title.isBlank() || title.length() > 2000
                || !(kind.equals("LAW") ? id.startsWith("LOV-") : id.startsWith("FOR-")))
            throw new IOException("Missing or inconsistent metadata");
        String url = "https://lovdata.no/" + (kind.equals("LAW") ? "lov/" : "forskrift/") + id.substring(4);
        return new Parsed(new LawDocument(id, kind, title, field(header, "titleShort"), url, field(header, "ministry"),
                field(header, "legalArea"), field(header, "dateInForce"), field(header, "lastChangedBy"),
                field(header, "lastupdated"), true), page.selectFirst("html").attr("lang").toLowerCase(Locale.ROOT));
    }

    private static int languageRank(String language) {
        return switch(language) { case "nb" -> 0; case "no" -> 1; case "nn" -> 2; case "en" -> 3; default -> 4; };
    }

    private static String field(Element header, String cssClass) throws IOException {
        var element = header.selectFirst("dd." + cssClass);
        String value = element == null ? "" : element.text().trim();
        if (value.length() > 10000) throw new IOException("Metadata exceeds limits");
        return value;
    }
}
