import {chromium} from 'playwright-core'
import assert from 'node:assert/strict'
import {mkdirSync,writeFileSync} from 'node:fs'

// This narrowly scoped check never signs up, logs in, writes API data, or controls servers.
const origin=process.env.ORIPA_PREVIEW_ORIGIN??'http://127.0.0.1:5176'
if(!['http://127.0.0.1:5176','https://oripa-app-production.up.railway.app'].includes(origin))throw Error('Only the explicit ORIPA local/public origins are allowed')
const evidence=origin.startsWith('https:')?'preview-reset-public':'preview-reset'
const reportPath='test-results/'+evidence+(origin.startsWith('https:')?'':'-ui')+'.json'
const report={at:new Date().toISOString(),origin,scope:'Actual Vue preview at the explicit local/public origin; anonymous and signed-in UI fixture, not server-authentication verification',checks:[],requestsDuringPreview:[],unexpectedWrites:[],externalRequests:[],pageErrors:[],focus:[]}
mkdirSync('test-results',{recursive:true})
const save=()=>writeFileSync(reportPath,JSON.stringify(report,null,2))
const check=name=>{report.checks.push({name,result:'PASS'});save();console.log('PASS',name)}
const browser=await chromium.launch({executablePath:process.env.ORIPA_BROWSER_PATH??'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',headless:true})
const member='90000000-0000-4000-8000-000000000001'
const envelope=data=>({data,meta:{mode:'MOCK',realMoneyMoved:false,requestId:crypto.randomUUID(),memberId:member}})
async function fresh({signedIn=false,reducedMotion='no-preference',width=1280}={}){
 const context=await browser.newContext({viewport:{width,height:1000},reducedMotion}),page=await context.newPage(),requests=[]
 await context.addInitScript(()=>{localStorage.setItem('preview-reset-preserve','synthetic-existing-data');sessionStorage.setItem('preview-reset-preserve','synthetic-session-data')})
 page.setDefaultTimeout(15000);page.on('pageerror',e=>report.pageErrors.push(e.message));page.on('request',r=>{const u=new URL(r.url());if(u.pathname.startsWith('/api/'))requests.push({method:r.method(),path:u.pathname})})
 await context.route('**/*',async route=>{
  const req=route.request(),u=new URL(req.url())
  if(u.origin!==origin&&u.protocol!=='data:'){report.externalRequests.push(u.origin+u.pathname);return route.abort()}
  if(u.pathname==='/api/v1/catalog/preview-pool')return route.fulfill({status:200,contentType:'application/json',body:JSON.stringify(envelope({ids:[]}))})
  if(u.pathname.startsWith('/api/')&&req.method()!=='GET'){report.unexpectedWrites.push({method:req.method(),path:u.pathname});return route.abort()}
  if(signedIn){let data
   if(u.pathname==='/api/v1/auth/session')data={authenticated:true,member:{id:member,email:'preview-fixture@example.invalid',nickname:'체험 검수',emailVerified:false},csrfReady:true}
   else if(u.pathname==='/api/v1/me/accounts')data=[{id:'90000000-0000-4000-8000-000000000002',role:'SOURCE',label:'합성 보내는 계좌',mask:'가상 ****1001',depositCapability:'ELIGIBLE'},{id:'90000000-0000-4000-8000-000000000003',role:'TARGET',label:'합성 받는 계좌',mask:'가상 ****2001',depositCapability:'ELIGIBLE'}]
   else if(u.pathname==='/api/v1/me/transfers')data={items:[],mockTotalKrw:0,mockMonthTotalKrw:0}
   else if(u.pathname==='/api/v1/me/collection')data={items:[]}
   if(data!==undefined)return route.fulfill({status:200,contentType:'application/json',body:JSON.stringify(envelope(data))})
  }
  return route.continue()
 })
 return {context,page,requests,signedIn}
}
const state=f=>f.page.locator('.first-pack-preview').getAttribute('data-state')
async function home(f){await f.page.goto(origin+'/#/');await f.page.locator('.first-pack-preview').waitFor();await f.page.waitForLoadState('networkidle');assert.equal(await state(f),'closed')}
const storage=f=>f.page.evaluate(()=>JSON.stringify({local:Object.fromEntries(Object.entries(localStorage)),session:Object.fromEntries(Object.entries(sessionStorage))}))
async function revealed(f){await f.page.waitForFunction(()=>document.querySelector('.first-pack-preview')?.dataset.state==='revealed');assert.equal(await f.page.locator('.first-step-copy strong').innerText(),'첫걸음')}
async function closed(f){assert.equal(await state(f),'closed');assert.equal(await f.page.locator('.preview-primary').count(),0);assert.equal(await f.page.locator('.preview-again').count(),0);assert.equal(await f.page.locator('.preview-glow').count(),0);assert.equal(await f.page.locator('.preview-card').getAttribute('aria-hidden'),'true');assert.equal(await f.page.getByRole('button',{name:'체험 팩 열기',exact:true}).isEnabled(),true);assert.equal(await f.page.locator('.preview-stage').getAttribute('aria-busy'),'false');assert.equal(await f.page.locator('.packet-lid').evaluate(el=>getComputedStyle(el).animationName),'none')}
function noRequests(f,start,label){const requests=f.requests.slice(start);report.requestsDuringPreview.push({label,requests});assert.deepEqual(requests,[])}
async function focus(f,label){report.focus.push({label,value:await f.page.evaluate(()=>document.activeElement?.getAttribute('class')??document.activeElement?.tagName)});assert.equal(await f.page.locator('.preview-primary:focus').count(),0)}
async function runNormal(signedIn){
 const f=await fresh({signedIn});await home(f);const start=f.requests.length,before=await storage(f)
 const open=f.page.getByRole('button',{name:'체험 팩 열기',exact:true});await open.click();assert.equal(await state(f),'opening');assert.equal(await f.page.getByRole('button',{name:'체험 팩 열리는 중',exact:true}).isDisabled(),true);await f.page.locator('.preview-pack-button').evaluate(b=>{for(let i=0;i<30;i++)b.click()});await revealed(f)
 const oldReplay=await f.page.locator('.preview-again').elementHandle();await oldReplay.click();await closed(f);await oldReplay.evaluate(b=>{for(let i=0;i<30;i++)b.dispatchEvent(new MouseEvent('click',{bubbles:true}))});await f.page.waitForTimeout(950);await closed(f);await focus(f,signedIn?'member reset':'anonymous reset')
 await f.page.locator('.first-pack-preview').screenshot({path:`test-results/${evidence}-${signedIn?'member':'anonymous'}.png`})
 check(`${signedIn?'Member UI fixture':'Anonymous'} replay returns to a fully closed pack; no delayed reopen, glow, result, CTA or stale animation after rapid clicks`)
 const keyOpen=f.page.getByRole('button',{name:'체험 팩 열기',exact:true});await keyOpen.focus();await f.page.evaluate(()=>{window.__previewFocusMoves=0;document.addEventListener('focusin',()=>window.__previewFocusMoves++)});await keyOpen.press('Enter');await revealed(f);assert.equal(await f.page.evaluate(()=>window.__previewFocusMoves),0);await f.page.locator('.preview-again').press('Enter');await closed(f);await f.page.keyboard.press('Enter');await f.page.waitForTimeout(850);await closed(f)
 let reached=false;for(let i=0;i<20;i++){await f.page.keyboard.press('Tab');if(await f.page.locator('.preview-pack-button:focus').count()){reached=true;break}}assert.equal(reached,true);await f.page.keyboard.press('Space');await revealed(f);await f.page.locator('.preview-again').press('Space');await closed(f);await f.page.waitForTimeout(850);await closed(f)
 assert.deepEqual(await storage(f),before);noRequests(f,start,signedIn?'member reset/reopen/keyboards':'anonymous reset/reopen/keyboards')
 check(`${signedIn?'Member UI fixture':'Anonymous'} requires an explicit new Enter/Space action; reset does not steal focus or reopen, and API/localStorage/sessionStorage remain unchanged`)
 const routeStart=f.requests.length;await f.page.getByRole('button',{name:'체험 팩 열기',exact:true}).click();assert.equal(await state(f),'opening');await f.page.locator('nav a[href="#/oripa"]').click();await f.page.locator('.pack-grid').waitFor();await f.page.waitForTimeout(850);await f.page.locator('nav a[href="#/"]').click();await f.page.locator('.first-pack-preview').waitFor();await f.page.waitForLoadState('networkidle');await f.page.waitForTimeout(850);await closed(f);assert.deepEqual(await storage(f),before)
 // Catalog/home entry may read data; only read requests are permitted by the route guard above.
 assert.ok(f.requests.slice(routeStart).every(x=>x.method==='GET'))
 check(`${signedIn?'Member UI fixture':'Anonymous'} leaving during the opening cancels the old timer and reentering starts closed`)
 await f.context.close()
}
try{
 await runNormal(false);await runNormal(true)
 const f=await fresh({reducedMotion:'reduce',width:320});await home(f);const start=f.requests.length,before=await storage(f);await f.page.getByRole('button',{name:'체험 팩 열기',exact:true}).press('Enter');assert.equal(await state(f),'revealed');await f.page.locator('.preview-again').press('Space');await closed(f);await f.page.waitForTimeout(950);await closed(f);assert.equal(await f.page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);await f.page.locator('.first-pack-preview').screenshot({path:'test-results/'+evidence+'-mobile.png'});await f.page.getByRole('button',{name:'체험 팩 열기',exact:true}).press('Space');assert.equal(await state(f),'revealed');await f.page.locator('.preview-again').click();await closed(f);assert.deepEqual(await storage(f),before);noRequests(f,start,'reduced-motion mobile reset and explicit reopen');await f.context.close()
 check('320px reduced-motion preview reveals immediately only on explicit open; replay stays closed and makes no API/storage changes')
 assert.deepEqual(report.unexpectedWrites,[]);assert.deepEqual(report.externalRequests,[]);assert.deepEqual(report.pageErrors,[]);report.completedAt=new Date().toISOString();check('All isolated contexts closed with no API writes, external requests or page errors; existing users and databases were not modified')
}catch(error){report.failure={message:error.message};save();throw error}finally{await browser.close();save()}
