"""Local PC secure-prompt worker. Credentials arrive ONLY on anonymous stdin.

No private-folder discovery, credential persistence, real bank calls, or existing
database writes. Fresh DB + build copy use one unpredictable run ID. Test DB-name
guards are retargeted exactly in that COPY; original source remains untouched.
"""
import argparse
import base64
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import uuid
import xml.etree.ElementTree as ET

DB_PREFIX='oripa_mock_test_run_'
SAFE_CODES={'AUTH_INPUT_INVALID','LOCAL_AUTH_FAILED','CLUSTER_MISMATCH','APP_ROLE_UNSAFE','TARGET_COLLISION','LOCAL_PROCESS_FAILED','LOCAL_PROCESS_TIMEOUT','LOCAL_CANCELLED','CREATION_UNCERTAIN','TARGET_IDENTITY_CHANGED','TESTS_NOT_COMPLETE','TESTS_FAILED','BUILD_INPUT_INVALID','CLEANUP_FAILED','PENDING_RUN_NEEDS_REVIEW'}


class SafeError(Exception): pass


def read_credentials(stream):
    if stream.readline(80)!='ORIPA-SECURE-TESTS-V1\n': raise SafeError('AUTH_INPUT_INVALID')
    result=[]
    try:
        for _ in range(2):
            line=stream.readline(4097)
            if not line.endswith('\n') or len(line)>4096: raise ValueError()
            value=base64.b64decode(line.strip(),validate=True).decode('utf-8')
            if not value or len(value)>1024 or '\x00' in value: raise ValueError()
            result.append(value)
        if stream.read(1): raise ValueError()
    except Exception: raise SafeError('AUTH_INPUT_INVALID') from None
    return result


def target_name(run_id):
    if not re.fullmatch('[a-f0-9]{32}',run_id): raise SafeError('BUILD_INPUT_INVALID')
    return DB_PREFIX+run_id


def check_pending(root):
    for path in (root/'test-results').glob('secure-db-run-*.json'):
        try: row=json.loads(path.read_text(encoding='utf-8-sig'))
        except Exception: raise SafeError('PENDING_RUN_NEEDS_REVIEW') from None
        if row.get('mode')=='ACTUAL_POSTGRES' and row.get('cleanup') not in ('REMOVED','NOT_CREATED'):
            raise SafeError('PENDING_RUN_NEEDS_REVIEW')


def base_env(home):
    env={k:v for k,v in os.environ.items() if k.upper() in {'PATH','SYSTEMROOT','TEMP','TMP','COMSPEC','JAVA_HOME'}}
    env.update(USERPROFILE=str(home),HOME=str(home),MAVEN_SKIP_RC='true',MAVEN_OPTS=f'-XX:ErrorFile=NUL -XX:-HeapDumpOnOutOfMemoryError -Duser.home="{home}"')
    return env


def prepare(root,folder,database):
    if not re.fullmatch(DB_PREFIX+'[a-f0-9]{32}',database): raise SafeError('BUILD_INPUT_INVALID')
    for tree in (root/'backend/src',root/'dist-server'):
        if not tree.is_dir(): raise SafeError('BUILD_INPUT_INVALID')
        for path in (tree,*tree.rglob('*')):
            if path.is_symlink() or getattr(path.lstat(),'st_file_attributes',0)&0x400: raise SafeError('BUILD_INPUT_INVALID')
    backend=folder/'backend';backend.mkdir(parents=True,exist_ok=False)
    shutil.copytree(root/'backend/src',backend/'src')
    shutil.copyfile(root/'backend/pom.xml',backend/'pom.xml')
    shutil.copytree(root/'dist-server',folder/'dist-server')
    changed=[];classes=[];input_hashes={}
    for path in (backend/'src').rglob('*'):
        if not path.is_file() or path.suffix not in ('.java','.properties'): continue
        original=path.read_bytes();text=original.decode('utf-8-sig')
        if path.suffix=='.java' and 'EnabledIfEnvironmentVariable' in text and 'ORIPA_TEST_DB_URL' in text:
            classes.append('local.oripa.'+path.stem)
        if 'oripa_mock_test' in text:
            path.write_text(re.sub(r'oripa_mock_test(?![A-Za-z0-9_])',database,text),encoding='utf-8',newline='')
            relative=str(path.relative_to(folder));changed.append(relative);input_hashes[relative]=hashlib.sha256(original).hexdigest()
    if len(classes)<19: raise SafeError('BUILD_INPUT_INVALID')
    ns={'m':'http://maven.apache.org/POM/4.0.0'};tree=ET.parse(backend/'pom.xml');project=tree.getroot();q=lambda n:'{'+ns['m']+'}'+n
    plugins=project.find('m:build/m:plugins',ns)
    if plugins is None: raise SafeError('BUILD_INPUT_INVALID')
    plugin=ET.SubElement(plugins,q('plugin'))
    ET.SubElement(plugin,q('groupId')).text='org.apache.maven.plugins'
    ET.SubElement(plugin,q('artifactId')).text='maven-surefire-plugin'
    config=ET.SubElement(plugin,q('configuration'))
    for name,value in [('useFile','false'),('disableXmlReport','true'),('redirectTestOutputToFile','false'),('forkCount','0')]: ET.SubElement(config,q(name)).text=value
    ET.register_namespace('',ns['m']);ET.register_namespace('xsi','http://www.w3.org/2001/XMLSchema-instance')
    tree.write(backend/'pom.xml',encoding='utf-8',xml_declaration=True)
    home=folder/'home'
    if home.exists() and (not home.is_dir() or home.is_symlink() or getattr(home.lstat(),'st_file_attributes',0)&0x400): raise SafeError('BUILD_INPUT_INVALID')
    home.mkdir(exist_ok=True)
    return dict(classes=sorted(classes),adaptedFiles=changed,inputHashes=input_hashes,adaptation='EXACT_TEMPORARY_DATABASE_NAME_IN_BUILD_COPY_ONLY')


