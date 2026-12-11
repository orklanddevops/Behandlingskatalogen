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

-- All helpers are session-local. The preview transaction itself is read-only.
CREATE TEMP TABLE _code_lists (list_name text PRIMARY KEY, prefix text, sequence_name text);
INSERT INTO _code_lists VALUES
 ('PURPOSE','OBA','codelist_purpose_sequence'),
 ('INFORMASJONSIKKERHET_CATEGORY','AVT','codelist_informasjonsikkerhet_category_sequence'),
 ('CATEGORY','OPK','codelist_category_sequence'),
 ('THIRD_PARTY','EP','codelist_third_party_sequence'),
 ('SUBJECT_CATEGORY','PK','codelist_subject_category_sequence'),
 ('TEAM','TEAM','codelist_team_sequence'),
 ('TRANSFER_GROUNDS_OUTSIDE_EU','OGR','codelist_transfer_grounds_outside_eu_sequence'),
 ('DATA_ACCESS_CLASS','DTK','codelist_data_access_class_sequence');

CREATE TEMP TABLE _code_tables (table_name text PRIMARY KEY, id_column text);
INSERT INTO _code_tables VALUES
 ('process','process_id'), ('dp_process','dp_process_id'), ('policy','policy_id'),
 ('information_type','information_type_id'), ('disclosure','disclosure_id'),
 ('document','document_id'), ('processor','processor_id'), ('system_information','id');

-- * traverses array items. Every other component is an exact JSON object key.
CREATE TEMP TABLE _code_paths (table_name text, list_name text, path text[], is_array boolean);
INSERT INTO _code_paths VALUES
 ('process','PURPOSE','{purposes}',true),
 ('process','THIRD_PARTY','{commonExternalProcessResponsible}',false),
 ('process','TEAM','{affiliation,productTeams}',true),
 ('process','INFORMASJONSIKKERHET_CATEGORY','{qualitySystemLinks,documents,*,type}',false),
 ('dp_process','THIRD_PARTY','{externalProcessResponsible}',false),
 ('dp_process','TEAM','{affiliation,productTeams}',true),
 ('policy','PURPOSE','{purposes}',true),
 ('policy','SUBJECT_CATEGORY','{subjectCategories}',true),
 ('information_type','CATEGORY','{categories}',true),
 ('information_type','THIRD_PARTY','{sources}',true),
 ('information_type','TEAM','{productTeams}',true),
 ('disclosure','THIRD_PARTY','{recipient}',false),
 ('disclosure','TEAM','{productTeams}',true),
 ('document','SUBJECT_CATEGORY','{informationTypes,*,subjectCategories}',true),
 ('document','DATA_ACCESS_CLASS','{dataAccessClass}',false),
 ('processor','TRANSFER_GROUNDS_OUTSIDE_EU','{transferGroundsOutsideEU}',false),
 ('system_information','TEAM','{responsibleTeam,id}',false);

CREATE TEMP TABLE _code_sequence_state (list_name text, used numeric);
CREATE TEMP TABLE _code_protected (list_name text, code text, reason text);
CREATE TEMP TABLE _code_map (
 list_name text, old_code text, new_code text, short_name text, organization_number text,
 PRIMARY KEY(list_name, old_code), UNIQUE(list_name, new_code)
);
CREATE TEMP TABLE _code_fields (list_name text, table_name text, record_id text, location text, value jsonb, is_array boolean, error text);
CREATE TEMP TABLE _code_refs (list_name text, table_name text, record_id text, location text, code text);
CREATE TEMP TABLE _code_problems (list_name text, table_name text, record_id text, location text, problem text);
CREATE TEMP TABLE _code_changes (table_name text, table_id text, record jsonb);

