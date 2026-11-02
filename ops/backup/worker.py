"""Single-run private PostgreSQL -> age ciphertext -> private S3 backup.

No plaintext dump, database restore, account creation, or raw error logging.
"""
import datetime as dt
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import urllib.parse
import urllib.request
import uuid

ROOT = 'oripa/production/backups/v1/'
PRODUCER = 'ORIPA_AGE_BACKUP_V1'
UTC = dt.timezone.utc


class BackupError(Exception):
    pass


def required(env, name):
    value = env.get(name, '').strip()
    if not value or '\n' in value or '\r' in value:
        raise BackupError('CONFIGURATION_INCOMPLETE')
    return value


def settings(env):
    host = required(env, 'PGHOST')
    if not re.fullmatch(r'[a-z0-9-]+\.railway\.internal', host):
        raise BackupError('PRIVATE_DATABASE_HOST_REQUIRED')
    if required(env, 'PGDATABASE') != 'oripa_mock_public':
        raise BackupError('UNEXPECTED_DATABASE')
    required(env, 'PGUSER'); required(env, 'PGPASSWORD')
    recipient = required(env, 'BACKUP_AGE_RECIPIENT')
    if not re.fullmatch(r'age1[023456789acdefghjklmnpqrstuvwxyz]{58}', recipient):
        raise BackupError('AGE_PUBLIC_RECIPIENT_REQUIRED')
    endpoint = urllib.parse.urlsplit(required(env, 'BACKUP_S3_ENDPOINT'))
    if endpoint.scheme != 'https' or not endpoint.hostname or endpoint.username or endpoint.password or endpoint.query or endpoint.fragment or endpoint.path not in ('', '/'):
        raise BackupError('HTTPS_STORAGE_ENDPOINT_REQUIRED')
    for name in ('BACKUP_S3_BUCKET', 'BACKUP_S3_ACCESS_KEY_ID', 'BACKUP_S3_SECRET_ACCESS_KEY'):
        required(env, name)
    heartbeat = env.get('BACKUP_HEARTBEAT_URL', '').strip()
    if heartbeat:
        u = urllib.parse.urlsplit(heartbeat)
        if u.scheme != 'https' or u.hostname not in ('incidents.betterstack.com', 'uptime.betterstack.com') or u.username or u.password or u.port or u.query or u.fragment or not re.fullmatch(r'/api/v1/heartbeat/[A-Za-z0-9_-]+', u.path):
            raise BackupError('INVALID_HEARTBEAT_URL')
    return {'recipient': recipient, 'endpoint': endpoint.geturl(), 'bucket': env['BACKUP_S3_BUCKET'], 'heartbeat': heartbeat, 'prune': env.get('BACKUP_PRUNE_AFTER_VERIFIED_RESTORE') == 'true'}


def sha_file(path):
    digest = hashlib.sha256()
    with open(path, 'rb') as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b''):
            digest.update(block)
    return digest.hexdigest()


def encrypted_dump(path, recipient, env, timeout=600):
    # pg_dump sees credentials only through its private child environment.
    child_env = {k: v for k, v in env.items() if k.startswith('PG') or k in ('PATH', 'SYSTEMROOT', 'TEMP', 'TMP')}
    child_env['PGOPTIONS'] = '-c default_transaction_read_only=on'
    child_env['PGCONNECT_TIMEOUT'] = '15'
    dump = age = None
    try:
        with open(path, 'xb') as encrypted:
            dump = subprocess.Popen(['pg_dump', '--format=custom', '--no-owner', '--no-acl', '--lock-wait-timeout=10000'], stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, env=child_env)
            age = subprocess.Popen(['age', '--encrypt', '--recipient', recipient], stdin=dump.stdout, stdout=encrypted, stderr=subprocess.DEVNULL)
            dump.stdout.close()
            age.wait(timeout=timeout)
            dump.wait(timeout=15)
            if dump.returncode or age.returncode:
                raise BackupError('DUMP_OR_ENCRYPTION_FAILED')
        if path.stat().st_size < 100 or path.stat().st_size > 512 * 1024 * 1024:
            raise BackupError('ARCHIVE_SIZE_INVALID')
        with open(path, 'rb') as stream:
            if stream.read(22) != b'age-encryption.org/v1\n':
                raise BackupError('ENCRYPTED_ARCHIVE_REQUIRED')
    except subprocess.TimeoutExpired:
        raise BackupError('DUMP_TIMEOUT') from None
    finally:
        for child in (age, dump):
            if child is not None and child.poll() is None:
                child.kill(); child.wait()


def verify_object(s3, bucket, key, expected_hash, expected_bytes):
    response = s3.get_object(Bucket=bucket, Key=key)
    stream = response['Body']
    digest = hashlib.sha256(); size = 0
    try:
        for block in iter(lambda: stream.read(1024 * 1024), b''):
            digest.update(block); size += len(block)
            if size > expected_bytes:
                raise BackupError('STORAGE_READBACK_MISMATCH')
    finally:
        stream.close()
    if size != expected_bytes or digest.hexdigest() != expected_hash:
        raise BackupError('STORAGE_READBACK_MISMATCH')


