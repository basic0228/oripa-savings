import { chromium } from 'playwright-core'
import assert from 'node:assert/strict'
import { mkdirSync,writeFileSync } from 'node:fs'
const base='http://127.0.0.1:8087/api/v1'
const report={at:new Date().toISOString(),scope:'Real Spring Boot + MyBatis + PostgreSQL test DB + Vue, in-process MOCK finance only',checks:[],openings:[],pageErrors:[],externalRequests:[]}
const check=name=>{report.checks.push({name,result:'PASS'});console.log('PASS',name)}
async function call(path,body,expected=200){
 const response=await fetch(base+path,{method:body===undefined?'GET':'POST',headers:{'X-Oripa-Demo':'local-only',...(body===undefined?{}:{'Content-Type':'application/json'})},...(body===undefined?{}:{body:JSON.stringify(body)})})
 const value=await response.json();assert.equal(value.meta.mode,'MOCK');assert.equal(value.meta.realMoneyMoved,false)
 assert.equal(response.status,expected,`${path}: ${value.error?.code??''} ${value.error?.message??''}`);return value.data??value.error
}
const health=await call('/mock/health');assert.equal(health.database,'oripa_mock_test');assert.equal(health.databaseRole,'oripa_app')
check('API reports actual dedicated PostgreSQL test DB and non-admin app role')
const history=()=>call('/me/transfers?limit=100')
const baseline=await history()
assert.equal(baseline.items.some(v=>['CREATED','REQUESTED','PROCESSING','UNKNOWN'].includes(v.opening.status)),false,'Unexpected previous unresolved test opening')
for(const v of baseline.items)if(v.opening.status==='GRANTED')await call(`/openings/${v.opening.id}/revealed`,{})
const beforeCollection=(await call('/me/collection?limit=100')).items
const beforeCounts=new Map(beforeCollection.map(x=>[x.card.id,x.count]))
const packs=(await call('/packs')).items,accounts=await call('/me/accounts'),pack=packs[0]
const input=()=>({packId:pack.id,packVersionId:pack.versionId,sourceAccountId:accounts.find(a=>a.role==='SOURCE').id,targetAccountId:accounts.find(a=>a.role==='TARGET'&&a.depositCapability==='ELIGIBLE').id,clientRequestId:crypto.randomUUID()})
async function wait(id,predicate){for(let i=0;i<100;i++){const v=await call('/openings/'+id);if(predicate(v))return v;await new Promise(r=>setTimeout(r,200))}throw Error('Timed out: '+id)}
const legacy=JSON.stringify({version:1,syntheticSentinel:'real-server-test-preserves-browser-ledger'})
const browser=await chromium.launch({executablePath:process.env.ORIPA_BROWSER_PATH??'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',headless:true})
let context,page
async function fresh(){
 const c=await browser.newContext({viewport:{width:1280,height:1000}})
 await c.addInitScript(value=>localStorage.setItem('oripa.mock.ledger.v1',value),legacy)
 await c.route('**/*',r=>{const u=new URL(r.request().url());if(u.hostname==='127.0.0.1'||u.protocol==='data:')return r.continue();report.externalRequests.push(u.href);return r.abort()})
 const p=await c.newPage();p.setDefaultTimeout(12000);p.on('pageerror',e=>report.pageErrors.push(e.message));return {c,p}
}
async function navigate(path){await page.evaluate(p=>{location.hash='#'+p},path)}
async function submit(scenario){
 await navigate('/packs/'+pack.id)
 await page.getByRole('button',{name:/보낼 금액 확인/}).click()
 if(scenario!=='SUCCESS'){await page.locator('details.test-controls summary').click();await page.locator('details select').selectOption(scenario)}
 await page.getByRole('slider').press('End');await page.waitForURL(/transaction\//)
 const id=page.url().split('/transaction/')[1];report.openings.push({id,scenario});return id
}
async function resolveSuccess(){await page.locator('details.test-controls summary').click();await page.locator('.event-buttons button').filter({hasText:'도착 완료'}).click()}
try{
 ({c:context,p:page}=await fresh());await page.goto('http://127.0.0.1:5176/');await page.getByRole('note').filter({hasText:'실제 돈이 이동하지 않습니다'}).waitFor()
 const success=await submit('SUCCESS');let v=await wait(success,v=>v.openingStatus==='GRANTED')
 const grant=v.grant.id;await page.locator('.sealed-pack').click();await wait(success,v=>v.openingStatus==='REVEALED')
 await page.reload();await page.locator('.reveal-stage').waitFor();assert.equal((await call('/openings/'+success)).grant.id,grant)
 let diag=await call(`/mock/openings/${success}/diagnostics`);for(const key of ['openings','transfers','draws','grants','provider_submissions'])assert.equal(diag[key],1)
 check('Real UI success/reveal/reload keeps one transfer, fixed draw, grant and provider submission')
 const failed=await submit('FAILED');v=await wait(failed,v=>v.openingStatus==='FAILED');diag=await call(`/mock/openings/${failed}/diagnostics`);assert.equal(diag.draws,0);assert.equal(diag.grants,0);await page.locator('.transaction-details code').filter({hasText:'FAILED / FAILED'}).waitFor();check('Real UI failure persists without a draw or card')
 const unknown=await submit('UNKNOWN');await wait(unknown,v=>v.openingStatus==='UNKNOWN')
 await context.close();({c:context,p:page}=await fresh());await page.goto('http://127.0.0.1:5176/');await page.waitForURL(new RegExp(unknown));await page.locator('.transaction-page h1').waitFor()
 const blocked=await call('/openings',input(),409);assert.equal(blocked.code,'OPENING_IN_PROGRESS');assert.equal(blocked.openingId,unknown)
 assert.equal((await call(`/mock/openings/${unknown}/diagnostics`)).grants,0)
 await resolveSuccess();await wait(unknown,v=>v.openingStatus==='GRANTED');assert.equal((await call(`/mock/openings/${unknown}/diagnostics`)).provider_submissions,1)
 check('Fresh browser context restores UNKNOWN from DB, blocks new debit, then resolves the same transfer once')
 const debit=await submit('DEBIT_ONLY');v=await wait(debit,v=>v.transferStatus==='DEBIT_ONLY');assert.equal(v.openingStatus,'UNKNOWN');assert.equal(v.grantStatus,'NONE')
 await page.locator('.transaction-page h1').filter({hasText:'출금만'}).waitFor();assert.equal(await page.locator('.event-buttons button').filter({hasText:'실패'}).count(),0)
 assert.equal((await call('/openings',input(),409)).code,'OPENING_IN_PROGRESS');await resolveSuccess();await wait(debit,v=>v.openingStatus==='GRANTED')
 check('Real DEBIT_ONLY excludes card, blocks new transfer and exposes no final-failure action')
 const delay=await submit('GRANT_DELAY');v=await wait(delay,v=>v.openingStatus==='TRANSFER_SUCCEEDED')
 diag=await call(`/mock/openings/${delay}/diagnostics`);assert.equal(diag.draws,1);assert.equal(diag.grants,0);await wait(delay,v=>v.openingStatus==='GRANTED');assert.equal((await call(`/mock/openings/${delay}/diagnostics`)).draws,1)
 const all=(await call('/me/collection?limit=100')).items
 const deltas=all.map(x=>x.count-(beforeCounts.get(x.card.id)??0));assert.equal(deltas.reduce((a,b)=>a+b,0),4);assert.ok(deltas.some(n=>n>=2))
 assert.equal((await history()).mockTotalKrw,baseline.mockTotalKrw+4000)
 check('Grant-write failure reuses its committed draw; four successes aggregate duplicate card quantities and DB totals')
 await navigate('/collection');await page.locator('.collection-grid').waitFor();await navigate('/history');await page.locator(`a[href="#/transaction/${success}"]`).waitFor()
 await navigate('/transaction/'+delay);await page.locator('.reveal-stage').waitFor();await page.locator('details.test-controls summary').click();await page.locator('.event-buttons button').filter({hasText:'환입'}).click()
 await wait(delay,v=>v.openingStatus==='REVERSED');diag=await call(`/mock/openings/${delay}/diagnostics`);assert.equal(diag.active_grants,0);assert.equal(diag.draws,1);assert.equal(diag.grants,1)
 assert.equal((await call(`/openings/${delay}/result`)).status,'REVOKED');assert.equal((await history()).mockTotalKrw,baseline.mockTotalKrw+3000)
 check('Real UI collection/history/reversal preserve audit rows, revoke the card and subtract returned principal')
 assert.equal(await page.evaluate(()=>localStorage.getItem('oripa.mock.ledger.v1')),legacy)
 assert.deepEqual(report.pageErrors,[]);assert.deepEqual(report.externalRequests,[]);check('Synthetic legacy browser ledger preserved; no page errors or external requests')
 mkdirSync('test-results',{recursive:true});await page.screenshot({path:'test-results/postgres-ui-reversed.png',fullPage:true})
 report.successOpeningId=success;report.successGrantId=grant
}finally{await browser.close();mkdirSync('test-results',{recursive:true});writeFileSync('test-results/postgres-ui.json',JSON.stringify(report,null,2))}
