import fs from 'node:fs';
import assert from 'node:assert/strict';
import {uiGuideFixture} from './helpers/ui-guide-fixture.mjs';
const f=await uiGuideFixture(),{page,state,go,painted}=f,dir='test-results/bank-inquiry-ui';fs.mkdirSync(dir,{recursive:true});state.signed=true;
const report={at:new Date().toISOString(),checks:[],screens:[],calls:[]};
const member='aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',first='11111111-1111-4111-8111-111111111121',second='22222222-2222-4222-8222-222222222232';
let selected=first,hold,failNext=false;
const envelope=data=>({meta:{mode:'MOCK',realMoneyMoved:false,memberId:member,requestId:crypto.randomUUID()},data});
const snapshot=()=>({available:true,queriesAvailable:true,provider:'FIXTURE_BANK',environment:'TEST',transferSupported:false,selectedAccountId:selected,
 accounts:[{id:first,bankCode:'T01',bankName:'검수 은행',label:'생활 계좌',mask:'****1001',status:'ACTIVE',selected:selected===first,depositCapability:'UNKNOWN'},
 {id:second,bankCode:'T02',bankName:'두 번째 검수 은행',label:'저축 조회 계좌',mask:'****2001',status:'ACTIVE',selected:selected===second,depositCapability:'UNKNOWN'}]});
await page.route('**/api/v1/me/bank-links**',async route=>{
 const request=route.request(),path=new URL(request.url()).pathname,body=request.method()==='POST'?request.postDataJSON():undefined;
 report.calls.push({method:request.method(),path,body});
 if(request.method()==='GET')return route.fulfill({json:envelope(snapshot())});
 if(path.endsWith('/selection')){selected=body.accountId??undefined;return route.fulfill({json:envelope(snapshot())})}
 const accountId=path.split('/').at(-2);assert.ok([first,second].includes(accountId));
 if(hold)await hold;
 if(failNext){failNext=false;return route.fulfill({status:503,json:{meta:envelope(null).meta,error:{code:'BANK_LINK_QUERY_FAILED',message:'계좌 정보를 조회하지 못했어요. 잠시 후 다시 확인해 주세요.'}}})}
 if(path.endsWith('/balance')){assert.deepEqual(body,{});return route.fulfill({json:envelope({accountId,balanceKrw:accountId===first?12345:22222,availableKrw:12000,bankName:'검수 은행',productName:'조회 검수 통장',accountType:'2',checkedAt:new Date().toISOString()})})}
 if(path.endsWith('/transactions')){assert.ok(Object.keys(body).every(key=>['fromDate','toDate','direction','cursor'].includes(key)));if(body.cursor)assert.equal(body.cursor,'opaque-ui-next-page');
  return route.fulfill({json:envelope({accountId,items:[{date:body.fromDate,time:'12:00:00',direction:'입금',type:'대체',description:body.cursor?'다음 거래':'첫 입금',amountKrw:1000,balanceAfterKrw:12345}],...(body.cursor?{}:{nextCursor:'opaque-ui-next-page'}),checkedAt:new Date().toISOString()})})}
 throw new Error('Unexpected bank inquiry request');
});
const reads=()=>report.calls.filter(c=>/\/(balance|transactions)$/.test(c.path));
async function shot(name){await painted();const file=dir+'/'+name+'.png';await page.screenshot({path:file,fullPage:true});report.screens.push(file)}
try{
 await go('/accounts/linked','.bank-inquiry');assert.equal(reads().length,0);report.checks.push('Opening or selecting the account screen never automatically queries the bank');
 let release;hold=new Promise(resolve=>release=resolve);await page.locator('.bank-balance-button').evaluate(button=>{for(let n=0;n<10;n++)button.click()});
 await page.locator('.bank-balance-button[disabled]').waitFor();assert.equal(reads().length,1);release();hold=undefined;
 await page.locator('.bank-balance').filter({hasText:'12,345원'}).waitFor();assert.equal(reads().filter(c=>c.path.endsWith('/balance')).length,1);
 report.checks.push('Explicit balance lookup is scoped to the selected account and repeated input sends one request');
 await page.getByRole('tab',{name:'거래내역',exact:true}).click();await page.getByRole('button',{name:'거래내역 조회',exact:true}).click();await page.locator('.bank-transactions li').filter({hasText:'첫 입금'}).waitFor();
 await page.getByRole('button',{name:'다음 거래 더 보기',exact:true}).click();await page.locator('.bank-transactions li').filter({hasText:'다음 거래'}).waitFor();
 assert.equal(await page.locator('.bank-transactions li').count(),2);assert.equal(await page.locator('.bank-more-button').count(),0);
 assert.equal(reads().filter(c=>c.path.endsWith('/transactions')).length,2);report.checks.push('Transaction paging reuses only the opaque server cursor and appends the requested page');
 const before=reads().length;await page.getByLabel('입출금 구분').selectOption('I');assert.equal(await page.locator('.bank-transactions').count(),0);assert.equal(reads().length,before);
 failNext=true;await page.getByRole('tab',{name:'거래내역',exact:true}).click();await page.getByRole('button',{name:'거래내역 조회',exact:true}).click();await page.locator('.bank-inquiry [role=alert]').waitFor();assert.equal(await page.locator('.bank-transactions').count(),0);
 await page.getByRole('tab',{name:'거래내역',exact:true}).click();await page.getByRole('button',{name:'거래내역 조회',exact:true}).click();await page.locator('.bank-transactions li').waitFor();
 await page.locator('.bank-account').last().getByRole('button',{name:'기본 계좌로 선택',exact:true}).click();await page.locator('.bank-selection').filter({hasText:'****2001'}).waitFor();
 assert.equal(await page.locator('.bank-balance').count(),0);assert.equal(await page.locator('.bank-transactions').count(),0);
 report.checks.push('Changed filters and accounts clear previous results; a failed query can be retried without showing stale entries');
 for(const width of [1280,390,320]){await page.setViewportSize({width,height:1000});await go('/accounts/linked','.bank-inquiry');await page.getByRole('tab',{name:'잔액',exact:true}).click();await page.locator('.bank-balance-button').click();await page.locator('.bank-balance').waitFor();await page.getByRole('tab',{name:'거래내역',exact:true}).click();await page.getByRole('button',{name:'거래내역 조회',exact:true}).click();await page.locator('.bank-transactions li').waitFor();assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);await shot('inquiry-'+width)}
 report.checks.push('Populated bank lookup controls and results fit desktop, 390px and 320px screens');
 hold=new Promise(resolve=>release=resolve);await page.getByRole('tab',{name:'잔액',exact:true}).click();await page.locator('.bank-balance-button').click();await page.locator('.bank-balance-button[disabled]').waitFor();state.signed=false;
 await page.evaluate(()=>window.dispatchEvent(new Event('oripa:auth-expired')));release();hold=undefined;await page.waitForURL(url=>url.hash.startsWith('#/login'));
 assert.equal(await page.locator('.bank-balance').count(),0);assert.equal(await page.locator('.bank-transactions').count(),0);
 report.checks.push('Session changes remove private results and a delayed response cannot repaint the old account');
 assert.deepEqual(state.errors,[]);assert.deepEqual(state.unexpected,[]);assert.deepEqual(state.writes,[]);report.status='PASS';console.log('PASS',report.checks);
}catch(error){report.status='FAIL';report.failure=error.stack;console.error(error);process.exitCode=1;await shot('failure').catch(()=>{})}
finally{report.pageErrors=state.errors;report.applicationWritesForwarded=0;await f.close();fs.writeFileSync(dir+'/result.json',JSON.stringify(report,null,2))}
