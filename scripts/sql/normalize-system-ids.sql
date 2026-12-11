\set ON_ERROR_STOP on
\pset pager off
\if :{?apply}
\else
  \set apply false
\endif
\if :{?expected_plan_hash}
\else
  \set expected_plan_hash ''
\endif

-- Session-local tables are created before the read-only preview transaction.
CREATE TEMP TABLE _system_id_map (old_code text, new_code text, short_name text, system_type text);
CREATE TEMP TABLE _system_fields (location text, record_id text, value jsonb, is_array boolean);
CREATE TEMP TABLE _system_bad_fields (location text, record_id text);
CREATE TEMP TABLE _system_refs (location text, record_id text, code text);
CREATE TEMP TABLE _system_orphans (location text, record_id text, code text);

\if :apply
  BEGIN;
  SET LOCAL lock_timeout = '10s';
  LOCK TABLE codelist, process, dp_process, information_type, system_information, audit_version IN EXCLUSIVE MODE;
\else
  BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY;
\endif

-- Never call nextval/setval during preview. Preserve previously allocated numbers.
INSERT INTO _system_id_map
WITH reserved AS (
    SELECT CASE WHEN is_called THEN last_value ELSE last_value - 1 END::numeric AS number
    FROM system_code_sequence
    UNION ALL
    SELECT substring(code FROM 8)::numeric FROM codelist
    WHERE list_name = 'SYSTEM' AND code ~ '^SYSTEM-[0-9]+$'
    UNION ALL
    SELECT substring(table_id FROM 15)::numeric FROM audit_version
    WHERE table_name = 'CODELIST' AND table_id ~ '^SYSTEM-SYSTEM-[0-9]+$'
), legacy AS (
    SELECT code AS old_code, short_name, system_type,
           row_number() OVER (ORDER BY code COLLATE "C") AS ordinal
    FROM codelist WHERE list_name = 'SYSTEM' AND code !~ '^SYSTEM-[1-9][0-9]*$'
)
SELECT old_code, 'SYSTEM-' || ((SELECT greatest(coalesce(max(number), 0), 0) FROM reserved) + ordinal)::text AS new_code,
       short_name, system_type
FROM legacy;

INSERT INTO _system_fields
SELECT 'process.products'::text AS location, process_id::text AS record_id, data #> '{affiliation,products}' AS value, true AS is_array FROM process
UNION ALL SELECT 'process.disclosureDispatchers', process_id::text, data #> '{affiliation,disclosureDispatchers}', true FROM process
UNION ALL SELECT 'dp_process.products', dp_process_id::text, data #> '{affiliation,products}', true FROM dp_process
UNION ALL SELECT 'dp_process.disclosureDispatchers', dp_process_id::text, data #> '{affiliation,disclosureDispatchers}', true FROM dp_process
UNION ALL SELECT 'information_type.orgMaster', information_type_id::text, data -> 'orgMaster', false FROM information_type
UNION ALL SELECT 'system_information.system_code', id::text, to_jsonb(system_code), false FROM system_information;

INSERT INTO _system_bad_fields
SELECT location, record_id FROM _system_fields
WHERE (is_array AND jsonb_typeof(value) NOT IN ('array', 'null'))
   OR (NOT is_array AND jsonb_typeof(value) NOT IN ('string', 'null'))
   OR (is_array AND EXISTS (
       SELECT 1 FROM jsonb_array_elements(CASE WHEN jsonb_typeof(value) = 'array' THEN value ELSE '[]'::jsonb END) e
       WHERE jsonb_typeof(e) <> 'string'
   ));

INSERT INTO _system_refs
SELECT location, record_id, e.value #>> '{}' AS code FROM _system_fields f
CROSS JOIN LATERAL jsonb_array_elements(
    CASE WHEN f.is_array THEN CASE WHEN jsonb_typeof(f.value) = 'array' THEN f.value ELSE '[]'::jsonb END
         WHEN jsonb_typeof(f.value) = 'string' AND f.value <> '""'::jsonb THEN jsonb_build_array(f.value)
         ELSE '[]'::jsonb END
) e;

INSERT INTO _system_orphans
SELECT DISTINCT r.* FROM _system_refs r
WHERE NOT EXISTS (SELECT 1 FROM codelist c WHERE c.list_name = 'SYSTEM' AND c.code = r.code);

