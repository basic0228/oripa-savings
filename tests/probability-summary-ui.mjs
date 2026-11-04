import fs from 'node:fs';import assert from 'node:assert/strict';import {uiGuideFixture} from './helpers/ui-guide-fixture.mjs';
const dir='test-results/probability-summary-ui';fs.mkdirSync(dir,{recursive:true});const checks=[];
for(const engine of ['chromium','webkit']){
 const f=await uiGuideFixture({browser:engine,executablePath:engine==='webkit'?'C:/workspace/oripa-savings/.local/browsers/webkit-2215/Playwright.exe':undefined}),{page,external,own,go,state}=f;
 let pack;const env=data=>({meta:{mode:'MOCK',realMoneyMoved:false,memberId:'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa'},data});
 function grouped(base){pack={...structuredClone(external),cards:external.cards.slice(0,2)};pack.weights=pack.cards.map((c,i)=>({cardId:c.id,weight:i?1-base:base,probability:i?1-base:base,group:i?'RARE':'BASIC'}));}
 await page.route('**/api/v1/packs/'+external.id,r=>r.fulfill({json:env(pack)}));
 await page.route('**/api/v1/me/bank-sandbox**',r=>r.fulfill({json:env({available:false,environment:'SANDBOX',accounts:[]})}));
 const box=()=>page.locator('.candidate-section>details.probability-summary'),toggle=()=>box().locator(':scope>summary');
 try{
  grouped(5/7);
  for(const width of [320,390,1280]){
   await page.setViewportSize({width,height:1000});await go('/packs/'+external.id,'.candidate-section>details.probability-summary');
   assert.equal(await box().getAttribute('open'),null);assert.match(await toggle().innerText(),/기본 제외 28.57%/);assert.equal(await box().locator('table').isVisible(),false);assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));
   await box().screenshot({path:`${dir}/${engine}-closed-${width}.png`});await toggle().focus();await page.keyboard.press('Enter');assert.ok(await box().locator('table').isVisible());assert.match(await box().locator('tbody').innerText(),/기본\s+71.43%/);await box().screenshot({path:`${dir}/${engine}-open-${width}.png`});await toggle().press('Space');assert.equal(await box().getAttribute('open'),null);checks.push({engine,width,check:'default closed, redistributed probability, keyboard, layout'});
  }
  for(const [base,expected] of [[.7,'30%'],[.66665,'33.34%'],[0,'100%'],[1,'0%']]){grouped(base);await go('/packs/'+external.id,'.candidate-section>details.probability-summary');assert.equal(await toggle().locator('strong').innerText(),'기본 제외 '+expected);checks.push({engine,check:'unrounded complement',base,expected})}
  pack.weights=[];await go('/packs/'+external.id,'.candidate-section>details.probability-summary');assert.match(await toggle().innerText(),/확률 정보 확인 중/);assert.doesNotMatch(await toggle().innerText(),/100%/);
  await go('/packs/'+own.id,'.candidate-section>details.probability-summary');assert.equal(await box().getAttribute('open'),null);assert.match(await toggle().innerText(),/모든 카드 동일 확률/);await toggle().click();assert.match(await box().innerText(),/50종 각각 2%/);checks.push({engine,check:'missing weights guarded and uniform original not mislabelled'});
  state.signed=true;await go('/packs/'+own.id,'.pack-open-button');await page.locator('.pack-open-button').click();await page.getByRole('dialog').waitFor();await page.locator('.confirm-probability>summary').click();assert.equal(await page.locator('.confirm-probability>.probability-summary').evaluate(el=>el.tagName),'DIV');assert.ok(await page.locator('.confirm-probability .probability-summary__lead').isVisible());checks.push({engine,check:'confirmation probability content retains one disclosure'});
  assert.deepEqual(state.errors,[]);assert.deepEqual(state.unexpected,[]);assert.deepEqual(state.writes,[]);
 }finally{await f.close()}
}
fs.writeFileSync(dir+'/result.json',JSON.stringify({status:'PASS',checks,realBankCalls:0,productionApplicationWrites:0},null,2));console.log(JSON.stringify({status:'PASS',checks:checks.length}));
