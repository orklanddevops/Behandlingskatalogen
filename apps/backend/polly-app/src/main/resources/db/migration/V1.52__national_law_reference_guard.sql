-- JSON references need the same protection as a foreign key during law cleanup.
-- Existing orphaned references are tolerated until changed; new ones are rejected.
CREATE FUNCTION national_law_codes(document JSONB) RETURNS SETOF TEXT
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE bases JSONB; basis JSONB;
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
        IF coalesce(basis->>'nationalLaw', '') <> '' THEN
            RETURN NEXT basis->>'nationalLaw';
        END IF;
    END LOOP;
END;
$$;

CREATE FUNCTION guard_new_national_law_references() RETURNS TRIGGER
LANGUAGE plpgsql AS $$
DECLARE law TEXT; previous_data JSONB;
BEGIN
    IF TG_OP = 'UPDATE' THEN previous_data := OLD.data; END IF;
    FOR law IN
        SELECT DISTINCT code FROM national_law_codes(NEW.data) AS code
        EXCEPT SELECT code FROM national_law_codes(previous_data) AS code
        ORDER BY 1
    LOOP
        PERFORM 1 FROM codelist WHERE list_name = 'NATIONAL_LAW' AND code = law FOR KEY SHARE;
        IF NOT FOUND THEN
            RAISE EXCEPTION 'National law % no longer exists', law USING ERRCODE = '23503';
        END IF;
    END LOOP;
    RETURN NEW;
END;
$$;

CREATE TRIGGER process_national_law_guard BEFORE INSERT OR UPDATE OF data ON process
FOR EACH ROW EXECUTE FUNCTION guard_new_national_law_references();
CREATE TRIGGER policy_national_law_guard BEFORE INSERT OR UPDATE OF data ON policy
FOR EACH ROW EXECUTE FUNCTION guard_new_national_law_references();
CREATE TRIGGER disclosure_national_law_guard BEFORE INSERT OR UPDATE OF data ON disclosure
FOR EACH ROW EXECUTE FUNCTION guard_new_national_law_references();
