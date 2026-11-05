import importlib.util
import io
import json
from pathlib import Path
import tempfile
import unittest
import zipfile

spec=importlib.util.spec_from_file_location('oripa_dependency_audit',Path(__file__).resolve().parents[1]/'scripts/Audit-Dependencies.py')
a=importlib.util.module_from_spec(spec); spec.loader.exec_module(a)


def jar_bytes(properties=None):
    stream=io.BytesIO()
    with zipfile.ZipFile(stream,'w') as z:
        z.writestr('fixture.txt','synthetic-only')
        if properties: z.writestr('META-INF/maven/org.fixture/component/pom.properties',properties)
    return stream.getvalue()


class AuditTests(unittest.TestCase):
    def inventory(self,embedded=True,cache=True):
        with tempfile.TemporaryDirectory(prefix='oripa-synthetic-audit-') as folder:
            root=Path(folder)
            (root/'package-lock.json').write_text(json.dumps({'packages':{'':{'name':'never-upload-root'},'node_modules/@fixture/example':{'version':'1.2.3','dev':True},'node_modules/a/node_modules/deep':{'version':'2.0.0'}}}))
            blob=jar_bytes('groupId=org.fixture\nartifactId=component\nversion=1.0.0' if embedded else None)
            if cache:
                path=root/'.local/m2/org/fixture/component/1.0.0/component-1.0.0.jar';path.parent.mkdir(parents=True);path.write_bytes(blob)
            app=root/'app.jar'
            with zipfile.ZipFile(app,'w') as z:z.writestr('BOOT-INF/lib/component-1.0.0.jar',blob)
            return a.inventory(root,app)
    def test_scoped_and_nested_packages_and_runtime_scope(self):
        items,unresolved,_,_=self.inventory()
        self.assertEqual(len(items),3);self.assertFalse(unresolved)
        self.assertEqual(next(i for i in items if i['name']=='@fixture/example')['runtime'],False)
        self.assertTrue(next(i for i in items if i['name']=='deep')['runtime'])
        self.assertNotIn('never-upload-root',str(items))
    def test_missing_embedded_metadata_requires_exact_cache_identity(self):
        items,unresolved,_,_=self.inventory(embedded=False)
        self.assertFalse(unresolved);self.assertTrue(any(i['name']=='org.fixture:component' for i in items))
    def test_unidentified_artifact_is_not_silently_clean(self):
        _,unresolved,_,_=self.inventory(embedded=False,cache=False)
        self.assertEqual(unresolved,['component-1.0.0.jar'])
    def test_pagination_and_advisory_details_are_preserved(self):
        calls=[]
        def fetch(url,payload=None):
            calls.append((url,payload))
            if url.endswith('/querybatch'):
                return {'results':[{'vulns':[{'id':'GHSA-fixture'}],**({} if payload['queries'][0].get('page_token') else {'next_page_token':'second'})}]}
            return {'id':'GHSA-fixture','summary':'Synthetic advisory','affected':[]}
        findings,details=a.audit([dict(ecosystem='npm',name='fixture',version='1.0.0',runtime=True)],request=fetch)
        self.assertEqual(len(calls),3);self.assertEqual(findings[0]['advisories'],['GHSA-fixture']);self.assertIn('GHSA-fixture',details)
    def test_incomplete_response_fails_closed(self):
        with self.assertRaisesRegex(ValueError,'AUDIT_RESPONSE_INCOMPLETE'):
            a.audit([dict(ecosystem='npm',name='fixture',version='1.0.0')],request=lambda *args:{'results':[]})
    def test_api_query_contains_coordinates_only(self):
        def fetch(url,payload=None):
            self.assertEqual(set(payload),{'queries'})
            self.assertEqual(payload['queries'],[{'package':{'ecosystem':'npm','name':'fixture'},'version':'1.0.0'}])
            return {'results':[{}]}
        findings,_=a.audit([dict(ecosystem='npm',name='fixture',version='1.0.0',runtime=True)],request=fetch)
        self.assertEqual(findings,[])


if __name__=='__main__':unittest.main()
