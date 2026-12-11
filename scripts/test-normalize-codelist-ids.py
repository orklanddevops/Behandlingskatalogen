"""Test the VM wrapper with fake Docker and the SQL against an explicitly disposable PostgreSQL container."""
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import unittest
import uuid

ROOT = Path(__file__).resolve().parent.parent


class WrapperTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(prefix="bk-codelist-id-wrapper-")
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        (self.root / "scripts/sql").mkdir(parents=True)
        for name in ["normalize-codelist-ids.sh", "sql/normalize-codelist-ids.sql"]:
            shutil.copy(ROOT / "scripts" / name, self.root / "scripts" / name)
        (self.root / ".env.vm").write_text("POSTGRES_PASSWORD=test-only\n")
        self.bin = self.root / "bin"
        self.bin.mkdir()
        self.log = self.root / "calls.jsonl"
        (self.bin / "docker").write_text("""#!/usr/bin/env python3
import json, os, sys
from pathlib import Path
args = sys.argv[1:]
with open(os.environ['TEST_CALL_LOG'], 'a') as f:
    f.write(json.dumps(args) + '\\n')
if 'ps' in args:
    print('backend\\nfrontend')
elif 'pg_restore' in args:
    sys.exit(int(os.environ.get('TEST_RESTORE_EXIT', '0')))
elif 'pg_dump' in args:
    print('fake-dump')
    sys.exit(int(os.environ.get('TEST_DUMP_EXIT', '0')))
elif 'psql' in args:
    print('PLAN_HASH=' + 'a' * 32)
    sys.exit(int(os.environ.get('TEST_SQL_EXIT', '0')))
""")
        (self.bin / "docker").chmod(0o755)
        self.env = dict(os.environ, PATH=str(self.bin) + ":" + os.environ["PATH"], TEST_CALL_LOG=str(self.log))
        self.plan = self.root / "plan.txt"
        self.plan.write_text("PLAN_HASH=" + "a" * 32 + "\n")

    def run_script(self, *args, **env):
        return subprocess.run(["bash", "scripts/normalize-codelist-ids.sh", *args], cwd=self.root,
                              env=dict(self.env, **env), text=True, capture_output=True)

    def calls(self):
        return [json.loads(line) for line in self.log.read_text().splitlines()] if self.log.exists() else []

    def test_default_only_previews(self):
        result = self.run_script()
        self.assertEqual(result.returncode, 0, result.stderr)
        calls = self.calls()
        self.assertTrue(any("apply=false" in c for c in calls))
        self.assertFalse(any("stop" in c or "pg_dump" in c or "apply=true" in c for c in calls))
        self.assertTrue(list(self.root.glob(".codelist-id-migration/*/preview.txt")))

    def test_apply_requires_plan(self):
        self.assertNotEqual(self.run_script("apply").returncode, 0)
        self.assertEqual(self.calls(), [])

    def test_backup_precedes_apply_and_services_are_resumed(self):
        result = self.run_script("apply", str(self.plan))
        self.assertEqual(result.returncode, 0, result.stderr)
        calls = self.calls()
        stop = next(i for i, c in enumerate(calls) if "stop" in c)
        backup = next(i for i, c in enumerate(calls) if "pg_dump" in c)
        verify = next(i for i, c in enumerate(calls) if "pg_restore" in c)
        apply = next(i for i, c in enumerate(calls) if "apply=true" in c)
        resume = next(i for i, c in enumerate(calls) if "up" in c)
        self.assertLess(stop, backup)
        self.assertLess(backup, verify)
        self.assertLess(verify, apply)
        self.assertLess(apply, resume)

    def test_failed_backup_never_applies_and_resumes_services(self):
        result = self.run_script("apply", str(self.plan), TEST_DUMP_EXIT="1")
        self.assertNotEqual(result.returncode, 0)
        self.assertFalse(any("apply=true" in c for c in self.calls()))
        self.assertTrue(any("up" in c for c in self.calls()))

    def test_unreadable_backup_never_applies_and_resumes_services(self):
        result = self.run_script("apply", str(self.plan), TEST_RESTORE_EXIT="1")
        self.assertNotEqual(result.returncode, 0)
        self.assertFalse(any("apply=true" in c for c in self.calls()))
        self.assertTrue(any("up" in c for c in self.calls()))

    def test_invalid_plan_never_calls_docker(self):
        self.plan.write_text("Not a migration plan")
        self.assertNotEqual(self.run_script("apply", str(self.plan)).returncode, 0)
        self.assertEqual(self.calls(), [])

    def test_failed_sql_retains_backup_and_resumes_services(self):
        result = self.run_script("apply", str(self.plan), TEST_SQL_EXIT="3")
        self.assertNotEqual(result.returncode, 0)
        self.assertTrue(list(self.root.glob(".codelist-id-migration/*/before.dump")))
        self.assertTrue(any("up" in c for c in self.calls()))



