import assert from 'node:assert/strict';
import fs from 'node:fs';
import {uiGuideFixture} from './helpers/ui-guide-fixture.mjs';
const results=[];
for(const engine of ['chromium','webkit']){
 const f=await uiGuideFixture({browser:engine,executablePath:engine==='webkit'?'C:/workspace/oripa-savings/.local/browsers/webkit-2215/Playwright.exe':undefined});
 const {page,external,state,go}=f;state.signed=true;
 const member='aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',source='11111111-1111-4111-8111-111111111121',target='22222222-2222-4222-8222-222222222232';
 const initialVersion=external.versionId,nextVersion=crypto.randomUUID();let pack={...structuredClone(external),probabilityVersionId:'binding-before'},reads=0;const requests=[];
 const env=data=>({meta:{mode:'MOCK',realMoneyMoved:false,memberId:member},data});
 await page.addInitScript(({member,source,target})=>localStorage.setItem(`oripa.savings.preferences.v1.${member}`,JSON.stringify({mode:'bank',mock:{source:'',target:''},bank:{source,target}})),{member,source,target});
 await page.route('**/api/v1/packs/'+external.id,r=>{reads++;return r.fulfill({json:env(pack)})});
 await page.route('**/api/v1/packs/'+external.id+'/transfer-preview**',r=>r.fulfill({json:env({pack,allowed:true})}));
 await page.route('**/api/v1/me/bank-sandbox**',r=>{
  const path=new URL(r.request().url()).pathname;
  if(r.request().method()==='GET')return r.fulfill({json:env({available:true,environment:'SANDBOX',recipientAvailable:false,accounts:[{id:source,bankCode:'004',bankName:'Source fixture',mask:'1234-****',numberDisplayReady:true,transferAgreed:true,status:'ACTIVE'},{id:target,bankCode:'003',bankName:'Target fixture',mask:'****5678',numberDisplayReady:true,transferAgreed:true,status:'ACTIVE'}]})});
  if(path.endsWith('/preview'))return r.fulfill({json:env({allowed:true,amountKrw:pack.amountKrw})});
  assert.ok(path.endsWith('/openings'));requests.push(r.request().postDataJSON());pack={...pack,versionId:nextVersion,probabilityVersionId:'binding-after'};
  return r.fulfill({status:409,json:{...env(null),error:{code:'PACK_VERSION_CHANGED',message:'Changed sandbox fixture version'}}});
 });
 const submit=()=>page.locator('#sandbox-transfer-slider').evaluate(e=>{e.value='100';e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}))});
 try{
  await go('/packs/'+external.id,'.pack-open-button');await page.waitForFunction(()=>document.querySelector('.sandbox-picker'));
  await page.locator('.pack-open-button').click();await page.getByRole('dialog').waitFor();assert.equal(await page.locator('#sandbox-transfer-slider').inputValue(),'0');
  await page.waitForFunction(()=>!document.querySelector('#sandbox-transfer-slider').disabled);await submit();
  await page.waitForFunction(()=>!document.querySelector('[role="dialog"]'));
  await page.waitForFunction(()=>document.body.textContent.includes('새 확률을 확인'));
  assert.equal(requests.length,1);assert.equal(requests[0].packVersionId,initialVersion);assert.equal(requests[0].probabilityVersionId,'binding-before');assert.ok(reads>=2);
  assert.equal(await page.evaluate(member=>localStorage.getItem(`oripa.server.sandbox-request.v1.${member}`),member),null);
  await page.waitForTimeout(200);assert.equal(requests.length,1);
  await page.locator('.pack-open-button').click();await page.getByRole('dialog').waitFor();assert.equal(await page.locator('#sandbox-transfer-slider').inputValue(),'0');
  await page.waitForFunction(()=>!document.querySelector('#sandbox-transfer-slider').disabled);assert.equal(requests.length,1);
  await submit();await page.waitForFunction(()=>!document.querySelector('[role="dialog"]'));await page.waitForTimeout(200);
  assert.equal(requests.length,2);assert.equal(requests[1].packVersionId,nextVersion);assert.equal(requests[1].probabilityVersionId,'binding-after');assert.notEqual(requests[1].clientRequestId,requests[0].clientRequestId);
  for(const input of requests){assert.equal(input.sourceAccountId,source);assert.equal(input.targetAccountId,target);assert.ok(!('amountKrw' in input));assert.ok(!('userId' in input));}
  assert.deepEqual(state.errors,[]);assert.deepEqual(state.unexpected,[]);assert.deepEqual(state.writes,[]);
  results.push({engine,staleDialogClosed:true,detailReloaded:true,newVersionRequiresExplicitConfirmation:true,noAutomaticResubmit:true,requests:requests.length});
 }finally{await f.close()}
}
fs.mkdirSync('test-results/application-rarity-sandbox-stale-ui',{recursive:true});fs.writeFileSync('test-results/application-rarity-sandbox-stale-ui/result.json',JSON.stringify({status:'PASS',results,realBankCalls:0,productionWrites:0},null,2));console.log(JSON.stringify({status:'PASS',results}));