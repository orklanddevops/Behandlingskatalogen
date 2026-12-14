package no.nav.data.polly.codelist;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import no.nav.data.polly.codelist.domain.Codelist;
import no.nav.data.polly.codelist.domain.ListName;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

@Service
@RequiredArgsConstructor
public class NationalLawCleanupService {
    private final CodelistService codelistService;

    @PersistenceContext
    private EntityManager entityManager;

    public record Entry(String code, String shortName) {}
    public record Preview(long total, List<Entry> candidates, String token) {}
    public record Deleted(int deleted) {}

    // All persisted references count, including ended/archived records.
    private static final String UNUSED = """
            WITH used AS (
                SELECT national_law_codes(data) AS code FROM process
                UNION SELECT national_law_codes(data) FROM policy
                UNION SELECT national_law_codes(data) FROM disclosure
            )
            SELECT c.* FROM codelist c
            WHERE c.list_name = 'NATIONAL_LAW'
              AND NOT EXISTS (SELECT 1 FROM used u WHERE u.code = c.code)
            ORDER BY c.code
            """;

    @Transactional(readOnly = true)
    public Preview preview() {
        return describe(candidates());
    }

    @Transactional(timeout = 60)
    public Deleted delete(String token) {
        if (token == null || !token.matches("[0-9a-f]{64}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Forhåndsvis lovene før sletting.");
        }
        // Lock writers before examining references. The reference triggers also reject
        // stale writers that were validated from an application cache before this commit.
        entityManager.createNativeQuery("SET LOCAL lock_timeout = '5s'").executeUpdate();
        entityManager.createNativeQuery("LOCK TABLE process, policy, disclosure, codelist IN SHARE ROW EXCLUSIVE MODE").executeUpdate();
        List<Codelist> entries = candidates();
        if (!describe(entries).token().equals(token)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Lovene eller bruken er endret. Hent en ny forhåndsvisning før sletting.");
        }
        entries.forEach(entityManager::remove); // Preserve ordinary per-entry audit history.
        entityManager.flush();
        codelistService.evictLawsAfterCommit(entries.stream().map(Codelist::getCode).toList());
        return new Deleted(entries.size());
    }

    @SuppressWarnings("unchecked")
    private List<Codelist> candidates() {
        return entityManager.createNativeQuery(UNUSED, Codelist.class).getResultList();
    }

    private Preview describe(List<Codelist> entries) {
        long total = ((Number) entityManager.createNativeQuery(
                "SELECT count(*) FROM codelist WHERE list_name = 'NATIONAL_LAW'").getSingleResult()).longValue();
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            add(digest, Long.toString(total));
            for (Codelist entry : entries) {
                add(digest, entry.getCode());
                add(digest, entry.getShortName());
                add(digest, entry.getDescription());
            }
            return new Preview(total, entries.stream().map(e -> new Entry(e.getCode(), e.getShortName())).toList(),
                    HexFormat.of().formatHex(digest.digest()));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void add(MessageDigest digest, String text) {
        String value = text == null ? "-1:" : text.length() + ":" + text;
        digest.update(value.getBytes(StandardCharsets.UTF_8));
    }
}