CREATE FUNCTION pg_temp.code_fields(payload jsonb, path text[], location text)
RETURNS TABLE(field_location text, value jsonb, error text) LANGUAGE plpgsql AS $$
DECLARE item record;
BEGIN
  IF cardinality(path) = 0 THEN
    RETURN QUERY SELECT location, payload, NULL::text;
  ELSIF payload IS NULL OR payload = 'null'::jsonb THEN
    RETURN;
  ELSIF path[1] = '*' THEN
    IF jsonb_typeof(payload) <> 'array' THEN
      RETURN QUERY SELECT location, payload, 'Forventet en liste med objekter'::text;
    ELSE
      FOR item IN SELECT e.value, e.ordinality FROM jsonb_array_elements(payload) WITH ORDINALITY e LOOP
        IF jsonb_typeof(item.value) <> 'object' THEN
          RETURN QUERY SELECT location || '[' || (item.ordinality - 1) || ']', item.value, 'Forventet et objekt'::text;
        ELSE
          RETURN QUERY SELECT * FROM pg_temp.code_fields(item.value, path[2:], location || '[' || (item.ordinality - 1) || ']');
        END IF;
      END LOOP;
    END IF;
  ELSIF jsonb_typeof(payload) <> 'object' THEN
    RETURN QUERY SELECT location, payload, 'Forventet et objekt'::text;
  ELSE
    RETURN QUERY SELECT * FROM pg_temp.code_fields(payload -> path[1], path[2:], location || '.' || path[1]);
  END IF;
END $$;

CREATE FUNCTION pg_temp.code_rewrite(payload jsonb, path text[], list_id text, is_array boolean)
RETURNS jsonb LANGUAGE plpgsql AS $$
DECLARE replacement jsonb; item record; result jsonb := '[]'::jsonb;
BEGIN
  IF payload IS NULL OR payload = 'null'::jsonb THEN RETURN payload; END IF;
  IF cardinality(path) = 0 THEN
    IF is_array THEN
      SELECT coalesce(jsonb_agg(coalesce(to_jsonb(m.new_code), e.value) ORDER BY e.ordinality), '[]'::jsonb)
      INTO replacement FROM jsonb_array_elements(payload) WITH ORDINALITY e
      LEFT JOIN _code_map m ON m.list_name = list_id AND m.old_code = e.value #>> '{}';
    ELSE
      SELECT to_jsonb(new_code) INTO replacement FROM _code_map
      WHERE list_name = list_id AND old_code = payload #>> '{}';
    END IF;
    RETURN coalesce(replacement, payload);
  ELSIF path[1] = '*' THEN
    FOR item IN SELECT e.value FROM jsonb_array_elements(payload) e LOOP
      result := result || jsonb_build_array(pg_temp.code_rewrite(item.value, path[2:], list_id, is_array));
    END LOOP;
    RETURN result;
  ELSIF payload ? path[1] THEN
    RETURN jsonb_set(payload, ARRAY[path[1]], pg_temp.code_rewrite(payload -> path[1], path[2:], list_id, is_array), false);
  END IF;
  RETURN payload;
END $$;

CREATE FUNCTION pg_temp.code_payload(payload jsonb, table_id text) RETURNS jsonb LANGUAGE plpgsql AS $$
DECLARE spec record;
BEGIN
  FOR spec IN SELECT * FROM _code_paths WHERE table_name = table_id LOOP
    payload := pg_temp.code_rewrite(payload, spec.path, spec.list_name, spec.is_array);
  END LOOP;
  RETURN payload;
END $$;

\if :apply
  BEGIN;
  SET LOCAL lock_timeout = '10s';
  LOCK TABLE codelist, process, dp_process, policy, information_type, disclosure, document,
    processor, system_information, audit_version IN EXCLUSIVE MODE;
\else
  BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY;
\endif

DO $$
DECLARE spec record;
BEGIN
  FOR spec IN SELECT * FROM _code_lists LOOP
    EXECUTE format('INSERT INTO _code_sequence_state SELECT %L, CASE WHEN is_called THEN last_value ELSE last_value - 1 END FROM %I',
                   spec.list_name, spec.sequence_name);
  END LOOP;
END $$;

INSERT INTO _code_protected
SELECT list_name, code, 'Fast kode for annet overfoeringsgrunnlag' FROM codelist
WHERE list_name = 'TRANSFER_GROUNDS_OUTSIDE_EU' AND code = 'OTHER'
UNION ALL
SELECT list_name, code, 'Ekstern team-ID paa UUID-format' FROM codelist
WHERE list_name = 'TEAM' AND code ~* '^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$';

