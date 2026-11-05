import base64
import copy
import importlib.util
import io
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
import uuid
from unittest.mock import patch
import xml.etree.ElementTree as ET

ROOT=Path(__file__).resolve().parents[1]
spec=importlib.util.spec_from_file_location('secure_runner',ROOT/'scripts/secure_postgres_runner.py')
r=importlib.util.module_from_spec(spec);spec.loader.exec_module(r)


def source(root):
    main=root/'backend/src/main/java/local/oripa';tests=root/'backend/src/test/java/local/oripa'
    main.mkdir(parents=True);tests.mkdir(parents=True)
    (main/'Application.java').write_text('guard "oripa_mock_dev" "oripa_mock_test"',encoding='utf-8')
    for i in range(19):(tests/f'Fixture{i}Test.java').write_text('@EnabledIfEnvironmentVariable ORIPA_TEST_DB_URL oripa_mock_test',encoding='utf-8')
    (root/'backend/pom.xml').write_text('<project xmlns="http://maven.apache.org/POM/4.0.0"><build><plugins/></build></project>',encoding='utf-8')
    (root/'dist-server').mkdir();(root/'dist-server/index.html').write_text('synthetic only')


def output(classes,failed=False,skip=False):
    rows=[f'[INFO] Tests run: 1, Failures: {int(failed and i==0)}, Errors: 0, Skipped: {int(skip and i==0)}, Time elapsed: 0.1 s -- in {c}' for i,c in enumerate(classes)]
    return '\n'.join(rows+[f'[INFO] Tests run: {len(classes)}, Failures: {int(failed)}, Errors: 0, Skipped: {int(skip)}','[INFO] BUILD FAILURE' if failed else '[INFO] BUILD SUCCESS'])


class Fake:
    simulated=True
    def __init__(self):
        self.events=[];self.rows={n:{'original':'preserved'} for n in ('postgres','oripa_mock_dev','oripa_mock_test','oripa_mock_public')};self.previous=copy.deepcopy(self.rows)
        self.fail=None;self.collision=False;self.changed=False;self.exists_calls=0
    def check_owner(self):
        self.events.append('owner')
        if self.fail=='owner':raise r.SafeError('LOCAL_AUTH_FAILED')
    def exists(self,name):self.exists_calls+=1;self.events.append('exists');return self.collision
    def create(self,name,marker):
        self.events.append('create')
        if self.fail=='create':raise r.SafeError('LOCAL_PROCESS_TIMEOUT')
        self.rows[name]=dict(oid=12345,owner='oripa_app',marker=None)
    def mark(self,name,marker):
        self.events.append('mark')
        if self.fail=='mark':raise r.SafeError('LOCAL_PROCESS_FAILED')
        self.rows[name]['marker']=marker
    def identity(self,name):
        row=copy.deepcopy(self.rows[name])
        if self.changed:row['oid']+=1
        return row
    def check_app(self,name):
        self.events.append('app')
        if self.fail=='app':raise r.SafeError('LOCAL_AUTH_FAILED')
    def tests(self,name):
        self.events.append('tests')
        if self.fail=='exception':raise RuntimeError('synthetic-secret-never-log')
        if self.fail=='identity':self.changed=True
        classes=['local.oripa.Fixture'+str(i)+'Test' for i in range(19)]
        return output(classes[:-1] if self.fail=='missing' else classes,failed=self.fail=='tests',skip=self.fail=='skip')
    def drop(self,name):
        self.events.append('drop')
        if self.fail=='drop':raise r.SafeError('LOCAL_PROCESS_FAILED')
        del self.rows[name]


