"""Disposable real PostgreSQL tests. Never reads existing DBs or credentials.

The only cluster this runner can start/stop is its own newly created UUID folder.
SCRAM credentials are generated per run; initdb's plaintext file exists briefly
under a current-user-only ACL. No trust auth, service registration, or network API.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import secrets
import shutil
import socket
import subprocess
import sys
import uuid

import secure_postgres_runner as secure

PREFIX = 'disposable-pg-tests-'
PORT = 55438
SAFE = {'PORT_IN_USE', 'ACL_NOT_RESTRICTED', 'CLUSTER_IDENTITY_MISMATCH',
        'OWN_SERVER_NOT_STOPPED', 'PLAINTEXT_SECRET_REMAINS', 'PREVIOUS_RUN_UNRESOLVED',
        'START_IDENTITY_UNCERTAIN', 'SOURCE_CHANGED', 'LOCAL_PROCESS_FAILED',
        'LOCAL_PROCESS_TIMEOUT', 'BUILD_INPUT_INVALID', 'LOCAL_CANCELLED'}


def plain(path):
    if path.is_symlink() or getattr(path.lstat(), 'st_file_attributes', 0) & 0x400:
        raise secure.SafeError('CLUSTER_IDENTITY_MISMATCH')


def owned_folder(root, folder, run_id):
    if not re.fullmatch('[a-f0-9]{32}', run_id):
        raise secure.SafeError('CLUSTER_IDENTITY_MISMATCH')
    if folder != root / '.local' / (PREFIX + run_id):
        raise secure.SafeError('CLUSTER_IDENTITY_MISMATCH')
    for path in (root, root / '.local', folder):
        if path.exists(): plain(path)


def source_hashes(root):
    paths = [root / 'backend/pom.xml']
    for directory in (root / 'backend/src', root / 'dist-server'):
        for path in directory.rglob('*'):
            plain(path)
            if path.is_file(): paths.append(path)
    return {str(p.relative_to(root)): hashlib.sha256(p.read_bytes()).hexdigest()
            for p in sorted(paths)}


def previous_runs(root):
    for path in (root / 'test-results').glob('disposable-postgres-*.json'):
        try: row = json.loads(path.read_text(encoding='utf-8'))
        except Exception: raise secure.SafeError('PREVIOUS_RUN_UNRESOLVED') from None
        if row.get('mode') == 'ACTUAL_DISPOSABLE_POSTGRES' and row.get('cleanup') != 'REMOVED':
            raise secure.SafeError('PREVIOUS_RUN_UNRESOLVED')


def available_port():
    try:
        with socket.socket() as probe:
            if hasattr(socket, 'SO_EXCLUSIVEADDRUSE'):
                probe.setsockopt(socket.SOL_SOCKET, socket.SO_EXCLUSIVEADDRUSE, 1)
            probe.bind(('127.0.0.1', PORT))
    except OSError: raise secure.SafeError('PORT_IN_USE') from None


class IsolatedNative(secure.Native):
    def __init__(self, root, folder, owner, app):
        super().__init__(root, folder, owner, app)
        self.data = folder / 'cluster'
        self.failure_details = []

    def restrict_acl(self):
        # Empty newly created directory only. No ACL of an existing path changes.
        script = r'''
$ErrorActionPreference='Stop'
$p=$env:ORIPA_DISPOSABLE_FOLDER
$sid=[Security.Principal.WindowsIdentity]::GetCurrent().User
$acl=New-Object System.Security.AccessControl.DirectorySecurity
$acl.SetAccessRuleProtection($true,$false)
$acl.AddAccessRule((New-Object System.Security.AccessControl.FileSystemAccessRule($sid,'FullControl','ContainerInherit,ObjectInherit','None','Allow')))
Set-Acl -LiteralPath $p -AclObject $acl
$actual=Get-Acl -LiteralPath $p
$rules=@($actual.GetAccessRules($true,$true,[Security.Principal.SecurityIdentifier]))
if(!$actual.AreAccessRulesProtected -or $rules.Count -ne 1 -or $rules[0].IdentityReference -ne $sid -or $rules[0].AccessControlType -ne 'Allow' -or $rules[0].FileSystemRights -ne 'FullControl'){throw 'ACL_NOT_RESTRICTED'}
Write-Output 'ACL_RESTRICTED'
'''
        env = secure.base_env(self.folder / 'home')
        env['ORIPA_DISPOSABLE_FOLDER'] = str(self.folder)
        result = self.native([str(Path(os.environ['SystemRoot']) / 'System32/WindowsPowerShell/v1.0/powershell.exe'),
                              '-NoProfile', '-NonInteractive', '-Command', script], env)
        if result.strip() != 'ACL_RESTRICTED': raise secure.SafeError('ACL_NOT_RESTRICTED')

    def sql(self, sql, database='postgres', app=False):
        if database != 'postgres': self.name(database)
        env = secure.base_env(self.folder / 'home')
        env.update(PGPASSWORD=self.app if app else self.owner, PGCONNECT_TIMEOUT='5',
                   PGPASSFILE=str(self.folder / 'NO_PASSWORD_FILE'),
                   PGSERVICEFILE=str(self.folder / 'NO_SERVICE_FILE'),
                   PGOPTIONS='-c statement_timeout=15000 -c lock_timeout=5000')
        args = [str(self.root / '.local/tools/pgsql/bin/psql.exe'), '-X', '--no-password',
                '-A', '-t', '-h', '127.0.0.1', '-p', str(PORT), '-U',
                'oripa_app' if app else 'oripa_owner', '-d', database, '-v', 'ON_ERROR_STOP=1']
        return self.native(args, env, sql.encode()).strip()

    def check_owner(self):
        row = json.loads(self.sql("SELECT json_build_object('role',current_user,'database',current_database(),'directory',current_setting('data_directory'),'port',current_setting('port'),'address',host(inet_server_addr()),'systemId',(SELECT system_identifier::text FROM pg_control_system()))"))
        normalize = lambda x: os.path.normcase(os.path.abspath(x))
        self.identity_checks = dict(role=row.get('role') == 'oripa_owner', database=row.get('database') == 'postgres',
                                    port=row.get('port') == str(PORT), loopback=row.get('address') == '127.0.0.1',
                                    dataDirectory=normalize(row.get('directory', '')) == normalize(str(self.data)))
        if not all(self.identity_checks.values()):
            raise secure.SafeError('CLUSTER_IDENTITY_MISMATCH')
        return row['systemId']

    def tests(self, name):
        self.name(name)
        url = 'jdbc:postgresql://127.0.0.1:' + str(PORT) + '/' + name
        env = secure.base_env(self.folder / 'home')
        env['MAVEN_OPTS'] += ' -Dspring.test.context.cache.maxSize=6'
        env.update(ORIPA_DB_USER='oripa_app', ORIPA_DB_PASSWORD=self.app,
                   ORIPA_TEST_DB_URL=url, ORIPA_DB_URL=url, SERVER_PORT='0',
                   ORIPA_KFTC_ENVIRONMENT='DISABLED', ORIPA_KFTC_BANK_LINK_ENABLED='false',
                   ORIPA_KFTC_SANDBOX_TRANSFERS_ENABLED='false', ORIPA_KFTC_SANDBOX_QUERIES_ENABLED='false',
                   ORIPA_KFTC_SANDBOX_RECIPIENT_CHECKS_ENABLED='false',
                   SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE='2', SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE='1')
        result = self.native(secure.maven_command(self.root, self.folder, ['-Ppublic-web', 'verify']),
                             env, timeout=900, allow_failure=True)
        # Whitelisted exception types and our own source frames only, never values/SQL.
        for line in result.splitlines():
            match = re.search(r'(?:Caused by: )?((?:org|java|javax|local)\.[A-Za-z0-9_.$]+(?:Exception|Error))\b', line)
            if match: self.failure_details.append(match[1])
            frame = re.search(r'\bat (local\.oripa\.[A-Za-z0-9_.$]+\([A-Za-z0-9_]+\.java:[0-9]+\))', line)
            if frame: self.failure_details.append(frame[1])
        self.failure_details = list(dict.fromkeys(self.failure_details))[:80]
        return result

    def ctl(self, action):
        args = [str(self.root / '.local/tools/pgsql/bin/pg_ctl.exe'), action, '-D', str(self.data), '-w', '-t', '30']
        if action == 'start': args += ['-l', str(self.folder / 'postgres.log')]
        if action == 'stop': args += ['-m', 'fast']
        # A Windows daemon can retain inherited PIPE handles after pg_ctl exits.
        # File handles avoid waiting forever in communicate(); no credentials are
        # present in this control command, environment, or diagnostic output.
        try:
            with (self.folder / 'pg-control.log').open('ab') as stream:
                result = subprocess.run(args, stdin=subprocess.DEVNULL, stdout=stream, stderr=stream,
                                        env=secure.base_env(self.folder / 'home'), cwd=self.folder,
                                        timeout=45, creationflags=getattr(subprocess, 'CREATE_NO_WINDOW', 0))
            if result.returncode: raise secure.SafeError('LOCAL_PROCESS_FAILED')
        except subprocess.TimeoutExpired:
            raise secure.SafeError('LOCAL_PROCESS_TIMEOUT') from None

    def pid_identity(self):
        path = self.data / 'postmaster.pid'
        if not path.exists(): return None
        plain(path)
        lines = path.read_text(encoding='utf-8').splitlines()
        if (len(lines) < 6 or not lines[0].isdigit()
            or os.path.normcase(os.path.abspath(lines[1])) != os.path.normcase(str(self.data))
            or lines[3] != str(PORT) or lines[5] != '127.0.0.1'):
            raise secure.SafeError('START_IDENTITY_UNCERTAIN')
        return int(lines[0])


def plaintext_count(folder, values):
    needles = [v.encode() for v in values]
    total = 0
    for path in folder.rglob('*'):
        plain(path)
        if not path.is_file(): continue
        found = False
        with path.open('rb') as stream:
            carry = b''
            while chunk := stream.read(1024 * 1024):
                data = carry + chunk
                if any(value in data for value in needles): found = True; break
                carry = data[-128:]
        total += int(found)
    return total


def run(root):
    run_id = uuid.uuid4().hex
    folder = root / '.local' / (PREFIX + run_id)
    report_path = root / 'test-results' / ('disposable-postgres-' + run_id + '.json')
    report = dict(ok=False, mode='ACTUAL_DISPOSABLE_POSTGRES', runId=run_id,
                  folder=str(folder), port=PORT, cleanup='NOT_STARTED', phase='PRECHECK',
                  existingDatabaseAccess=False, privateDirectoryAccessed=False,
                  productionAccess=False, plaintextCredentialFilesRetained=False,
                  credentialsGeneratedForThisRunOnly=True, actualDbTestsExecuted=False)
    def save(): report_path.write_text(json.dumps(report, indent=2) + '\n', encoding='utf-8')
    driver = None; created = False; start_attempted = False; pid = None
    before = None; owner = app = None
    try:
        previous_runs(root); available_port(); owned_folder(root, folder, run_id)
        before = source_hashes(root)
        folder.mkdir(exist_ok=False); created = True
        report['cleanup'] = 'PENDING'; save()
        owner = secrets.token_urlsafe(36); app = secrets.token_urlsafe(36)
        driver = IsolatedNative(root, folder, owner, app)
        driver.restrict_acl(); report['currentUserOnlyAclVerified'] = True
        pwfile = folder / 'initdb-password.tmp'
        try:
            with pwfile.open('xb') as stream: stream.write(owner.encode() + b'\n')
            driver.native([str(root / '.local/tools/pgsql/bin/initdb.exe'), '-D', str(driver.data),
                           '--username=oripa_owner', '--pwfile=' + str(pwfile),
                           '--auth-host=scram-sha-256', '--auth-local=scram-sha-256',
                           '--encoding=UTF8', '--locale=C', '--no-instructions'],
                          secure.base_env(folder / 'home'), timeout=90)
        finally:
            if pwfile.exists(): pwfile.unlink()
        report['initialPasswordFileRemoved'] = True
        config = ("\nlisten_addresses='127.0.0.1'\nport=" + str(PORT)
                  + "\npassword_encryption='scram-sha-256'\nmax_connections=40\n"
                  + "log_statement='none'\nlog_min_error_statement='panic'\nlog_error_verbosity='terse'\n"
                  + "log_connections=off\nlog_disconnections=off\nlogging_collector=off\n")
        with (driver.data / 'postgresql.conf').open('a', encoding='utf-8') as stream: stream.write(config)
        # Refuse any default trust/peer lines, including replication entries.
        hba = (driver.data / 'pg_hba.conf').read_text(encoding='utf-8')
        lines = [line.split() for line in hba.splitlines() if line.strip() and not line.lstrip().startswith('#')]
        if not lines or any(row[-1] != 'scram-sha-256' for row in lines): raise secure.SafeError('CLUSTER_IDENTITY_MISMATCH')
        report.update(phase='START_PENDING', scramOnly=True); save()
        start_attempted = True; driver.ctl('start')
        pid = driver.pid_identity()
        if pid is None: raise secure.SafeError('START_IDENTITY_UNCERTAIN')
        report.update(systemId=driver.check_owner(), serverPid=pid, phase='SERVER_IDENTIFIED'); save()
        driver.sql("CREATE ROLE oripa_app LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION PASSWORD '" + app + "'")
        report['postgresVersion'] = driver.sql('SHOW server_version')
        # execute creates only a UUID DB; original runner still rejects dev/test/public names.
        def checkpoint(inner):
            report.update(testRun=inner, phase=inner.get('phase', 'TESTS')); save()
        inner = secure.execute(root, folder, driver, run_id, checkpoint)
        report.update(testRun=inner, ok=inner['ok'], actualDbTestsExecuted=inner.get('actualDbTestsExecuted', False),
                      failureDetails=driver.failure_details)
    except Exception as error:
        code = str(error) if isinstance(error, secure.SafeError) else 'LOCAL_PROCESS_FAILED'
        report['code'] = code if code in SAFE else 'LOCAL_PROCESS_FAILED'
        if driver: report['identityChecks'] = getattr(driver, 'identity_checks', {})
    finally:
        stopped = not start_attempted
        try:
            if driver and start_attempted:
                current = driver.pid_identity()
                if current is not None:
                    if pid is not None and current != pid: raise secure.SafeError('START_IDENTITY_UNCERTAIN')
                    driver.ctl('stop')
                stopped = driver.pid_identity() is None
            report['ownServerStopped'] = stopped
            if created and stopped:
                owned_folder(root, folder, run_id)
                report['plaintextSecretFilesAfterRun'] = plaintext_count(folder, [owner, app]) if owner and app else 0
                if report['plaintextSecretFilesAfterRun']: report.update(ok=False, code='PLAINTEXT_SECRET_REMAINS')
                # Delete exactly our newly-created UUID directory, never follow reparse points.
                for path in folder.rglob('*'): plain(path)
                shutil.rmtree(folder)
                report['cleanup'] = 'REMOVED' if not folder.exists() else 'MANUAL_REVIEW_REQUIRED'
            elif created:
                report.update(ok=False, cleanup='MANUAL_REVIEW_REQUIRED', cleanupCode='OWN_SERVER_NOT_STOPPED')
            else: report['cleanup'] = 'REMOVED'
        except Exception:
            report.update(ok=False, cleanup='MANUAL_REVIEW_REQUIRED', cleanupCode='OWN_SERVER_NOT_STOPPED')
        if before is not None:
            try: report['sourcePreserved'] = source_hashes(root) == before
            except Exception: report['sourcePreserved'] = False
            if not report['sourcePreserved']: report.update(ok=False, code='SOURCE_CHANGED')
        owner = app = None
        if driver: driver.owner = driver.app = None
        report['plaintextCredentialFilesRetained'] = (False if report['cleanup'] == 'REMOVED' else None)
        report['phase'] = 'FINISHED'; save()
    print(json.dumps({k: report[k] for k in ('ok', 'runId', 'cleanup', 'actualDbTestsExecuted')}))
    return report


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, required=True)
    args = parser.parse_args()
    root = args.root.resolve()
    if os.name != 'nt' or not (root / 'scripts/secure_postgres_runner.py').is_file():
        print('{"ok":false,"code":"BUILD_INPUT_INVALID"}'); return 1
    return 0 if run(root)['ok'] else 1


if __name__ == '__main__': raise SystemExit(main())
