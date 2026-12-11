package no.nav.data.polly.codelist.domain;

public enum ListName {
    PURPOSE,
    INFORMASJONSIKKERHET_CATEGORY,
    CATEGORY,
    THIRD_PARTY,
    NATIONAL_LAW,
    SENSITIVITY,
    SUBJECT_CATEGORY,
    GDPR_ARTICLE,
    DEPARTMENT,
    SEKSJON,
    SUB_DEPARTMENT,
    TEAM,
    SYSTEM,
    TRANSFER_GROUNDS_OUTSIDE_EU,
    DATA_ACCESS_CLASS;

    public String getAutomaticCodePrefix() {
        return switch (this) {
            case PURPOSE -> "OBA";
            case INFORMASJONSIKKERHET_CATEGORY -> "AVT";
            case CATEGORY -> "OPK";
            case THIRD_PARTY -> "EP";
            case SUBJECT_CATEGORY -> "PK";
            case TEAM -> "TEAM";
            case SYSTEM -> "SYSTEM";
            case TRANSFER_GROUNDS_OUTSIDE_EU -> "OGR";
            case DATA_ACCESS_CLASS -> "DTK";
            default -> null;
        };
    }

    public String getAutomaticCodeSequence() {
        if (getAutomaticCodePrefix() == null) {
            throw new IllegalStateException("No automatic code sequence for " + name());
        }
        return this == SYSTEM ? "system_code_sequence"
                : "codelist_" + name().toLowerCase(java.util.Locale.ROOT) + "_sequence";
    }

    public boolean isOrganisation() {
        return this == DEPARTMENT || this == SEKSJON || this == SUB_DEPARTMENT;
    }
}
