import { spawn, spawnSync } from 'node:child_process'
import { readFile, writeFile, mkdir, readdir } from 'node:fs/promises'
import { resolve, join } from 'node:path'
import http from 'node:http'
import assert from 'node:assert/strict'
import { chromium } from 'playwright-core'

const folder = resolve(process.argv[2] ?? '')
const label = process.argv[3] ?? 'stage'
const port = Number(process.argv[4] ?? 4174)
const base = `http://127.0.0.1:${port}/`
if (!folder || !['stage', 'extracted'].includes(label)) throw new Error('Usage: node delivery-tools/verify-delivery.mjs PACKAGE_FOLDER stage|extracted')
const out = resolve('test-results', `delivery-${label}`)
await mkdir(out, { recursive: true })
const report = { result: 'PENDING', phase: label, node: process.version, launchCommand: `node ./serve-demo.mjs --port ${port}`, runtimeDependenciesInstalled: false, checks: [], screenshots: [], browserErrors: [], externalRequests: [] }
const pass = name => { report.checks.push({ name, result: 'PASS' }); console.log('PASS', name) }
const env = { ...process.env }
for (const key of ['FINANCE_PROVIDER','VITE_FINANCE_PROVIDER','ALLOW_LIVE_TRANSFERS','VITE_ALLOW_LIVE_TRANSFERS','FINANCE_API_BASE_URL','FINANCE_CREDENTIAL_REF']) delete env[key]
const child = spawn(process.execPath, ['./serve-demo.mjs', '--port', String(port)], { cwd: folder, env, windowsHide: true, stdio: ['ignore', 'pipe', 'pipe'] })
let output = ''
const ready = new Promise((resolveReady, reject) => {
  const deadline = setTimeout(() => reject(new Error('Local launcher did not become ready in 20s')), 20000)
  child.stdout.on('data', data => { output += data; if (output.includes(`ORIPA_LOCAL_URL=${base}`)) { clearTimeout(deadline); resolveReady() } })
  child.stderr.on('data', data => { output += data })
  child.on('exit', code => { clearTimeout(deadline); reject(new Error(`Local launcher exited (${code}): ${output.trim()}`)) })
})
let browser
try {
  await ready; pass('Extractable package starts with documented Node command and no npm install')
  const response = await fetch(base)
  assert.equal(response.status, 200); assert.match(response.headers.get('content-security-policy'), /connect-src 'none'/)
  const html = await response.text(); assert.match(html, /ORIPA/)
  const assetNames = await readdir(join(folder, 'www', 'assets'))
  for (const name of assetNames) assert.equal((await fetch(`${base}assets/${name}`)).status, 200)
  pass('Packaged HTML, JS and CSS return 200 with network-disabled CSP')
  assert.equal((await fetch(base, { method: 'POST' })).status, 405)
  assert.equal((await fetch(`${base}serve-demo.mjs`)).status, 404)
  assert.equal((await fetch(`${base}api/v1/openings`)).status, 404)
  const rawStatus = (path, host) => new Promise((done, reject) => { const req = http.request({ hostname: '127.0.0.1', port, path, headers: { Host: host ?? `127.0.0.1:${port}` } }, res => {res.resume();done(res.statusCode)}); req.on('error',reject);req.end() })
  assert.equal(await rawStatus('/assets/%2e%2e/README.txt'),404)
  assert.equal(await rawStatus('/', 'untrusted.invalid'),403)
  pass('Static launcher rejects writes, traversal, foreign Host and business API routes')
  for (const denied of [{ FINANCE_PROVIDER:'LIVE' },{ ALLOW_LIVE_TRANSFERS:'true' },{ FINANCE_API_BASE_URL:'https://invalid.example.test' }]) {
    const rejected = spawnSync(process.execPath,['./serve-demo.mjs'], { cwd:folder,env:{...env,...denied},encoding:'utf8',windowsHide:true,timeout:15000 })
    assert.notEqual(rejected.status,0);assert.match(rejected.stderr,/LIVE_DISABLED/)
  }
  pass('Packaged launcher refuses LIVE, live-transfer enablement and finance URL configuration')
  browser = await chromium.launch({ executablePath: 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe', headless:true })
  const context = await browser.newContext({ viewport:{width:1280,height:1000},reducedMotion:'reduce' })
  await context.route('**/*', route => { const url=new URL(route.request().url()); if(url.hostname==='127.0.0.1'||url.protocol==='data:')return route.continue();report.externalRequests.push(route.request().url());return route.abort() })
  const page=await context.newPage();page.setDefaultTimeout(15000);page.on('pageerror',e=>report.browserErrors.push(e.message))
  const shot=async name=>{await page.screenshot({path:join(out,`${name}.png`),fullPage:true});report.screenshots.push(`${name}.png`)}
  const ledger=()=>page.evaluate(()=>{const raw=localStorage.getItem('oripa.mock.ledger.v1');return raw?JSON.parse(raw):null})
  await page.goto(base,{waitUntil:'domcontentloaded'});await page.getByText('작은 저축이,').waitFor();await shot('01-home-desktop')
  await page.locator('.hero-panel').click();await page.getByRole('button',{name:'모의 송금 정보 확인 →'}).waitFor();await shot('02-pack-detail')
  await page.getByRole('button',{name:'모의 송금 정보 확인 →'}).click();await shot('03-transfer-review');assert.equal(await ledger(),null)
  await page.getByRole('slider').press('ArrowRight');assert.equal(await page.getByRole('slider').inputValue(),'0');assert.equal(await ledger(),null)
  await page.getByRole('slider').press('End');await page.waitForURL(/transaction/);await page.getByRole('button',{name:'저장된 카드 개봉하기'}).waitFor()
  const first=(await ledger()).grants[0].id
  await page.getByRole('button',{name:'저장된 카드 개봉하기'}).click();await shot('04-card-result')
  await page.reload();await page.getByText('모의 카드 · ACTIVE',{exact:false}).waitFor();assert.equal((await ledger()).grants[0].id,first);assert.equal((await ledger()).grants.length,1)
  await page.getByRole('link',{name:'컬렉션 보기 →',exact:true}).click();await page.getByText('1종 · 1장 · 모의 수집 기록').waitFor();await shot('05-collection')
  await page.goto(`${base}#/history`);await page.getByText('모의 저축 내역', {exact:false}).first().waitFor().catch(()=>{});await page.locator('.history-row').waitFor();await shot('06-history')
  pass('Production bundle completes sample transfer, fixed card reveal/reload, collection and history')
  await page.evaluate(()=>localStorage.clear());await page.goto(`${base}?scenario=unknown#/oripa`,{waitUntil:'domcontentloaded'});await page.locator('.pack-item').first().click();await page.getByRole('button',{name:'모의 송금 정보 확인 →'}).click();await page.getByText('모의 테스트 시나리오',{exact:true}).click();await page.locator('details select').selectOption('UNKNOWN');await page.getByRole('slider').press('End');await page.getByText('UNKNOWN / UNKNOWN',{exact:true}).waitFor();await shot('07-unknown')
  await page.reload();await page.getByText('UNKNOWN / UNKNOWN',{exact:true}).waitFor();assert.equal((await ledger()).openings.length,1);assert.equal((await ledger()).grants.length,0)
  await page.locator('.wordmark').click();await page.locator('.hero-panel').click();assert.equal(await page.getByRole('button',{name:'모의 송금 정보 확인 →'}).isDisabled(),true)
  pass('Production bundle restores UNKNOWN and blocks another transfer without granting a card')
  await page.evaluate(()=>localStorage.clear());await page.setViewportSize({width:390,height:844});await page.goto(`${base}?view=mobile#/`,{waitUntil:'domcontentloaded'});await page.getByText('작은 저축이,').waitFor();assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);await shot('08-home-mobile')
  pass('Production bundle renders at 390px without horizontal overflow')
  assert.deepEqual(report.browserErrors,[]);assert.deepEqual(report.externalRequests,[])
  pass('No browser exceptions or attempted external HTTP requests in packaged run')
  report.result='PASS'
} catch(error) {report.result='FAIL';report.failure=error.message;process.exitCode=1}
finally {
  if(browser)await browser.close()
  child.kill()
  await writeFile(join(out,'verification.json'),JSON.stringify(report,null,2))
  console.log(JSON.stringify(report,null,2))
}