def parse_results(output,expected):
    pattern=re.compile(r'Tests run: (\d+), Failures: (\d+), Errors: (\d+), Skipped: (\d+)(?:, Time elapsed: .*? -- in (local\.oripa\.[A-Za-z0-9_.$]+))?')
    rows={};summary=None
    for match in pattern.finditer(output):
        row=dict(zip(('total','failures','errors','skipped'),map(int,match.groups()[:4])))
        if match[5]: rows[match[5]]=row
        else: summary=row
    if summary is None: raise SafeError('TESTS_NOT_COMPLETE')
    complete=all(c in rows and rows[c]['total']>0 and not rows[c]['skipped'] for c in expected)
    db_tests=sum(rows[c]['total']-rows[c]['skipped'] for c in expected if c in rows)
    return dict(**summary,passed=summary['total']-summary['failures']-summary['errors']-summary['skipped'],dbTests=db_tests,dbClasses=sum(c in rows for c in expected),requiredClassesComplete=complete,buildSucceeded='BUILD SUCCESS' in output)


def maven_command(root,folder,goals):
    args=[str(root/'.local/tools/apache-maven-3.10.0/bin/mvn.cmd'),'-o','-B','-f',str(folder/'backend/pom.xml'),'-Dmaven.repo.local='+str(root/'.local/m2')]+goals
    comspec=os.environ.get('COMSPEC',r'C:\Windows\System32\cmd.exe')
    if any(re.search(r'[\r\n"&|<>^%!]',arg) for arg in [comspec]+args): raise SafeError('BUILD_INPUT_INVALID')
    # cmd.exe has different quote parsing from C argv. A list would be re-escaped
    # by Python's list2cmdline and corrupt the required nested cmd /s /c quotes.
    return '"'+comspec+'" /d /s /c "'+' '.join('"'+arg+'"' for arg in args)+'"'