CONTAINER = os.environ.get("CODELIST_ID_TEST_CONTAINER", "")
DEFINITIONS = {
    "PURPOSE": ("OBA", "codelist_purpose_sequence"),
    "INFORMASJONSIKKERHET_CATEGORY": ("AVT", "codelist_informasjonsikkerhet_category_sequence"),
    "CATEGORY": ("OPK", "codelist_category_sequence"),
    "THIRD_PARTY": ("EP", "codelist_third_party_sequence"),
    "SUBJECT_CATEGORY": ("PK", "codelist_subject_category_sequence"),
    "TEAM": ("TEAM", "codelist_team_sequence"),
    "TRANSFER_GROUNDS_OUTSIDE_EU": ("OGR", "codelist_transfer_grounds_outside_eu_sequence"),
    "DATA_ACCESS_CLASS": ("DTK", "codelist_data_access_class_sequence"),
}
TABLES = {
    "process": "process_id", "dp_process": "dp_process_id", "policy": "policy_id",
    "information_type": "information_type_id", "disclosure": "disclosure_id",
    "document": "document_id", "processor": "processor_id", "system_information": "id"
}
EXTERNAL_TEAM = "12345678-1234-1234-1234-123456789abc"
REMOTE_ONLY_TEAM = "22345678-1234-1234-1234-123456789abc"


