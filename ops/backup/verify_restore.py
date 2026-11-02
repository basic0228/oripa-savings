"""Read this task's newest S3 backup; restore only to a new local temporary DB."""
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import uuid

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / '.local/ops-python'))
import boto3
from botocore.config import Config
import worker


def native(args, data=None, env=None):
    result = subprocess.run([str(a) for a in args], input=data, stdout=subprocess.PIPE, stderr=subprocess.PIPE, env=env, timeout=180)
    if result.returncode:
        raise worker.BackupError('OWNED_RESTORE_PROCESS_FAILED')
    return result.stdout


def main():
    report = {'ok': False, 'productionDatabaseWrites': 0, 'productionDatabaseConnection': False, 'plaintextDumpFiles': 0, 'temporaryDatabaseRemoved': False}
    database = None; created = False; local = None
    pg = ROOT / '.local/tools/pgsql/bin'
    def sql(text, target='postgres', owner=True):
        role = local['owner'] if owner else local['user']
        env = {**os.environ, 'PGPASSWORD': local['ownerPassword'] if owner else local['password']}
        return native([pg / 'psql.exe', '-X', '-q', '-A', '-t', '-h', '127.0.0.1', '-p', '55437', '-U', role, '-d', target, '-v', 'ON_ERROR_STOP=1'], text.encode(), env).decode().strip()
    try:
        cli = ROOT / '.npm-cache/_npx/ae494ffcf6d5e7b1/node_modules/@railway/cli/bin/railway.js'
        # Authenticated CLI output stays in this process. No tokens/files copied.
        variables = json.loads(native(['node', cli, 'variables', '--project', 'c1c801cb-29c7-4558-a2c0-a41db9af4457', '--environment', '5bc60a02-c262-4237-a7be-24b7eb0577bf', '--service', '91fe0b0a-8fad-47d8-b115-c8c7b46eb818', '--json']))
        config = worker.settings(variables)
        s3 = boto3.client('s3', endpoint_url=config['endpoint'], region_name=variables.get('BACKUP_S3_REGION', 'auto'), aws_access_key_id=variables['BACKUP_S3_ACCESS_KEY_ID'], aws_secret_access_key=variables['BACKUP_S3_SECRET_ACCESS_KEY'], config=Config(signature_version='s3v4', s3={'addressing_style': 'virtual'}, connect_timeout=15, read_timeout=60))
        manifests = []
        for page in s3.get_paginator('list_objects_v2').paginate(Bucket=config['bucket'], Prefix=worker.ROOT + 'daily/'):
            manifests += [obj['Key'] for obj in page.get('Contents', []) if re.fullmatch(re.escape(worker.ROOT) + r'daily/\d{8}T\d{6}Z-[a-f0-9]{32}\.dump\.age\.json', obj['Key'])]
        if not manifests:
            raise worker.BackupError('NO_COMPLETED_BACKUP')
        key = sorted(manifests)[-1]
        stream = s3.get_object(Bucket=config['bucket'], Key=key)['Body']
        try:
            manifest = json.loads(stream.read(8193))
        finally:
            stream.close()
        if manifest.get('producer') != worker.PRODUCER or manifest.get('database') != 'oripa_mock_public' or manifest.get('objectKey') != key[:-5] or manifest.get('readbackVerified') is not True:
            raise worker.BackupError('INVALID_COMPLETED_MANIFEST')
        folder = ROOT / '.local/private/automatic-backup-recovery-20261102'
        archive = folder / (Path(manifest['objectKey']).name)
        stream = s3.get_object(Bucket=config['bucket'], Key=manifest['objectKey'])['Body']
        digest = hashlib.sha256(); size = 0
        try:
            with archive.open('xb') as output:
                for block in iter(lambda: stream.read(1024 * 1024), b''):
                    size += len(block)
                    if size > 512 * 1024 * 1024:
                        raise worker.BackupError('RESTORE_ARCHIVE_TOO_LARGE')
                    digest.update(block); output.write(block)
        finally:
            stream.close()
        if size != manifest['cipherBytes'] or digest.hexdigest() != manifest['cipherSha256']:
            raise worker.BackupError('SAVED_BACKUP_HASH_MISMATCH')
        raw = native([ROOT / '.local/tools/age-1.3.2/age/age.exe', '-d', '-i', folder / 'identity.agekey', archive])
        if not raw.startswith(b'PGDMP'):
            raise worker.BackupError('DECRYPTED_ARCHIVE_INVALID')
        local = json.loads((ROOT / '.local/private/database.json').read_text(encoding='utf-8-sig'))
        if any(not re.fullmatch(r'[a-z_][a-z0-9_]*', local[k]) for k in ('owner', 'user')):
            raise worker.BackupError('INVALID_LOCAL_ROLE')
        database = 'oripa_restore_backup_' + uuid.uuid4().hex
        if not re.fullmatch(r'oripa_restore_backup_[a-f0-9]{32}', database) or sql("SELECT count(*) FROM pg_database WHERE datname='" + database + "'") != '0':
            raise worker.BackupError('RESTORE_TARGET_COLLISION')
        native([pg / 'createdb.exe', '-h', '127.0.0.1', '-p', '55437', '-U', local['owner'], '-O', local['user'], database], env={**os.environ, 'PGPASSWORD': local['ownerPassword']}); created = True
        sql('REVOKE CONNECT ON DATABASE ' + database + ' FROM PUBLIC')
        native([pg / 'pg_restore.exe', '--no-owner', '--no-acl', '--exit-on-error', '-h', '127.0.0.1', '-p', '55437', '-U', local['user'], '-d', database], raw, {**os.environ, 'PGPASSWORD': local['password']})
        counts = json.loads(sql("SELECT json_build_object('members',(SELECT count(*) FROM oripa_mock.app_user),'openings',(SELECT count(*) FROM oripa_mock.opening),'transfers',(SELECT count(*) FROM oripa_mock.transfer),'draws',(SELECT count(*) FROM oripa_mock.card_draw_result),'grants',(SELECT count(*) FROM oripa_mock.card_grant),'invalidForeignKeys',(SELECT count(*) FROM pg_constraint c JOIN pg_namespace n ON n.oid=c.connamespace WHERE c.contype='f' AND NOT c.convalidated AND n.nspname='oripa_mock'),'flywayVersion',(SELECT max(version::int) FROM public.flyway_schema_history WHERE success))", database, False))
        audit = json.loads(sql("SELECT row_to_json(a) FROM (SELECT preserved_core_tables,core_unchanged,active_plans,grouped_source_packs,uniform_source_packs FROM oripa_mock.collection_policy_release_audit WHERE release_code='collection-policy-v1')a", database, False))
        if counts['invalidForeignKeys'] or counts['flywayVersion'] != 11 or audit != {'preserved_core_tables': 23, 'core_unchanged': True, 'active_plans': 3, 'grouped_source_packs': 80, 'uniform_source_packs': 41}:
            raise worker.BackupError('RESTORED_POLICY_OR_FOREIGN_KEYS_INVALID')
        report.update(ok=True, manifestKey=key, cipherSha256=digest.hexdigest(), cipherBytes=size, localEncryptedArchive=str(archive), counts=counts, policyAudit=audit, recoveryKeyUploaded=False)
    except Exception as error:
        report['code'] = str(error) if isinstance(error, worker.BackupError) else 'BACKUP_RESTORE_VERIFICATION_FAILED'
    finally:
        if created and re.fullmatch(r'oripa_restore_backup_[a-f0-9]{32}', database):
            try:
                native([pg / 'dropdb.exe', '-h', '127.0.0.1', '-p', '55437', '-U', local['owner'], database], env={**os.environ, 'PGPASSWORD': local['ownerPassword']})
                report['temporaryDatabaseRemoved'] = True
            except Exception:
                report['ok'] = False; report['code'] = 'TEMPORARY_RESTORE_CLEANUP_FAILED'
        (ROOT / 'test-results/automatic-backup-restore.json').write_text(json.dumps(report, indent=2) + '\n')
    print(json.dumps(report, indent=2))
    return 0 if report['ok'] else 1


if __name__ == '__main__':
    raise SystemExit(main())