class Native:
    simulated=False
    def __init__(self,root,folder,owner,app):
        self.root=root;self.folder=folder;self.owner=owner;self.app=app
    def native(self,args,env,data=None,timeout=30,allow_failure=False):
        p=subprocess.Popen(args,stdin=subprocess.PIPE if data is not None else subprocess.DEVNULL,stdout=subprocess.PIPE,stderr=subprocess.PIPE,env=env,cwd=self.folder,creationflags=getattr(subprocess,'CREATE_NO_WINDOW',0))
        try: out,err=p.communicate(input=data,timeout=timeout)
        except (subprocess.TimeoutExpired,KeyboardInterrupt) as error:
            if os.name=='nt' and p.poll() is None:
                # Only our still-held child PID and its descendants, never any pre-existing server.
                subprocess.run([os.path.join(os.environ.get('SystemRoot',r'C:\Windows'),'System32/taskkill.exe'),'/PID',str(p.pid),'/T','/F'],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=10)
            if p.poll() is None: p.kill()
            p.communicate()
            raise SafeError('LOCAL_CANCELLED' if isinstance(error,KeyboardInterrupt) else 'LOCAL_PROCESS_TIMEOUT') from None
        if p.returncode and not allow_failure: raise SafeError('LOCAL_PROCESS_FAILED')
        return out.decode('utf-8',errors='replace')
    def name(self,name):
        if not re.fullmatch(DB_PREFIX+'[a-f0-9]{32}',name): raise SafeError('CLUSTER_MISMATCH')
        return name
    def sql(self,sql,database='postgres',app=False):
        if database!='postgres' and not re.fullmatch(DB_PREFIX+'[a-f0-9]{32}',database): raise SafeError('CLUSTER_MISMATCH')
        role='oripa_app' if app else 'oripa_owner';env=base_env(self.folder/'home')
        env.update(PGPASSWORD=self.app if app else self.owner,PGCONNECT_TIMEOUT='5',PGPASSFILE=str(self.folder/'NO_PASSWORD_FILE'),PGSERVICEFILE=str(self.folder/'NO_SERVICE_FILE'),PGOPTIONS='-c statement_timeout=15000 -c lock_timeout=5000')
        args=[str(self.root/'.local/tools/pgsql/bin/psql.exe'),'-X','--no-password','-A','-t','-h','127.0.0.1','-p','55437','-U',role,'-d',database,'-v','ON_ERROR_STOP=1']
        return self.native(args,env,sql.encode()).strip()
    def check_owner(self):
        try: row=json.loads(self.sql("SELECT json_build_object('role',current_user,'database',current_database(),'directory',current_setting('data_directory'),'port',current_setting('port'),'address',host(inet_server_addr()),'canCreate',(SELECT rolsuper OR rolcreatedb FROM pg_roles WHERE rolname=current_user))"))
        except Exception: raise SafeError('LOCAL_AUTH_FAILED') from None
        normalize=lambda s:os.path.normcase(os.path.abspath(s)).replace('\\','/').rstrip('/')
        if row.get('role')!='oripa_owner' or row.get('database')!='postgres' or row.get('port')!='55437' or row.get('address')!='127.0.0.1' or not row.get('canCreate') or normalize(row.get('directory',''))!=normalize(str(self.root/'.local/postgres-data')): raise SafeError('CLUSTER_MISMATCH')
    def exists(self,name): return self.sql("SELECT EXISTS(SELECT 1 FROM pg_database WHERE datname='"+self.name(name)+"')")=='t'
    def create(self,name,marker):
        self.sql('CREATE DATABASE '+self.name(name)+' WITH OWNER oripa_app TEMPLATE template0')
    def mark(self,name,marker):
        if marker!='ORIPA_SECURE_TEST_RUN:'+self.name(name)[len(DB_PREFIX):]: raise SafeError('CLUSTER_MISMATCH')
        self.sql("COMMENT ON DATABASE "+name+" IS '"+marker+"'; REVOKE CONNECT ON DATABASE "+name+' FROM PUBLIC;')
    def identity(self,name):
        return json.loads(self.sql("SELECT json_build_object('oid',oid::bigint,'owner',pg_get_userbyid(datdba),'marker',shobj_description(oid,'pg_database')) FROM pg_database WHERE datname='"+self.name(name)+"'"))
    def check_app(self,name):
        self.name(name)
        try: row=json.loads(self.sql("SELECT json_build_object('role',current_user,'database',current_database(),'unsafe',(SELECT rolsuper OR rolcreatedb OR rolcreaterole OR rolreplication FROM pg_roles WHERE rolname=current_user))",name,True))
        except Exception: raise SafeError('LOCAL_AUTH_FAILED') from None
        if row.get('role')!='oripa_app' or row.get('database')!=name or row.get('unsafe') is not False: raise SafeError('APP_ROLE_UNSAFE')
    def tests(self,name):
        self.name(name)
        env=base_env(self.folder/'home');env.update(ORIPA_DB_USER='oripa_app',ORIPA_DB_PASSWORD=self.app,ORIPA_TEST_DB_URL='jdbc:postgresql://127.0.0.1:55437/'+name,ORIPA_DB_URL='jdbc:postgresql://127.0.0.1:55437/'+name,ORIPA_KFTC_ENVIRONMENT='DISABLED',ORIPA_KFTC_BANK_LINK_ENABLED='false',ORIPA_KFTC_SANDBOX_TRANSFERS_ENABLED='false',ORIPA_KFTC_SANDBOX_QUERIES_ENABLED='false',ORIPA_KFTC_SANDBOX_RECIPIENT_CHECKS_ENABLED='false',SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE='2',SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE='1')
        command=maven_command(self.root,self.folder,['-Ppublic-web','verify'])
        return self.native(command,env,timeout=900,allow_failure=True)
    def drop(self,name): self.sql('DROP DATABASE '+self.name(name))


