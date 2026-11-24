import {chromium} from 'playwright-core'
import assert from 'node:assert/strict'
import fs from 'node:fs/promises'

await fs.mkdir('test-results/account-detail', {recursive:true})
const site=process.env.ORIPA_UI_BASE_URL??'http://127.0.0.1:5396'
const browser=await chromium.launch({executablePath:process.env.ORIPA_EDGE_PATH??'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',headless:true})
const member={id:'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',email:'fixture@example.invalid',nickname:'계좌 검수'}
const packId='aaaaaaaa-bbbb-4bbb-8bbb-aaaaaaaaaaaa'
const packPath='/packs/'+packId+'?amount=1000&from=home'
const settingsPath='/accounts/linked?configure=savings&returnTo='+encodeURIComponent(packPath)
const prefKey='oripa.savings.preferences.v1.'+member.id, callbackKey='oripa.savings.return.'+member.id
const bank=(step,code,bankName,status='ACTIVE')=>({id:'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaa0'+step,bankCode:code,bankName,label:'검수계좌'+step,mask:'•••000'+step,status,selected:false,depositCapability:'UNKNOWN',numberDisplayReady:true})
const a=bank(1,'004','은행 A'),c=bank(2,'088','은행 B'),expired=bank(3,'007','만료은행','EXPIRED'),revoking=bank(4,'011','해제은행','REVOKING')
const pack={id:packId,versionId:packId,name:'봄불 원정대',amountKrw:1000,color:'#415342',description:'검수 팩',cards:[],cardCount:50,originalSeriesId:'springfire'}
const envelope=data=>({meta:{mode:'MOCK',realMoneyMoved:false,memberId:member.id},data})
try{
 for(const width of [320,409,1280]){
  const context=await browser.newContext({viewport:{width,height:900}})
  const p=await context.newPage(), writes=[]
  let accounts=[a,c,expired,revoking],env='READ_ONLY',callbackFails=false,available=true,loadFails=false
  const state=()=>({available,queriesAvailable:false,provider:'FIXTURE',environment:env,transferSupported:false,accounts})
  await p.route('**/*',r=>{
   const req=r.request(),u=new URL(req.url()); if(u.origin!==site)return r.abort()
   if(!u.pathname.startsWith('/api/v1/'))return req.method()==='GET'?r.continue():r.abort()
   const path=u.pathname.slice(7)
   if(req.method()!=='GET'){
    writes.push(path)
    if(path==='/me/bank-links/start')return r.fulfill({json:envelope({authorizationUrl:'https://openapi.openbanking.or.kr/fixture-only'})})
    if(path!=='/me/bank-links/complete')return r.abort()
    if(callbackFails)return r.fulfill({status:409,json:{meta:envelope(null).meta,error:{code:'BANK_LINK_SESSION_EXPIRED',message:'계좌 연결 시간이 지났어요. 계좌 연결하기를 눌러 다시 인증해 주세요.'}}})
    return r.fulfill({json:envelope(state())})
   }
   if(loadFails&&path==='/me/bank-links')return r.fulfill({status:503,json:{meta:envelope(null).meta,error:{code:'SERVICE_UNAVAILABLE',message:'일시적으로 확인할 수 없어요.'}}})
   const data=path==='/auth/session'?{authenticated:true,member,mailCapabilities:{}}:
     path==='/me/bank-links'?state():path==='/me/qa-transfer'?{available:false,accountIds:[]}:
     path==='/me/savings-preparation'?{accounts:[]}:path==='/packs/'+packId?pack:
     path==='/packs'?{items:[pack]}:{items:[]}
   return r.fulfill({json:envelope(data)})
  })
  await p.goto(site+'/#'+packPath)
  await p.getByRole('button',{name:'저축 계좌 확인',exact:true}).click()
  const source=p.getByLabel('출금 계좌',{exact:true}),target=p.getByLabel('저축 계좌',{exact:true})
  await source.waitFor();await target.waitFor()
  assert.equal(await p.locator('.bank-connection-bar').count(),1)
  assert.equal(await p.locator('.bank-connection-bar').evaluate(el=>getComputedStyle(el,'::after').content),'none')
  await p.screenshot({path:'test-results/account-detail/connected-'+width+'.png'})
  assert.equal(await source.locator('option').count(),3)
  assert.equal(await source.getByRole('option',{name:/은행 A.*0001/}).count(),1)
  assert.equal(await target.getByRole('option',{name:/만료은행|해제은행/}).count(),0)
  await source.selectOption(a.id)
  await p.waitForFunction(({id})=>{const s=document.querySelector('select[aria-label="저축 계좌"]');return [...s.options].some(o=>o.value===id&&o.disabled)},{id:a.id})
  const save=p.getByRole('button',{name:'저장하고 팩으로 돌아가기',exact:true})
  assert.equal(await save.isDisabled(),true)
  await target.selectOption(c.id)
  assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth),width)
  await save.click();await p.waitForURL(u=>u.hash==='#'+packPath)
  assert.deepEqual(await p.evaluate(k=>JSON.parse(localStorage.getItem(k)),prefKey),{mode:'mock',mock:{source:'',target:''},bank:{source:a.id,target:c.id}})
  assert.deepEqual(writes,[])
  await p.goto(site+'/?saved='+width+'#'+settingsPath)
  await source.waitFor()
  assert.equal(await source.inputValue(),a.id);assert.equal(await target.inputValue(),c.id)
  accounts=[a,{...c,status:'EXPIRED'},expired,revoking]
  await p.goto(site+'/?inactive='+width+'#'+settingsPath)
  await p.getByRole('button',{name:'계좌 연결하기',exact:true}).waitFor().catch(async error=>{await p.screenshot({path:'test-results/account-detail/debug-inactive-'+width+'.png'});throw error})
  assert.equal(await p.getByRole('button',{name:'계좌 연결하기',exact:true}).count(),1)
  assert.equal(await source.count(),0)
  accounts=[a,c]
  for(const [step,fragment,message] of [[0,'complete=fixture-ticket','본인 인증을 마치고 계좌를 연결했어요.'],[1,'link=cancelled','계좌 연결을 취소했어요.'],[2,'link=failed','계좌 연결을 완료하지 못했어요. 다시 연결해 주세요.'],[3,'complete=expired-fixture','계좌 연결 시간이 지났어요. 계좌 연결하기를 눌러 다시 인증해 주세요.']]){
   callbackFails=step===3
   await p.evaluate(({key,back})=>sessionStorage.setItem(key,back),{key:callbackKey,back:packPath})
   await p.goto(site+'/?callback='+step+'#/accounts/linked?'+fragment)
   await p.getByText(message,{exact:true}).waitFor()
   await source.waitFor()
   assert.equal(new URLSearchParams(new URL(p.url()).hash.slice(new URL(p.url()).hash.indexOf('?')+1)).get('returnTo'),packPath)
   assert.ok(!p.url().includes('complete='))
  }
  await p.goto(site+'/?external=true#/accounts/linked?configure=savings&returnTo='+encodeURIComponent('https://example.invalid'))
  await source.waitFor()
  assert.equal(await p.getByRole('link',{name:'팩 상세로 돌아가기'}).count(),0)
  assert.deepEqual(writes,['/me/bank-links/complete','/me/bank-links/complete'])
  available=false; env='DISABLED'; accounts=[]
  await p.goto(site+'/?disabled='+width+'#/accounts/linked?configure=savings')
  await p.locator('.bank-unavailable').waitFor()
  assert.equal(await p.locator('.bank-unavailable').count(),1)
  assert.equal(await p.locator('.bank-heading').count(),0)
  assert.deepEqual(await p.locator('.layout-back').evaluate(el=>{const rect=el.getBoundingClientRect();return [rect.width,rect.height,getComputedStyle(el,'::before').width]}),[44,44,'34px'])
  assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth),width)
  await p.screenshot({path:'test-results/account-detail/unavailable-'+width+'.png'})
  loadFails=true
  await p.goto(site+'/?load-error='+width+'#/accounts/linked')
  await p.locator('.account-status-panel').getByRole('alert').waitFor()
  assert.equal(await p.locator('.bank-heading').count(),0)
  loadFails=false
  await p.getByRole('button',{name:'다시 시도',exact:true}).click()
  await p.locator('.bank-unavailable').waitFor()
  assert.equal(await p.locator('#savings-availability-title').count(),0)
  assert.equal(await p.getByRole('button',{name:/계좌 연결하기|계좌 추가하기/}).count(),0)
  available=true; env='READ_ONLY'
  await p.goto(site+'/?prospect='+width+'#/accounts/linked')
  await p.getByRole('link',{name:'저축 계좌 설정',exact:true}).click()
  const connect=p.getByRole('button',{name:'계좌 연결하기',exact:true})
  assert.equal(await connect.count(),1)
  await p.screenshot({path:'test-results/account-detail/available-empty-'+width+'.png'})
  // Fulfill the synthetic consent in-process; wait for navigation before the test callback.
  await p.route('https://openapi.openbanking.or.kr/fixture-only',r=>r.fulfill({contentType:'text/html',body:'<p>Fixture only</p>'}))
  const redirect=p.waitForURL('https://openapi.openbanking.or.kr/fixture-only')
  await connect.click(); await redirect
  await p.goto(site+'/?mycallback='+width+'#/accounts/linked?link=cancelled')
  await p.getByText('계좌 연결을 취소했어요.',{exact:true}).waitFor()
  assert.equal(new URL(p.url()).hash,'#/accounts/linked?configure=savings')
  await connect.waitFor()
  await p.goto(site+'/?backfromcallback='+width+'#/my')
  await p.getByRole('link',{name:/계좌 연결·관리/}).click()
  await p.waitForURL(u=>u.hash==='#/accounts/linked')
  assert.deepEqual(writes,['/me/bank-links/complete','/me/bank-links/complete','/me/bank-links/start'])
  console.log('READ_ONLY account preference, callback cases and same pack, no finance POST',width)
  await context.close()
 }
}finally{await browser.close()}