SELECT md5(coalesce(jsonb_agg(to_jsonb(m) ORDER BY old_code COLLATE "C")::text, '[]')) AS plan_hash
FROM _system_id_map m \gset
\echo PLAN_HASH=:plan_hash
\echo 'Gammel ID -> ny ID (navn og type beholdes):'
SELECT * FROM _system_id_map ORDER BY old_code COLLATE "C";
\echo 'Antall referanser som oppdateres:'
SELECT location, count(*) AS references, count(DISTINCT record_id) AS records
FROM _system_refs JOIN _system_id_map ON code = old_code GROUP BY location ORDER BY location;
\echo 'Ugyldige felt (maa vaere tom foer gjennomfoering):'
TABLE _system_bad_fields;
\echo 'Referanser til ukjente systemer (maa vaere tom foer gjennomfoering):'
TABLE _system_orphans;

\if :apply
  SELECT :'expected_plan_hash' <> '' AND :'expected_plan_hash' = :'plan_hash' AS plan_matches \gset
  \if :plan_matches
  \else
    \echo 'AVBRUTT: Forhaandsvisningen mangler eller er utdatert. Lag en ny plan.'
    DO $$ BEGIN RAISE EXCEPTION 'Forhaandsvisningen mangler eller er utdatert.'; END $$;
  \endif
  DO $$
  BEGIN
    IF EXISTS (SELECT FROM _system_bad_fields) OR EXISTS (SELECT FROM _system_orphans) THEN
      RAISE EXCEPTION 'Avbrutt: ugyldige systemfelt eller referanser til ukjente systemer.';
    END IF;
    IF EXISTS (SELECT FROM _system_id_map WHERE substring(new_code FROM 8)::numeric >= 9223372036854775807) THEN
      RAISE EXCEPTION 'Avbrutt: systemsekvensen har ikke nok ledige numre.';
    END IF;
  END $$;
  SELECT EXISTS (SELECT FROM _system_id_map) AS has_changes \gset
  \if :has_changes

    CREATE TABLE IF NOT EXISTS system_id_migration_log (
      run_id uuid NOT NULL, migrated_at timestamp NOT NULL, actor text NOT NULL,
      old_code text NOT NULL, new_code text NOT NULL UNIQUE, short_name text,
      PRIMARY KEY (run_id, old_code)
    );
    CREATE TEMP TABLE _system_run ON COMMIT DROP AS SELECT gen_random_uuid() AS id, now() AS time;
    INSERT INTO system_id_migration_log
    SELECT r.id, r.time, 'system-id-migration', m.old_code, m.new_code, m.short_name
    FROM _system_id_map m CROSS JOIN _system_run r;

    CREATE FUNCTION pg_temp.system_refs(payload jsonb, master boolean) RETURNS jsonb
    LANGUAGE plpgsql AS $$
    DECLARE path text[]; replacement jsonb;
    BEGIN
      IF master THEN
        SELECT to_jsonb(new_code) INTO replacement FROM _system_id_map WHERE old_code = payload ->> 'orgMaster';
        IF FOUND THEN payload := jsonb_set(payload, '{orgMaster}', replacement); END IF;
      ELSE
        FOREACH path SLICE 1 IN ARRAY ARRAY[['affiliation','products'],['affiliation','disclosureDispatchers']]
        LOOP
          IF jsonb_typeof(payload #> path) = 'array' THEN
            SELECT coalesce(jsonb_agg(coalesce(to_jsonb(m.new_code), e.value) ORDER BY e.ordinality), '[]'::jsonb)
            INTO replacement
            FROM jsonb_array_elements(payload #> path) WITH ORDINALITY e
            LEFT JOIN _system_id_map m ON m.old_code = e.value #>> '{}';
            payload := jsonb_set(payload, path, replacement);
          END IF;
        END LOOP;
      END IF;
      RETURN payload;
    END $$;

    CREATE TEMP TABLE _system_changes (table_name text, table_id text, record jsonb) ON COMMIT DROP;

    WITH changed AS (
      UPDATE process p SET data = pg_temp.system_refs(data, false),
        last_modified_by = 'system-id-migration', last_modified_date = now()
      WHERE data IS DISTINCT FROM pg_temp.system_refs(data, false)
      RETURNING process_id::text AS id, to_jsonb(p) AS record
    ) INSERT INTO _system_changes SELECT 'PROCESS', id, record FROM changed;

    WITH changed AS (
      UPDATE dp_process p SET data = pg_temp.system_refs(data, false),
        last_modified_by = 'system-id-migration', last_modified_date = now()
      WHERE data IS DISTINCT FROM pg_temp.system_refs(data, false)
      RETURNING dp_process_id::text AS id, to_jsonb(p) AS record
    ) INSERT INTO _system_changes SELECT 'DP_PROCESS', id, record FROM changed;

    WITH changed AS (
      UPDATE information_type i SET data = pg_temp.system_refs(data, true),
        last_modified_by = 'system-id-migration', last_modified_date = now()
      WHERE data IS DISTINCT FROM pg_temp.system_refs(data, true)
      RETURNING information_type_id::text AS id, to_jsonb(i) AS record
    ) INSERT INTO _system_changes SELECT 'INFORMATION_TYPE', id, record FROM changed;

    WITH changed AS (
      UPDATE system_information s SET system_code = m.new_code, version = version + 1,
        last_modified_by = 'system-id-migration', last_modified_date = now()
      FROM _system_id_map m WHERE s.system_code = m.old_code
      RETURNING s.id::text AS id, to_jsonb(s) AS record
    ) INSERT INTO _system_changes SELECT 'SYSTEM_INFORMATION', id, record FROM changed;

    -- Historical payloads keep their original contents; history remains findable under the new ID.
    UPDATE audit_version a SET table_id = 'SYSTEM-' || m.new_code
    FROM _system_id_map m WHERE a.table_name = 'CODELIST' AND a.table_id = 'SYSTEM-' || m.old_code;

    WITH changed AS (
      UPDATE codelist c SET code = m.new_code, last_modified_by = 'system-id-migration', last_modified_date = now()
      FROM _system_id_map m WHERE c.list_name = 'SYSTEM' AND c.code = m.old_code
      RETURNING 'SYSTEM-' || c.code AS id, to_jsonb(c) AS record
    ) INSERT INTO _system_changes SELECT 'CODELIST', id, record FROM changed;

    -- Produce the same camelCase entity shape as the application's audit listener.
    INSERT INTO audit_version (audit_id, action, table_name, table_id, time, user_id, data)
    SELECT gen_random_uuid(), 'UPDATE', table_name, table_id, now(), 'system-id-migration',
      jsonb_build_object(
        'createdBy', record -> 'created_by', 'createdDate', record -> 'created_date',
        'lastModifiedBy', record -> 'last_modified_by', 'lastModifiedDate', record -> 'last_modified_date'
      ) || CASE WHEN table_name = 'CODELIST' THEN jsonb_build_object(
        'list', record -> 'list_name', 'code', record -> 'code', 'shortName', record -> 'short_name',
        'description', record -> 'description', 'systemType', record -> 'system_type'
      ) ELSE jsonb_build_object('id', table_id, 'data', record -> 'data') END
      || CASE WHEN table_name = 'SYSTEM_INFORMATION' THEN jsonb_build_object(
        'systemCode', record -> 'system_code', 'version', record -> 'version'
      ) WHEN table_name = 'INFORMATION_TYPE' THEN jsonb_build_object('termId', record -> 'term_id')
        ELSE '{}'::jsonb END
    FROM _system_changes;

    -- ALTER SEQUENCE RESTART rolls back with the transaction (unlike setval).
    DO $$
    DECLARE next_number numeric;
    BEGIN
      SELECT greatest(
        (SELECT max(substring(code FROM 8)::numeric) FROM codelist WHERE list_name = 'SYSTEM' AND code ~ '^SYSTEM-[0-9]+$'),
        (SELECT CASE WHEN is_called THEN last_value + 1::numeric ELSE last_value END FROM system_code_sequence)
      ) INTO next_number;
      next_number := greatest(next_number, (SELECT max(substring(new_code FROM 8)::numeric) + 1 FROM _system_id_map));
      EXECUTE format('ALTER SEQUENCE system_code_sequence RESTART WITH %s', next_number);
      IF EXISTS (SELECT FROM codelist WHERE list_name = 'SYSTEM' AND code !~ '^SYSTEM-[1-9][0-9]*$')
         OR EXISTS (SELECT FROM system_information s JOIN _system_id_map m ON s.system_code = m.old_code)
         OR EXISTS (SELECT FROM process WHERE data IS DISTINCT FROM pg_temp.system_refs(data, false))
         OR EXISTS (SELECT FROM dp_process WHERE data IS DISTINCT FROM pg_temp.system_refs(data, false))
         OR EXISTS (SELECT FROM information_type WHERE data IS DISTINCT FROM pg_temp.system_refs(data, true))
      THEN RAISE EXCEPTION 'Etterkontroll feilet; alle endringer rulles tilbake.';
      END IF;
    END $$;
    SELECT table_name, count(*) AS changed_records FROM _system_changes GROUP BY table_name ORDER BY table_name;
    SELECT id AS migration_run_id FROM _system_run;
  \else
    \echo 'Ingen system-ID-er trenger endring.'
  \endif
  COMMIT;
  \echo 'Gjennomfoert.'
\else
  ROLLBACK;
  \echo 'Kun forhaandsvisning. Ingen permanente endringer eller sekvensnumre er brukt.'
\endif
