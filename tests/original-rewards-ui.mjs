import {chromium} from 'playwright-core'
import fs from 'node:fs'
import assert from 'node:assert/strict'

// Creates one synthetic member and MOCK opening, on an isolated local test API only.
const origin='http://127.0.0.1:5185',out='test-results/original-rewards-ui.json'
const report={at:new Date().toISOString(),origin,checks:[],pageErrors:[],screens:[]}
const save=()=>fs.writeFileSync(out,JSON.stringify(report,null,2))
const check=name=>{report.checks.push({name,result:'PASS'});save();console.log('PASS',name)}
const browser=await chromium.launch({executablePath:process.env.ORIPA_BROWSER_PATH??'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',headless:true})
const context=await browser.newContext({viewport:{width:1280,height:1000}}),page=await context.newPage(),writes=[]
page.setDefaultTimeout(25000)
page.on('pageerror',e=>report.pageErrors.push(e.message))
page.on('request',r=>{if(r.method()!=='GET'&&new URL(r.url()).pathname.startsWith('/api/'))writes.push({path:new URL(r.url()).pathname,body:r.postDataJSON()})})
await context.route('**/*',r=>new URL(r.request().url()).origin===origin?r.continue():r.abort())
async function api(path,body,status=200){const token=(await context.cookies()).find(c=>c.name==='ORIPA_XSRF')?.value;const r=body===undefined?await context.request.get(origin+'/api/v1'+path):await context.request.post(origin+'/api/v1'+path,{headers:{Origin:origin,'X-ORIPA-CSRF':token??''},data:body});const value=await r.json();assert.equal(r.status(),status,path+' '+value.error?.code);assert.equal(value.meta.realMoneyMoved,false);return value.data}
async function nav(path){await page.goto(origin+'/#'+path)}
async function waitOpening(id,status){for(let i=0;i<100;i++){const v=await api('/openings/'+id);if(v.openingStatus===status)return v;await new Promise(r=>setTimeout(r,200))}throw Error('Opening did not reach '+status)}
async function decoded(){await page.evaluate(async()=>{await Promise.all([...document.images].map(img=>img.decode().catch(()=>{})));await Promise.all([...document.querySelectorAll('svg image')].map(img=>new Promise(resolve=>{const i=new Image();i.onload=resolve;i.onerror=resolve;i.src=img.getAttribute('href')})));await Promise.all([...document.querySelectorAll('[style]')].map(el=>{const u=getComputedStyle(el).backgroundImage.match(/url\("?([^"\)]+)"?\)/)?.[1];return u?new Promise(resolve=>{const i=new Image();i.onload=resolve;i.onerror=resolve;i.src=u}):Promise.resolve()}));await new Promise(r=>requestAnimationFrame(()=>requestAnimationFrame(r)))})}
async function shot(name,selector){await decoded();const file='test-results/original-rewards-'+name+'.png';await page.locator(selector).screenshot({path:file});report.screens.push(file)}
try{
 const health=await api('/mock/health');assert.equal(health.database,'oripa_mock_test')
 const plans=(await api('/packs')).items.filter(p=>p.originalSeriesId);assert.equal(plans.length,9)
 await nav('/catalog/series/moonharbor');await page.locator('.original-reward-plans a').first().waitFor();assert.equal(await page.locator('.original-reward-plans a').count(),3)
 const before=writes.length,storage=await page.evaluate(()=>JSON.stringify({...localStorage}))
 await page.getByRole('button',{name:'팩 미리 열어보기'}).click();await page.locator('.springfire-result .springfire-card').waitFor();assert.equal(writes.length,before);assert.equal(await page.evaluate(()=>JSON.stringify({...localStorage})),storage)
 check('Free preview remains separate from saving grants and collection storage')
 const plan=plans.find(p=>p.originalSeriesId==='moonharbor'&&p.amountKrw===5000)
 await page.locator(`.original-reward-plans a[href="#/packs/${plan.id}"]`).click();await page.locator('.detail-copy button.primary:not([disabled])').waitFor();await page.getByRole('button',{name:'후보 카드 더 보기'}).click();await page.getByRole('button',{name:'후보 카드 더 보기'}).click();assert.equal(await page.locator('.candidate-section .original-reward').count(),50)
 assert.match(await page.locator('.original-amount-picker').innerText(),/금액을 높여도 지급 수량과 확률은 같아요/)
 await page.locator('.detail-copy button.primary').click();await page.waitForURL(/#\/login/);assert.ok(decodeURIComponent(page.url()).includes('returnTo=/packs/'+plan.id))
 const member={email:'original-ui-'+crypto.randomUUID()+'@example.invalid',password:crypto.randomUUID()+'!aA9',nickname:'원본지급화면검수'}
 await api('/auth/session');await api('/auth/register',member,201)
 await page.getByLabel('이메일',{exact:true}).fill(member.email);await page.getByLabel('비밀번호',{exact:true}).fill(member.password);await page.getByRole('button',{name:'로그인',exact:true}).click();await page.waitForURL(origin+'/#/packs/'+plan.id);await page.locator('.detail-copy button.primary:not([disabled])').waitFor()
 assert.equal(writes.filter(w=>w.path==='/api/v1/openings').length,0)
 check('Original series offers all three amounts and login returns to the selected pack without submitting')
 await page.locator('.detail-copy button.primary').click();await page.getByRole('dialog').waitFor();await page.waitForFunction(()=>document.querySelector('#transfer-slider')?.disabled===false)
 assert.match(await page.getByRole('dialog').innerText(),/5,000원/)
 await page.locator('#transfer-slider').evaluate(el=>{el.value='100';el.dispatchEvent(new Event('input',{bubbles:true}));for(let i=0;i<2;i++)el.dispatchEvent(new Event('change',{bubbles:true}))})
 await page.waitForURL(/#\/transaction\//);const id=page.url().split('/transaction/')[1];await waitOpening(id,'GRANTED');await page.getByRole('button',{name:'내 카드 열어보기',exact:true}).waitFor()
 assert.equal(writes.filter(w=>w.path==='/api/v1/openings').length,1);const submitted=writes.find(w=>w.path==='/api/v1/openings').body;assert.equal(submitted.probabilityVersionId,plan.probabilityVersionId);assert.equal(submitted.catalogPackId,undefined)
 assert.ok((await page.locator('.sealed-pack img').getAttribute('src')).startsWith('/assets/originals/rewards/v1/'))
 await shot('sealed-1280','.reveal-stage')
 await page.getByRole('button',{name:'내 카드 열어보기',exact:true}).evaluate(el=>{for(let i=0;i<20;i++)el.click()});const view=await waitOpening(id,'REVEALED'),card=view.grant.card;await page.locator('.original-reward').waitFor();assert.equal(await page.locator('.original-reward').getAttribute('data-original-card-code'),card.originalArt.id)
 assert.deepEqual(card,plan.cards.find(c=>c.id===card.id));assert.ok(card.originalArt.id.startsWith('SF02-'))
 for(const width of [1280,375,320]){await page.setViewportSize({width,height:1000});await shot('result-'+width,'.transaction-page');assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false)}
 check('Successful saving renders the frozen original pack and matching drawn card; repeated slider/reveal events do not duplicate grants')
 await page.reload();await page.locator('.original-reward').waitFor();assert.deepEqual((await api('/openings/'+id)).grant.card,card)
 await nav('/collection');await page.locator('.original-reward').waitFor();assert.equal(await page.locator('.original-reward').getAttribute('data-original-card-code'),card.originalArt.id);assert.equal(await page.locator('.collection-grid>article').count(),1);await shot('collection-320','.collection-grid')
 await nav('/history');assert.match(await page.locator('.history-row').innerText(),/달빛나루/)
 await page.getByRole('button',{name:'로그아웃',exact:true}).click();await page.waitForURL(origin+'/#/');await nav('/transaction/'+id);await page.waitForURL(/#\/login/);await page.getByLabel('이메일',{exact:true}).fill(member.email);await page.getByLabel('비밀번호',{exact:true}).fill(member.password);await page.getByRole('button',{name:'로그인',exact:true}).click();await page.locator('.original-reward').waitFor();assert.deepEqual((await api('/openings/'+id)).grant.card,card)
 check('Refresh, history, collection and a fresh login retain the same server grant')
 await page.locator('.test-controls summary').click();await page.getByRole('button',{name:'이 기록 되돌리기 · 카드도 제외돼요',exact:true}).click();await page.waitForFunction(()=>document.querySelector('[data-opening-status]')?.getAttribute('data-opening-status')==='REVERSED');assert.equal((await api('/me/collection')).items.length,0);assert.equal((await api('/openings/'+id)).grant.status,'REVOKED')
 assert.deepEqual(report.pageErrors,[]);report.openingId=id;report.grantId=view.grant.id;report.cardId=card.id;report.completedAt=new Date().toISOString();check('Reversal removes the matching reward from collection and retains the history; no JavaScript errors')
}catch(e){report.failure=e.message;await page.screenshot({path:'test-results/original-rewards-ui-failure.png',fullPage:true}).catch(()=>{});throw e}finally{await browser.close();save()}
