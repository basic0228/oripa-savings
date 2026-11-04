import fs from 'node:fs';import assert from 'node:assert/strict';import {uiGuideFixture} from './helpers/ui-guide-fixture.mjs';
const f=await uiGuideFixture(),{page,state,go,painted}=f,dir='test-results/bank-mask-ui';fs.mkdirSync(dir,{recursive:true});state.signed=true;
const memberId='aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',id='11111111-1111-4111-8111-111111111121';let legacy=true,calls=0,fail=false,hold,release;const checks=[];
const envelope=data=>({meta:{mode:'MOCK',realMoneyMoved:false,memberId,requestId:crypto.randomUUID()},data});
const snapshot=()=>({available:true,queriesAvailable:true,refreshAvailable:true,provider:'KFTC',environment:'SANDBOX',transferSupported:false,selectedAccountId:id,accounts:[{id,bankCode:'004',bankName:'검수은행',label:'생활계좌',mask:legacy?'****1234':'1234-****',numberDisplayReady:!legacy,status:'ACTIVE',selected:true,depositCapability:'UNKNOWN'}]});
await page.route('**/api/v1/me/bank-links**',async route=>{
 const req=route.request();if(req.method()==='GET')return route.fulfill({json:envelope(snapshot())});
 assert.ok(new URL(req.url()).pathname.endsWith('/refresh'));calls++;if(hold)await hold;
 if(fail){fail=false;return route.fulfill({status:503,json:{...envelope(null),error:{code:'BANK_LINK_REFRESH_FAILED',message:'fixture',retryable:true}}})}
 legacy=false;return route.fulfill({json:envelope(snapshot())});
});
try{
 await go('/accounts/linked','.bank-account');assert.equal(await page.locator('.bank-mask').innerText(),'번호 표시 재확인');assert.ok(!(await page.locator('body').innerText()).includes('****1234'));assert.equal(await page.locator('.bank-inquiry').count(),0);assert.equal(calls,0);checks.push('기존 저장값은 번호로 보여주지 않고 명시적 재확인 안내');
 hold=new Promise(resolve=>release=resolve);await page.getByRole('button',{name:'등록 정보 새로고침',exact:true}).evaluate(button=>{button.click();button.click()});await page.getByRole('button',{name:'등록 정보 새로고침',exact:true}).waitFor({state:'visible'});await page.waitForFunction(()=>document.querySelector('.bank-refresh button').disabled);assert.equal(calls,1);release();hold=undefined;
 await page.locator('.bank-mask').filter({hasText:'1234-****'}).waitFor();assert.match(await page.locator('.bank-selection').innerText(),/1234-\*\*\*\*/);assert.ok(!(await page.locator('body').innerText()).includes('****1234'));assert.match(await page.locator('.bank-mask-source').innerText(),/테스트 API/);await page.locator('.bank-inquiry').waitFor();checks.push('한 번의 재확인으로 앞자리·별표 위치 보존 및 선택 계좌 유지');
 for(const width of [1280,390,320]){await page.setViewportSize({width,height:900});await painted();assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true);await page.screenshot({path:dir+`/mask-${width}.png`,fullPage:true})}checks.push('1280·390·320px 번호·새로고침 버튼 배치');
 fail=true;await page.getByRole('button',{name:'등록 정보 새로고침',exact:true}).click();await page.getByRole('alert').filter({hasText:'등록 정보를 다시 확인하지 못했어요.'}).waitFor();assert.equal(await page.locator('.bank-mask').innerText(),'1234-****');assert.equal(await page.getByRole('button',{name:'등록 정보 새로고침',exact:true}).isEnabled(),true);checks.push('재확인 실패 시 마지막 확인 표시 유지·재시도 안내');
 hold=new Promise(resolve=>release=resolve);await page.getByRole('button',{name:'등록 정보 새로고침',exact:true}).click();await page.waitForFunction(()=>document.querySelector('.bank-refresh button').disabled);state.signed=false;await page.evaluate(()=>window.dispatchEvent(new Event('oripa:auth-expired')));release();hold=undefined;await page.waitForURL(url=>url.hash.startsWith('#/login'));assert.equal(await page.locator('.bank-mask').count(),0);checks.push('로그아웃 후 늦게 도착한 계좌 정보 폐기');
 assert.deepEqual(state.errors,[]);assert.deepEqual(state.unexpected,[]);fs.writeFileSync(dir+'/result.json',JSON.stringify({at:new Date().toISOString(),checks,calls,realBankCalls:0},null,2));console.log(JSON.stringify({passed:checks.length,calls}));
}finally{if(release)release();await f.close()}
