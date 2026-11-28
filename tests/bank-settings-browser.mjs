import assert from 'node:assert/strict'
import {createServer} from 'node:http'
import {readFile} from 'node:fs/promises'
import {chromium} from 'playwright-core'

const root=new URL('../dist-server/',import.meta.url)
const server=createServer(async(req,res)=>{
 try{
  const pathname=new URL(req.url,'http://localhost').pathname
  const path=pathname==='/'?'index.html':pathname.slice(1)
  const file=new URL(path,root)
  if(!file.href.startsWith(root.href)){res.writeHead(404).end();return}
  const ext=path.split('.').at(-1)
  res.writeHead(200,{'Content-Type':{html:'text/html',js:'text/javascript',css:'text/css'}[ext]??'application/octet-stream'}).end(await readFile(file))
 }catch{res.writeHead(404).end()}
})
await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve))
let browser
try{
 browser=await chromium.launch({executablePath:process.env.ORIPA_BROWSER_PATH??'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',headless:true})
 const base='http://127.0.0.1:'+server.address().port+'/'
 const member={id:'test-member',email:'fixture@example.invalid',nickname:'검증 계정',emailVerified:true}
 const bank={id:'account-to-consent',bankCode:'004',bankName:'KB',label:'보내는 통장',mask:'***1',numberDisplayReady:true,status:'ACTIVE',selected:false,transferAgreed:false}
 const qa=[{id:'initial-source',label:'기본 통장',mask:'***0',role:'SOURCE'},{id:'initial-target',label:'기본 저축 통장',mask:'***9',role:'TARGET',depositCapability:'ELIGIBLE'},{id:'source',label:'내 생활 통장',mask:'***1',role:'SOURCE'},{id:'target',label:'내 저축 통장',mask:'***2',role:'TARGET',depositCapability:'ELIGIBLE'}]
 for(const width of [320,1280]){
  const page=await browser.newPage({viewport:{width,height:850}})
  page.setDefaultTimeout(12000)
  let consentStarts=0,completes=0,confirmed=false,selected=null
  const mutations=[],inquiries=[]
  const second={...bank,id:'other-account',bankCode:'088',bankName:'신한',mask:'***2',transferAgreed:true}
  const state=()=>({available:true,queriesAvailable:true,registrationAvailable:true,transferSupported:false,transferConsentEnabled:true,sandboxTransferActionsEnabled:false,provider:'KFTC',environment:'SANDBOX',accounts:[{...bank,transferAgreed:confirmed,selected:selected===bank.id},{...second,selected:selected===second.id}]})
  await page.route('**/*',async route=>{
   const request=route.request(),url=new URL(request.url())
   if(url.hostname!=='127.0.0.1'){
    if(url.hostname==='testapi.openbanking.or.kr')return route.fulfill({contentType:'text/html; charset=utf-8',body:'<h1>인증 화면 (테스트 대역)</h1>'})
    return route.abort()
   }
   if(!url.pathname.startsWith('/api/v1/'))return route.continue()
   const path=url.pathname.slice('/api/v1'.length)
   const meta={mode:'MOCK',realMoneyMoved:false,memberId:member.id}
   if(!['GET','HEAD','OPTIONS'].includes(request.method()))mutations.push(path)
   let data={accounts:qa}
   if(path==='/auth/session')data={member}
   if(path==='/me/qa-transfer')data={available:true,accountIds:qa.map(a=>a.id)}
   if(path==='/me/bank-links')data=state()
   if(path==='/me/bank-links/selection'){assert.ok([bank.id,second.id,null].includes(request.postDataJSON().accountId));selected=request.postDataJSON().accountId;data=state()}
   if(path.endsWith('/balance')||path.endsWith('/transactions'))inquiries.push({path,body:request.postDataJSON()})
   if(path==='/me/bank-links/'+second.id+'/balance')data={balanceKrw:42000,availableKrw:40000,productName:'테스트 통장'}
   if(path.endsWith('/transactions'))data={items:[]}
   if(path==='/me/bank-links/'+second.id+'/transactions')data={items:[{date:'2026-11-20',time:'09:00:00',direction:'입금',type:'이체',description:'자동 조회 내역',amountKrw:1000,balanceAfterKrw:42000}]}
   if(path==='/me/bank-links/'+bank.id+'/balance')return route.fulfill({status:503,json:{meta,error:{code:'BANK_UNAVAILABLE',message:'잔액을 확인할 수 없어요.'}}})
   if(path==='/me/bank-links/'+bank.id+'/consent'){
    assert.equal(request.method(),'POST')
    consentStarts++
    data={authorizationUrl:'https://testapi.openbanking.or.kr/oauth/2.0/authorize',expiresAt:'2026-11-28T00:00:00Z'}
   }
   if(path==='/me/bank-links/complete'){
    const {ticket}=request.postDataJSON()
    completes++
    if(ticket==='unconfirmed-ticket')return route.fulfill({status:422,json:{meta,error:{code:'BANK_CONSENT_NOT_CONFIRMED',message:'출금 동의가 확인되지 않았어요.'}}})
    assert.equal(ticket,'fixture-ticket')
    confirmed=true;data={...state(),consentCompleted:true}
   }
   return route.fulfill({json:{meta,data}})
  })
  await page.goto(base+'#/accounts/linked?configure=savings')
  await page.getByRole('heading',{name:'어느 계좌에 저축할까요?'}).waitFor()
  const selects=page.getByRole('combobox')
  await selects.first().waitFor()
  assert.equal(await selects.count(),2)
  assert.equal(await page.getByRole('heading',{name:/^내 계좌/}).count(),0)
  assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true)
  await page.getByText('보낼 계좌와 받을 계좌를 정해요. 설정만으로 돈이 이동하지는 않아요.').waitFor()
  await selects.first().selectOption('source')
  await selects.last().selectOption('target')
  await page.getByRole('button',{name:'저축 계좌 저장'}).click()
  await page.getByText('저축 계좌를 저장했어요.').waitFor()
  await page.reload()
  await selects.first().waitFor()
  assert.equal(await selects.first().inputValue(),'source')
  assert.equal(await selects.last().inputValue(),'target')
  assert.deepEqual(mutations,[])
  await page.getByRole('link',{name:'계좌 조회·연결 관리'}).click()
  await page.locator('.bank-inline-savings summary').click()
  await page.getByRole('heading',{name:'어느 계좌에 저축할까요?'}).waitFor()
  await selects.first().waitFor()
  assert.equal(await selects.first().inputValue(),'source')
  await selects.last().selectOption('initial-target')
  await page.getByRole('button',{name:'저축 계좌 저장'}).click()
  await page.getByText('저축 계좌를 저장했어요.').waitFor()
  assert.ok(page.url().endsWith('#/accounts/linked'))
  assert.deepEqual(inquiries,[])
  await page.locator('.bank-inline-savings summary').click()
  const firstCard=page.locator('.bank-account').filter({has:page.getByRole('heading',{name:'KB',exact:true})})
  const secondCard=page.locator('.bank-account').filter({has:page.getByRole('heading',{name:'신한',exact:true})})
  assert.equal(await page.getByRole('button',{name:'잔액·내역 보기'}).count(),0)
  const mask=await secondCard.locator('.bank-mask').boundingBox()
  await page.mouse.click(mask.x+5,mask.y+5)
  const inquiry=page.locator('.bank-inquiry[aria-labelledby="bank-inquiry-title"]')
  await inquiry.getByRole('heading',{name:'신한'}).waitFor()
  assert.equal(await inquiry.evaluate(el=>el===document.activeElement),true)
  assert.equal(await secondCard.getByRole('button',{name:'신한',exact:true}).getAttribute('aria-expanded'),'true')
  const layout=await inquiry.evaluate(el=>({container:el.parentElement.className,id:el.parentElement.id,prior:el.parentElement.classList.contains('bank-inquiry-inline')?el.parentElement.previousElementSibling?.querySelector('h3')?.textContent:undefined}))
  assert.deepEqual(layout,width===320?{container:'bank-inquiry-inline',id:'bank-inquiry-inline-other-account',prior:'신한'}:{container:'',id:'bank-inquiry-main',prior:undefined})
  const accountBounds=await secondCard.boundingBox(),detailBounds=await inquiry.boundingBox()
  assert.ok(width===320?detailBounds.y>=accountBounds.y+accountBounds.height:detailBounds.x>=accountBounds.x+accountBounds.width)
  await inquiry.getByText('42,000원',{exact:true}).waitFor()
  await inquiry.getByRole('tab',{name:'거래내역'}).click()
  await inquiry.getByText('자동 조회 내역').waitFor()
  await inquiry.getByRole('tab',{name:'잔액'}).click()
  await inquiry.getByText('42,000원',{exact:true}).waitFor()
  await inquiry.getByRole('tab',{name:'거래내역'}).click()
  await inquiry.getByText('자동 조회 내역').waitFor()
  assert.deepEqual(inquiries.map(x=>x.path),['/me/bank-links/'+second.id+'/balance','/me/bank-links/'+second.id+'/transactions'])
  await inquiry.getByRole('combobox',{name:'입출금 구분'}).selectOption('I')
  await inquiry.getByRole('button',{name:'조건 적용'}).click()
  await inquiry.getByText('자동 조회 내역').waitFor()
  assert.equal(inquiries.at(-1).body.direction,'I')
  if(process.env.ORIPA_CAPTURE_ACCOUNT_UI)await page.screenshot({path:'test-results/bank-management-'+width+'.png',fullPage:true,animations:'disabled'})
  assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true)
  assert.deepEqual(mutations.splice(0),['/me/bank-links/selection','/me/bank-links/'+second.id+'/balance','/me/bank-links/'+second.id+'/transactions','/me/bank-links/'+second.id+'/transactions'])
  await firstCard.getByRole('button',{name:'KB',exact:true}).click()
  await inquiry.getByRole('alert').waitFor()
  assert.equal(await inquiry.getByText('42,000원',{exact:true}).count(),0)
  await inquiry.getByRole('tab',{name:'잔액'}).click()
  assert.equal(inquiries.filter(x=>x.path==='/me/bank-links/'+bank.id+'/balance').length,1)
  await inquiry.getByRole('button',{name:'잔액 다시 확인'}).click()
  await inquiry.getByRole('alert').waitFor()
  assert.equal(inquiries.filter(x=>x.path==='/me/bank-links/'+bank.id+'/balance').length,2)
  mutations.length=0
  async function startConsent(){
   await firstCard.getByText('계좌 관리',{exact:true}).click()
   await firstCard.getByRole('button',{name:/출금 동의하기/}).click()
   await page.getByRole('heading',{name:'인증 화면 (테스트 대역)'}).waitFor()
  }
  await startConsent()
  await page.goto(base+'#/accounts/linked?link=cancelled')
  await page.getByText('은행 인증을 취소했어요.').waitFor()
  assert.equal(completes,0)
  assert.equal(await firstCard.getByText('출금 동의 완료',{exact:true}).count(),0)
  await startConsent()
  await page.goto(base+'#/accounts/linked?complete=unconfirmed-ticket')
  await page.getByText(/출금 동의가 확인되지 않았어요/).waitFor()
  assert.equal(await firstCard.getByText('출금 동의 완료',{exact:true}).count(),0)
  await startConsent()
  assert.equal(consentStarts,3)
  await page.goto(base+'#/accounts/linked?complete=fixture-ticket')
  await page.getByText('출금 동의를 완료했어요. 동의만으로 돈이 빠져나가지는 않아요.').waitFor()
  assert.equal(completes,2)
  const startPath='/me/bank-links/'+bank.id+'/consent',completePath='/me/bank-links/complete'
  assert.deepEqual(mutations.filter(path=>!path.endsWith('/balance')),[startPath,startPath,completePath,startPath,completePath])
  assert.equal(await page.getByRole('button',{name:/출금 동의하기/}).count(),0)
  assert.equal(await firstCard.getByText('출금 동의 완료',{exact:true}).count(),1)
  await page.close()
  console.log('Saving setup and consent browser fixture passed at '+width+'px')
 }
}finally{await browser?.close();server.close()}
