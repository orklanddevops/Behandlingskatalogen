-- Existing codes and references remain unchanged; only new automatic IDs use these sequences.
DO $$
DECLARE entry record; highest numeric;
BEGIN
    FOR entry IN SELECT * FROM (VALUES
        ('PURPOSE', 'OBA', 'codelist_purpose_sequence'),
        ('INFORMASJONSIKKERHET_CATEGORY', 'AVT', 'codelist_informasjonsikkerhet_category_sequence'),
        ('CATEGORY', 'OPK', 'codelist_category_sequence'),
        ('THIRD_PARTY', 'EP', 'codelist_third_party_sequence'),
        ('SUBJECT_CATEGORY', 'PK', 'codelist_subject_category_sequence'),
        ('TEAM', 'TEAM', 'codelist_team_sequence'),
        ('TRANSFER_GROUNDS_OUTSIDE_EU', 'OGR', 'codelist_transfer_grounds_outside_eu_sequence'),
        ('DATA_ACCESS_CLASS', 'DTK', 'codelist_data_access_class_sequence')
    ) AS definitions(list_name, prefix, sequence_name)
    LOOP
        EXECUTE format('CREATE SEQUENCE %I', entry.sequence_name);
        SELECT coalesce(max(number), 0) INTO highest FROM (
            SELECT substring(code FROM length(entry.prefix) + 2)::numeric AS number FROM codelist
            WHERE list_name = entry.list_name AND code ~ ('^' || entry.prefix || '-[0-9]+$')
            UNION ALL
            SELECT substring(table_id FROM length(entry.list_name) + length(entry.prefix) + 3)::numeric
            FROM audit_version WHERE table_name = 'CODELIST'
            AND table_id ~ ('^' || entry.list_name || '-' || entry.prefix || '-[0-9]+$')
        ) reserved;
        PERFORM setval(entry.sequence_name::regclass, greatest(highest, 1)::bigint, highest >= 1);
    END LOOP;
END $$;

ALTER TABLE codelist ADD COLUMN organization_number TEXT;
ALTER TABLE codelist ADD CONSTRAINT codelist_organization_number_check
    CHECK (organization_number IS NULL OR (list_name = 'THIRD_PARTY' AND organization_number ~ '^[0-9]{9}$'));
