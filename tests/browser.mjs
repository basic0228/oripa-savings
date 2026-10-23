import { chromium } from 'playwright-core'
import assert from 'node:assert/strict'
import { mkdir, writeFile } from 'node:fs/promises'
import { packs, accounts } from '../.test-build/apps/mobile/src/api/fixtures.js'

const base='http://127.0.0.1:5173/'
const output='test-results'
await mkdir(output,{recursive:true})
const report={environment:'Installed Microsoft Edge, headless; local Vite; browser demo only',checks:[],errors:[],externalRequests:[],screenshots:[]}
const browser=await chromium.launch({executablePath:process.env.ORIPA_BROWSER_PATH??'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',headless:true})
const context=await browser.newContext({viewport:{width:1280,height:1000},reducedMotion:'reduce'})
await context.route('**/*',route=>{const url=new URL(route.request().url());if(url.hostname==='127.0.0.1'||url.protocol==='data:')return route.continue();report.externalRequests.push(route.request().url());return route.abort()})
const page=await context.newPage()
page.on('pageerror',e=>report.errors.push(e.message))
page.setDefaultTimeout(12000)
const check=(name)=>{report.checks.push({name,result:'PASS'});console.log('PASS',name)}
const ledger=()=>page.evaluate(()=>{const text=localStorage.getItem('oripa.mock.ledger.v1');return text?JSON.parse(text):null})
async function shot(name){await page.screenshot({path:`${output}/${name}.png`,fullPage:true});report.screenshots.push(`${name}.png`)}
async function pack(){await page.goto(`${base}#/packs/${packs[0].id}`);await page.getByRole('button',{name:'모의 송금 정보 확인 →'}).waitFor()}
async function submit(scenario='SUCCESS'){
  await pack();await page.getByRole('button',{name:'모의 송금 정보 확인 →'}).click()
  if(scenario!=='SUCCESS'){await page.getByText('모의 테스트 시나리오',{exact:true}).click();await page.locator('details select').selectOption(scenario)}
  await page.getByRole('slider').focus();await page.getByRole('slider').press('End')
  await page.waitForURL(/transaction/)
}
async function reset(){await page.evaluate(()=>localStorage.clear());await page.goto(`${base}?fresh=${Date.now()}#/`);await page.getByText('작은 저축이,').waitFor()}
try{
  await page.goto(base);await page.getByText('작은 저축이,').waitFor()
  await page.getByRole('note').filter({hasText:'실제 돈이 이동하지 않습니다'}).waitFor();check('Desktop home renders with persistent MOCK notice')
  await shot('desktop-home')
  await pack();await page.getByRole('button',{name:'모의 송금 정보 확인 →'}).click()
  await page.getByRole('slider').press('ArrowRight');assert.equal(await page.getByRole('slider').inputValue(),'0');assert.equal(await ledger(),null)
  await page.getByRole('button',{name:'송금 확인 닫기'}).click();assert.equal(await ledger(),null);check('Partial slider and close create no opening or transfer')
  await page.getByLabel('받는 가상 계좌').selectOption(accounts[2].id)
  await page.getByRole('button',{name:'모의 송금 정보 확인 →'}).click();assert.equal(await page.getByRole('slider').isDisabled(),true);check('UNKNOWN deposit capability disables confirmation slider')
  await page.getByRole('button',{name:'송금 확인 닫기'}).click();await page.getByLabel('받는 가상 계좌').selectOption(accounts[1].id)
  await submit();await page.getByText('PROCESSING / PROCESSING',{exact:true}).waitFor();check('Processing state is visible and hides the bottom navigation')
  assert.equal(await page.locator('nav.bottom-nav').count(),0)
  await page.getByRole('button',{name:'저장된 카드 개봉하기'}).waitFor();let d=await ledger();assert.equal(d.openings.length,1);assert.equal(d.transfers.length,1);assert.equal(d.grants.length,1);const grant=d.grants[0].id
  await page.reload();await page.getByRole('button',{name:'저장된 카드 개봉하기'}).waitFor();await page.getByText('연출 건너뛰고 저장된 결과 보기 →',{exact:true}).click();await page.getByText('모의 카드 · ACTIVE',{exact:false}).waitFor();d=await ledger();assert.equal(d.grants.length,1);assert.equal(d.grants[0].id,grant);check('Successful transfer, reload and reveal preserve one fixed card')
  await shot('desktop-result')
  await page.getByRole('link',{name:'컬렉션 보기 →',exact:true}).click();await page.getByText('1종 · 1장 · 모의 수집 기록').waitFor();check('Collection aggregates the successful mock grant')
  await page.goto(`${base}#/my`);await page.getByRole('heading',{name:'1,000원',exact:true}).waitFor();check('My page shows receipt-confirmed mock savings only')
  await reset();await submit('UNKNOWN');await page.getByText('UNKNOWN / UNKNOWN',{exact:true}).waitFor();await shot('desktop-unknown');await page.reload();await page.getByText('UNKNOWN / UNKNOWN',{exact:true}).waitFor()
  const unknown=(await ledger()).openings[0].id
  await page.goto(`${base}#/packs/${packs[0].id}`);assert.equal(await page.getByRole('button',{name:'모의 송금 정보 확인 →'}).isDisabled(),true)
  d=await ledger();assert.equal(d.openings.length,1);assert.equal(d.grants.length,0);assert.equal(d.provider[0].submissions,1);check('UNKNOWN survives reload and blocks new transfer and card grant')
  await page.goto(`${base}#/transaction/${unknown}`);await page.getByText('UNKNOWN / UNKNOWN',{exact:true}).waitFor();await page.getByText('시연용 상태 이벤트 (실제 금융 응답 아님)',{exact:true}).click();await page.getByRole('button',{name:'기존 건 수취 성공 확정'}).click();await page.getByRole('button',{name:'저장된 카드 개봉하기'}).waitFor();d=await ledger();assert.equal(d.openings.length,1);assert.equal(d.provider[0].submissions,1);assert.equal(d.grants.length,1);check('Explicit mock resolution reuses existing transfer and grants once')
  await reset();await submit('FAILED');await page.getByText('FAILED / FAILED',{exact:true}).waitFor();d=await ledger();assert.equal(d.grants.length,0);await page.goto(`${base}#/my`);await page.getByRole('heading',{name:'0원',exact:true}).waitFor();check('Final failure grants no card and contributes zero savings')
  await reset();await submit('DEBIT_ONLY');await page.getByText('UNKNOWN / DEBIT_ONLY',{exact:true}).waitFor();assert.equal(await page.getByRole('button',{name:'기존 건 최종 실패 확정'}).count(),0);d=await ledger();assert.equal(d.grants.length,0);check('DEBIT_ONLY maps to opening UNKNOWN and offers no final-failure action')
  await reset();await page.setViewportSize({width:390,height:844});await page.goto(base);await page.getByText('작은 저축이,').waitFor();assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);await shot('mobile-home');check('390px mobile home has no horizontal overflow')
  await submit();await page.getByRole('button',{name:'저장된 카드 개봉하기'}).waitFor();await page.getByRole('button',{name:'저장된 카드 개봉하기'}).click();await shot('mobile-result');assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);check('Mobile slider flow and stored result render without horizontal overflow')
  assert.deepEqual(report.errors,[]);assert.deepEqual(report.externalRequests,[]);check('No uncaught browser errors or attempted external HTTP requests')
}catch(e){report.errors.push(e.stack??e.message);await shot('failure').catch(()=>{});process.exitCode=1}
finally{await writeFile(`${output}/browser-report.json`,JSON.stringify(report,null,2));await browser.close();console.log(JSON.stringify(report,null,2))}
