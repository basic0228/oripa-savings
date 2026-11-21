import assert from 'node:assert/strict'
import {uiGuideFixture} from './helpers/ui-guide-fixture.mjs'
const f=await uiGuideFixture(),{page,state,go}=f
state.signed=true
const id='11111111-1111-4111-8111-111111111121'
const memberId='aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa'
const env=data=>({meta:{mode:'MOCK',realMoneyMoved:false,memberId,requestId:crypto.randomUUID()},data})
const account=(id,status,bankCode)=>({id,status,bankCode,bankName:'Fixture '+bankCode,label:'Query fixture',mask:'****1001',selected:true})
let failList=true,failUnlink=true,calls=[]
await page.route('**/api/v1/me/bank-links**',route=>{
 const req=route.request(),url=new URL(req.url())
 const fail=message=>route.fulfill({status:503,json:{...env(null),error:{code:'BANK_LINK_QUERY_FAILED',message}}})
 if(req.method()==='GET'){
  if(failList){failList=false;return fail('Unavailable fixture')}
  return route.fulfill({json:env({available:true,environment:'READ_ONLY',queriesAvailable:true,accounts:[account(id,'ACTIVE','T01'),account('22222222-2222-4222-8222-222222222232','EXPIRED','T02'),account('33333333-3333-4333-8333-333333333343','REVOKING','T03')]})})
 }
 if(url.pathname.endsWith('/transactions')){
  const body=req.postDataJSON();calls.push(body)
  return route.fulfill({json:env({accountId:id,items:[],...(!body.cursor?{nextCursor:'opaque-fixture'}:{})})})
 }
 if(url.pathname.endsWith('/unlink')&&failUnlink){failUnlink=false;return fail('Unlink fixture')}
 throw new Error('Unexpected account fixture operation')
})
try{
 await page.setViewportSize({width:320,height:800})
 await go('/accounts/linked?link=failed','.bank-empty')
 assert.equal(await page.locator('.bank-accounts [role=alert]').count(),2)
 await page.locator('.bank-empty button').click()
 await page.locator('.bank-inquiry').waitFor()
 assert.equal(await page.locator('.bank-accounts [role=alert]').count(),0)
 for(const code of ['T02','T03']){
  const row=page.locator('.bank-account[data-bank='+code+']')
  assert.equal(await row.locator('.bank-badge--warning').count(),1)
  assert.equal(await row.locator('.bank-view-button,.bank-clear,.bank-account__actions>.secondary').count(),0)
 }
 assert.equal(await page.locator('.bank-account--selected').count(),1)
 await page.locator('#bank-tab-transactions').click()
 const from=page.locator('input[type=date]').first(),to=page.locator('input[type=date]').last()
 await from.fill('2025-01-01');await to.fill('2025-04-04')
 await page.locator('.bank-inquiry__form button').click()
 await page.locator('#bank-range-error').waitFor()
 assert.equal(calls.length,0)
 assert.equal(await to.getAttribute('aria-invalid'),'true')
 assert.equal(await to.evaluate(el=>el===document.activeElement),true)
 await to.fill('2025-04-03')
 await page.locator('.bank-inquiry__form button').click()
 await page.waitForFunction(()=>!document.querySelector('.bank-inquiry__form button').disabled)
 assert.equal(calls.length,1)
 assert.equal(calls[0].fromDate,'2025-01-01')
 assert.equal(calls[0].toDate,'2025-04-03')
 assert.equal(await page.locator('#bank-range-error').count(),0)
 await page.locator('.bank-account[data-bank=T03] summary').click()
 await page.locator('.bank-account[data-bank=T03] .bank-unlink').click()
 await page.locator('.bank-dialog-actions .primary').click()
 await page.getByRole('dialog').getByRole('alert').waitFor()
 await page.locator('.bank-dialog-actions .secondary').click()
 await page.getByRole('dialog').waitFor({state:'hidden'})
 assert.equal(await page.locator('.bank-accounts [role=alert]:visible').count(),0)
 for(const width of [320,390,1280]){
  await page.setViewportSize({width,height:820})
  await page.evaluate(()=>document.fonts.ready)
  assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth))
 }
 assert.deepEqual(state.errors,[])
 console.info('Account management UI: callback/load errors, retry, inactive badges/actions, inclusive date boundary, focused errors, modal cancel, responsive widths passed')
}catch(e){console.error(await page.locator('.bank-accounts').innerText().catch(()=>''),state.errors,state.unexpected);throw e}finally{await f.close()}

