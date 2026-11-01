import { createServer } from 'vite'
import { chromium } from 'playwright-core'
import assert from 'node:assert/strict'
import { mkdirSync, writeFileSync } from 'node:fs'
import net from 'node:net'
// Refuse to send requests to an unrelated process on the reserved backend port.
await new Promise((resolve,reject)=>{
 const s=net.connect({host:'127.0.0.1',port:8087})
 s.on('connect',()=>{s.destroy();reject(new Error('8087 is occupied; offline verification refused'))})
 s.on('error',e=>e.code==='ECONNREFUSED'?resolve():reject(e))
 s.setTimeout(3000,()=>{s.destroy();reject(new Error('8087 status uncertain'))})
})
process.env.VITE_DATA_MODE='SERVER'
const server=await createServer({configFile:'apps/mobile/vite.config.ts',server:{port:5176,host:'127.0.0.1',strictPort:true}})
let browser
const report={scope:'SERVER mode offline guard only, not a DB/UI integration pass',checks:[],pageErrors:[],externalRequests:[]}
const legacy=JSON.stringify({version:1,syntheticSentinel:'preserve-existing-browser-data'})
try{
 await server.listen()
 browser=await chromium.launch({executablePath:process.env.ORIPA_BROWSER_PATH??'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',headless:true})
 const context=await browser.newContext({viewport:{width:1280,height:900}})
 await context.addInitScript(value=>localStorage.setItem('oripa.mock.ledger.v1',value),legacy)
 await context.route('**/*',r=>{const u=new URL(r.request().url());if(u.hostname==='127.0.0.1'||u.protocol==='data:')return r.continue();report.externalRequests.push(u.href);return r.abort()})
 const page=await context.newPage()
 page.on('pageerror',e=>report.pageErrors.push(e.message))
 await page.goto('http://127.0.0.1:5176/')
 await page.getByRole('alert').filter({hasText:'로컬 백엔드'}).waitFor()
 assert.equal(await page.evaluate(()=>localStorage.getItem('oripa.mock.ledger.v1')),legacy)
 assert.equal(await page.evaluate(()=>localStorage.getItem('oripa.server.pending-request.v1')),null)
 assert.ok(await page.getByRole('note').filter({hasText:'실제 돈이 이동하지 않습니다'}).count())
 assert.equal(await page.getByRole('button',{name:/보낼 금액 확인/}).count(),0)
 assert.deepEqual(report.pageErrors,[]);assert.deepEqual(report.externalRequests,[])
 mkdirSync('test-results',{recursive:true})
 await page.screenshot({path:'test-results/server-offline.png',fullPage:true})
 report.checks=['Visible backend-offline error','Persistent MOCK notice','Synthetic legacy ledger preserved','No browser fallback or new pending transfer','No page errors or external requests'].map(name=>({name,result:'PASS'}))
 writeFileSync('test-results/server-offline.json',JSON.stringify(report,null,2))
 console.log(JSON.stringify(report))
}finally{if(browser)await browser.close();await server.close()}
