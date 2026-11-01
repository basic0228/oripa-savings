import { chromium } from 'playwright-core'
import assert from 'node:assert/strict'
import { mkdir,writeFile } from 'node:fs/promises'
import { packs,accounts } from '../.test-build/apps/mobile/src/api/fixtures.js'
const browser=await chromium.launch({executablePath:process.env.ORIPA_BROWSER_PATH??'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',headless:true})
try{
 const context=await browser.newContext(),a=await context.newPage(),b=await context.newPage()
 await a.goto('http://127.0.0.1:5173/',{waitUntil:'domcontentloaded',timeout:30000})
 await b.goto('http://127.0.0.1:5173/',{waitUntil:'domcontentloaded',timeout:30000})
 await Promise.all([a.getByText('저축은 차곡차곡,').waitFor(),b.getByText('저축은 차곡차곡,').waitFor()])
 await a.setViewportSize({width:390,height:844});await a.screenshot({path:'test-results/mobile-home.png',fullPage:true})
 const r={packId:packs[0].id,packVersionId:packs[0].versionId,sourceAccountId:accounts[0].id,targetAccountId:accounts[1].id,clientRequestId:crypto.randomUUID()}
 const submit=(page)=>page.evaluate(async input=>{
  const {MockSavingsApi,browserLock}=await import('/src/api/mock.ts')
  const api=new MockSavingsApi(localStorage,browserLock())
  const values=await Promise.all(Array.from({length:5},()=>api.createOpening(input)))
  return values.map(v=>v.data.opening.id)
 },r)
 const result=await Promise.all([submit(a),submit(b)])
 assert.equal(new Set(result.flat()).size,1)
 const db=await a.evaluate(()=>JSON.parse(localStorage.getItem('oripa.mock.ledger.v1')))
 assert.equal(db.openings.length,1);assert.equal(db.transfers.length,1);assert.equal(db.provider.length,1);assert.equal(db.provider[0].submissions,1)
 const report={result:'PASS',environment:'Installed Edge headless, two same-origin pages, real navigator.locks and localStorage',concurrentRequests:10,openingCount:db.openings.length,transferCount:db.transfers.length,providerSubmitCount:db.provider[0].submissions,serverGuarantee:false}
 await mkdir('test-results',{recursive:true});await writeFile('test-results/cross-tab-report.json',JSON.stringify(report,null,2));console.log(JSON.stringify(report,null,2))
}finally{await browser.close()}
