import {chromium} from 'playwright-core'
import {spawn} from 'node:child_process'
import {readFileSync,writeFileSync,openSync,closeSync,mkdirSync} from 'node:fs'
import assert from 'node:assert/strict'
const origin='http://127.0.0.1:5176',report={at:new Date().toISOString(),scope:'Two isolated browser contexts, real Vue/Spring Security/PostgreSQL test DB',checks:[],pageErrors:[],externalRequests:[]}
const check=name=>{report.checks.push({name,result:'PASS'});console.log('PASS',name);writeFileSync('test-results/auth-ui.json',JSON.stringify(report,null,2))}
async function shell(file,args=[]){const o=openSync('.local/auth-control.stdout.log','w'),e=openSync('.local/auth-control.stderr.log','w');try{await new Promise((resolve,reject)=>{const p=spawn('pwsh.exe',['-NoProfile','-File','scripts/'+file,...args],{stdio:['ignore',o,e],windowsHide:true});const t=setTimeout(()=>{p.kill();reject(Error('Control outcome uncertain; inspect process state before retry'))},120000);p.on('error',x=>{clearTimeout(t);reject(x)});p.on('exit',code=>{clearTimeout(t);code===0?resolve():reject(Error('App control failed; inspect .local/auth-control.stderr.log'))})})}finally{closeSync(o);closeSync(e)}}
const browser=await chromium.launch({executablePath:process.env.ORIPA_BROWSER_PATH??'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',headless:true})
const legacy=JSON.stringify({version:1,syntheticSentinel:'do-not-migrate-demo-records'})
async function fresh(){const context=await browser.newContext({viewport:{width:1280,height:1000}});await context.addInitScript(value=>localStorage.setItem('oripa.mock.ledger.v1',value),legacy);await context.route('**/*',r=>{const u=new URL(r.request().url());if(u.hostname==='127.0.0.1'||u.protocol==='data:')return r.continue();report.externalRequests.push(u.href);return r.abort()});const page=await context.newPage();page.setDefaultTimeout(12000);page.on('pageerror',e=>report.pageErrors.push(e.message));return {context,page}}
async function api(f,path,body,status=200){const cookies=await f.context.cookies(),csrf=cookies.find(c=>c.name==='ORIPA_XSRF')?.value;const r=body===undefined?await f.page.request.get(origin+'/api/v1'+path):await f.page.request.post(origin+'/api/v1'+path,{headers:{'X-ORIPA-CSRF':csrf??''},data:body});const j=await r.json();assert.equal(r.status(),status,path+' '+j.error?.code);assert.equal(j.meta.mode,'MOCK');assert.equal(j.meta.realMoneyMoved,false);return j.data??j.error}
async function nav(f,path){await f.page.evaluate(path=>{location.hash='#'+path},path)}
async function login(f,email,password){await f.page.goto(origin+'/#/login');await f.page.getByLabel('이메일',{exact:true}).fill(email);await f.page.getByLabel('비밀번호',{exact:true}).fill(password);await f.page.getByRole('button',{name:'로그인',exact:true}).click();await f.page.locator('.member-tools').waitFor()}
async function register(f,tag){const email=tag+'.'+crypto.randomUUID()+'@example.invalid',password=crypto.randomUUID()+'!aA9',nickname='회원'+tag+crypto.randomUUID().slice(0,4);await f.page.goto(origin+'/#/register');await f.page.getByLabel('이메일',{exact:true}).fill(email);await f.page.getByLabel('닉네임',{exact:true}).fill(nickname);await f.page.getByLabel('비밀번호',{exact:true}).fill(password);await f.page.getByRole('button',{name:'회원가입',exact:true}).click();await f.page.waitForURL(/#\/login/);await login(f,email,password);const member=(await api(f,'/auth/session')).member;return {...f,email,password,nickname,id:member.id}}
async function wait(f,id,status){for(let i=0;i<100;i++){const v=await api(f,'/openings/'+id);if(v.openingStatus===status)return v;await new Promise(r=>setTimeout(r,200))}throw Error('Opening state timeout')}
async function submit(f,pack,scenario='SUCCESS'){await nav(f,'/packs/'+pack.id);await f.page.getByRole('button',{name:/보낼 금액 확인/}).click();if(scenario!=='SUCCESS'){await f.page.locator('details.test-controls summary').click();await f.page.locator('details select').selectOption(scenario)}await f.page.getByRole('slider').press('End');await f.page.waitForURL(/transaction\//);return f.page.url().split('/transaction/')[1]}
let a,b,expiry
mkdirSync('test-results',{recursive:true})
try{
 a=await fresh();const h=await api(a,'/mock/health');assert.equal(h.database,'oripa_mock_test');assert.equal(h.authentication,'LOCAL_MEMBER_SESSION')
 await a.page.goto(origin+'/#/my');await a.page.waitForURL(/#\/login/);await a.page.screenshot({path:'test-results/auth-login.png',fullPage:true})
 check('Anonymous private screen redirects to login; actual API is session-authenticated test DB')
 a=await register(a,'A');b=await register(await fresh(),'B')
 const aa=await api(a,'/me/accounts'),ba=await api(b,'/me/accounts');assert.equal(aa.length,3);assert.equal(ba.length,3);assert.equal(aa.some(x=>ba.some(y=>x.id===y.id)),false)
 for(const f of [a,b]){assert.equal((await api(f,'/me/collection')).items.length,0);assert.equal((await api(f,'/me/transfers')).items.length,0)}
 check('A/B UI signup/login create disjoint synthetic accounts and inherit no demo assets')
 const pack=(await api(a,'/packs')).items[0],success=await submit(a,pack);let saved=await wait(a,success,'GRANTED');const grant=saved.grant.id
 await a.page.locator('.sealed-pack').click();await wait(a,success,'REVEALED');await a.page.reload();await a.page.locator('.reveal-stage').waitFor();assert.equal((await api(a,'/openings/'+success)).grant.id,grant)
 await nav(a,'/collection');await a.page.locator('.collection-grid').waitFor();await nav(a,'/history');await a.page.locator(`a[href="#/transaction/${success}"]`).waitFor()
 check('Authenticated A UI transfers, reveals, reloads and displays its own saved collection/history')
 for(const suffix of ['', '/result'])await api(b,'/openings/'+success+suffix,undefined,404)
 await api(b,'/openings/'+success+'/revealed',{},404);await api(b,'/mock/openings/'+success+'/events',{fixtureEventCode:'RETURNED'},404);await api(b,'/mock/openings/'+success+'/diagnostics',undefined,404)
 await api(b,'/me/accounts',{fixtureAccountId:aa[0].id,role:'SOURCE'},404)
 assert.equal((await api(b,'/me/transfers?userId='+a.id)).items.length,0);await nav(b,'/collection');await b.page.locator('.empty').first().waitFor()
 check('B direct IDOR across details/result/reveal/reversal/diagnostics/accounts is denied; B lists stay empty')
 const unknown=await submit(a,pack,'UNKNOWN');const uv=await wait(a,unknown,'UNKNOWN');await a.page.reload();await a.page.locator('[data-opening-status="UNKNOWN"]').first().waitFor()
 const br={packId:pack.id,packVersionId:pack.versionId,sourceAccountId:ba.find(x=>x.role==='SOURCE').id,targetAccountId:ba.find(x=>x.role==='TARGET'&&x.depositCapability==='ELIGIBLE').id,clientRequestId:uv.opening.request.clientRequestId}
 const bv=await api(b,'/openings',br,202);await wait(b,bv.openingId,'GRANTED');assert.ok(unknown!==bv.openingId)
 const blocked={...uv.opening.request,clientRequestId:crypto.randomUUID()};assert.equal((await api(a,'/openings',blocked,409)).code,'OPENING_IN_PROGRESS')
 assert.equal((await api(a,'/mock/openings/'+unknown+'/diagnostics')).grants,0);await a.page.locator('details.test-controls summary').click();await a.page.locator('.event-buttons button').filter({hasText:'도착 완료'}).click();await wait(a,unknown,'GRANTED')
 assert.equal((await api(a,'/mock/openings/'+unknown+'/diagnostics')).provider_submissions,1)
 check('A UNKNOWN restores from DB and blocks only A; B same idempotency key works independently; A resolves once')
 await a.page.getByRole('button',{name:'로그아웃',exact:true}).click();await a.page.locator('.guest-summary').waitFor();assert.equal(await a.page.locator('.transaction-details').count(),0)
 assert.equal((await api(b,'/auth/session')).member.id,b.id)
 await login(a,b.email,b.password);await nav(a,'/history');await a.page.locator(`a[href="#/transaction/${bv.openingId}"]`).waitFor();assert.equal(await a.page.locator(`a[href="#/transaction/${success}"]`).count(),0)
 assert.equal(await a.page.evaluate(()=>localStorage.getItem('oripa.mock.ledger.v1')),legacy)
 check('Logout/back navigation clears private UI; same browser logging in as B cannot display A history; separate B session survives')
 const sessionCookies=await b.context.cookies(),session=sessionCookies.find(c=>c.name==='ORIPA_SESSION');assert.ok(session?.httpOnly);assert.equal(session.sameSite,'Strict');assert.equal(session.secure,false)
 await a.context.close();await b.context.close()
 await shell('Local-App.ps1',['-Action','Stop']);await shell('Local-App.ps1',['-Action','Start','-Database','test','-SessionIdleSeconds','3'])
 expiry=await fresh();await login(expiry,a.email,a.password);await new Promise(r=>setTimeout(r,4300));await expiry.page.reload();await expiry.page.waitForURL(/#\/login/);await expiry.page.getByText(/로그인 시간이 지났/).first().waitFor();await login(expiry,a.email,a.password)
 assert.equal((await api(expiry,'/auth/session')).member.id,a.id);assert.equal((await api(expiry,'/openings/'+success)).grant.id,grant)
 check('Real short-session expiry returns login with notice; relogin restores the same member and persisted card after server restart')
 await expiry.context.close();expiry=undefined
 await shell('Local-App.ps1',['-Action','Stop']);await shell('Local-App.ps1',['-Action','Start','-Database','dev'])
 const final=await fresh();await final.page.goto(origin+'/#/');await final.page.locator('.guest-summary').waitFor();assert.equal((await api(final,'/mock/health')).database,'oripa_mock_dev');await final.page.screenshot({path:'test-results/auth-ready-home.png',fullPage:true});await final.context.close()
 assert.deepEqual(report.pageErrors,[]);assert.deepEqual(report.externalRequests,[])
 report.finalDatabase='oripa_mock_dev';report.fixtureMemberIds=[a.id,b.id];report.persistedOpeningId=success
 check('Final dev server presents the public home with optional login and no seeded login credentials; no page errors/external requests')
}finally{await browser.close();writeFileSync('test-results/auth-ui.json',JSON.stringify(report,null,2))}