class SecureRunnerTests(unittest.TestCase):
    def run_fake(self,fail=None,collision=False):
        with tempfile.TemporaryDirectory(prefix='oripa-secure-launcher-') as folder:
            root=Path(folder);self.assertIn(Path(tempfile.gettempdir()).resolve(),root.resolve().parents);source(root)
            driver=Fake();driver.fail=fail;driver.collision=collision
            states=[];report=r.execute(root,root/'run',driver,'a'*32,lambda x:states.append(copy.deepcopy(x)))
            for name,row in driver.previous.items():self.assertEqual(driver.rows[name],row)
            return report,driver,states
    def test_stdin_protocol_supports_unicode_without_logging(self):
        values=['synthetic-owner-'+uuid.uuid4().hex,'synthetic-app-한글-'+uuid.uuid4().hex]
        wire='ORIPA-SECURE-TESTS-V1\n'+'\n'.join(base64.b64encode(v.encode()).decode() for v in values)+'\n'
        self.assertEqual(r.read_credentials(io.StringIO(wire)),values)
    def test_invalid_protocol_is_generic(self):
        for wire in ('bad\n','ORIPA-SECURE-TESTS-V1\nnot!base64\nX\n','ORIPA-SECURE-TESTS-V1\n\n\n','ORIPA-SECURE-TESTS-V1\n'+base64.b64encode(b'x').decode()+'\n'+base64.b64encode(b'y').decode()+'\nextra'):
            with self.assertRaisesRegex(r.SafeError,'^AUTH_INPUT_INVALID$'):r.read_credentials(io.StringIO(wire))
    def test_only_generated_names_are_allowed(self):
        for value in ('oripa_mock_dev','../escape','a'*31,'A'*32,"a';DROP DATABASE other"):
            with self.assertRaises(r.SafeError):r.target_name(value)
    def test_unresolved_previous_run_prevents_another_attempt(self):
        with tempfile.TemporaryDirectory(prefix='oripa-secure-launcher-') as folder:
            root=Path(folder);reports=root/'test-results';reports.mkdir();path=reports/'secure-db-run-fixture.json'
            path.write_text(json.dumps({'mode':'ACTUAL_POSTGRES','cleanup':'CREATION_UNCERTAIN'}))
            with self.assertRaisesRegex(r.SafeError,'PENDING_RUN_NEEDS_REVIEW'):r.check_pending(root)
            path.write_text(json.dumps({'mode':'ACTUAL_POSTGRES','cleanup':'REMOVED'}));r.check_pending(root)
            path.write_text('{malformed')
            with self.assertRaises(r.SafeError):r.check_pending(root)
    def test_base_environment_has_no_inherited_credentials(self):
        with patch.dict(os.environ,{'PGPASSWORD':'synthetic','ORIPA_DB_PASSWORD':'synthetic','ORIPA_KFTC_CLIENT_SECRET':'synthetic','UNRELATED_SECRET':'synthetic'}):
            env=r.base_env(Path('synthetic-home'))
        for name in ('PGPASSWORD','ORIPA_DB_PASSWORD','ORIPA_KFTC_CLIENT_SECRET','UNRELATED_SECRET'):self.assertNotIn(name,env)
        self.assertIn('-XX:-HeapDumpOnOutOfMemoryError',env['MAVEN_OPTS'])
    def test_success_is_explicitly_synthetic_and_existing_rows_preserved(self):
        result,driver,states=self.run_fake()
        self.assertTrue(result['ok']);self.assertEqual(result['mode'],'SYNTHETIC');self.assertFalse(result['actualDbTestsExecuted']);self.assertEqual(result['cleanup'],'REMOVED');self.assertEqual(result['dbClasses'],19)
        self.assertEqual(driver.events,['owner','exists','create','mark','app','tests','drop']);self.assertEqual(states[-1]['phase'],'FINISHED')
    def test_owner_failure_never_creates_or_tests(self):
        result,d,_=self.run_fake('owner');self.assertFalse(result['ok']);self.assertNotIn('create',d.events);self.assertNotIn('tests',d.events)
    def test_collision_never_drops_or_retries(self):
        result,d,_=self.run_fake(collision=True);self.assertEqual(result['code'],'TARGET_COLLISION');self.assertNotIn('drop',d.events);self.assertEqual(d.exists_calls,1)
    def test_uncertain_creation_never_retries_or_drops(self):
        result,d,states=self.run_fake('create');self.assertEqual(d.events.count('create'),1);self.assertNotIn('drop',d.events);self.assertEqual(result['cleanup'],'CREATION_UNCERTAIN');self.assertEqual(states[-2]['phase'],'CREATE_PENDING')
    def test_app_auth_failure_removes_only_own_new_database(self):
        result,d,_=self.run_fake('app');self.assertEqual(result['code'],'LOCAL_AUTH_FAILED');self.assertEqual(result['cleanup'],'REMOVED');self.assertNotIn('tests',d.events)
    def test_mark_failure_cleans_confirmed_new_oid(self):
        result,d,_=self.run_fake('mark');self.assertFalse(result['ok']);self.assertEqual(result['cleanup'],'REMOVED')
    def test_changed_identity_prevents_drop(self):
        result,d,_=self.run_fake('identity');self.assertFalse(result['ok']);self.assertNotIn('drop',d.events);self.assertEqual(result['cleanup'],'MANUAL_REVIEW_REQUIRED')
    def test_test_failure_skip_and_missing_class_never_report_pass(self):
        for fail in ('tests','skip','missing'):
            result,d,_=self.run_fake(fail);self.assertFalse(result['ok']);self.assertEqual(result['cleanup'],'REMOVED');self.assertFalse(result['actualDbTestsExecuted'])
    def test_cleanup_failure_overrides_success(self):
        result,_,_=self.run_fake('drop');self.assertFalse(result['ok']);self.assertEqual(result['cleanup'],'MANUAL_REVIEW_REQUIRED')
    def test_sensitive_exception_not_in_report_or_checkpoints(self):
        result,_,states=self.run_fake('exception');self.assertNotIn('synthetic-secret-never-log',json.dumps(states));self.assertEqual(result['code'],'LOCAL_PROCESS_FAILED')
    def test_prepare_changes_only_copy_and_disables_disk_reports(self):
        with tempfile.TemporaryDirectory(prefix='oripa-secure-launcher-') as folder:
            root=Path(folder);source(root);before=(root/'backend/src/main/java/local/oripa/Application.java').read_bytes()
            build=root/'run';name=r.target_name('a'*32);meta=r.prepare(root,build,name)
            self.assertEqual(before,(root/'backend/src/main/java/local/oripa/Application.java').read_bytes());text=(build/'backend/src/main/java/local/oripa/Application.java').read_text();self.assertIn(name,text);self.assertIn('oripa_mock_dev',text)
            ns={'m':'http://maven.apache.org/POM/4.0.0'};config=ET.parse(build/'backend/pom.xml').find('.//m:configuration',ns)
            for key,value in [('useFile','false'),('disableXmlReport','true'),('redirectTestOutputToFile','false'),('forkCount','0')]:self.assertEqual(config.find('m:'+key,ns).text,value)
            self.assertEqual(len(meta['classes']),19)
    def test_native_sql_has_no_password_argument_and_rejects_existing_db(self):
        native=r.Native(Path('synthetic-root'),Path('synthetic-run'),'OWNER_CANARY','APP_CANARY');calls=[]
        native.native=lambda args,env,data=None,**kwargs:calls.append((args,env,data)) or 'ok'
        name=r.target_name('a'*32);native.sql('SELECT current_database()',name,True)
        args,env,data=calls[0];self.assertNotIn('APP_CANARY',str(args));self.assertEqual(env['PGPASSWORD'],'APP_CANARY');self.assertNotIn('OWNER_CANARY',str(env));self.assertIn(b'SELECT',data)
        with self.assertRaises(r.SafeError):native.sql('SELECT 1','oripa_mock_test')
        with self.assertRaises(r.SafeError):native.drop('oripa_mock_dev')
    def test_maven_gets_only_app_credential_and_fixed_local_url(self):
        native=r.Native(Path(r'C:\workspace\oripa-savings'),Path(r'C:\run with spaces'),'OWNER_CANARY','APP_CANARY');calls=[]
        native.native=lambda args,env,**kwargs:calls.append((args,env,kwargs)) or 'output'
        name=r.target_name('a'*32);native.tests(name);args,env,kwargs=calls[0]
        self.assertNotIn('APP_CANARY',str(args));self.assertEqual(env['ORIPA_DB_PASSWORD'],'APP_CANARY');self.assertNotIn('OWNER_CANARY',str(env));self.assertEqual(env['ORIPA_TEST_DB_URL'],'jdbc:postgresql://127.0.0.1:55437/'+name);self.assertEqual(env['ORIPA_KFTC_ENVIRONMENT'],'DISABLED');self.assertTrue(kwargs['allow_failure'])
        self.assertIsInstance(args,str)
    def test_maven_paths_with_cmd_metacharacters_are_rejected(self):
        for value in ('bad&path','bad%PATH%','bad!path','bad"path'):
            with self.assertRaises(r.SafeError):r.maven_command(Path(value),Path('safe'),['verify'])
    def test_actual_child_stdout_is_memory_only(self):
        with tempfile.TemporaryDirectory(prefix='oripa-secure-launcher-') as folder:
            canary='synthetic-'+uuid.uuid4().hex;native=r.Native(Path(folder),Path(folder),canary,canary);env=r.base_env(Path(folder));env['SYNTHETIC_SECRET']=canary
            result=native.native([sys.executable,'-c','import os; print(os.environ["SYNTHETIC_SECRET"])'],env)
            self.assertIn(canary,result);self.assertFalse(any(Path(folder).iterdir()))
    def test_native_timeout_is_bounded_for_our_own_child_only(self):
        with tempfile.TemporaryDirectory(prefix='oripa-secure-launcher-') as folder:
            native=r.Native(Path(folder),Path(folder),'fixture','fixture')
            with self.assertRaisesRegex(r.SafeError,'LOCAL_PROCESS_TIMEOUT'):
                native.native([sys.executable,'-c','import time; time.sleep(5)'],r.base_env(Path(folder)),timeout=0.1)