@unittest.skipUnless(CONTAINER, "Set CODELIST_ID_TEST_CONTAINER to a disposable PostgreSQL test container")
class DatabaseTest(unittest.TestCase):
    def sql(self, text, *, script=False, apply=False, plan=""):
        command = ["docker", "exec", "-i", CONTAINER, "psql", "-X", "-qAt",
                   "-v", "ON_ERROR_STOP=1", "-U", "bk_test", "-d", "bk_test"]
        if script:
            command += ["-v", "apply=" + str(apply).lower(), "-v", "expected_plan_hash=" + plan]
        return subprocess.run(command, input="set search_path to " + self.schema + ";\n" + text,
                              text=True, capture_output=True)

    def query(self, text):
        result = self.sql(text)
        self.assertEqual(result.returncode, 0, result.stderr)
        return result.stdout.strip()

    def setUp(self):
        if not CONTAINER.startswith("bk-codelist-id-cleanup-test"):
            self.fail("Use a dedicated bk-codelist-id-cleanup-test* container, never an application database")
        self.schema = "test_" + uuid.uuid4().hex
        self.script = (ROOT / "scripts/sql/normalize-codelist-ids.sql").read_text()
        statements = ["""
create schema """ + self.schema + """;
set search_path to """ + self.schema + """;
create table codelist (
 list_name text not null, code text not null, short_name text, description text, system_type text, organization_number text,
 created_by text default 'original', created_date timestamp default now(),
 last_modified_by text, last_modified_date timestamp, primary key(list_name, code)
);
create table audit_version (
 audit_id uuid primary key default gen_random_uuid(), action text default 'UPDATE', table_name text,
 table_id text, time timestamp default now(), user_id text default 'original', data jsonb
);
"""]
        for table, key in TABLES.items():
            statements.append(f"""create table {table} (
 {key} uuid primary key default gen_random_uuid(), data jsonb,
 created_by text default 'original', created_date timestamp default now(), last_modified_by text, last_modified_date timestamp
);""")
        statements += [
            "alter table information_type add column term_id text;",
            "alter table policy add column information_type_id uuid;",
            "alter table policy add column information_type_name text default 'Policy OLD';",
            "alter table policy add column process_id uuid;",
            "alter table system_information add column system_code text default 'LEGACY_SYSTEM';",
            "alter table system_information add column version bigint default 3;"
        ]
        for name, (prefix, sequence) in DEFINITIONS.items():
            statements += [
                f"create sequence {sequence} start 101;",
                f"insert into codelist(list_name,code,short_name,description) values ('{name}','OLD','{name}','OLD unchanged'),('{name}','{prefix}-034','Existing standard','Keep');",
                f"""insert into audit_version(table_name,table_id,data) values ('CODELIST','{name}-OLD','{{"list":"{name}","code":"OLD","shortName":"Before"}}');"""
            ]
        statements += [
            "insert into codelist(list_name,code) values ('CATEGORY','UNUSED'),('SYSTEM','LEGACY_SYSTEM'),('SENSITIVITY','SAERLIGE'),('GDPR_ARTICLE','ART61C'),('NATIONAL_LAW','LOV_2018_06_22_83'),('DEPARTMENT','external-unit'),('SEKSJON','external-section'),('SUB_DEPARTMENT','external-sub'),('TRANSFER_GROUNDS_OUTSIDE_EU','OTHER');",
            f"insert into codelist(list_name,code) values ('TEAM','{EXTERNAL_TEAM}');",
            "update codelist set organization_number='921233418' where list_name='THIRD_PARTY' and code='OLD';",
            """insert into audit_version(table_name,table_id,data) values ('CODELIST','PURPOSE-OBA-150','{"code":"OBA-150"}');"""
        ]
        payloads = {
            "process": {
                "name": "OLD", "purposes": ["OLD", "OBA-034", "OLD"],
                "commonExternalProcessResponsible": "OLD",
                "affiliation": {"productTeams": ["OLD", EXTERNAL_TEAM, REMOTE_ONLY_TEAM], "products": ["LEGACY_SYSTEM"], "nomDepartmentId": "external-unit"},
                "qualitySystemLinks": {"documents": [{"type": "OLD", "name": "OLD", "url": "https://example.invalid/OLD"}, {"type": "OLD", "name": "Two"}]},
                "notes": "OLD",
            },
            "dp_process": {"externalProcessResponsible": "OLD", "affiliation": {"productTeams": ["OLD"]}},
            "policy": {"purposes": ["OLD"], "subjectCategories": ["OLD", "OLD"], "legalBases": [{"gdpr": "ART61C", "nationalLaw": "LOV_2018_06_22_83"}]},
            "information_type": {"categories": ["OLD"], "sources": ["OLD"], "productTeams": ["OLD"], "keywords": ["OLD"], "sensitivity": "SAERLIGE", "orgMaster": "LEGACY_SYSTEM"},
            "disclosure": {"recipient": "OLD", "productTeams": ["OLD"], "nomDepartmentId": "external-unit"},
            "document": {"informationTypes": [{"informationTypeId": EXTERNAL_TEAM, "subjectCategories": ["OLD", "OLD"]}, {"subjectCategories": None}, {}], "dataAccessClass": "OLD", "name": "OLD"},
            "processor": {"name": "Changed", "transferGroundsOutsideEU": "OLD", "countries": ["OLD"]},
            "system_information": {"responsibleTeam": {"id": "OLD", "name": "OLD"}, "organisationalUnit": "external-unit", "documents": [{"type": "HOVEDAVTALE", "name": "OLD"}]},
        }
        for table, data in payloads.items():
            statements.append(f"insert into {table}(data) values ('{json.dumps(data)}');")
        statements += [
            """insert into process(data) values ('{"name":"Empty","purposes":null,"affiliation":{"productTeams":[]},"qualitySystemLinks":null}'), ('{"name":"Missing"}');""",
            """insert into processor(data) values ('{"name":"Fixed","transferGroundsOutsideEU":"OTHER"}');"""
        ]
        self.query("\n".join(statements))

    def tearDown(self):
        self.query("drop schema " + self.schema + " cascade;")

    def preview(self):
        result = self.sql(self.script, script=True)
        self.assertEqual(result.returncode, 0, result.stderr)
        match = re.search(r"^PLAN_HASH=([a-f0-9]{32})$", result.stdout, re.M)
        self.assertIsNotNone(match, result.stdout)
        return match.group(1)

    def snapshot(self):
        fields = ["'codes',(select jsonb_agg(to_jsonb(t) order by list_name,code) from codelist t)",
                  "'audit',(select jsonb_agg(to_jsonb(t) order by audit_id) from audit_version t)",
                  "'log',to_regclass('codelist_id_migration_log')::text"]
        for table, key in TABLES.items():
            fields.append(f"'{table}',(select jsonb_agg(to_jsonb(t) order by {key}) from {table} t)")
        for name, (_, sequence) in DEFINITIONS.items():
            fields.append(f"'{name}',(select jsonb_build_object('last_value',last_value,'is_called',is_called) from {sequence})")
        result = self.query("select jsonb_build_object(" + ",".join(fields) + ");")
        if self.query("select to_regclass('codelist_id_migration_log') is not null;") == "t":
            result += self.query("select jsonb_agg(to_jsonb(t) order by list_name,old_code) from codelist_id_migration_log t;")
        return result

    def test_preview_is_read_only_and_deterministic(self):
        before = self.snapshot()
        self.assertEqual(self.preview(), self.preview())
        self.assertEqual(before, self.snapshot())

    def test_apply_updates_all_paths_preserves_scopes_fixed_codes_and_metadata(self):
        original_fixed_processor = self.query("select to_jsonb(t) from processor t where data->>'name'='Fixed';")
        result = self.sql(self.script, script=True, apply=True, plan=self.preview())
        self.assertEqual(result.returncode, 0, result.stderr)
        mapping = {}
        for name, (prefix, _) in DEFINITIONS.items():
            expected = prefix + ("-151" if name == "PURPOSE" else "-101")
            code = self.query(f"select code from codelist where list_name='{name}' and short_name='{name}';")
            self.assertEqual(code, expected)
            mapping[name] = code
            self.assertEqual(self.query(f"select count(*) from codelist where list_name='{name}' and code='{prefix}-034';"), "1")
        def payload(table):
            return json.loads(self.query(f"select data from {table} limit 1;"))
        process = json.loads(self.query("select data from process where data->>'name'='OLD';"))
        self.assertEqual(process["purposes"], ["OBA-151", "OBA-034", "OBA-151"])
        self.assertEqual(process["commonExternalProcessResponsible"], mapping["THIRD_PARTY"])
        self.assertEqual(process["affiliation"]["productTeams"], [mapping["TEAM"], EXTERNAL_TEAM, REMOTE_ONLY_TEAM])
        self.assertEqual(process["affiliation"]["products"], ["LEGACY_SYSTEM"])
        self.assertEqual(process["notes"], "OLD")
        self.assertEqual([item["type"] for item in process["qualitySystemLinks"]["documents"]], [mapping["INFORMASJONSIKKERHET_CATEGORY"]] * 2)
        self.assertEqual(process["qualitySystemLinks"]["documents"][0]["url"], "https://example.invalid/OLD")
        self.assertEqual(payload("dp_process")["externalProcessResponsible"], mapping["THIRD_PARTY"])
        self.assertEqual(payload("dp_process")["affiliation"]["productTeams"], [mapping["TEAM"]])
        self.assertEqual(payload("policy")["purposes"], [mapping["PURPOSE"]])
        self.assertEqual(payload("policy")["subjectCategories"], [mapping["SUBJECT_CATEGORY"]] * 2)
        info = payload("information_type")
        self.assertEqual(info["categories"], [mapping["CATEGORY"]])
        self.assertEqual(info["sources"], [mapping["THIRD_PARTY"]])
        self.assertEqual(info["productTeams"], [mapping["TEAM"]])
        self.assertEqual(info["keywords"], ["OLD"])
        self.assertEqual(info["sensitivity"], "SAERLIGE")
        self.assertEqual(payload("disclosure")["recipient"], mapping["THIRD_PARTY"])
        self.assertEqual(payload("disclosure")["productTeams"], [mapping["TEAM"]])
        doc = payload("document")
        self.assertEqual(doc["dataAccessClass"], mapping["DATA_ACCESS_CLASS"])
        self.assertEqual(doc["informationTypes"][0]["subjectCategories"], [mapping["SUBJECT_CATEGORY"]] * 2)
        self.assertIsNone(doc["informationTypes"][1]["subjectCategories"])
        self.assertEqual(doc["informationTypes"][2], {})
        self.assertEqual(self.query("select data->>'transferGroundsOutsideEU' from processor where data->>'name'='Changed';"), mapping["TRANSFER_GROUNDS_OUTSIDE_EU"])
        self.assertEqual(original_fixed_processor, self.query("select to_jsonb(t) from processor t where data->>'name'='Fixed';"))
        self.assertEqual(payload("system_information")["responsibleTeam"], {"id": mapping["TEAM"], "name": "OLD"})
        self.assertEqual(self.query("select system_code || ':' || version from system_information;"), "LEGACY_SYSTEM:4")
        self.assertEqual(self.query("select organization_number from codelist where list_name='THIRD_PARTY' and code='EP-101';"), "921233418")
        self.assertEqual(self.query("select data->>'organizationNumber' from audit_version where table_name='CODELIST' and user_id='codelist-id-migration' and data->>'list'='THIRD_PARTY';"), "921233418")
        self.assertEqual(self.query("select table_id from audit_version where user_id='original' and data->>'list'='CATEGORY';"), "CATEGORY-OPK-101")
        self.assertEqual(self.query("select data->>'code' from audit_version where user_id='original' and data->>'list'='CATEGORY';"), "OLD")
        self.assertEqual(self.query("select count(*) from codelist_id_migration_log;"), "9")
        self.assertEqual(self.query("select count(*) from audit_version where user_id='codelist-id-migration';"), "17")
        self.assertEqual(self.query("select count(*) from codelist where code in ('SAERLIGE','ART61C','LOV_2018_06_22_83','OTHER','external-unit','external-section','external-sub','LEGACY_SYSTEM');"), "8")
        after = self.snapshot()
        result = self.sql(self.script, script=True, apply=True, plan=self.preview())
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(after, self.snapshot())
        self.assertEqual(self.query("select nextval('codelist_purpose_sequence');"), "152")
        self.assertEqual(self.query("select nextval('codelist_category_sequence');"), "103")

    def test_stale_plan_is_rejected_without_changes(self):
        plan = self.preview()
        self.query("insert into codelist(list_name,code) values ('PURPOSE','NEW_LEGACY');")
        before = self.snapshot()
        self.assertNotEqual(self.sql(self.script, script=True, apply=True, plan=plan).returncode, 0)
        self.assertEqual(before, self.snapshot())

    def test_foreign_system_plan_is_rejected(self):
        before = self.snapshot()
        result = self.sql(self.script, script=True, apply=True, plan="d751713988987e9331980363e24189ce")
        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(before, self.snapshot())

    def test_unknown_references_and_malformed_nested_fields_block_apply(self):
        for data in [
            {"purposes": ["MISSING"]},
            {"purposes": [123]},
            {"qualitySystemLinks": {"documents": "bad"}},
            {"qualitySystemLinks": {"documents": [{"type": ["OLD"]}]}},
        ]:
            self.query("update process set data='" + json.dumps(data) + "';")
            before = self.snapshot()
            result = self.sql(self.script, script=True, apply=True, plan=self.preview())
            self.assertNotEqual(result.returncode, 0, result.stdout)
            self.assertEqual(before, self.snapshot())

    def test_failure_after_sequence_restart_rolls_back_all_lists(self):
        before = self.snapshot()
        script = self.script.replace("  COMMIT;", "  SELECT 1/0;\n  COMMIT;")
        result = self.sql(script, script=True, apply=True, plan=self.preview())
        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(before, self.snapshot())

    def test_sequence_change_invalidates_plan(self):
        plan = self.preview()
        self.query("select nextval('codelist_team_sequence');")
        before = self.snapshot()
        result = self.sql(self.script, script=True, apply=True, plan=plan)
        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(before, self.snapshot())


if __name__ == "__main__":
    unittest.main()
