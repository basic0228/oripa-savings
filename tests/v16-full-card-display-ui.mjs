import { chromium } from 'playwright-core'
import assert from 'node:assert/strict'
import fs from 'node:fs/promises'
const root='http://127.0.0.1:5196', dir='test-results/v16-portraits'
await fs.mkdir(dir,{recursive:true})
const browser=await chromium.launch({executablePath:'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',headless:true})
try {
 const page=await browser.newPage({viewport:{width:1280,height:900}})
 const errors=[], writes=[]
 const member={id:'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',email:'qa@example.invalid',nickname:'화면 검수'}
 const packId='aaaaaaaa-bbbb-4bbb-8bbb-aaaaaaaaaaaa'
 const oid='bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb'
 let cards=[],pack
 page.on('pageerror',error=>errors.push(error.message))
 await page.route('**/*',async r=>{
    const req=r.request(),u=new URL(req.url()),p=u.pathname.slice(7)
    if(u.origin!==root)return r.abort()
    if(!u.pathname.startsWith('/api/'))return req.method()==='GET'?r.continue():r.abort()
    if(req.method()!=='GET'){writes.push(p);return r.abort()}
    const value=p==='/auth/session'?{member,mailCapabilities:{delivery:'DISABLED'}}:
      p==='/catalog/filters'?{rarities:['N','R'],languages:['ko']}:
      p==='/catalog/cards'?{items:[],total:0}:
      p==='/catalog/preview-pool'?{ids:[]}:
      p==='/me/savings-preparation'?{accounts:[]}:
      p==='/me/accounts'?[]:
      p==='/me/transfers'?{items:[],mockTotalKrw:0,mockMonthTotalKrw:0}:
      p==='/me/collection'?{items:cards.length?[{card:cards[0],count:2}]:[]}:
      p==='/packs'?{items:pack?[pack]:[]}:
      p==='/packs/'+packId?pack:
      p==='/openings/'+oid?{opening:{id:oid,request:{packId},amountKrw:1000,status:'REVEALED',packName:'봄불 원정대'},transfer:{id:oid,status:'SUCCEEDED'},grant:{id:oid,openingId:oid,card:cards[0],status:'ACTIVE',grantedAt:'2026-11-20T01:20:00Z',collectorPoints:2}}:null
    return r.fulfill({json:{meta:{mode:'MOCK',realMoneyMoved:false,memberId:member.id,requestId:crypto.randomUUID()},data:value}})
 })
 await page.goto(root+'/#/catalog')
 const fixture=await page.evaluate(async()=>{const s=(await import('/src/data/original-series.ts')).originalSeries[0];return {cover:s.cover,cards:s.cards.slice(0,3)}})
 cards=fixture.cards.map((originalArt,i)=>({id:'00000000-0000-4000-8000-00000000000'+i,name:originalArt.name,rarity:originalArt.rarity,originalArt,rendererVersion:1,shape:'orbit',color:'#415342'}))
 pack={id:packId,versionId:packId,originalSeriesId:'springfire',name:'봄불 원정대',amountKrw:1000,description:'Original card catalogue',imageUrl:fixture.cover,cards,weights:cards.map(c=>({cardId:c.id,probability:1/3})),color:'#415342'}
 async function check(selector,width,name) {
    const loc=page.locator(selector).first()
    await loc.waitFor({timeout:10000}).catch(async e=>{throw Error(selector+String.fromCharCode(10)+await page.locator('body').innerText()+String.fromCharCode(10)+errors.join(' | '),{cause:e})})
    await loc.scrollIntoViewIfNeeded()
    const dimensions=await loc.evaluate(el=>{const r=el.getBoundingClientRect();return {w:r.width,h:r.height,frame:!!el.querySelector('header'),title:!!el.querySelector('h2'),code:!!el.querySelector('footer')}})
    assert.ok(dimensions.w>0 && Math.abs(dimensions.w/dimensions.h - 63/88)<.03, JSON.stringify(dimensions))
    assert.ok(dimensions.frame&&dimensions.title&&dimensions.code)
    assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true)
    if(name)await loc.screenshot({path:dir+'/'+name+'-'+width+'.png'})
 }
 for(const width of [1280,390]) {
   await page.setViewportSize({width,height:900})
   await page.goto(root+'/#/catalog')
   const search=page.locator('.catalog-controls input')
   await search.fill('SF01-001')
   await page.getByRole('button',{name:'찾아보기',exact:true}).click()
   await check('.original-search .springfire-card',width,'catalog')
   assert.equal(await page.locator('.original-search .springfire-card').count(),1)
   await page.goto(root+'/#/packs/'+packId)
   await check('.candidate-grid .springfire-card',width,'pack')
   assert.equal(await page.locator('.mock-banner,.pack-open-button,.test-controls').count(),0)
   await page.goto(root+'/#/collection')
   await check('.springfire-card',width,'binder')
   await page.goto(root+'/#/transaction/'+oid)
   await check('.springfire-card',width,'receipt')
 }
 assert.deepEqual(errors,[]);assert.deepEqual(writes,[])
 console.log('Catalogue, pack candidates, binder, receipt: full 63:88 card with frame/name/code at 1280 and 390, no API writes')
} finally {await browser.close()}
