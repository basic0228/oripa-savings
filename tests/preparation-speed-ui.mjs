import fs from 'node:fs';import assert from 'node:assert/strict';
const baseline=process.env.ORIPA_PREPARATION_BASELINE==='true';
const {uiGuideFixture}=await import(process.env.ORIPA_PREPARATION_HELPER??'./helpers/ui-guide-fixture.mjs');
const f=await uiGuideFixture(),{page,state,own,oid,go,painted}=f,dir='test-results/preparation';fs.mkdirSync(dir,{recursive:true});state.signed=true;
const report={at:new Date().toISOString(),baseline,latencyPerRequestMs:200,checks:[],requests:[],productionApplicationWrites:0,realBankCalls:0};
const memberId='aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',source='11111111-1111-4111-8111-111111111111',target='22222222-2222-4222-8222-222222222222',otherTarget='22222222-2222-4222-8222-222222222223';
const accounts=[{id:source,label:'체험 입출금',mask:'****1001',role:'SOURCE',accountType:'DEMAND',depositCapability:'ELIGIBLE',sample:true},{id:target,label:'체험 자유적금',mask:'****2001',role:'TARGET',accountType:'FREE_INSTALLMENT_SAVINGS',depositCapability:'ELIGIBLE',sample:true},{id:otherTarget,label:'다른 체험 적금',mask:'****2002',role:'TARGET',accountType:'FREE_INSTALLMENT_SAVINGS',depositCapability:'ELIGIBLE',sample:true}];
const env=data=>({meta:{mode:'MOCK',realMoneyMoved:false,memberId,requestId:crypto.randomUUID()},data});
const opening=()=>({opening:{id:oid,userId:memberId,request:{packId:own.id,packVersionId:own.versionId,sourceAccountId:source,targetAccountId:target,clientRequestId:oid},packName:own.name,amountKrw:own.amountKrw,status:'UNKNOWN',createdAt:new Date().toISOString(),scenario:'UNKNOWN'},transfer:{id:oid,openingId:oid,status:'UNKNOWN'}});
let holdPreparation,holdPreview,blocked=false,failPreparation=false,active=false;
await page.route('**/api/v1/**',async route=>{
 const req=route.request(),url=new URL(req.url()),path=url.pathname.slice(7);report.requests.push({path,query:url.search,method:req.method()});
 await new Promise(resolve=>setTimeout(resolve,200));
 if(path==='/me/savings-preparation'){
  if(holdPreparation)await holdPreparation;
  if(failPreparation){failPreparation=false;return route.fulfill({status:503,json:{...env(null),error:{code:'SERVER_UNAVAILABLE',message:'fixture'}}})}
  return route.fulfill({json:env({accounts,pending:active?opening():undefined})});
 }
 if(path.endsWith('/transfer-preview')){
  const captured=blocked;
  if(url.searchParams.get('targetAccountId')===otherTarget&&holdPreview)await holdPreview;
  return route.fulfill({json:env({pack:own,source:accounts[0],target:accounts.find(a=>a.id===url.searchParams.get('targetAccountId')),allowed:!captured,reason:captured?'ACCOUNT_NOT_ELIGIBLE':undefined})});
 }
 return route.fallback();
});
const count=part=>report.requests.filter(x=>x.path===part).length;
const ready=()=>page.waitForFunction(()=>{const b=document.querySelector('.transfer-ready .primary');return b&&!b.disabled});
async function shot(name){await painted();await page.locator('.account-section').screenshot({path:dir+'/'+name+'.png'})}
try{
 await page.setViewportSize({width:390,height:1000});const started=performance.now();await go('/packs/'+own.id,'.transfer-ready');await ready();
 report.readyMs=Math.round(performance.now()-started);report.initialRequests=[...report.requests];await shot(baseline?'before':'after');
 if(baseline){report.status='PASS';console.log(JSON.stringify({baseline:true,readyMs:report.readyMs,requests:report.initialRequests.length}));}
 else{
  assert.equal(count('/packs'),0);assert.equal(count('/me/transfers'),0);assert.equal(count('/me/collection'),0);assert.equal(count('/me/savings-preparation'),1);assert.equal(count('/packs/'+own.id),1);assert.equal(count('/packs/'+own.id+'/transfer-preview'),1);
  report.checks.push('계좌 화면은 전체 팩·내역·도감을 기다리지 않고 준비 1회·상세 1회·미리보기 1회로 표시');
  let release;holdPreparation=new Promise(r=>release=r);await go('/packs/'+own.id,'.detail-stage');await page.getByRole('status').filter({hasText:'계좌와 진행 중인 기록을 확인'}).waitFor();assert.equal(await page.locator('.account-section').count(),0);release();holdPreparation=undefined;await ready();report.checks.push('느린 계좌 응답 중에도 팩 상세를 표시하고 준비 전 제출 차단');
  active=true;await go('/packs/'+own.id,'.transfer-ready');await page.getByRole('link',{name:'이전 결과 이어보기 →',exact:true}).waitFor();assert.equal(await page.locator('.transfer-ready .primary').isDisabled(),true);active=false;report.checks.push('현재 진행 중인 거래는 빠른 준비 응답으로 복구하며 새 요청 차단');
  failPreparation=true;await go('/packs/'+own.id,'.detail-stage');await page.getByRole('button',{name:'계좌 다시 불러오기',exact:true}).waitFor();assert.equal(await page.locator('.account-section').count(),0);await page.getByRole('button',{name:'계좌 다시 불러오기',exact:true}).click();await ready();assert.equal(await page.getByRole('alert').count(),0);report.checks.push('준비 실패 시 팩을 유지하고 계좌 조회만 재시도하며 성공 후 이전 오류 제거');
  holdPreview=new Promise(r=>release=r);const requested=page.waitForRequest(r=>r.url().includes('/transfer-preview?')&&r.url().includes(otherTarget));await page.getByLabel('받을 체험 계좌',{exact:true}).selectOption(otherTarget);await requested;
  blocked=true;await page.getByLabel('받을 체험 계좌',{exact:true}).selectOption(target);await page.locator('.account-panel .alert').waitFor();release();holdPreview=undefined;await painted();assert.equal(await page.locator('.transfer-ready .primary').isDisabled(),true);blocked=false;report.checks.push('선택 변경 중 늦은 미리보기 응답이 새 계좌의 차단 상태를 덮어쓰지 않음');
  await page.getByLabel('받을 체험 계좌',{exact:true}).selectOption(otherTarget);await ready();
  for(const width of [1280,390,320]){await page.setViewportSize({width,height:1000});await go('/packs/'+own.id,'.transfer-ready');await ready();assert.equal(await page.getByLabel('받을 체험 계좌',{exact:true}).inputValue(),otherTarget);assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);await shot('accounts-'+width)}report.checks.push('1280·390·320px 계좌 선택과 금액 확인 배치 및 저장한 선택 유지');
  holdPreparation=new Promise(r=>release=r);await go('/packs/'+own.id,'.detail-stage');state.signed=false;await page.evaluate(()=>window.dispatchEvent(new Event('oripa:auth-expired')));release();holdPreparation=undefined;await page.getByRole('button',{name:'로그인하고 계좌 확인 →',exact:true}).waitFor();assert.equal(await page.locator('.account-section').count(),0);assert.equal(await page.evaluate(key=>localStorage.getItem(key),'oripa.server.target.v2.'+memberId),otherTarget);report.checks.push('로그아웃 중 늦은 응답을 숨기고 해당 회원의 저장된 선택은 보존');
  assert.deepEqual(state.errors,[]);assert.deepEqual(state.unexpected,[]);assert.deepEqual(state.writes,[]);report.status='PASS';console.log(JSON.stringify({status:report.status,readyMs:report.readyMs,initialRequests:report.initialRequests.length,checks:report.checks.length}));
 }
}catch(e){report.status='FAIL';report.failure=e.stack;console.error(e);process.exitCode=1;await page.screenshot({path:dir+'/failure.png',fullPage:true}).catch(()=>{})}
finally{await f.close();fs.writeFileSync(dir+'/'+(baseline?'before':'after')+'.json',JSON.stringify(report,null,2))}
