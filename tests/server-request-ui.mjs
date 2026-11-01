import { createServer } from 'vite'
import { chromium } from 'playwright-core'
import { packs, accounts } from '../.test-build/apps/mobile/src/api/fixtures.js'
import { mkdirSync,writeFileSync } from 'node:fs'
import assert from 'node:assert/strict'
process.env.VITE_DATA_MODE='SERVER'
const server=await createServer({configFile:'apps/mobile/vite.config.ts',server:{port:5176,host:'127.0.0.1',strictPort:true}})
const report={scope:'Vue + HTTP fixture wiring only, not backend/DB guarantees',checks:[]}
let browser
const meta={mode:'MOCK',realMoneyMoved:false,requestId:crypto.randomUUID()}
try{
 await server.listen()
 browser=await chromium.launch({executablePath:process.env.ORIPA_BROWSER_PATH??'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',headless:true})
 for(const status of [422,503]){
  const context=await browser.newContext()
  const requests=[],errors=[]
  await context.route('**/api/v1/**',async r=>{
   const req=r.request(),url=new URL(req.url()),path=url.pathname
   let data={}
   if(path==='/api/v1/openings'){
    requests.push(req.postDataJSON())
    return r.fulfill({status,contentType:'application/json',body:JSON.stringify({meta,error:{code:status===422?'ACCOUNT_NOT_ELIGIBLE':'MOCK_TEMPORARILY_UNAVAILABLE',message:status===422?'샘플 계좌 재선택 필요':'접수 결과 불명확',retryable:status===503,nextAction:status===422?'CHANGE_ACCOUNT':'RETRY_SAME_REQUEST'}})})
   }
   if(path==='/api/v1/packs')data={items:packs}
   else if(path==='/api/v1/me/accounts')data=accounts
   else if(path.endsWith('/transfer-preview'))data={pack:packs[0],source:accounts[0],target:accounts[1],allowed:true}
   else if(path==='/api/v1/me/transfers')data={items:[],mockTotalKrw:0,mockMonthTotalKrw:0}
   else if(path==='/api/v1/me/collection')data={items:[]}
   return r.fulfill({status:200,contentType:'application/json',body:JSON.stringify({meta,data})})
  })
  const page=await context.newPage();page.setDefaultTimeout(10000);page.on('pageerror',e=>{errors.push(e.message);console.log('Page error',e.message)})
  await page.goto('http://127.0.0.1:5176/#/packs/'+packs[0].id)
  try { await page.getByRole('button',{name:/보낼 금액 확인/}).click() } catch(e) { console.log('PAGE TEXT',await page.locator('body').innerText());throw e }
  await page.getByRole('slider').press('End')
  await page.getByRole('alert').filter({hasText:status===422?'샘플 계좌 재선택 필요':'접수 결과 불명확'}).first().waitFor()
  const pending=await page.evaluate(()=>localStorage.getItem('oripa.server.pending-request.v1'))
  if(status===422){
   assert.equal(pending,null)
   await page.reload()
   await page.getByRole('button',{name:/보낼 금액 확인/}).waitFor()
   assert.equal(requests.length,1)
   report.checks.push({name:'422 pre-acceptance rejection clears cached key and reload does not replay rejected request',result:'PASS'})
  }else{
   assert.ok(pending)
   const key=JSON.parse(pending).clientRequestId
   await page.reload()
   await page.getByRole('alert').filter({hasText:'접수 결과 불명확'}).waitFor()
   assert.equal(requests.length,2);assert.equal(requests[1].clientRequestId,key)
   assert.equal(JSON.parse(await page.evaluate(()=>localStorage.getItem('oripa.server.pending-request.v1'))).clientRequestId,key)
   report.checks.push({name:'503 uncertainty preserves the same key and re-entry retries that request',result:'PASS'})
  }
  assert.deepEqual(errors,[])
  await context.close()
 }
 mkdirSync('test-results',{recursive:true});writeFileSync('test-results/server-request-ui.json',JSON.stringify(report,null,2));console.log(JSON.stringify(report))
}finally{if(browser)await browser.close();await server.close()}