def execute(root,folder,driver,run_id,checkpoint=lambda report:None):
    name=target_name(run_id);marker='ORIPA_SECURE_TEST_RUN:'+run_id
    report=dict(ok=False,mode='SYNTHETIC' if driver.simulated else 'ACTUAL_POSTGRES',database=name,existingDatabaseWrites=0,privateDirectoryAccessed=False,credentialsSaved=False,cleanup='NOT_CREATED',testsStarted=False,actualDbTestsExecuted=False)
    created=False;identity=None;metadata=None
    try:
        metadata=prepare(root,folder,name);report['build']=metadata;report['phase']='BUILD_PREPARED';checkpoint(report)
        driver.check_owner()
        if driver.exists(name): raise SafeError('TARGET_COLLISION')
        # An uncertain CREATE is never retried or followed by an unproven DROP.
        report['cleanup']='CREATION_UNCERTAIN'
        report['phase']='CREATE_PENDING';checkpoint(report)
        driver.create(name,marker);created=True
        identity=driver.identity(name)
        if not identity or type(identity.get('oid')) is not int or identity.get('owner')!='oripa_app' or identity.get('marker') is not None: raise SafeError('TARGET_IDENTITY_CHANGED')
        report['databaseOid']=identity['oid'];report['phase']='CREATED';checkpoint(report)
        driver.mark(name,marker);marked=driver.identity(name)
        if marked!={**identity,'marker':marker}: raise SafeError('TARGET_IDENTITY_CHANGED')
        report['databaseOid']=identity['oid'];driver.check_app(name)
        report['testsStarted']=True
        report['phase']='TESTS_RUNNING';checkpoint(report)
        output=driver.tests(name)
        counts=parse_results(output,metadata['classes']);report.update(counts,actualDbTestsExecuted=not driver.simulated and counts['dbTests']>0)
        if not counts['requiredClassesComplete']: raise SafeError('TESTS_NOT_COMPLETE')
        if counts['skipped'] or counts['failures'] or counts['errors'] or not counts['buildSucceeded']: raise SafeError('TESTS_FAILED')
        report['ok']=True
        output=None
    except Exception as error:
        code=str(error) if isinstance(error,SafeError) else 'LOCAL_PROCESS_FAILED'
        report['code']=code if code in SAFE_CODES else 'LOCAL_PROCESS_FAILED'
        report['failureType']=type(error).__name__
        report['phaseAtFailure']=report.get('phase')
        frames=[];tb=error.__traceback__
        while tb is not None:
            frames.append(dict(file=Path(tb.tb_frame.f_code.co_filename).name,line=tb.tb_lineno));tb=tb.tb_next
        report['failureLocations']=frames[-8:]
    finally:
        if created:
            try:
                # Identity must be proven before deletion; never FORCE or terminate another session.
                current=driver.identity(name)
                if identity is None or not current or current.get('oid')!=identity['oid'] or current.get('owner')!='oripa_app' or current.get('marker') not in (None,marker): raise SafeError('TARGET_IDENTITY_CHANGED')
                driver.drop(name);report['cleanup']='REMOVED'
            except Exception: report.update(ok=False,cleanup='MANUAL_REVIEW_REQUIRED',cleanupCode='CLEANUP_FAILED')
    report['phase']='FINISHED';checkpoint(report)
    return report


def main():
    parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('--root',type=Path,required=True);args=parser.parse_args()
    owner=app=None;driver=None;report=None
    run_id=uuid.uuid4().hex;root=args.root.resolve();folder=root/'.local'/('secure-db-tests-'+run_id)
    output=root/'test-results'/('secure-db-run-'+run_id+'.json');output.parent.mkdir(exist_ok=True)
    def save(report):output.write_text(json.dumps(report,indent=2)+'\n',encoding='utf-8')
    try:
        owner,app=read_credentials(sys.stdin)
        check_pending(root)
        driver=Native(root,folder,owner,app)
        report=execute(root,folder,driver,run_id,checkpoint=save)
    except Exception as error:
        code=str(error) if isinstance(error,SafeError) else 'AUTH_INPUT_INVALID'
        report=dict(ok=False,mode='ACTUAL_POSTGRES',code=code if code in SAFE_CODES else 'AUTH_INPUT_INVALID',cleanup='NOT_CREATED',actualDbTestsExecuted=False)
    finally:
        owner=app=None
        if driver: driver.owner=driver.app=None
    save(report)
    # Only a fixed numeric/enum subset is returned to the PowerShell UI.
    print('ORIPA_SAFE_RESULT='+json.dumps({k:report[k] for k in ('ok','passed','skipped','cleanup') if k in report}))
    return 0 if report['ok'] else 1


if __name__=='__main__': raise SystemExit(main())
