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
        self.tmp = tempfile.TemporaryDirectory(prefix="bk-system-id-wrapper-")
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        (self.root / "scripts/sql").mkdir(parents=True)
        for name in ["normalize-system-ids.sh", "sql/normalize-system-ids.sql"]:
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
        return subprocess.run(["bash", "scripts/normalize-system-ids.sh", *args], cwd=self.root,
                              env=dict(self.env, **env), text=True, capture_output=True)

    def calls(self):
        return [json.loads(line) for line in self.log.read_text().splitlines()] if self.log.exists() else []

    def test_default_only_previews(self):
        result = self.run_script()
        self.assertEqual(result.returncode, 0, result.stderr)
        calls = self.calls()
        self.assertTrue(any("apply=false" in c for c in calls))
        self.assertFalse(any("stop" in c or "pg_dump" in c or "apply=true" in c for c in calls))
        self.assertTrue(list(self.root.glob(".system-id-migration/*/preview.txt")))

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
        self.assertTrue(list(self.root.glob(".system-id-migration/*/before.dump")))
        self.assertTrue(any("up" in c for c in self.calls()))


CONTAINER = os.environ.get("SYSTEM_ID_TEST_CONTAINER", "")


@unittest.skipUnless(CONTAINER, "Set SYSTEM_ID_TEST_CONTAINER to a disposable PostgreSQL test container")
class DatabaseTest(unittest.TestCase):
    def sql(self, text, *, script=False, apply=False, plan=""):
        command = ["docker", "exec", "-i", CONTAINER, "psql", "-X", "-qAt",
                   "-v", "ON_ERROR_STOP=1", "-U", "bk_test", "-d", "bk_test"]
        if script:
            command += ["-v", "apply=" + str(apply).lower(), "-v", "expected_plan_hash=" + plan]
        result = subprocess.run(command, input="set search_path to " + self.schema + ";\n" + text,
                                text=True, capture_output=True)
        return result

    def query(self, text):
        result = self.sql(text)
        self.assertEqual(result.returncode, 0, result.stderr)
        return result.stdout.strip()

    def setUp(self):
        if not CONTAINER.startswith("bk-system-id-cleanup-test"):
            self.fail("Use a dedicated bk-system-id-cleanup-test* container, never an application database")
        self.schema = "test_" + uuid.uuid4().hex
        self.script = (ROOT / "scripts/sql/normalize-system-ids.sql").read_text()
        self.query("""
create schema """ + self.schema + """;
set search_path to """ + self.schema + """;
create table codelist (
 list_name text not null, code text not null, short_name text, description text, system_type text,
 created_by text default 'original', created_date timestamp default now(),
 last_modified_by text, last_modified_date timestamp, primary key(list_name, code)
);
create table process (
 process_id uuid primary key default gen_random_uuid(), data jsonb,
 created_by text default 'original', created_date timestamp default now(), last_modified_by text, last_modified_date timestamp
);
create table dp_process (like process including all);
alter table dp_process rename column process_id to dp_process_id;
create table information_type (like process including all);
alter table information_type rename column process_id to information_type_id;
alter table information_type add column term_id text;
create table system_information (
 id uuid primary key default gen_random_uuid(), system_code text unique, version bigint default 3, data jsonb,
 created_by text default 'original', created_date timestamp default now(), last_modified_by text, last_modified_date timestamp
);
create table audit_version (
 audit_id uuid primary key default gen_random_uuid(), action text default 'UPDATE', table_name text,
 table_id text, time timestamp default now(), user_id text default 'original', data jsonb
);
create sequence system_code_sequence start 101;
insert into codelist(list_name, code, short_name, description, system_type) values
 ('SYSTEM','ERP','ERP name','Contains ERP and M365','APPLICATION'),
 ('SYSTEM','M365','Office','Unchanged','SERVICE'),
 ('SYSTEM','SYSTEM-001','Leading zeros','Unchanged',null),
 ('SYSTEM','SYSTEM-7','Existing standard','Unchanged','SYSTEM'),
 ('TEAM','ERP','Unrelated team','Unchanged',null);
insert into process(data) values
 ('{"name":"ERP","affiliation":{"products":["ERP","M365","ERP","SYSTEM-7"],"disclosureDispatchers":["M365"],"productTeams":["ERP"]},"notes":"ERP M365"}'),
 ('{"name":"Empty","affiliation":{"products":null,"disclosureDispatchers":[]} }'),
 ('{"name":"Missing affiliation"}');
insert into dp_process(data) values ('{"affiliation":{"products":["M365"],"disclosureDispatchers":["ERP"]}}');
insert into information_type(data, term_id) values ('{"orgMaster":"ERP","categories":["ERP"]}', 'ERP');
insert into system_information(system_code, data) values ('ERP','{"notes":"Keep ERP","supplierIds":["ERP"]}');
insert into audit_version(table_name, table_id, data) values
 ('CODELIST','SYSTEM-ERP','{"list":"SYSTEM","code":"ERP","shortName":"ERP name"}'),
 ('CODELIST','SYSTEM-SYSTEM-150','{"list":"SYSTEM","code":"SYSTEM-150"}'),
 ('OTHER','SYSTEM-ERP','{"code":"ERP"}');
""")

    def tearDown(self):
        self.query("drop schema " + self.schema + " cascade;")

    def preview(self):
        result = self.sql(self.script, script=True)
        self.assertEqual(result.returncode, 0, result.stderr)
        match = re.search(r"^PLAN_HASH=([a-f0-9]{32})$", result.stdout, re.M)
        self.assertIsNotNone(match, result.stdout)
        return match.group(1)

    def snapshot(self):
        return self.query("""
select jsonb_build_object(
 'codes',(select jsonb_agg(to_jsonb(c) order by list_name,code) from codelist c),
 'process',(select jsonb_agg(to_jsonb(p) order by process_id) from process p),
 'dp',(select jsonb_agg(to_jsonb(p) order by dp_process_id) from dp_process p),
 'info',(select jsonb_agg(to_jsonb(p) order by information_type_id) from information_type p),
 'system',(select jsonb_agg(to_jsonb(p) order by id) from system_information p),
 'audit',(select jsonb_agg(to_jsonb(p) order by audit_id) from audit_version p),
 'sequence',(select jsonb_build_object('last_value',last_value,'is_called',is_called) from system_code_sequence),
 'log',to_regclass('system_id_migration_log')::text
);
""")

    def test_preview_is_read_only_deterministic_and_does_not_reserve_numbers(self):
        before = self.snapshot()
        self.assertEqual(self.preview(), self.preview())
        self.assertEqual(before, self.snapshot())

    def test_apply_updates_only_system_references_and_preserves_history(self):
        result = self.sql(self.script, script=True, apply=True, plan=self.preview())
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(self.query("select code from codelist where short_name='ERP name';"), "SYSTEM-151")
        self.assertEqual(self.query("select system_type from codelist where code='SYSTEM-151';"), "APPLICATION")
        p = json.loads(self.query("select data from process where data->>'name'='ERP';"))
        self.assertEqual(p["affiliation"]["products"], ["SYSTEM-151", "SYSTEM-152", "SYSTEM-151", "SYSTEM-7"])
        self.assertEqual(p["affiliation"]["disclosureDispatchers"], ["SYSTEM-152"])
        self.assertEqual(p["affiliation"]["productTeams"], ["ERP"])
        self.assertEqual(p["notes"], "ERP M365")
        self.assertEqual(self.query("select data->>'orgMaster' from information_type;"), "SYSTEM-151")
        self.assertEqual(self.query("select term_id from information_type;"), "ERP")
        self.assertEqual(self.query("select data#>>'{affiliation,disclosureDispatchers,0}' from dp_process;"), "SYSTEM-151")
        self.assertEqual(self.query("select system_code || ':' || version from system_information;"), "SYSTEM-151:4")
        self.assertEqual(self.query("select data->>'notes' from system_information;"), "Keep ERP")
        self.assertEqual(self.query("select table_id from audit_version where user_id='original' and data->>'code'='ERP' and table_name='CODELIST';"), "SYSTEM-SYSTEM-151")
        self.assertEqual(self.query("select data->>'code' from audit_version where user_id='original' and table_name='CODELIST' and data->>'code'='ERP';"), "ERP")
        self.assertEqual(self.query("select table_id from audit_version where table_name='OTHER';"), "SYSTEM-ERP")
        self.assertEqual(self.query("select count(*) from system_id_migration_log;"), "3")
        self.assertEqual(self.query("select count(*) from audit_version where user_id='system-id-migration';"), "7")
        self.assertEqual(self.query("select nextval('system_code_sequence');"), "154")
        after = self.snapshot()
        result = self.sql(self.script, script=True, apply=True, plan=self.preview())
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(after, self.snapshot())

    def test_stale_plan_rolls_back_everything(self):
        plan = self.preview()
        self.query("insert into codelist(list_name, code) values ('SYSTEM','NEW_LEGACY');")
        before = self.snapshot()
        self.assertNotEqual(self.sql(self.script, script=True, apply=True, plan=plan).returncode, 0)
        self.assertEqual(before, self.snapshot())

    def test_orphan_and_invalid_json_block_apply(self):
        record_id = self.query("select process_id from process where data->>'name'='ERP';")
        for value in ['{"affiliation":{"products":["MISSING"]}}', '{"affiliation":{"products":"ERP"}}']:
            self.query("update process set data='" + value + "' where process_id='" + record_id + "';")
            before = self.snapshot()
            result = self.sql(self.script, script=True, apply=True, plan=self.preview())
            self.assertNotEqual(result.returncode, 0, result.stdout)
            self.assertEqual(before, self.snapshot())

    def test_apply_without_plan_is_rejected(self):
        before = self.snapshot()
        result = self.sql(self.script, script=True, apply=True)
        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(before, self.snapshot())

    def test_late_failure_rolls_back_rows_history_log_and_sequence(self):
        plan = self.preview()
        before = self.snapshot()
        script = self.script.replace("  COMMIT;", "  SELECT 1/0;\n  COMMIT;")
        self.assertNotEqual(self.sql(script, script=True, apply=True, plan=plan).returncode, 0)
        self.assertEqual(before, self.snapshot())


if __name__ == "__main__":
    unittest.main()
