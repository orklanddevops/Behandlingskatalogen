package no.nav.data.polly.codelist.lovdata;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Pattern;

public final class LawIdentity {
    private static final Pattern ID = Pattern.compile("^(LOV|FOR|FORSKRIFT)[-_](\\d{4})[-_](\\d{2})[-_](\\d{2})(?:[-_](\\d+))?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern REFERENCE = Pattern.compile("^(?:(?:NL|SF)/)?(lov|forskrift)/(\\d{4}-\\d{2}-\\d{2}(?:-\\d+)?)(?:/.*)?$", Pattern.CASE_INSENSITIVE);
    private LawIdentity() {}

    public static String normalize(String value, boolean regulationForBareDate) {
        if (value == null || value.isBlank()) return null;
        String text = value.trim();
        if (text.matches("(?i)^https?://.*")) {
            try {
                URI uri = URI.create(text);
                if (!"lovdata.no".equalsIgnoreCase(uri.getHost()) && !"www.lovdata.no".equalsIgnoreCase(uri.getHost())) return null;
                text = uri.getPath().replaceFirst("^/dokument/", "").replaceFirst("^/", "");
            } catch (IllegalArgumentException error) { return null; }
        }
        var reference = REFERENCE.matcher(text);
        if (reference.matches()) {
            text = (reference.group(1).equalsIgnoreCase("forskrift") ? "FOR-" : "LOV-") + reference.group(2);
        } else if (text.matches("\\d{4}[-_]\\d{2}[-_]\\d{2}(?:[-_]\\d+)?")) {
            text = (regulationForBareDate ? "FOR-" : "LOV-") + text;
        }
        var match = ID.matcher(text);
        if (!match.matches()) return null;
        try { java.time.LocalDate.of(Integer.parseInt(match.group(2)), Integer.parseInt(match.group(3)), Integer.parseInt(match.group(4))); }
        catch (java.time.DateTimeException error) { return null; }
        String suffix = match.group(5) == null || new java.math.BigInteger(match.group(5)).signum() == 0 ? "" : "-" + new java.math.BigInteger(match.group(5));
        return (match.group(1).equalsIgnoreCase("LOV") ? "LOV-" : "FOR-")
                + match.group(2) + "-" + match.group(3) + "-" + match.group(4) + suffix;
    }

    public static String nameKey(String text) {
        if (text == null) return "";
        return java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC)
                .split("\\s+[–—]\\s+")[0].toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }
}