class PromptBridgeTests(unittest.TestCase):
    def run_prompt(self,variant='success',check_only=False):
        with tempfile.TemporaryDirectory(prefix='oripa secure prompt ') as folder:
            root=Path(folder);scripts=root/'scripts';scripts.mkdir()
            (scripts/'Run-SecurePostgresTests.ps1').write_bytes((ROOT/'scripts/Run-SecurePostgresTests.ps1').read_bytes())
            for name in ('.local/tools/pgsql/bin/psql.exe','.local/tools/apache-maven-3.10.0/bin/mvn.cmd'):
                p=root/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_bytes(b'presence-only fixture; never executed')
            fake='''import sys,base64,os,json
assert os.environ.get('INHERITED_SECRET') is None
lines=sys.stdin.read().splitlines()
assert lines[0]=='ORIPA-SECURE-TESTS-V1'
values=[base64.b64decode(v).decode() for v in lines[1:]]
for value in values: print(value); print(value,file=sys.stderr)
report={'ok':True,'passed':1,'skipped':0,'cleanup':'REMOVED'}
if os.environ.get('UNEXPECTED_FLAG'): raise RuntimeError('unexpected inheritance')
'''
            if variant=='malformed':fake+="report['passed']=values[0]\n"
            fake+="print('ORIPA_SAFE_RESULT='+json.dumps(report))\n"
            (scripts/'secure_postgres_runner.py').write_text(fake)
            shim='''function Get-Credential { param($UserName,$Message)
if($env:SYNTH_CANCEL -eq 'yes'){return $null}
$text=if($UserName -eq 'oripa_owner'){$env:SYNTH_OWNER}else{$env:SYNTH_APP}
$secure=ConvertTo-SecureString -String $text -AsPlainText -Force
return [PSCredential]::new($UserName,$secure)
}
. "$PSScriptRoot/scripts/Run-SecurePostgresTests.ps1"'''
            if check_only:shim+=' -CheckOnly'
            (root/'shim.ps1').write_text(shim,encoding='utf-8-sig')
            owner='SYNTHETIC-OWNER-'+uuid.uuid4().hex;app='SYNTHETIC-APP-'+uuid.uuid4().hex
            env={**os.environ,'SYNTH_OWNER':owner,'SYNTH_APP':app,'INHERITED_SECRET':'must-not-forward','SYNTH_CANCEL':'yes' if variant=='cancel' else 'no'}
            process=subprocess.run(['powershell.exe','-NoProfile','-ExecutionPolicy','Bypass','-File',str(root/'shim.ps1')],capture_output=True,env=env,timeout=30)
            combined=process.stdout+process.stderr
            for secret in (owner,app):
                self.assertNotIn(secret.encode(),combined)
                self.assertNotIn(base64.b64encode(secret.encode()),combined)
                for path in root.rglob('*'):
                    if path.is_file():self.assertNotIn(secret.encode(),path.read_bytes())
            return process.returncode,combined
    def test_powershell_secure_pipe_never_echoes_child_secret_output(self):
        code,out=self.run_prompt();self.assertEqual(code,0);self.assertIn(b'PASS: 1',out)
    def test_cancel_never_starts_runner(self):
        code,out=self.run_prompt('cancel');self.assertNotEqual(code,0);self.assertIn(b'cancelled',out)
    def test_malformed_child_counts_do_not_echo_secret_conversion_error(self):
        code,out=self.run_prompt('malformed');self.assertNotEqual(code,0);self.assertIn(b'invalid test counts',out)
    def test_check_only_has_no_prompt_or_database(self):
        code,out=self.run_prompt('cancel',True);self.assertEqual(code,0);self.assertIn(b'No credential prompt',out)


if __name__=='__main__':unittest.main()
