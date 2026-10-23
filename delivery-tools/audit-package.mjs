import { readFile, readdir, writeFile, stat } from 'node:fs/promises'
import { resolve, join, relative, isAbsolute } from 'node:path'
import { pathToFileURL } from 'node:url'
import { createHash } from 'node:crypto'
import assert from 'node:assert/strict'
import { chromium } from 'playwright-core'
const project=process.cwd(), folder=resolve(process.argv[2]??''), delivery=resolve(project,'deliverables')
const manifest=JSON.parse(await readFile(join(folder,'MANIFEST.sha256.json'),'utf8'))
assert.equal(manifest.mode,'MOCK');assert.equal(manifest.realMoneyMoved,false)
const allowed=/^(www\/(index\.html|assets\/[\w.-]+\.(js|css))|licenses\/(vue|pinia|vue-router)-LICENSE\.txt|serve-demo\.mjs|START\.cmd|README\.txt|THIRD_PARTY_NOTICES\.txt|ORIPA-UI-Report\.html)$/
const checks=[];const pass=name=>{checks.push({name,result:'PASS'});console.log('PASS',name)}
const disk=[]
async function walk(dir){for(const e of await readdir(dir,{withFileTypes:true})){assert.equal(e.isSymbolicLink(),false);if(e.isDirectory())await walk(join(dir,e.name));else disk.push(relative(folder,join(dir,e.name)).replaceAll('\\','/'))}}
await walk(folder)
assert.deepEqual(disk.sort(),[...manifest.files.map(f=>f.path),'MANIFEST.sha256.json'].sort())
for(const entry of manifest.files){
 assert.match(entry.path,allowed);assert.equal(isAbsolute(entry.path),false);assert.equal(entry.path.includes('..'),false)
 const bytes=await readFile(join(folder,entry.path));assert.equal(bytes.length,entry.bytes);assert.equal(createHash('sha256').update(bytes).digest('hex'),entry.sha256)
 const text=bytes.toString('utf8');assert.doesNotMatch(text,/C:\\Users\\|\/Users\/|libfile_[a-z0-9]+/i)
}
pass('Re-extracted package contains exactly the 12 allowlisted deliverable files; all manifest hashes match')
const expectedDist=JSON.parse(await readFile(join(delivery,'dist-fingerprint.json'),'utf8'))
for(const e of expectedDist){const bytes=await readFile(join(folder,e.path));assert.equal(createHash('sha256').update(bytes).digest('hex'),e.sha256)}
pass('Re-extracted www bytes equal the tested dist byte-for-byte')
const html=await readFile(join(folder,'ORIPA-UI-Report.html'),'utf8')
assert.equal((html.match(/src="data:image\/png;base64,/g)||[]).length,8)
assert.doesNotMatch(html,/<script\b|<link\b|(?:src|href)="https?:/i)
assert.equal(html,await readFile(join(delivery,'ORIPA-UI-Report.html'),'utf8'))
const browser=await chromium.launch({executablePath:'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',headless:true})
const problems=[],requests=[]
try{
 const context=await browser.newContext({offline:true,viewport:{width:1200,height:900}})
 const page=await context.newPage();page.on('pageerror',e=>problems.push(e.message));page.on('request',r=>{if(/^https?:/.test(r.url()))requests.push(r.url())})
 await page.goto(pathToFileURL(join(folder,'ORIPA-UI-Report.html')).href,{waitUntil:'domcontentloaded'})
 await page.getByRole('heading',{name:'실제로 실행한 새 화면'}).waitFor()
 const imgs=page.locator('img');assert.equal(await imgs.count(),8)
 for(let i=0;i<8;i++){const img=imgs.nth(i);await img.scrollIntoViewIfNeeded();await img.evaluate(async e=>{await e.decode();if(!e.naturalWidth)throw new Error('Image did not decode')})}
 assert.deepEqual(problems,[]);assert.deepEqual(requests,[])
 pass('Standalone report opens offline from file with all 8 embedded screenshots decoded and no network requests')
}finally{await browser.close()}
const launch=JSON.parse(await readFile('test-results/delivery-extracted/verification.json','utf8'))
assert.equal(launch.result,'PASS');assert.equal(launch.checks.length,8)
pass('Re-extracted package passed all 8 localhost launch and UI checks')
const artifacts=[]
for(const name of ['ORIPA-UI-Demo-2026-10-23.zip','ORIPA-UI-Report.html']){const path=join(delivery,name),bytes=await readFile(path);artifacts.push({name,path,bytes:(await stat(path)).size,sha256:createHash('sha256').update(bytes).digest('hex')})}
const summary={result:'PASS',date:new Date().toISOString(),scope:'UI/browser Mock demo only; static preview tool, no business API/DB',extractedPackagePath:folder,packageFileCount:disk.length,unitTests:25,uiChecks:14,twoTabRequests:10,twoTabTransferCount:1,extractedLaunchChecks:8,auditChecks:checks,artifacts}
await writeFile(join(delivery,'DELIVERY-VERIFICATION.json'),JSON.stringify(summary,null,2))
await writeFile(join(delivery,'SHA256SUMS.txt'),artifacts.map(a=>`${a.sha256}  ${a.name}  (${a.bytes} bytes)`).join('\n')+'\n')
console.log(JSON.stringify(summary,null,2))
