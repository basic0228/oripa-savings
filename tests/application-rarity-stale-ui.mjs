import assert from 'node:assert/strict';
import fs from 'node:fs';
import {uiGuideFixture} from './helpers/ui-guide-fixture.mjs';
const results=[];
for(const engine of ['chromium','webkit']){
 const f=await uiGuideFixture({browser:engine,executablePath:engine==='webkit'?'C:/workspace/oripa-savings/.local/browsers/webkit-2215/Playwright.exe':undefined});
 const {page,external,state,go}=f;state.signed=true;let pack={...structuredClone(external),probabilityVersionId:'binding-before'},reads=0;const requests=[];
 const env=data=>({meta:{mode:'MOCK',realMoneyMoved:false,memberId:'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa'},data});
 await page.route('**/api/v1/packs/'+external.id,r=>{reads++;return r.fulfill({json:env(pack)})});
 await page.route('**/api/v1/me/bank-sandbox**',r=>r.fulfill({json:env({available:false,environment:'SANDBOX',accounts:[]})}));
 await page.route('**/api/v1/packs/'+external.id+'/transfer-preview**',r=>r.fulfill({json:env({pack,allowed:true})}));
 await page.route('**/api/v1/openings',r=>{requests.push(r.request().postDataJSON());pack={...pack,versionId:crypto.randomUUID(),probabilityVersionId:'binding-after'};return r.fulfill({status:409,json:{...env(null),error:{code:'PACK_VERSION_CHANGED',message:'Changed fixture version'}}})});
 try{
  await go('/packs/'+external.id,'.pack-open-button');await page.locator('.pack-open-button').click();await page.getByRole('dialog').waitFor();
  await page.locator('#transfer-slider').evaluate(e=>{e.value='100';e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}))});
  await page.waitForFunction(()=>!document.querySelector('[role="dialog"]'));
  await page.waitForFunction(()=>document.body.textContent.includes('새 확률을 확인'));
  assert.equal(requests.length,1);assert.equal(requests[0].probabilityVersionId,'binding-before');assert.ok(reads>=2);
  await page.waitForTimeout(200);assert.equal(requests.length,1);
  await page.locator('.pack-open-button').click();await page.getByRole('dialog').waitFor();assert.equal(await page.locator('#transfer-slider').inputValue(),'0');
  await page.keyboard.press('Escape');assert.equal(await page.getByRole('dialog').count(),0);assert.equal(requests.length,1);
  assert.deepEqual(state.errors,[]);assert.deepEqual(state.unexpected,[]);results.push({engine,staleRejected:true,detailReloaded:true,explicitReconfirmation:true,noAutomaticResubmit:true});
 }finally{await f.close()}
}
fs.mkdirSync('test-results/application-rarity-stale-ui',{recursive:true});fs.writeFileSync('test-results/application-rarity-stale-ui/result.json',JSON.stringify({status:'PASS',results,realBankCalls:0,productionWrites:0},null,2));console.log(JSON.stringify({status:'PASS',results}));
