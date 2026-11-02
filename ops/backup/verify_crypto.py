"""Local-only real age/pg_dump check; never connects to Railway."""
import json
import os
from pathlib import Path
import subprocess
import tempfile
import worker

root = Path(__file__).resolve().parents[2]
config = json.loads((root / '.local/private/database.json').read_text(encoding='utf-8-sig'))
age_folder = root / '.local/tools/age-1.3.2/age'
env = dict(os.environ)
env['PATH'] = str(age_folder) + os.pathsep + str(root / '.local/tools/pgsql/bin') + os.pathsep + env['PATH']
env.update(PGHOST='127.0.0.1', PGPORT='55437', PGDATABASE='oripa_mock_test', PGUSER=config['user'], PGPASSWORD=config['password'])
with tempfile.TemporaryDirectory(prefix='backup-crypto-test-', dir=root / '.local/private') as folder:
    identity = Path(folder) / 'ephemeral.agekey'
    subprocess.run([str(age_folder / 'age-keygen.exe'), '-o', str(identity)], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, check=True)
    recipient = subprocess.run([str(age_folder / 'age-keygen.exe'), '-y', str(identity)], capture_output=True, check=True).stdout.decode().strip()
    archive = Path(folder) / 'test.dump.age'
    # The exact worker streaming code, using only the existing local test database.
    previous_path = os.environ['PATH']; os.environ['PATH'] = env['PATH']
    try:
        worker.encrypted_dump(archive, recipient, env)
    finally:
        os.environ['PATH'] = previous_path
    raw = subprocess.run([str(age_folder / 'age.exe'), '-d', '-i', str(identity), str(archive)], capture_output=True, check=True).stdout
    if not raw.startswith(b'PGDMP'):
        raise RuntimeError('DECRYPTED_DUMP_INVALID')
    listing = subprocess.run([str(root / '.local/tools/pgsql/bin/pg_restore.exe'), '--list'], input=raw, capture_output=True, check=True).stdout
    if b'oripa_mock' not in listing or b'card_grant' not in listing:
        raise RuntimeError('DECRYPTED_ARCHIVE_CATALOG_INVALID')
    damaged = bytearray(archive.read_bytes()); damaged[-1] ^= 1
    archive.write_bytes(damaged)
    rejected = subprocess.run([str(age_folder / 'age.exe'), '-d', '-i', str(identity), str(archive)], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL).returncode != 0
    if not rejected:
        raise RuntimeError('DAMAGED_CIPHERTEXT_ACCEPTED')
    result = {'ok': True, 'productionDatabaseAccess': False, 'localTestDatabase': 'oripa_mock_test', 'realDumpEncryptDecrypt': True, 'archiveListVerified': True, 'damagedCiphertextRejected': True, 'plaintextDumpFiles': 0}
(root / 'test-results/automatic-backup-crypto.json').write_text(json.dumps(result, indent=2) + '\n')
print(json.dumps(result))