INSERT INTO _code_map
WITH reserved AS (
 SELECT list_name, used AS number FROM _code_sequence_state
 UNION ALL
 SELECT c.list_name, substring(c.code FROM length(s.prefix) + 2)::numeric FROM codelist c
 JOIN _code_lists s ON s.list_name = c.list_name WHERE c.code ~ ('^' || s.prefix || '-[0-9]+$')
 UNION ALL
 SELECT s.list_name, substring(a.table_id FROM length(s.list_name) + length(s.prefix) + 3)::numeric
 FROM audit_version a JOIN _code_lists s ON a.table_name = 'CODELIST'
 AND a.table_id ~ ('^' || s.list_name || '-' || s.prefix || '-[0-9]+$')
), maximums AS (
 SELECT list_name, greatest(coalesce(max(number), 0), 0) AS used FROM reserved GROUP BY list_name
), legacy AS (
 SELECT c.*, s.prefix, row_number() OVER (PARTITION BY c.list_name ORDER BY c.code COLLATE "C") AS ordinal
 FROM codelist c JOIN _code_lists s ON s.list_name = c.list_name
 WHERE NOT EXISTS (SELECT FROM _code_protected p WHERE p.list_name = c.list_name AND p.code = c.code)
 AND NOT CASE WHEN c.code ~ ('^' || s.prefix || '-[0-9]+$')
              THEN substring(c.code FROM length(s.prefix) + 2)::numeric > 0 ELSE false END
)
SELECT l.list_name, l.code, l.prefix || '-' || (m.used + l.ordinal)::text, l.short_name, l.organization_number
FROM legacy l JOIN maximums m ON m.list_name = l.list_name;

DO $$
DECLARE spec record;
BEGIN
  FOR spec IN SELECT * FROM _code_tables LOOP
    EXECUTE format(
      'INSERT INTO _code_fields SELECT p.list_name, p.table_name, t.%I::text, f.field_location, f.value, p.is_array, f.error
       FROM %I t JOIN _code_paths p ON p.table_name = %L
       CROSS JOIN LATERAL pg_temp.code_fields(t.data, p.path, p.table_name) f',
       spec.id_column, spec.table_name, spec.table_name);
  END LOOP;
END $$;

INSERT INTO _code_problems
SELECT list_name, table_name, record_id, location,
 coalesce(error, 'Forventet ' || CASE WHEN is_array THEN 'liste med ID-er' ELSE 'en ID som tekst' END)
FROM _code_fields WHERE error IS NOT NULL
 OR (is_array AND jsonb_typeof(value) NOT IN ('array','null'))
 OR (NOT is_array AND jsonb_typeof(value) NOT IN ('string','null'))
 OR (is_array AND EXISTS (
     SELECT FROM jsonb_array_elements(CASE WHEN jsonb_typeof(value) = 'array' THEN value ELSE '[]'::jsonb END) e
     WHERE jsonb_typeof(e) <> 'string'));

INSERT INTO _code_refs
SELECT list_name, table_name, record_id, location, e.value #>> '{}' FROM _code_fields f
CROSS JOIN LATERAL jsonb_array_elements(
 CASE WHEN is_array AND jsonb_typeof(f.value) = 'array' THEN f.value
      WHEN NOT is_array AND jsonb_typeof(f.value) = 'string' AND f.value <> '""'::jsonb THEN jsonb_build_array(f.value)
      ELSE '[]'::jsonb END) e;

INSERT INTO _code_problems
SELECT DISTINCT r.list_name, r.table_name, r.record_id, r.location, 'Ukjent kode: ' || r.code
FROM _code_refs r
WHERE NOT EXISTS (SELECT FROM codelist c WHERE c.list_name = r.list_name AND c.code = r.code)
AND NOT (r.list_name = 'TEAM' AND r.code ~* '^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$');

