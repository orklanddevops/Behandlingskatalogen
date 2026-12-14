package no.nav.data.polly.codelist.lovdata;

import org.apache.commons.compress.archivers.tar.*;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class LovdataArchiveParserTest {
    static String header(String id,String ref) {
        return "<!DOCTYPE html><html><head><title>Other</title></head><body><header class='documentHeader'><dl>"
            + "<dd class='legacyID'>" + id + "</dd><dd class='refid'>" + ref + "</dd>"
            + "<dd class='title'>Lov om eksempel &amp; innsyn</dd><dd class='titleShort'>Eksempelloven</dd>"
            + "<dd class='ministry'><ul><li>Departementet</li></ul></dd><dd class='lastChangedBy'>lov/2025-01-01-1</dd>"
            + "</dl></header><main><script>alert('ignored')</script>Full text is not stored</main></body></html>";
    }
    static byte[] archive(String... entries) throws IOException {
        var bytes=new ByteArrayOutputStream();
        try (var tar=new TarArchiveOutputStream(new BZip2CompressorOutputStream(bytes))) {
            int i=0;
            for (String content:entries) {
                byte[] data=content.getBytes(StandardCharsets.UTF_8);
                var entry=new TarArchiveEntry("nl/test" + i++ + ".xml");
                entry.setSize(data.length); tar.putArchiveEntry(entry); tar.write(data); tar.closeArchiveEntry();
            }
        }
        return bytes.toByteArray();
    }

    @Test void parsesActualHtmlMetadataWithoutRenderingRemoteMarkup() throws Exception {
        var found=new LovdataArchiveParser().parse(archive(header("LOV-2018-06-22-83","lov/2018-06-22-83")),"LAW");
        assertThat(found).hasSize(1);
        assertThat(found.getFirst().id()).isEqualTo("LOV-2018-06-22-83");
        assertThat(found.getFirst().title()).isEqualTo("Lov om eksempel & innsyn");
        assertThat(found.getFirst().ministry()).isEqualTo("Departementet");
        assertThat(found.getFirst().url()).isEqualTo("https://lovdata.no/lov/2018-06-22-83");
        assertThat(found.getFirst().code()).isEqualTo("LOV_2018_06_22_83");
        var regulation=new LovdataArchiveParser().parse(archive(header("FOR-2020-01-01-0001","forskrift/2020-01-01-1")),"REGULATION").getFirst();
        assertThat(regulation.code()).isEqualTo("FORSKRIFT_2020_01_01_1");
        assertThat(regulation.url()).isEqualTo("https://lovdata.no/forskrift/2020-01-01-1");
    }
    @Test void rejectsPartialMalformedDuplicateAndWrongTypeSnapshots() throws Exception {
        var parser=new LovdataArchiveParser();
        String valid=header("LOV-2018-06-22-83","lov/2018-06-22-83");
        assertThatThrownBy(() -> parser.parse(archive(valid,valid),"LAW")).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> parser.parse(archive(valid,"<html>broken</html>"),"LAW")).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> parser.parse(archive(valid),"REGULATION")).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> parser.parse(archive(),"LAW")).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> parser.parse(archive(header("LOV-2018-06-22-83","lov/2018-06-22-84")),"LAW")).isInstanceOf(IOException.class);
    }
    @Test void mergesLanguageVariantsByIdentityAndPrefersBokmaal() throws Exception {
        String original=header("LOV-1814-05-17","lov/1814-05-17");
        String nynorsk=original.replace("<html>","<html lang='nn'>").replace("Lov om eksempel &amp; innsyn","Nynorsk tittel");
        String bokmaal=original.replace("<html>","<html lang='nb'>").replace("Lov om eksempel &amp; innsyn","Bokmålstittel");
        var parser=new LovdataArchiveParser();
        assertThat(parser.parse(archive(nynorsk,bokmaal),"LAW")).singleElement().satisfies(doc -> assertThat(doc.title()).isEqualTo("Bokmålstittel"));
        assertThat(parser.parse(archive(bokmaal,nynorsk),"LAW")).singleElement().satisfies(doc -> assertThat(doc.title()).isEqualTo("Bokmålstittel"));
    }

    @Test void recognizesLegacyAliasesAndDoesNotTreatUntrustedUrlsAsLovdata() {
        assertThat(LawIdentity.normalize("LOV_2018_06_22_83",false)).isEqualTo("LOV-2018-06-22-83");
        assertThat(LawIdentity.normalize("https://lovdata.no/dokument/SF/forskrift/2020-01-01-01#x",false)).isEqualTo("FOR-2020-01-01-1");
        assertThat(LawIdentity.normalize("2020-01-01-1",true)).isEqualTo("FOR-2020-01-01-1");
        assertThat(LawIdentity.normalize("https://example.org/lov/2018-06-22-83",false)).isNull();
        assertThat(LawIdentity.normalize("LOV_1814_05_17_000",false)).isEqualTo("LOV-1814-05-17");
        assertThat(LawIdentity.normalize("2020-02-31-1",false)).isNull();
        assertThat(LawIdentity.normalize("Redaksjonell forklaring 2020-01-01",false)).isNull();
    }

    @Test
    @EnabledIfEnvironmentVariable(named="LOVDATA_LIVE_ARCHIVE_DIR",matches=".+")
    void parsesCompleteDownloadedPublicDatasets() throws Exception {
        var root=Path.of(System.getenv("LOVDATA_LIVE_ARCHIVE_DIR"));
        var parser=new LovdataArchiveParser();
        assertThat(parser.parse(Files.readAllBytes(root.resolve("gjeldende-lover.tar.bz2")),"LAW")).hasSizeGreaterThan(100);
        assertThat(parser.parse(Files.readAllBytes(root.resolve("gjeldende-sentrale-forskrifter.tar.bz2")),"REGULATION")).hasSizeGreaterThan(1000);
    }
}
