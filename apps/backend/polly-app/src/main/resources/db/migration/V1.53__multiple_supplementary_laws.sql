-- Preserve legacy records as stored. Usage searches and the existing reference
-- guards now cover both the original single law and every supplementary law.
CREATE OR REPLACE FUNCTION national_law_codes(document JSONB) RETURNS SETOF TEXT
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE bases JSONB; basis JSONB; laws JSONB; law JSONB;
BEGIN
    bases := document->'legalBases';
    IF bases IS NULL OR bases = 'null'::jsonb THEN RETURN; END IF;
    IF jsonb_typeof(bases) <> 'array' THEN
        RAISE EXCEPTION 'Invalid legalBases: expected array' USING ERRCODE = '22023';
    END IF;
    FOR basis IN SELECT value FROM jsonb_array_elements(bases) LOOP
        IF jsonb_typeof(basis) <> 'object'
           OR (basis ? 'nationalLaw' AND jsonb_typeof(basis->'nationalLaw') NOT IN ('string', 'null')) THEN
            RAISE EXCEPTION 'Invalid nationalLaw reference' USING ERRCODE = '22023';
        END IF;
        IF coalesce(basis->>'nationalLaw', '') <> '' THEN RETURN NEXT basis->>'nationalLaw'; END IF;
        laws := basis->'supplementaryLaws';
        IF laws IS NULL OR laws = 'null'::jsonb THEN CONTINUE; END IF;
        IF jsonb_typeof(laws) <> 'array' THEN
            RAISE EXCEPTION 'Invalid supplementaryLaws: expected array' USING ERRCODE = '22023';
        END IF;
        FOR law IN SELECT value FROM jsonb_array_elements(laws) LOOP
            IF jsonb_typeof(law) <> 'object'
               OR jsonb_typeof(law->'nationalLaw') IS DISTINCT FROM 'string'
               OR coalesce(law->>'nationalLaw', '') = '' THEN
                RAISE EXCEPTION 'Invalid supplementary law reference' USING ERRCODE = '22023';
            END IF;
            RETURN NEXT law->>'nationalLaw';
        END LOOP;
    END LOOP;
END;
$$;