SELECT md5('codelist-id-migration-v1:' || coalesce(jsonb_agg(to_jsonb(m) ORDER BY list_name COLLATE "C", old_code COLLATE "C")::text, '[]')) AS plan_hash
FROM _code_map m \gset
\echo PLAN_HASH=:plan_hash
\echo 'Gammel ID -> ny ID (navn og organisasjonsnummer beholdes):'
SELECT * FROM _code_map ORDER BY list_name, old_code COLLATE "C";
\echo 'Antall referanser som oppdateres:'
SELECT r.list_name, r.table_name, count(*) AS references, count(DISTINCT r.record_id) AS records
FROM _code_refs r JOIN _code_map m ON m.list_name = r.list_name AND m.old_code = r.code
GROUP BY r.list_name, r.table_name ORDER BY r.list_name, r.table_name;
\echo 'Faste og eksterne koder innenfor de valgte kodeverkene som beholdes:'
TABLE _code_protected;
\echo 'Hele kodeverk som holdes utenfor (inkludert SYSTEM med eget skript):'
SELECT list_name, count(*) AS unchanged FROM codelist WHERE list_name NOT IN (SELECT list_name FROM _code_lists)
GROUP BY list_name ORDER BY list_name;
\echo 'Problemer (maa vaere tom foer gjennomfoering):'
TABLE _code_problems;

