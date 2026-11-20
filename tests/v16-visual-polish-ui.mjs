
import {chromium} from 'playwright-core'
import assert from 'node:assert/strict'
import fs from 'node:fs/promises'
const root='http://127.0.0.1:5196'
const dir=process.env.V16_POLISH_OUT??'test-results/v16-visual-polish'
await fs.mkdir(dir,{recursive:true})
const browser=await chromium.launch({executablePath:'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',headless:true})
const member={id:'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',email:'visual@example.invalid',nickname:'시각 검수'}
let memberPresent=false,variant='empty',releaseFixture,started=false
const denied=[],shots=[]
try{
 const page=await browser.newPage({viewport:{width:390,height:900}})
 await page.route('**/*',async r=>{
  const request=r.request(),url=new URL(request.url()),p=url.pathname.replace('/api/v1','')
  if(url.origin!==root||request.method()!=='GET'){denied.push(request.method()+':'+url.pathname);return r.abort()}
  if(!url.pathname.startsWith('/api'))return r.continue()
  const envelope=data=>({data,meta:{memberId:memberPresent?member.id:undefined,mode:'MOCK',realMoneyMoved:false}})
  if(p==='/me/transfers'){
   assert.equal(memberPresent,true)
   if(variant==='error')return r.fulfill({status:503,json:{error:{code:'TEMPORARY',message:'조회할 수 없음'}}})
   if(variant==='slow'){started=true;await new Promise(resolve=>releaseFixture=resolve)}
   const items=variant==='unavailable'?[{opening:{id:'fixture-record',createdAt:new Date().toISOString(),packName:'검수 팩',amountKrw:1000,status:'GRANTED'},transfer:{status:'SUCCEEDED'}}]:[]
   return r.fulfill({json:envelope({items,mockTotalKrw:1000,mockMonthTotalKrw:1000})})
  }
  const payload=p==='/auth/session'?{member:memberPresent?member:null,mailCapabilities:{delivery:'DISABLED',emailVerification:true,passwordReset:true}}:
   p==='/me/savings-preparation'?{accounts:[]}:p==='/collectors/today'?{available:true,items:[]}:p==='/me/collector-profile'?{available:true,participating:false,nickname:null}:
   p==='/catalog/filters'?{rarities:[],languages:[]}:p==='/catalog/preview-pool'?{ids:[]}:
   p==='/me/bank-links'?{available:false,queriesAvailable:false,accounts:[]}:
   p==='/packs'||p==='/catalog/cards'||p==='/me/collection'?{items:[],total:0}:null
  return r.fulfill({json:envelope(payload)})
 })
 let visit=0
 const state=async (position,path,kind,w=390)=>{
  await page.setViewportSize({width:w,height:900});await page.goto(root+'/?ui='+visit+++'#'+path)
  const el=page.locator('.v16-savings-value[data-kind='+kind+']')
  await el.waitFor()
  assert.doesNotMatch(await el.innerText(), /—|0원|1,000원/)
  assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true)
  if(path==='/')assert.equal(await page.locator('.v16-month .brush-mark,#recommend-title.brush-mark,.v16-feature-copy h3.brush-mark').count(),0)
  await page.screenshot({path:dir+'/'+position+'-'+w+'.png'});shots.push(position)
 }
 for(const w of [320,390,1280]){
  memberPresent=false;variant='empty';await state('guest','/','guest',w)
  memberPresent=true;variant='slow';await state('loading','/','loading',w)
  assert.equal(started,true);variant='empty';releaseFixture();await page.locator('[data-kind=empty]').waitFor()
  await state('empty','/','empty',w)
  variant='error';await state('failure','/','error',w)
  variant='empty';await page.getByRole('button',{name:'다시 시도',exact:true}).click();await page.locator('[data-kind=empty]').waitFor()
  variant='unavailable';await state('unavailable','/','unavailable',w)
  variant='empty';await state('my','/my','empty',w)
  await state('history','/history','empty',w)
  await page.goto(root+'/?ui='+visit+++'#/collection')
  await page.getByText('아직 모은 카드가 없어요.',{exact:true}).waitFor()
  await page.screenshot({path:dir+'/collection-empty-'+w+'.png'});shots.push('collection')
  await page.goto(root+'/?ui='+visit+++'#/collectors/today')
  await page.getByText('오늘은 아직 순위가 없어요.',{exact:true}).waitFor()
  await page.screenshot({path:dir+'/rank-empty-'+w+'.png'});shots.push('rank')
 }
 assert.deepEqual(denied,[])
 console.log('Verified '+shots.length+' guest/loading/empty/error/unavailable/retry/collection/ranking screenshot checks without any data writes')
}finally{await browser.close()}
