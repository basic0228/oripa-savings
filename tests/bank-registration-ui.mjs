import fs from 'node:fs';import assert from 'node:assert/strict';import {uiGuideFixture} from './helpers/ui-guide-fixture.mjs';
const f=await uiGuideFixture(),{page,state,go,painted}=f,dir='test-results/bank-registration-ui';fs.mkdirSync(dir,{recursive:true});state.signed=true;
const origin='http://127.0.0.1:5188',memberId='aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',account='11111111-1111-4111-8111-111111111121';
let linked=false,selected,starts=0,completions=0,emptyFailure=false;const checks=[];
const snapshot=()=>({available:true,queriesAvailable:false,provider:'KFTC',environment:'SANDBOX',transferSupported:false,selectedAccountId:selected,accounts:linked?[{id:account,bankCode:'004',bankName:'검수은행',label:'생활계좌',mask:'****1234',status:'ACTIVE',selected:selected===account,depositCapability:'UNKNOWN'}]:[]});
const envelope=data=>({meta:{mode:'MOCK',realMoneyMoved:false,memberId,requestId:crypto.randomUUID()},data});
await page.route('**/api/v1/me/bank-links**',route=>{
 const req=route.request(),path=new URL(req.url()).pathname;
 if(req.method()==='GET')return route.fulfill({json:envelope(snapshot())});
 const body=req.postDataJSON();
 if(path.endsWith('/start')){starts++;return route.fulfill({json:envelope({authorizationUrl:'https://testapi.openbanking.or.kr/oauth/2.0/authorize?response_type=code&scope=login%20inquiry&auth_type=0&register_info=A&state='+('s'.repeat(32)),expiresAt:'2026-11-04T12:00:00Z'})})}
 if(path.endsWith('/complete')){completions++;assert.equal(body.ticket,'ui-registration-ticket');if(emptyFailure)return route.fulfill({status:422,json:{...envelope(null),error:{code:'BANK_LINK_NO_ACCOUNTS',message:'No inquiry accounts',retryable:false}}});linked=true;return route.fulfill({json:envelope(snapshot())})}
 if(path.endsWith('/selection')){selected=body.accountId;return route.fulfill({json:envelope(snapshot())})}
 if(path.endsWith('/unlink')){linked=false;selected=undefined;return route.fulfill({json:envelope(snapshot())})}
 throw new Error('Unexpected registration action');
});
await page.route('https://testapi.openbanking.or.kr/oauth/2.0/authorize?*',route=>route.fulfill({contentType:'text/html; charset=utf-8',body:`<!doctype html><html lang="ko"><meta charset="utf-8"><h1>금융결제원 인증 화면 검수</h1><button onclick="location.href='${origin}/#/accounts/linked?complete=ui-registration-ticket'">본인 인증 완료 (검수)</button></html>`}));
try{
 await go('/accounts/linked','.bank-register');assert.match(await page.locator('.bank-register').innerText(),/금융결제원 테스트 환경/);assert.equal(await page.locator('.bank-register li').count(),3);assert.equal(await page.locator('input').count(),0);checks.push('테스트 환경·등록 절차·은행 화면 입력 위치 표시');
 for(const width of [1280,390,320]){await page.setViewportSize({width,height:900});await painted();assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true);await page.screenshot({path:dir+`/registration-${width}.png`,fullPage:true})}checks.push('1280·390·320px 배치와 버튼 접근성');
 await page.getByRole('button',{name:'계좌 연결하기 →',exact:true}).click();await page.getByRole('button',{name:'본인 인증 완료 (검수)'}).waitFor();assert.equal(new URL(page.url()).host,'testapi.openbanking.or.kr');checks.push('등록 버튼으로 허용된 금융결제원 인증 주소 이동');
 await page.getByRole('button',{name:'본인 인증 완료 (검수)'}).click();await page.locator('.bank-account').waitFor();assert.equal(starts,1);assert.equal(completions,1);assert.ok(!page.url().includes('complete='));assert.match(await page.locator('.bank-account').innerText(),/\*\*\*\*1234/);checks.push('인증 완료 후 계좌 목록 표시·일회성 완료 값 제거');
 await page.getByRole('button',{name:'기본 계좌로 선택',exact:true}).click();await page.locator('.bank-selection').filter({hasText:'****1234'}).waitFor();checks.push('등록한 계좌 선택');
 await page.getByRole('button',{name:'연결 해제',exact:true}).click();await page.locator('.bank-dialog-actions .primary').click();await page.getByText('아직 연결한 계좌가 없어요.',{exact:true}).waitFor();checks.push('해제 후 등록 시작 화면 복귀');
 await go('/accounts/linked?link=cancelled','.bank-register');assert.match(await page.getByRole('status').innerText(),/취소/);assert.equal(starts,1);assert.equal(await page.getByRole('button',{name:'계좌 연결하기 →',exact:true}).isEnabled(),true);checks.push('인증 취소 후 직접 다시 시작');
 emptyFailure=true;await go('/accounts/linked?complete=ui-registration-ticket','.bank-register');await page.getByRole('alert').filter({hasText:'조회에 동의한 계좌를 찾지 못했어요.'}).waitFor();assert.ok(!page.url().includes('complete='));assert.equal(await page.getByRole('button',{name:'계좌 연결하기 →',exact:true}).isEnabled(),true);checks.push('조회 동의 계좌가 없으면 테스트 정보·계좌 선택 확인 안내');
 assert.deepEqual(state.errors,[]);assert.deepEqual(state.unexpected,[]);fs.writeFileSync(dir+'/result.json',JSON.stringify({at:new Date().toISOString(),checks,starts,completions,realBankCalls:0},null,2));console.log(JSON.stringify({passed:checks.length,starts,completions}));
}finally{await f.close()}
