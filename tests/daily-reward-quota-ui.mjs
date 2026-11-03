import fs from 'node:fs';
import assert from 'node:assert/strict';
import {uiGuideFixture} from './helpers/ui-guide-fixture.mjs';

const f=await uiGuideFixture(),{page,state,own,go}=f;
const dir='test-results/daily-reward-quota-ui';fs.mkdirSync(dir,{recursive:true});state.signed=true;
let remaining=2,legacy=false,posts=0;
const memberId='aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa';
const envelope=data=>({meta:{mode:'MOCK',realMoneyMoved:false,memberId,requestId:crypto.randomUUID()},data});
const accounts=[{id:'11111111-1111-4111-8111-111111111111',label:'체험 입출금',mask:'****1001',role:'SOURCE',accountType:'DEMAND',depositCapability:'ELIGIBLE',sample:true},{id:'22222222-2222-4222-8222-222222222222',label:'체험 자유적금',mask:'****2001',role:'TARGET',accountType:'FREE_INSTALLMENT_SAVINGS',depositCapability:'ELIGIBLE',sample:true}];
const message='오늘의 카드 보상 3회를 모두 이용했어요. 한국 시간 자정 이후 다시 이용해 주세요.';
const checks=[];
await page.route('**/api/v1/packs/*/transfer-preview?*',route=>route.fulfill({json:envelope({pack:own,source:accounts[0],target:accounts[1],allowed:remaining>0,reason:remaining?undefined:message,reasonCode:remaining?undefined:'DAILY_REWARD_LIMIT_REACHED',...(!legacy?{dailyRewardQuota:{limit:3,used:3-remaining,remaining,day:'2026-11-04',timeZone:'Asia/Seoul',resetsAt:'2026-11-04T15:00:00Z',basis:'OPENING_CREATED_DATE'}}:{})})}));
await page.route('**/api/v1/openings',route=>{posts++;return route.fulfill({status:422,json:{...envelope(null),error:{code:'DAILY_REWARD_LIMIT_REACHED',message,retryable:false,nextAction:'WAIT_UNTIL_NEXT_DAY'}}})});
try{
  await go('/packs/'+own.id,'.account-panel');
  await page.locator('.account-panel .reward-quota').waitFor();assert.match(await page.locator('.account-panel').innerText(),/오늘 2회 남았어요/);
  const submit=()=>page.getByRole('button',{name:'보낼 금액 확인 →',exact:true});assert.equal(await submit().isEnabled(),true);
  await submit().click();assert.match(await page.getByRole('dialog').innerText(),/회원당 하루 3회/);checks.push('남은 횟수와 한국 시간 기준을 상세·최종 확인에 표시');

  remaining=0;await go('/packs/'+own.id,'.account-panel');await page.getByRole('alert').filter({hasText:message}).waitFor();assert.equal(await submit().isDisabled(),true);assert.doesNotMatch(await page.locator('.account-panel').innerText(),/다른 계좌를 골라/);assert.equal(posts,0);checks.push('한도 도달 시 송금 버튼 차단·계좌 오류와 구분');
  await page.setViewportSize({width:390,height:844});await page.locator('.account-panel').scrollIntoViewIfNeeded();assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true);await page.screenshot({path:dir+'/limit-mobile.png',fullPage:true});

  remaining=1;await go('/packs/'+own.id,'.account-panel');await submit().click();await page.getByRole('slider').press('End');await page.getByRole('dialog').getByRole('alert').filter({hasText:message}).waitFor();assert.equal(posts,1);assert.equal(await page.getByRole('slider').inputValue(),'0');assert.ok(!page.url().includes('/transaction/'));checks.push('미리보기 후 한도 경합에도 서버 오류 안내·중복 전송 없음');

  legacy=true;await go('/packs/'+own.id,'.account-panel');assert.equal(await page.locator('.reward-quota').count(),0);assert.equal(await submit().isEnabled(),true);checks.push('이전 미리보기 응답과 호환');
  assert.deepEqual(state.errors,[]);assert.deepEqual(state.unexpected,[]);
  fs.writeFileSync(dir+'/result.json',JSON.stringify({at:new Date().toISOString(),checks,posts,realBankCalls:0},null,2));console.log(JSON.stringify({passed:checks.length,posts}));
}finally{await f.close()}
