import importlib.util
import io
import json
import os
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / 'scripts'))
import disposable_postgres_runner as runner


class DisposableRunnerTests(unittest.TestCase):
    def test_folder_guard_rejects_existing_clusters_and_non_uuid(self):
        root = Path('fixture-root').resolve()
        for folder, run_id in ((root / '.local/postgres-data', 'a' * 32),
                               (root / '.local/private', 'a' * 32),
                               (root / '.local' / (runner.PREFIX + 'x'), 'x')):
            with self.assertRaises(runner.secure.SafeError): runner.owned_folder(root, folder, run_id)

    def test_database_commands_use_only_separate_port_and_ephemeral_password(self):
        driver = runner.IsolatedNative(Path('root'), Path('run'), 'OWNER_CANARY', 'APP_CANARY')
        calls = []
        driver.native = lambda args, env, data=None, **kwargs: calls.append((args, env, data)) or 'ok'
        driver.sql('SELECT 1', runner.secure.target_name('a' * 32), True)
        args, env, data = calls[0]
        self.assertEqual(args[args.index('-p') + 1], '55438')
        self.assertNotIn('APP_CANARY', str(args)); self.assertEqual(env['PGPASSWORD'], 'APP_CANARY')
        self.assertNotIn('OWNER_CANARY', str(env))
        for database in ('oripa_mock_dev', 'oripa_mock_test', 'oripa_mock_public'):
            with self.assertRaises(runner.secure.SafeError): driver.sql('SELECT 1', database)

    def test_maven_has_only_temporary_credentials_and_local_random_port(self):
        driver = runner.IsolatedNative(Path(r'C:\fixture'), Path(r'C:\test folder'), 'OWNER_CANARY', 'APP_CANARY')
        calls = []
        driver.native = lambda args, env, **kwargs: calls.append((args, env)) or ''
        driver.tests(runner.secure.target_name('a' * 32))
        args, env = calls[0]
        self.assertIn('127.0.0.1:55438/oripa_mock_test_run_', env['ORIPA_TEST_DB_URL'])
        self.assertEqual(env['SERVER_PORT'], '0'); self.assertEqual(env['ORIPA_DB_PASSWORD'], 'APP_CANARY')
        self.assertNotIn('OWNER_CANARY', str(env)); self.assertNotIn('APP_CANARY', str(args))
        self.assertEqual(env['ORIPA_KFTC_BANK_LINK_ENABLED'], 'false')

    def test_diagnostics_contain_only_exception_types_and_source_frames(self):
        driver = runner.IsolatedNative(Path('root'), Path('run'), 'OWNER_CANARY', 'APP_CANARY')
        driver.native = lambda *args, **kwargs: 'Caused by: java.lang.IllegalStateException: APP_CANARY\n\tat local.oripa.Example.method(Example.java:9)\n'
        driver.tests(runner.secure.target_name('a' * 32))
        self.assertEqual(driver.failure_details, ['java.lang.IllegalStateException', 'local.oripa.Example.method(Example.java:9)'])
        self.assertNotIn('CANARY', str(driver.failure_details))

    def test_pending_failed_cleanup_blocks_new_cluster(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp); (root / 'test-results').mkdir()
            path = root / 'test-results/disposable-postgres-fixture.json'
            path.write_text(json.dumps({'mode': 'ACTUAL_DISPOSABLE_POSTGRES', 'cleanup': 'MANUAL_REVIEW_REQUIRED'}))
            with self.assertRaises(runner.secure.SafeError): runner.previous_runs(root)
            path.write_text(json.dumps({'mode': 'ACTUAL_DISPOSABLE_POSTGRES', 'cleanup': 'REMOVED'}))
            runner.previous_runs(root)

    def test_plaintext_scanner_covers_boundary(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / 'log'; path.write_bytes(b'x' * (1024 * 1024 - 3) + b'CANARY')
            self.assertEqual(runner.plaintext_count(Path(tmp), ['CANARY', 'absent']), 1)

    def run_fake(self, fail_at=None):
        with tempfile.TemporaryDirectory(prefix='oripa-disposable-tests-') as tmp:
            root = Path(tmp); (root / '.local').mkdir(); (root / 'test-results').mkdir()
            (root / 'backend/src').mkdir(parents=True); (root / 'backend/pom.xml').write_text('fixture')
            (root / 'dist-server').mkdir(); (root / 'dist-server/index.html').write_text('preserved')
            events = []; original = runner.IsolatedNative

            class Fake(original):
                def restrict_acl(self): events.append('acl')
                def native(self, args, env, data=None, **kwargs):
                    if any('initdb.exe' in str(arg) for arg in args):
                        events.append('initdb')
                        self.assert_bootstrap_file = list(self.folder.glob('*.tmp')) != []
                        if fail_at == 'initdb': raise runner.secure.SafeError('LOCAL_PROCESS_FAILED')
                        self.data.mkdir(); (self.data / 'pg_hba.conf').write_text('host all all 127.0.0.1/32 scram-sha-256\n')
                        (self.data / 'postgresql.conf').write_text('')
                    return ''
                def ctl(self, action):
                    events.append(action)
                    if action == 'start':
                        (self.data / 'postmaster.pid').write_text('12345\n' + str(self.data) + '\n1\n55438\n\n127.0.0.1\n')
                    elif action == 'stop': (self.data / 'postmaster.pid').unlink()
                def check_owner(self):
                    events.append('identity')
                    if fail_at == 'identity': raise runner.secure.SafeError('CLUSTER_IDENTITY_MISMATCH')
                    return 'fixture-system-id'
                def sql(self, statement, *args, **kwargs): events.append('sql'); return '17.11'

            def execute(root, folder, driver, run_id, checkpoint):
                events.append('tests')
                self.assertFalse((folder / 'initdb-password.tmp').exists())
                result = dict(ok=fail_at != 'tests', actualDbTestsExecuted=False, cleanup='REMOVED')
                checkpoint(result); return result

            with patch.object(runner, 'available_port'), patch.object(runner, 'IsolatedNative', Fake), patch.object(runner.secure, 'execute', execute), patch('sys.stdout', new_callable=io.StringIO):
                result = runner.run(root)
            self.assertEqual(result['cleanup'], 'REMOVED')
            self.assertEqual(list((root / '.local').iterdir()), [])
            self.assertEqual((root / 'dist-server/index.html').read_text(), 'preserved')
            self.assertTrue(result['sourcePreserved']); self.assertFalse(result['existingDatabaseAccess'])
            report = next((root / 'test-results').glob('*.json')).read_text()
            self.assertNotIn('CANARY', report)
            return result, events

    def test_success_stops_and_removes_only_new_cluster(self):
        result, events = self.run_fake()
        self.assertTrue(result['ok']); self.assertEqual(events[0:2], ['acl', 'initdb'])
        self.assertIn('tests', events); self.assertEqual(events[-1], 'stop')

    def test_initdb_failure_removes_secret_and_never_starts(self):
        result, events = self.run_fake('initdb')
        self.assertFalse(result['ok']); self.assertNotIn('start', events); self.assertNotIn('tests', events)

    def test_identity_mismatch_stops_only_new_server_before_any_role_or_tests(self):
        result, events = self.run_fake('identity')
        self.assertFalse(result['ok']); self.assertNotIn('sql', events); self.assertNotIn('tests', events)
        self.assertEqual(events[-1], 'stop')

    def test_test_failure_still_stops_and_removes_cluster(self):
        result, events = self.run_fake('tests')
        self.assertFalse(result['ok']); self.assertEqual(events[-1], 'stop')

    def test_acl_changes_only_owned_new_folder(self):
        driver = runner.IsolatedNative(Path('root'), Path('run'), 'fixture-owner', 'fixture-app')
        calls = []
        driver.native = lambda args, env, **kwargs: calls.append((args, env)) or 'ACL_RESTRICTED\n'
        with patch.dict(os.environ, {'SystemRoot': r'C:\Windows'}): driver.restrict_acl()
        args, env = calls[0]
        self.assertIn('Set-Acl -LiteralPath $p', args[-1])
        self.assertEqual(env['ORIPA_DISPOSABLE_FOLDER'], 'run')
        self.assertNotIn('fixture-owner', str(args)); self.assertNotIn('fixture-app', str(env))

    def test_pid_guard_rejects_another_directory_or_port(self):
        with tempfile.TemporaryDirectory() as tmp:
            driver = runner.IsolatedNative(Path(tmp), Path(tmp) / 'new', 'fixture', 'fixture')
            driver.data.mkdir(parents=True)
            path = driver.data / 'postmaster.pid'
            path.write_text('123\nother\n1\n55437\n\n127.0.0.1\n')
            with self.assertRaises(runner.secure.SafeError): driver.pid_identity()

    def test_daemon_control_does_not_inherit_capture_pipes(self):
        with tempfile.TemporaryDirectory() as tmp:
            folder = Path(tmp)
            driver = runner.IsolatedNative(folder, folder, 'OWNER_CANARY', 'APP_CANARY')
            with patch.object(runner.subprocess, 'run') as execute:
                execute.return_value.returncode = 0
                driver.ctl('start')
                args, kwargs = execute.call_args
                self.assertNotEqual(kwargs['stdout'], runner.subprocess.PIPE)
                self.assertNotEqual(kwargs['stderr'], runner.subprocess.PIPE)
                self.assertEqual(kwargs['timeout'], 45)
                self.assertNotIn('CANARY', str(args)); self.assertNotIn('CANARY', str(kwargs['env']))

    def test_identity_query_uses_host_not_inet_text_with_network_mask(self):
        folder = Path('fixture').resolve()
        driver = runner.IsolatedNative(folder, folder, 'fixture', 'fixture')
        calls = []
        row = dict(role='oripa_owner', database='postgres', directory=str(driver.data), port='55438', address='127.0.0.1', systemId='fixture')
        driver.sql = lambda query: calls.append(query) or json.dumps(row)
        self.assertEqual(driver.check_owner(), 'fixture')
        self.assertIn('host(inet_server_addr())', calls[0])
        row['address'] = '127.0.0.2'
        with self.assertRaises(runner.secure.SafeError): driver.check_owner()

    def test_build_accepts_profile_cache_created_before_prepare(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp); src = root / 'backend/src/test/java/local/oripa'
            src.mkdir(parents=True)
            for i in range(19): (src / ('Fixture' + str(i) + 'Test.java')).write_text('@EnabledIfEnvironmentVariable ORIPA_TEST_DB_URL oripa_mock_test')
            (root / 'backend/pom.xml').write_text('<project xmlns="http://maven.apache.org/POM/4.0.0"><build><plugins/></build></project>')
            (root / 'dist-server').mkdir(); (root / 'dist-server/index.html').write_text('fixture')
            folder = root / 'run'; home = folder / 'home'; home.mkdir(parents=True)
            (home / 'cache.txt').write_text('runtime cache')
            metadata = runner.secure.prepare(root, folder, runner.secure.target_name('a' * 32))
            self.assertEqual(len(metadata['classes']), 19)
            self.assertEqual((home / 'cache.txt').read_text(), 'runtime cache')

    def test_database_identity_casts_postgres_oid_to_json_integer(self):
        driver = runner.IsolatedNative(Path('root'), Path('run'), 'fixture', 'fixture')
        calls = []
        driver.sql = lambda query: calls.append(query) or '{"oid":123,"owner":"oripa_app","marker":null}'
        self.assertEqual(driver.identity(runner.secure.target_name('a' * 32))['oid'], 123)
        self.assertIn("'oid',oid::bigint", calls[0])


if __name__ == '__main__': unittest.main()
