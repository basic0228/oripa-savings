import datetime as dt
import io
import json
from pathlib import Path
import tempfile
import unittest

import worker as w


ENV = {'PGHOST': 'postgres.railway.internal', 'PGDATABASE': 'oripa_mock_public', 'PGUSER': 'fixture', 'PGPASSWORD': 'NEVER_PRINT_THIS', 'BACKUP_AGE_RECIPIENT': 'age1' + 'q' * 58, 'BACKUP_S3_ENDPOINT': 'https://storage.example.invalid', 'BACKUP_S3_BUCKET': 'fixture', 'BACKUP_S3_ACCESS_KEY_ID': 'fixture', 'BACKUP_S3_SECRET_ACCESS_KEY': 'NEVER_PRINT_THIS', 'BACKUP_HEARTBEAT_URL': 'https://incidents.betterstack.com/api/v1/heartbeat/fixture'}
NOW = dt.datetime(2026, 11, 1, 18, tzinfo=w.UTC)  # Monday 03:00 KST


class Store:
    def __init__(self):
        self.objects = {}; self.deleted = []; self.corrupt = False; self.puts = 0; self.fail_at = 0

    def put_object(self, Bucket, Key, Body, **kwargs):
        self.puts += 1
        if self.fail_at == self.puts:
            raise RuntimeError('sensitive provider body NEVER_PRINT_THIS')
        self.objects[Key] = Body.read() if hasattr(Body, 'read') else Body

    def get_object(self, Bucket, Key):
        body = self.objects[Key]
        if self.corrupt:
            body = body + b'X'
        return {'Body': io.BytesIO(body)}

    def delete_object(self, Bucket, Key):
        self.deleted.append(Key); self.objects.pop(Key, None)

    def get_paginator(self, name):
        assert name == 'list_objects_v2'
        return self

    def paginate(self, **kwargs):
        yield {'Contents': [{'Key': k, 'Size': len(v)} for k, v in self.objects.copy().items()]}


def fixture_dump(path, recipient, env):
    path.write_bytes(b'age-encryption.org/v1\n' + b'ENCRYPTED-FIXTURE' * 20)


class BackupTests(unittest.TestCase):
    def run_backup(self, store=None, now=NOW, env=None, dump=fixture_dump):
        events = []
        result = w.execute(env or ENV, store or Store(), dump=dump, ping=lambda url, failed=False: events.append(failed) or ('FAILURE' if failed else 'SUCCESS'), now=now)
        return result, events

    def test_daily_ciphertext_and_manifest_are_read_back_before_success(self):
        store = Store(); result, events = self.run_backup(store)
        self.assertTrue(result['ok']); self.assertEqual(events, [False]); self.assertEqual(store.puts, 2)
        self.assertEqual(result['retention'], 'DISABLED_UNTIL_VERIFIED_RESTORE')

    def test_weekly_follows_korean_sunday_not_utc_sunday(self):
        sunday_kst = dt.datetime(2026, 10, 31, 18, tzinfo=w.UTC)
        result, events = self.run_backup(now=sunday_kst)
        self.assertEqual(len(result['manifestKeys']), 2); self.assertEqual(events, [False])
        self.assertIn('/weekly/', result['manifestKeys'][1])

    def test_storage_corruption_never_emits_success(self):
        store = Store(); store.corrupt = True; events = []
        with self.assertRaisesRegex(w.BackupError, 'STORAGE_READBACK_MISMATCH'):
            w.execute(ENV, store, dump=fixture_dump, ping=lambda url, failed=False: events.append(failed), now=NOW)
        self.assertEqual(events, [True])

    def test_partial_manifest_upload_never_emits_success(self):
        store = Store(); store.fail_at = 2; events = []
        with self.assertRaises(RuntimeError):
            w.execute(ENV, store, dump=fixture_dump, ping=lambda url, failed=False: events.append(failed), now=NOW)
        self.assertEqual(events, [True])

    def test_failed_dump_never_uploads(self):
        store = Store(); events = []
        def fail(*args):
            raise w.BackupError('DUMP_OR_ENCRYPTION_FAILED')
        with self.assertRaises(w.BackupError):
            w.execute(ENV, store, dump=fail, ping=lambda url, failed=False: events.append(failed), now=NOW)
        self.assertEqual(store.puts, 0); self.assertEqual(events, [True])

    def test_failed_success_heartbeat_is_not_reported_as_backup_success(self):
        events = []
        def fail(url, failed=False):
            events.append(failed)
            raise w.BackupError('HEARTBEAT_FAILED')
        with self.assertRaises(w.BackupError):
            w.execute(ENV, Store(), dump=fixture_dump, ping=fail, now=NOW)
        self.assertEqual(events, [False, True])

    def test_public_or_other_database_targets_rejected(self):
        for change in ({'PGHOST': 'localhost'}, {'PGHOST': 'public.example.invalid'}, {'PGDATABASE': 'postgres'}):
            with self.subTest(change=change), self.assertRaises(w.BackupError):
                w.settings({**ENV, **change})

    def test_private_key_and_insecure_storage_rejected(self):
        for change in ({'BACKUP_AGE_RECIPIENT': 'AGE-SECRET-KEY-1SECRET'}, {'BACKUP_S3_ENDPOINT': 'http://storage.example.invalid'}, {'BACKUP_S3_ENDPOINT': 'https://user:secret@storage.example.invalid'}):
            with self.subTest(change=change), self.assertRaises(w.BackupError):
                w.settings({**ENV, **change})

    def test_heartbeat_never_targets_arbitrary_hosts_or_redirect_urls(self):
        for url in ('https://evil.example.invalid/api/v1/heartbeat/a', 'https://incidents.betterstack.com/api/v1/heartbeat/a?secret=b', 'https://user:secret@incidents.betterstack.com/api/v1/heartbeat/a'):
            with self.subTest(url=url), self.assertRaises(w.BackupError):
                w.settings({**ENV, 'BACKUP_HEARTBEAT_URL': url})

    def test_retention_keeps_new_backups_and_ignores_foreign_objects(self):
        store = Store(); result, _ = self.run_backup(store)
        foreign = w.ROOT + 'daily/20200101T000000Z-' + 'a' * 32 + '.dump.age.json'
        store.objects[foreign] = b'{"producer":"someone-else"}'
        store.objects['unrelated/object'] = b'untouched'
        self.assertEqual(w.prune(store, 'fixture', NOW + dt.timedelta(days=13)), 0)
        self.assertEqual(w.prune(store, 'fixture', NOW + dt.timedelta(days=15)), 1)
        self.assertIn(foreign, store.objects); self.assertIn('unrelated/object', store.objects)
        self.assertEqual(len(store.deleted), 2)

    def test_weekly_archives_survive_daily_retention(self):
        store = Store(); sunday = dt.datetime(2026, 10, 31, 18, tzinfo=w.UTC)
        self.run_backup(store, now=sunday)
        self.assertEqual(w.prune(store, 'fixture', sunday + dt.timedelta(days=15)), 1)
        self.assertEqual(w.prune(store, 'fixture', sunday + dt.timedelta(days=55)), 0)
        self.assertEqual(w.prune(store, 'fixture', sunday + dt.timedelta(days=56)), 1)

    def test_encrypted_temporary_file_is_removed_on_failure(self):
        paths = []
        def dump(path, recipient, env):
            paths.append(path); fixture_dump(path, recipient, env)
        store = Store(); store.fail_at = 1
        with self.assertRaises(RuntimeError):
            self.run_backup(store, dump=dump)
        self.assertFalse(paths[0].exists())


if __name__ == '__main__':
    unittest.main()