def save(s3, config, path, now):
    digest = sha_file(path); size = path.stat().st_size
    run = uuid.uuid4().hex
    kst = now.astimezone(dt.timezone(dt.timedelta(hours=9)))
    tiers = ['daily'] + (['weekly'] if kst.weekday() == 6 else [])
    saved = []
    for tier in tiers:
        key = ROOT + tier + '/' + now.strftime('%Y%m%dT%H%M%SZ') + '-' + run + '.dump.age'
        with open(path, 'rb') as body:
            s3.put_object(Bucket=config['bucket'], Key=key, Body=body, ContentType='application/octet-stream', Metadata={'producer': PRODUCER, 'sha256': digest})
        verify_object(s3, config['bucket'], key, digest, size)
        manifest = {'producer': PRODUCER, 'database': 'oripa_mock_public', 'createdAt': now.isoformat(), 'tier': tier, 'objectKey': key, 'cipherSha256': digest, 'cipherBytes': size, 'recipientSha256': hashlib.sha256(config['recipient'].encode()).hexdigest(), 'readbackVerified': True}
        encoded = json.dumps(manifest, sort_keys=True).encode()
        manifest_key = key + '.json'
        s3.put_object(Bucket=config['bucket'], Key=manifest_key, Body=encoded, ContentType='application/json')
        verify_object(s3, config['bucket'], manifest_key, hashlib.sha256(encoded).hexdigest(), len(encoded))
        saved.append(manifest_key)
    return {'cipherSha256': digest, 'cipherBytes': size, 'manifestKeys': saved}


def prune(s3, bucket, now):
    """Only this producer's dated, verified archives. Enabled after restore drill."""
    deleted = 0
    pattern = re.compile(re.escape(ROOT) + r'(daily|weekly)/(\d{8}T\d{6}Z)-[a-f0-9]{32}\.dump\.age\.json')
    for page in s3.get_paginator('list_objects_v2').paginate(Bucket=bucket, Prefix=ROOT):
        for obj in page.get('Contents', []):
            key = obj['Key']; match = pattern.fullmatch(key)
            if not match or obj.get('Size', 0) > 8192:
                continue
            created = dt.datetime.strptime(match[2], '%Y%m%dT%H%M%SZ').replace(tzinfo=UTC)
            keep = 14 if match[1] == 'daily' else 56
            if now - created < dt.timedelta(days=keep):
                continue
            body = s3.get_object(Bucket=bucket, Key=key)['Body']
            try:
                manifest = json.loads(body.read(8193))
            except (ValueError, UnicodeError):
                continue
            finally:
                body.close()
            if manifest.get('producer') != PRODUCER or manifest.get('objectKey') != key[:-5] or manifest.get('tier') != match[1] or manifest.get('readbackVerified') is not True or manifest.get('database') != 'oripa_mock_public':
                continue
            s3.delete_object(Bucket=bucket, Key=key[:-5])
            s3.delete_object(Bucket=bucket, Key=key)
            deleted += 1
    return deleted


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


def heartbeat(url, failed=False):
    if not url:
        return 'NOT_CONFIGURED'
    opener = urllib.request.build_opener(NoRedirect())
    try:
        with opener.open(url + ('/fail' if failed else ''), timeout=15) as response:
            if response.status != 200:
                raise BackupError('HEARTBEAT_FAILED')
    except Exception:
        raise BackupError('HEARTBEAT_FAILED') from None
    return 'FAILURE_REPORTED' if failed else 'SUCCESS_REPORTED'


def execute(env, s3, dump=encrypted_dump, ping=heartbeat, now=None):
    config = settings(env)
    now = now or dt.datetime.now(UTC)
    try:
        # Only the ciphertext touches an ephemeral local file. Private key absent.
        with tempfile.TemporaryDirectory(prefix='oripa-encrypted-backup-') as folder:
            path = Path(folder) / 'snapshot.dump.age'
            dump(path, config['recipient'], env)
            report = save(s3, config, path, now)
        report['prunedArchives'] = prune(s3, config['bucket'], now) if config['prune'] else 0
        report['retention'] = '14_DAILY_8_WEEKLY' if config['prune'] else 'DISABLED_UNTIL_VERIFIED_RESTORE'
        report['heartbeat'] = ping(config['heartbeat'])
        report['ok'] = True
        return report
    except Exception:
        try:
            ping(config['heartbeat'], failed=True)
        except Exception:
            pass
        raise


def main():
    os.umask(0o077)
    try:
        config = settings(os.environ)
        import boto3
        from botocore.config import Config
        s3 = boto3.client('s3', endpoint_url=config['endpoint'], region_name=os.environ.get('BACKUP_S3_REGION', 'auto'), aws_access_key_id=os.environ['BACKUP_S3_ACCESS_KEY_ID'], aws_secret_access_key=os.environ['BACKUP_S3_SECRET_ACCESS_KEY'], config=Config(signature_version='s3v4', s3={'addressing_style': os.environ.get('BACKUP_S3_ADDRESSING_STYLE', 'virtual')}, connect_timeout=15, read_timeout=60, retries={'max_attempts': 2}))
        print(json.dumps(execute(os.environ, s3), sort_keys=True))
        return 0
    except Exception as error:
        # Provider/DB exceptions can contain credentials, URLs, or row contents.
        code = str(error) if isinstance(error, BackupError) else 'BACKUP_FAILED'
        print(json.dumps({'ok': False, 'code': code}))
        return 1


if __name__ == '__main__':
    raise SystemExit(main())
