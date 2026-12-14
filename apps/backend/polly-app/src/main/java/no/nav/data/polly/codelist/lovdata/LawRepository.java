package no.nav.data.polly.codelist.lovdata;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.sql.*;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.*;

@Repository
@RequiredArgsConstructor
public class LawRepository {
    private final JdbcTemplate jdbc;
    public record Status(Instant startedAt, Instant lastSuccess, boolean running, String lastError, int laws, int regulations, int missing) {}
    public record Search(List<LawDocument> hits, long total) {}

    public Status status() {
        var counts = jdbc.queryForMap("select count(*) filter(where available and kind='LAW') laws, count(*) filter(where available and kind='REGULATION') regulations, count(*) filter(where not available) missing from lovdata_document");
        return jdbc.queryForObject("select * from lovdata_sync where id=1", (rs, row) -> {
            Instant started = instant(rs, "started_at");
            boolean stale = rs.getBoolean("running") && started != null && started.isBefore(Instant.now().minusSeconds(900));
            return new Status(started, instant(rs,"last_success"), rs.getBoolean("running") && !stale,
                    stale ? "Forrige oppdatering ble avbrutt. Prøv igjen." : rs.getString("last_error"),
                    ((Number)counts.get("laws")).intValue(), ((Number)counts.get("regulations")).intValue(), ((Number)counts.get("missing")).intValue());
        });
    }

    public Search search(String query, String kind, int page) {
        StringBuilder where = new StringBuilder(" where available");
        List<Object> arguments = new ArrayList<>();
        if (!kind.equals("ALL")) { where.append(" and kind=?"); arguments.add(kind); }
        for (String term : query.toLowerCase(Locale.ROOT).split("\\s+")) {
            where.append(" and position(? in lower(concat_ws(' ', title,short_title,document_id,replace(document_id,'-','_'),ministry,legal_area))) > 0");
            arguments.add(term);
        }
        long total = Objects.requireNonNull(jdbc.queryForObject("select count(*) from lovdata_document" + where, Long.class, arguments.toArray()));
        arguments.add(20); arguments.add(page * 20);
        var hits = jdbc.query("select * from lovdata_document" + where + " order by lower(title),document_id limit ? offset ?", LawRepository::map, arguments.toArray());
        return new Search(hits, total);
    }

    public Optional<LawDocument> find(String id) {
        return jdbc.query("select * from lovdata_document where document_id=?", LawRepository::map, id).stream().findFirst();
    }
    public Map<String,String> bindings() {
        Map<String,String> result = new HashMap<>();
        jdbc.query("select document_id,code from lovdata_import", rs -> { result.put(rs.getString(1),rs.getString(2)); });
        return result;
    }
    public void bind(String id, String code) {
        jdbc.update("insert into lovdata_import(document_id,code) values (?,?) on conflict(document_id) do nothing",id,code);
    }
    public void lockImports() {
        // Also serializes with manual code-list writes. Import never updates existing code-list rows.
        jdbc.execute("set local lock_timeout='10s'");
        jdbc.execute("lock table codelist in share row exclusive mode");
    }
    @Transactional
    public void started() { jdbc.update("update lovdata_sync set running=true,started_at=now(),last_error=null where id=1"); }
    @Transactional
    public void failed() { jdbc.update("update lovdata_sync set running=false,last_error=? where id=1",
            "Oppdateringen fra Lovdata feilet. Siste fungerende søkegrunnlag er beholdt. Prøv igjen eller kontakt systemansvarlig."); }

    @Transactional
    public void publish(List<LawDocument> documents, int minimumLaws, int minimumRegulations) {
        long laws = documents.stream().filter(doc -> doc.kind().equals("LAW")).count();
        long regulations = documents.stream().filter(doc -> doc.kind().equals("REGULATION")).count();
        var previous = status();
        if (laws < minimumLaws || regulations < minimumRegulations
                || laws < previous.laws() * 0.7 || regulations < previous.regulations() * 0.7
                || documents.stream().map(LawDocument::id).distinct().count() != documents.size())
            throw new IllegalArgumentException("Incomplete Lovdata snapshot");
        jdbc.execute("set local statement_timeout='120s'");
        jdbc.update("update lovdata_document set available=false where available");
        jdbc.batchUpdate("""
            insert into lovdata_document(document_id,kind,title,short_title,url,ministry,legal_area,date_in_force,last_changed,last_corrected,available,synchronized_at)
            values (?,?,?,?,?,?,?,?,?,?,true,now()) on conflict(document_id) do update set
            kind=excluded.kind,title=excluded.title,short_title=excluded.short_title,url=excluded.url,ministry=excluded.ministry,
            legal_area=excluded.legal_area,date_in_force=excluded.date_in_force,last_changed=excluded.last_changed,
            last_corrected=excluded.last_corrected,available=true,synchronized_at=excluded.synchronized_at
            """, documents, 250, (ps, doc) -> {
            String[] fields = {doc.id(),doc.kind(),doc.title(),doc.shortTitle(),doc.url(),doc.ministry(),doc.legalArea(),doc.dateInForce(),doc.lastChanged(),doc.lastCorrected()};
            for (int i=0;i<fields.length;i++) ps.setString(i+1,fields[i]);
        });
        jdbc.update("update lovdata_sync set running=false,last_success=now(),last_error=null where id=1");
    }

    private static Instant instant(ResultSet rs,String field) throws SQLException {
        OffsetDateTime value=rs.getObject(field,OffsetDateTime.class); return value==null ? null : value.toInstant();
    }
    private static LawDocument map(ResultSet rs,int row) throws SQLException {
        return new LawDocument(rs.getString("document_id"),rs.getString("kind"),rs.getString("title"),rs.getString("short_title"),
                rs.getString("url"),rs.getString("ministry"),rs.getString("legal_area"),rs.getString("date_in_force"),
                rs.getString("last_changed"),rs.getString("last_corrected"),rs.getBoolean("available"));
    }
}