\if :apply
  SELECT :'expected_plan_hash' <> '' AND :'expected_plan_hash' = :'plan_hash' AS plan_matches \gset
  \if :plan_matches
  \else
    DO $$ BEGIN RAISE EXCEPTION 'Forhaandsvisningen mangler eller er utdatert. Lag en ny plan.'; END $$;
  \endif
  DO $$
  BEGIN
    IF EXISTS (SELECT FROM _code_problems) THEN RAISE EXCEPTION 'Avbrutt: ugyldige felt eller ukjente koder i rapporten.'; END IF;
    IF EXISTS (SELECT FROM _code_map m JOIN _code_lists s USING(list_name)
               WHERE substring(m.new_code FROM length(s.prefix)+2)::numeric >= 9223372036854775807) THEN
      RAISE EXCEPTION 'Ikke nok ledige sekvensnumre.';
    END IF;
  END $$;
  SELECT EXISTS (SELECT FROM _code_map) AS has_changes \gset
  \if :has_changes
    CREATE TABLE IF NOT EXISTS codelist_id_migration_log (
      run_id uuid NOT NULL, migrated_at timestamp NOT NULL, actor text NOT NULL,
      list_name text NOT NULL, old_code text NOT NULL, new_code text NOT NULL, short_name text,
      PRIMARY KEY(run_id, list_name, old_code), UNIQUE(list_name, new_code)
    );
    CREATE TEMP TABLE _code_run ON COMMIT DROP AS SELECT gen_random_uuid() AS id, now() AS time;
    INSERT INTO codelist_id_migration_log
    SELECT r.id, r.time, 'codelist-id-migration', m.list_name, m.old_code, m.new_code, m.short_name
    FROM _code_map m CROSS JOIN _code_run r;

    DO $$
    DECLARE spec record; invalid boolean;
    BEGIN
      FOR spec IN SELECT * FROM _code_tables LOOP
        EXECUTE format(
          'WITH changed AS (
            UPDATE %I t SET data = pg_temp.code_payload(data, %L),
             last_modified_by = ''codelist-id-migration'', last_modified_date = now() %s
            WHERE data IS DISTINCT FROM pg_temp.code_payload(data, %L)
            RETURNING t.%I::text AS id, to_jsonb(t) AS record
           ) INSERT INTO _code_changes SELECT %L, id, record FROM changed',
          spec.table_name, spec.table_name,
          CASE WHEN spec.table_name = 'system_information' THEN ', version = version + 1' ELSE '' END,
          spec.table_name, spec.id_column, upper(spec.table_name));
        EXECUTE format('SELECT EXISTS (SELECT FROM %I WHERE data IS DISTINCT FROM pg_temp.code_payload(data,%L))',
                       spec.table_name, spec.table_name) INTO invalid;
        IF invalid THEN RAISE EXCEPTION 'Etterkontroll feilet for %', spec.table_name; END IF;
      END LOOP;
    END $$;

    UPDATE audit_version a SET table_id = m.list_name || '-' || m.new_code
    FROM _code_map m WHERE a.table_name = 'CODELIST' AND a.table_id = m.list_name || '-' || m.old_code;
    WITH changed AS (
      UPDATE codelist c SET code = m.new_code, last_modified_by = 'codelist-id-migration', last_modified_date = now()
      FROM _code_map m WHERE c.list_name = m.list_name AND c.code = m.old_code
      RETURNING c.list_name || '-' || c.code AS id, to_jsonb(c) AS record
    ) INSERT INTO _code_changes SELECT 'CODELIST', id, record FROM changed;

    INSERT INTO audit_version(audit_id,action,table_name,table_id,time,user_id,data)
    SELECT gen_random_uuid(), 'UPDATE', table_name, table_id, now(), 'codelist-id-migration',
      jsonb_build_object(
        'createdBy', record -> 'created_by', 'createdDate', record -> 'created_date',
        'lastModifiedBy', record -> 'last_modified_by', 'lastModifiedDate', record -> 'last_modified_date'
      ) || CASE WHEN table_name = 'CODELIST' THEN jsonb_build_object(
        'list', record -> 'list_name', 'code', record -> 'code', 'shortName', record -> 'short_name',
        'description', record -> 'description', 'systemType', record -> 'system_type',
        'organizationNumber', record -> 'organization_number'
      ) ELSE jsonb_build_object('id', table_id, 'data', record -> 'data') END
      || CASE WHEN table_name = 'SYSTEM_INFORMATION' THEN jsonb_build_object(
        'systemCode', record -> 'system_code', 'version', record -> 'version'
      ) WHEN table_name = 'INFORMATION_TYPE' THEN jsonb_build_object('termId',record -> 'term_id')
        WHEN table_name = 'POLICY' THEN jsonb_build_object(
          'informationTypeId',record -> 'information_type_id', 'informationTypeName',record -> 'information_type_name',
          'process',jsonb_build_object('id',record -> 'process_id'),
          'informationType',jsonb_build_object('id',record -> 'information_type_id')
        ) ELSE '{}'::jsonb END
    FROM _code_changes;

    DO $$
    DECLARE spec record; next_number numeric; used_number numeric;
    BEGIN
      IF (SELECT count(*) FROM _code_changes WHERE table_name='CODELIST') <> (SELECT count(*) FROM _code_map)
         OR EXISTS (SELECT FROM codelist c JOIN _code_map m ON c.list_name=m.list_name AND c.code=m.old_code) THEN
        RAISE EXCEPTION 'Etterkontroll av kodeverk feilet.';
      END IF;
      FOR spec IN SELECT DISTINCT s.* FROM _code_lists s JOIN _code_map m USING(list_name) LOOP
        EXECUTE format('SELECT CASE WHEN is_called THEN last_value ELSE last_value - 1 END FROM %I',
                       spec.sequence_name) INTO used_number;
        SELECT greatest(used_number, max(substring(new_code FROM length(spec.prefix)+2)::numeric)) + 1 INTO next_number
        FROM _code_map WHERE list_name=spec.list_name;
        -- Transactional RESTART ensures sequence changes also roll back on any subsequent failure.
        EXECUTE format('ALTER SEQUENCE %I RESTART WITH %s',spec.sequence_name,next_number);
      END LOOP;
    END $$;
    SELECT table_name, count(*) AS changed_records FROM _code_changes GROUP BY table_name ORDER BY table_name;
    SELECT id AS migration_run_id FROM _code_run;
  \else
    \echo 'Ingen lokale kodeverk-ID-er trenger endring.'
  \endif
  COMMIT;
  \echo 'Gjennomfoert.'
\else
  ROLLBACK;
  \echo 'Kun forhaandsvisning. Ingen permanente endringer eller sekvensnumre er brukt.'
\endif
