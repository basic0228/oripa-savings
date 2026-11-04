import fs from 'node:fs';import assert from 'node:assert/strict';import {uiGuideFixture} from './helpers/ui-guide-fixture.mjs';
const f=await uiGuideFixture(),{page,state,go,painted}=f,dir='test-results/multiple-bank-ui';fs.mkdirSync(dir,{recursive:true});state.signed=true;
const memberId='aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',kb='11111111-1111-4111-8111-111111111121',ibk='22222222-2222-4222-8222-222222222232';let imported=false,refreshes=0,failNext=false;
const accounts=()=>[{id:kb,bankCode:'004',bankName:'KB국민은행',label:'입출금',mask:'1234-****',numberDisplayReady:true,status:'ACTIVE',selected:true,depositCapability:'UNKNOWN'},...(imported?[{id:ibk,bankCode:'003',bankName:'IBK기업은행',label:'입출금',mask:'****5678',numberDisplayReady:true,status:'ACTIVE',selected:false,depositCapability:'UNKNOWN'}]:[])];
const snapshot=()=>({available:true,queriesAvailable:false,refreshAvailable:true,provider:'KFTC',environment:'SANDBOX',transferSupported:false,selectedAccountId:kb,accounts:accounts()});
const envelope=data=>({meta:{mode:'MOCK',realMoneyMoved:false,memberId,requestId:crypto.randomUUID()},data});
await page.route('**/api/v1/me/bank-links**',route=>{
 const req=route.request();if(req.method()==='GET')return route.fulfill({json:envelope(snapshot())});
 assert.ok(new URL(req.url()).pathname.endsWith('/refresh'));assert.deepEqual(req.postDataJSON(),{});refreshes++;
 if(failNext){failNext=false;return route.fulfill({status:503,json:{...envelope(null),error:{code:'BANK_LINK_REFRESH_FAILED',message:'fixture',retryable:true}}})}
 imported=true;return route.fulfill({json:envelope(snapshot())});
});
const checks=[];
try{
 await go('/accounts/linked','.bank-account');assert.equal(await page.locator('.bank-account').count(),1);assert.match(await page.locator('.bank-list-title').innerText(),/등록한 계좌 1개/);
 await page.getByRole('button',{name:'등록 정보 새로고침',exact:true}).click();await page.getByRole('status').filter({hasText:'새 계좌 1개를 목록에 추가했어요.'}).waitFor();assert.equal(await page.locator('.bank-account').count(),2);assert.match(await page.locator('.bank-list-title').innerText(),/등록한 계좌 2개/);assert.match(await page.locator('.bank-account').filter({hasText:'IBK기업은행'}).innerText(),/\*\*\*\*5678/);assert.match(await page.locator('.bank-selection').innerText(),/KB국민은행/);checks.push('기존 국민은행 선택 유지·새 기업은행 표시·추가 개수 안내');
 await page.getByRole('button',{name:'등록 정보 새로고침',exact:true}).click();await page.getByRole('status').filter({hasText:'등록 정보를 다시 확인했어요.'}).waitFor();assert.equal(await page.locator('.bank-account').count(),2);await go('/accounts/linked','.bank-account');assert.equal(await page.locator('.bank-account').count(),2);checks.push('반복 새로고침과 페이지 재진입에서도 두 계좌 유지·중복 없음');
 failNext=true;await page.getByRole('button',{name:'등록 정보 새로고침',exact:true}).click();await page.getByRole('alert').filter({hasText:'등록 정보를 다시 확인하지 못했어요.'}).waitFor();assert.equal(await page.locator('.bank-account').count(),2);checks.push('동기화 실패 시 기존 은행 목록 보존');
 for(const width of [1280,390,320]){await page.setViewportSize({width,height:900});await painted();assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true);await page.screenshot({path:dir+`/banks-${width}.png`,fullPage:true})}checks.push('1280·390·320px 두 은행과 등록 개수 배치');
 assert.deepEqual(state.errors,[]);assert.deepEqual(state.unexpected,[]);fs.writeFileSync(dir+'/result.json',JSON.stringify({at:new Date().toISOString(),checks,refreshes,realBankCalls:0},null,2));console.log(JSON.stringify({passed:checks.length,refreshes}));
}finally{await f.close()}
