import {test} from 'node:test'
import assert from 'node:assert/strict'
import {safeReturnTo,publicBrowsePath,loginLocation,cancelLocation,authPath,accountActionPath} from '../.test-build/apps/mobile/src/api/navigation.js'
test('return targets reject external, encoded, auth-loop, query and malformed destinations',()=>{
 for(const value of ['https://evil.example','//evil.example','/\\evil.example','/%2f%2fevil.example','/login','/register','/history?next=https://evil.example','/history#fragment','/history\n','javascript:alert(1)',[],null])assert.equal(safeReturnTo(value),'/my')
 assert.deepEqual(loginLocation('//evil.example'),{path:'/login',query:{returnTo:'/my'}})
})
test('public browse and cancellation do not expose private screens; safe GET views survive login',()=>{
 for(const path of ['/','/oripa','/packs/30000000-0000-4000-8000-000000000001']){assert.equal(publicBrowsePath(path),true);assert.equal(cancelLocation(path),path)}
 for(const path of ['/my','/history','/collection','/accounts','/transaction/60000000-0000-4000-8000-000000000001']){assert.equal(publicBrowsePath(path),false);assert.equal(safeReturnTo(path),path);assert.equal(cancelLocation(path),'/')}
})

test('selected source pack survives login as an internal preparation view',()=>{const path='/packs/30000000-0000-4000-8000-000000000001/source/11111111-1111-4111-8111-111111111111';assert.equal(safeReturnTo(path),path);assert.equal(publicBrowsePath(path),true);assert.equal(cancelLocation(path),path);for(const invalid of [path+'?open=true',path+'/../../history',path.replace('/source/','/source/%2f')])assert.equal(safeReturnTo(invalid),'/my')})

test('account recovery routes cannot become return targets or expose protected account settings',()=>{
 assert.equal(safeReturnTo('/account/security'),'/account/security');assert.equal(publicBrowsePath('/account/security'),false);assert.equal(cancelLocation('/account/security'),'/');
 for(const path of ['/forgot-password','/reset-password','/verify-email']){assert.equal(accountActionPath(path),true);assert.equal(authPath(path),true);assert.equal(publicBrowsePath(path),false);assert.equal(safeReturnTo(path),'/my');assert.equal(safeReturnTo(path+'?token=secret'),'/my')}
})
