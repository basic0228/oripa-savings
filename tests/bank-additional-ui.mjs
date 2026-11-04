import fs from 'node:fs';
import assert from 'node:assert/strict';
import {uiGuideFixture} from './helpers/ui-guide-fixture.mjs';

const f=await uiGuideFixture(),{page,state,own,go,painted}=f,dir='test-results/bank-additional-ui';
fs.mkdirSync(dir,{recursive:true});state.signed=true;
const report={at:new Date().toISOString(),checks:[],screens:[],realBankCalls:0,productionApplicationWrites:0};
const memberId='aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',first='11111111-1111-4111-8111-111111111121',second='22222222-2222-4222-8222-222222222232';
let selected=first,hold,renewFailure=false,recipientFailure=false;
const calls=[];
const envelope=data=>({meta:{mode:'MOCK',realMoneyMoved:false,memberId,requestId:crypto.randomUUID()},data});
const accounts=()=>[{id:first,bankCode:'004',bankName:'KB국민은행',label:'생활 테스트 계좌',mask:'1234-****',numberDisplayReady:true,transferAgreed:true,status:'ACTIVE',selected:selected===first,depositCapability:'UNKNOWN'},{id:second,bankCode:'003',bankName:'IBK기업은행',label:'저축 테스트 계좌',mask:'****5678',numberDisplayReady:true,transferAgreed:true,status:'ACTIVE',selected:selected===second,depositCapability:'UNKNOWN'}];
const snapshot=()=>({available:true,queriesAvailable:true,renewAvailable:true,registrationAvailable:true,refreshAvailable:true,provider:'KFTC',environment:'SANDBOX',transferSupported:false,transferConsentEnabled:true,selectedAccountId:selected,accounts:accounts()});
const fail=(route,code)=>route.fulfill({status:code==='BANK_REAUTH_REQUIRED'?422:503,json:{...envelope(null),error:{code,message:'fixture'}}});
await page.route('**/api/v1/me/bank-links**',async route=>{
 const req=route.request(),path=new URL(req.url()).pathname;
 if(req.method()==='GET')return route.fulfill({json:envelope(snapshot())});
 calls.push(path);const body=req.postDataJSON();
 if(path.endsWith('/selection')){selected=body.accountId??undefined;return route.fulfill({json:envelope(snapshot())})}
 if(hold)await hold;
 if(path.endsWith('/renew')){assert.deepEqual(body,{});if(renewFailure){renewFailure=false;return fail(route,'BANK_REAUTH_REQUIRED')}return route.fulfill({json:envelope(snapshot())})}
 assert.ok(path.endsWith('/registration'));assert.deepEqual(body,{});const accountId=path.split('/').at(-2);
 assert.ok([first,second].includes(accountId));
 return route.fulfill({json:envelope({accountId,bankName:accountId===first?'KB국민은행':'IBK기업은행',mask:accountId===first?'1234-****':'****5678',holderMasked:'홍*동',accountType:'1',active:true,inquiryAgreed:true,transferAgreed:true,inquiryAgreedAt:'2026-11-04T01:00:00Z',transferAgreedAt:'2026-11-04T01:01:00Z',checkedAt:new Date().toISOString()})});
});
await page.route('**/api/v1/me/bank-sandbox**',async route=>{
 const req=route.request(),path=new URL(req.url()).pathname;
 if(req.method()==='GET')return route.fulfill({json:envelope({available:true,recipientAvailable:true,environment:'SANDBOX',realMoneyMoved:false,consentEnabled:true,setupRequired:false,accounts:accounts()})});
 calls.push(path);const input=req.postDataJSON();
 assert.ok(!('amountKrw'in input));assert.ok(!('userId'in input));
 if(path.endsWith('/preview'))return route.fulfill({json:envelope({allowed:input.sourceAccountId!==input.targetAccountId,reasonCode:input.sourceAccountId===input.targetAccountId?'BANK_SANDBOX_SAME_ACCOUNT':undefined,dailyRewardQuota:{limit:100,used:0,remaining:100,day:'2026-11-04',timeZone:'Asia/Seoul',resetsAt:'2026-11-04T15:00:00Z',basis:'OPENING_CREATED_DATE'},amountKrw:own.amountKrw})});
 assert.ok(path.endsWith('/recipient'),'No opening or transfer may be submitted by the lookup');
 if(hold)await hold;
 if(recipientFailure){recipientFailure=false;return fail(route,'BANK_RECIPIENT_QUERY_FAILED')}
 return route.fulfill({json:envelope({targetAccountId:input.targetAccountId,bankName:'IBK기업은행',mask:'****5678',holderMasked:'홍*동',amountKrw:own.amountKrw,receivable:true,checkedAt:new Date().toISOString(),environment:'SANDBOX',realMoneyMoved:false})});
});
const count=suffix=>calls.filter(path=>path.endsWith(suffix)).length;
async function shot(name){await painted();const file=dir+'/'+name+'.png';await page.screenshot({path:file,fullPage:true});report.screens.push(file)}
async function enterBank(){await go('/accounts/linked?configure=savings&returnTo=/packs/'+own.id,'.savings-settings[open]');await page.getByRole('button',{name:/은행 이체 테스트 연결한 계좌/}).click();await page.getByLabel('송금 계좌',{exact:true}).selectOption(first);await page.getByLabel('저축할 계좌',{exact:true}).selectOption(second);await page.getByRole('button',{name:'저장하고 팩으로 돌아가기',exact:true}).click();await page.locator('.pack-open-button').click();await page.waitForFunction(()=>{const b=document.querySelector('.sandbox-recipient button');return b&&!b.disabled})}
try{
 await go('/accounts/linked','.bank-inquiry');assert.equal(count('/registration'),0);assert.equal(count('/renew'),0);await page.getByRole('tab',{name:'등록·동의',exact:true}).click();
 await page.getByRole('button',{name:'등록·동의 확인',exact:true}).click();await page.locator('.bank-registration-info').waitFor();
 assert.match(await page.locator('.bank-registration-info').innerText(),/홍\*동/);assert.match(await page.locator('.bank-registration-info').innerText(),/수시입출금/);assert.match(await page.locator('.bank-registration-info').innerText(),/10:0?0|10시/);
 assert.equal(count('/registration'),1);report.checks.push('등록·동의 정보는 명시적으로 조회하며 예금주·계좌번호를 마스킹하고 동의 일시를 한국 시간으로 표시');
 await page.locator('.bank-account').last().getByRole('button',{name:'기본 계좌로 선택',exact:true}).click();await page.locator('.bank-inquiry-mask').filter({hasText:'****5678'}).waitFor();assert.equal(await page.locator('.bank-registration-info').count(),0);
 await page.locator('.bank-tools summary').click();let release;hold=new Promise(resolve=>release=resolve);const before=count('/renew');await page.locator('.bank-renew-button').evaluate(button=>{for(let n=0;n<8;n++)button.click()});
 await page.getByRole('button',{name:'인증 갱신',exact:true}).and(page.locator('[disabled]')).waitFor();assert.equal(count('/renew'),before+1);release();hold=undefined;
 await page.locator('.bank-status').filter({hasText:'인증을 갱신했어요'}).waitFor();assert.match(await page.locator('.bank-inquiry-mask').innerText(),/5678/);report.checks.push('인증 갱신은 중복 입력을 차단하고 기존 선택 계좌를 유지');
 renewFailure=true;await page.getByRole('button',{name:'인증 갱신',exact:true}).click();await page.getByRole('alert').filter({hasText:/다시|인증/}).waitFor();assert.match(await page.locator('.bank-inquiry-mask').innerText(),/5678/);report.checks.push('갱신 실패를 재인증 안내로 표시하고 기존 목록·선택 유지');
 await page.locator('.bank-tools summary').click();for(const width of [1280,390,320]){await page.setViewportSize({width,height:1000});await page.getByRole('button',{name:'등록·동의 확인',exact:true}).click();await page.locator('.bank-registration-info').waitFor();assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);await shot('consents-'+width)}report.checks.push('등록·동의 조회 결과와 갱신 버튼은 1280·390·320px에서 가로 넘침 없이 배치');
 hold=new Promise(resolve=>release=resolve);await page.getByRole('button',{name:'등록·동의 확인',exact:true}).click();await page.locator('.bank-registration-button[disabled]').waitFor();state.signed=false;await page.evaluate(()=>window.dispatchEvent(new Event('oripa:auth-expired')));release();hold=undefined;await page.waitForURL(u=>u.hash.startsWith('#/login'));assert.equal(await page.locator('.bank-registration-info').count(),0);report.checks.push('로그아웃 중 늦게 도착한 등록 정보는 이전 회원 화면에 표시되지 않음');
 state.signed=true;await enterBank();assert.equal(count('/recipient'),0);await page.getByRole('button',{name:'받을 계좌 확인',exact:true}).click();await page.locator('.sandbox-recipient [role=status]').waitFor();assert.match(await page.locator('.sandbox-recipient').innerText(),/홍\*동/);assert.match(await page.locator('.sandbox-recipient').innerText(),/1,000원/);assert.equal(count('/recipient'),1);assert.equal(count('/openings'),0);report.checks.push('수취조회는 선택한 팩의 고정 금액을 서버로 확인하고 이체·카드 지급 요청 없이 마스킹 결과 표시');
 await page.getByRole('button',{name:'계좌 설정 변경 →',exact:true}).click();await page.locator('.savings-settings[open]').waitFor();await page.getByLabel('송금 계좌',{exact:true}).selectOption(second);assert.equal(await page.locator('.settings-save button').isDisabled(),true);await page.getByLabel('저축할 계좌',{exact:true}).selectOption(first);await page.getByRole('button',{name:'저장하고 팩으로 돌아가기',exact:true}).click();await page.locator('.pack-open-button').click();await page.waitForFunction(()=>!document.querySelector('.sandbox-recipient button').disabled);assert.equal(await page.locator('.sandbox-recipient [role=status]').count(),0);recipientFailure=true;await page.getByRole('button',{name:'받을 계좌 확인',exact:true}).click();await page.getByRole('alert').filter({hasText:'받을 계좌를 확인하지 못했어요'}).waitFor();assert.equal(await page.locator('.sandbox-recipient [role=status]').count(),0);await page.getByRole('button',{name:'받을 계좌 확인',exact:true}).click();await page.locator('.sandbox-recipient [role=status]').waitFor();report.checks.push('계좌 변경 시 수취 결과 초기화·동일 계좌 차단·수취조회 실패 후 재시도');
 for(const width of [1280,390,320]){await page.setViewportSize({width,height:1000});assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);await shot('recipient-'+width)}report.checks.push('수취조회 안내·버튼·결과는 1280·390·320px 화면에 맞게 배치');
 hold=new Promise(resolve=>release=resolve);await page.getByRole('button',{name:'받을 계좌 확인',exact:true}).click();await page.locator('.sandbox-recipient button[disabled]').waitFor();state.signed=false;await page.evaluate(()=>window.dispatchEvent(new Event('oripa:auth-expired')));release();hold=undefined;await page.locator('.sandbox-picker').waitFor({state:'detached'});assert.equal(await page.locator('.sandbox-recipient [role=status]').count(),0);report.checks.push('로그아웃 중 늦은 수취 결과 폐기');
 assert.deepEqual(state.errors,[]);assert.deepEqual(state.unexpected,[]);assert.deepEqual(state.writes,[]);report.status='PASS';console.log(JSON.stringify({status:report.status,checks:report.checks.length,realBankCalls:0}));
}catch(error){report.status='FAIL';report.failure=error.stack;console.error(error);process.exitCode=1;await shot('failure').catch(()=>{})}
finally{report.pageErrors=state.errors;report.calls=calls;await f.close();fs.writeFileSync(dir+'/result.json',JSON.stringify(report,null,2))}
