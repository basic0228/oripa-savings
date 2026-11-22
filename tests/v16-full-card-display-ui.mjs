import { chromium } from 'playwright-core'
import assert from 'node:assert/strict'
import fs from 'node:fs/promises'
const root=process.env.ORIPA_UI_BASE_URL??'http://127.0.0.1:5196', dir='test-results/v16-portraits'
await fs.mkdir(dir,{recursive:true})
const browser=await chromium.launch({executablePath:'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',headless:true})
try {
 const page=await browser.newPage({viewport:{width:1280,height:900}})
 const errors=[], writes=[], permittedFixtureWrites=[]
 const member={id:'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',email:'qa@example.invalid',nickname:'화면 검수'}
 const packId='aaaaaaaa-bbbb-4bbb-8bbb-aaaaaaaaaaaa'
 const qaSource={id:'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaa10',label:'일반 입출금',mask:'•••0101',role:'SOURCE',depositCapability:'ELIGIBLE'}
 const qaSourceSecond={...qaSource,id:'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaa11',label:'두 번째 입출금',mask:'•••0111'}
 const linkedId='cccccccc-cccc-4ccc-8ccc-cccccccccccc'
 const linkedState=()=>({available:linkedFixture,queriesAvailable:false,provider:'TEST',environment:linkedFixture?'READ_ONLY':'DISABLED',transferSupported:false,accounts:linkedFixture?[{id:linkedId,bankCode:'000',bankName:'검증용 은행',label:'검증 계좌',mask:'•••0123',status:'ACTIVE',selected:false,depositCapability:'UNKNOWN',numberDisplayReady:true}]:[]})
 const qaTarget={id:'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaa20',label:'저축 계좌',mask:'•••0202',role:'TARGET',depositCapability:'ELIGIBLE'}
 const upgradeId='eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee'
 const upgradePreview=()=>({supported:true,level:upgradeLevel,recordedLevel:upgradeLevel,suspended:false,totalAcquired:4,activeQuantity:4,usedQuantity:upgradeLevel?3:0,availableQuantity:upgradeLevel?1:4,nextCost:upgradeLevel?5:3,canUpgrade:!upgradeLevel,...(upgradeLevel?{latestActionId:upgradeId}:{})})
 const oid='bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb'
 let historyFixture=false, historyReads=0, mailAvailable=true; let collectionMode='one', biggerCollection=[]; let cards=[],pack,sessionMember=member,openingState='REVEALED',transferState='SUCCEEDED',upgradeLevel=0,collectorAvailable=false,collectorError=false,collectorRows=false,collectorProfileReads=0,collectorName=null,qaAvailable=false,qaProfileFailed=false,linkedFixture=false,unlinkFailure=true
 let canonicalSummaryReady=false,canonicalSummaryReads=[]
 let finishLogoutFixture; const logoutFixtureGate=new Promise(resolve=>{finishLogoutFixture=resolve})
 const qaKst=new Date(Date.now()+9*3600000)
 const previousSummaryMonth=new Date(Date.UTC(qaKst.getUTCFullYear(),qaKst.getUTCMonth()-1,1)).toISOString().slice(0,7)
 page.on('pageerror',error=>errors.push(error.message))
 let previewOriginalOnly=false, importedCardDetailReads=0, importedPackFixture=false
 const homeBudget=[]
 let homeCoverFixtures=[]
 await page.route('**/*',async r=>{
    const req=r.request(),u=new URL(req.url()),p=u.pathname.slice(7)
    if(u.origin!==root)return r.abort()
    if(!u.pathname.startsWith('/api/'))return req.method()==='GET'?r.continue():r.abort()
    if(req.method()==='GET')homeBudget.push(u.pathname+u.search)
    if(p==='/me/collector-profile'&&req.method()==='GET')collectorProfileReads++
    if(p==='/me/qa-transfer'&&qaProfileFailed)return r.fulfill({status:503,json:{error:{code:'FIXTURE_QA_UNAVAILABLE'}}})
    if(p==='/me/savings-summary'){
      const month=u.searchParams.get('month');canonicalSummaryReads.push(month);
      const data=canonicalSummaryReady?{state:'READY',month,totalKrw:3000,monthlyKrw:month===previousSummaryMonth?1000:2000}:{state:'UNAVAILABLE',month}
      return r.fulfill({json:{meta:{mode:'MOCK',realMoneyMoved:false,memberId:member.id},data}})
    }
    if(p==='/collectors/today'&&collectorError)return r.fulfill({status:503,json:{error:{code:'FIXTURE_RANK_UNAVAILABLE'}}})
    if(req.method()!=='GET'){
      if(p==='/auth/logout'){
       permittedFixtureWrites.push(p);await logoutFixtureGate;sessionMember=null
       return r.fulfill({json:{data:{ok:true},meta:{mode:'MOCK',realMoneyMoved:false}}})
      }
      const cardPath='/me/collection/cards/'+cards[0]?.id
      if(p==='/openings/'+oid+'/revealed')openingState='REVEALED'
      else if(p===cardPath+'/upgrade')upgradeLevel=1
      else if(p===cardPath+'/upgrades/'+upgradeId+'/undo')upgradeLevel=0
      else if(p==='/me/qa-transfer/opening'&&qaAvailable){
       const input=req.postDataJSON()
       assert.equal(input.sourceAccountId,qaSourceSecond.id)
       assert.equal(input.targetAccountId,qaTarget.id)
       assert.ok(input.clientRequestId)
       openingState='GRANTED';transferState='SUCCEEDED'
      }
      else if(p==='/me/bank-links/'+linkedId+'/unlink'){
        permittedFixtureWrites.push(p)
        if(unlinkFailure)return r.fulfill({status:502,json:{error:{code:'FIXTURE_UNLINK_FAILED',message:'연결을 해제하지 못했어요.'}}})
        linkedFixture=false
        return r.fulfill({json:{meta:{memberId:member.id,mode:'MOCK',realMoneyMoved:false},data:linkedState()}})
      }
      else if(p==='/me/collector-profile'){
        const body=req.postDataJSON()
        assert.deepEqual(Object.keys(body).sort(),['nickname','participating'])
        collectorName=body.participating?body.nickname:null
      } else {writes.push(p);return r.abort()}
      permittedFixtureWrites.push(p)
    }
    if(p==='/me/transfers')historyReads++
    if(p.startsWith('/catalog/cards/'))importedCardDetailReads++
    const value=p==='/auth/session'?{member:sessionMember,mailCapabilities:{delivery:'DISABLED',passwordReset:mailAvailable,emailVerification:mailAvailable}}:
      p==='/collectors/today'?{available:collectorAvailable,items:collectorAvailable&&collectorRows?[{rank:1,nickname:'별자리',points:7},{rank:1,nickname:'빛나무',points:7},{rank:3,nickname:collectorName??'종이별',points:5},...Array.from({length:4},(_,i)=>({rank:i+4,nickname:'Scroll fixture '+i,points:4-i}))]:[]}:
      p==='/me/collector-profile'?{available:collectorAvailable,participating:collectorName!==null,nickname:collectorName}:
      p==='/me/bank-links'?linkedState():
      p==='/catalog/filters'?{rarities:['N','R'],languages:['KOR','ko']}:
      (p==='/catalog/cards'||p==='/catalog/packs')?(p==='/catalog/packs'&&importedPackFixture?{items:[{id:packId,name:'검수용 공개 팩',cardCount:3,imageUrl:pack.imageUrl}],total:1}:{items:[],total:0}):
      p==='/catalog/packs/'+packId?{id:packId,sourceRecordId:321,name:pack.name,seriesName:'검수용 원본 시리즈',boxName:'검수용 팩',cardCount:3,imageUrl:pack.imageUrl,amountKrw:1000,rewardPackId:packId,previewOnly:true}:
      p==='/catalog/preview-pool'?{ids:[],originalsOnly:previewOriginalOnly}:
      p==='/me/savings-preparation'?{accounts:qaAvailable?[qaSource,qaSourceSecond,qaTarget]:[]}:
      p==='/me/accounts'?qaAvailable?[qaSource,qaSourceSecond,qaTarget]:[]:
      p==='/me/qa-transfer'?{available:qaAvailable,accountIds:qaAvailable?[qaSource.id,qaSourceSecond.id,qaTarget.id]:[]}:
      p==='/packs/'+packId+'/transfer-preview'?{pack,allowed:true,source:qaSource,target:qaTarget}:
      p==='/me/transfers'?{items:historyFixture?[{opening:{id:oid,createdAt:new Date().toISOString(),packName:'상태 검수 팩',targetSnapshot:'검수 계좌',amountKrw:1000,status:'UNKNOWN'},transfer:{status:'DEBIT_ONLY'}}]:[],mockTotalKrw:0,mockMonthTotalKrw:0}:
      p==='/me/collection'?{items:collectionMode==='zero'?[]:collectionMode==='many'?biggerCollection:collectionMode==='external'?[{card:{id:'ext-test-card',sourceCardId:'external-source-test-card',name:'외부 검수 카드',rarity:'R',rendererVersion:1,shape:'orbit',color:'#415342'},count:2}]:cards.length?[{card:cards[0],count:upgradePreview().availableQuantity,upgrade:upgradePreview()}]:[]}:
      p.endsWith('/upgrade-preview')?upgradePreview():
      p==='/packs'?{items:pack?[pack,...homeCoverFixtures]:[]}:
      p==='/packs/'+packId?pack:
      (p==='/openings/'+oid||p==='/openings/'+oid+'/revealed'||p==='/me/qa-transfer/opening')?{opening:{id:oid,request:{packId},amountKrw:1000,originalSeriesId:'springfire',originalPackImageUrl:pack.imageUrl,status:openingState,packName:'봄불 원정대'},transfer:{id:oid,status:transferState},grant:transferState==='SUCCEEDED'?{id:oid,openingId:oid,card:cards[0],status:'ACTIVE',grantedAt:'2026-11-20T01:20:00Z',collectorPoints:2}:undefined}:null
    return r.fulfill({json:{meta:{mode:'MOCK',realMoneyMoved:false,memberId:member.id,requestId:crypto.randomUUID()},data:value}})
 })
 await page.goto(root+'/#/catalog?tab=cards')
 const fixture=await page.evaluate(async()=>{const s=(await import('/src/data/original-series.ts')).originalSeries[0];return {cover:s.cover,cards:s.cards.slice(0,3),many:s.cards.slice(0,15)}})
 cards=fixture.cards.map((originalArt,i)=>({id:'00000000-0000-4000-8000-00000000000'+i,name:originalArt.name,rarity:originalArt.rarity,originalArt,rendererVersion:1,shape:'orbit',color:'#415342'}))
 biggerCollection=fixture.many.map((originalArt,i)=>({card:{id:'binder-fixture-'+i,name:originalArt.name,rarity:originalArt.rarity,originalArt,rendererVersion:1,shape:'orbit',color:'#415342'},count:i+1}))
 pack={id:packId,versionId:packId,originalSeriesId:'springfire',name:'봄불 원정대',amountKrw:1000,description:'Original card catalogue',imageUrl:fixture.cover,cards,weights:cards.map(c=>({cardId:c.id,probability:1/3})),color:'#415342'}
 const additionalCovers=await page.evaluate(async()=>{const {originalSeries}=await import('/src/data/original-series.ts');return originalSeries.slice(1).map(({id,name,cover})=>({id,name,cover}))})
 homeCoverFixtures=additionalCovers.map((s,i)=>({...pack,id:'home-cover-fixture-'+s.id,originalSeriesId:s.id,name:s.name,imageUrl:s.cover,amountKrw:[5000,10000][i]}))
 for(const width of [320,390,435,1280]){
   await page.setViewportSize({width,height:900})
   await page.goto(root+'/#/')
   const originalHeights=[]
   for(const [amount,name] of [['1,000원','봄불 원정대'],['5,000원','달빛나루'],['10,000원','눈꽃산성']]){
     await page.getByRole('group',{name:'추천 팩 저축 기준 금액'}).getByRole('button',{name:amount,exact:true}).click()
     await page.locator('.v16-feature-copy h3').getByText(name,{exact:true}).waitFor()
     const img=page.locator('.v16-feature-art .original-pack-cover img')
     await img.waitFor()
     const measured=await img.evaluate(async image=>{
       await image.decode()
       const canvas=document.createElement('canvas')
       canvas.width=image.naturalWidth;canvas.height=image.naturalHeight
       const ctx=canvas.getContext('2d')
       ctx.drawImage(image,0,0)
       const {width:w,height:h}=canvas,{data}=ctx.getImageData(0,0,w,h)
       let top=h,bottom=-1,left=w,right=-1
       for(let y=0;y<h;y++)for(let x=0;x<w;x++)if(data[(y*w+x)*4+3]>=128){top=Math.min(top,y);bottom=Math.max(bottom,y);left=Math.min(left,x);right=Math.max(right,x)}
       const scale=Math.min(image.clientWidth/w,image.clientHeight/h)
       return {height:(bottom-top+1)*scale,width:(right-left+1)*scale,assetWidth:w,assetHeight:h,scale,fit:getComputedStyle(image).objectFit,
          overflow:document.documentElement.scrollWidth>innerWidth}
     })
     assert.equal(measured.fit,'contain')
     assert.ok(!measured.overflow&&measured.width>0&&measured.height>0)
     originalHeights.push(measured.height)
   }
   assert.ok(Math.max(...originalHeights)/Math.min(...originalHeights)<=1.04,JSON.stringify({width,originalHeights}))
 }
 homeCoverFixtures=[]

 async function check(selector,width,name) {
    const loc=page.locator(selector).first()
    await loc.waitFor({timeout:10000}).catch(async e=>{throw Error(selector+String.fromCharCode(10)+await page.locator('body').innerText()+String.fromCharCode(10)+errors.join(' | '),{cause:e})})
    await loc.scrollIntoViewIfNeeded()
    const dimensions=await loc.evaluate(el=>{const r=el.getBoundingClientRect();return {w:r.width,h:r.height,frame:!!el.querySelector('header'),title:!!el.querySelector('h2'),code:!!el.querySelector('footer')}})
    assert.ok(dimensions.w>0 && Math.abs(dimensions.w/dimensions.h - 63/88)<.03, JSON.stringify(dimensions))
    assert.ok(dimensions.frame&&dimensions.title&&dimensions.code)
    const overflow=await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth ? [...document.querySelectorAll("body *")].filter(x=>x.getBoundingClientRect().right>innerWidth+1).slice(0,15).map(x=>[x.className,x.getBoundingClientRect().right]) : []); assert.deepEqual(overflow,[],name+" "+width)
    if(name)await loc.screenshot({path:dir+'/'+name+'-'+width+'.png'})
 }
 sessionMember=null
 await page.setViewportSize({width:320,height:900})
 await page.goto(root+'/#/')
 await page.getByRole('link',{name:'도감찾기',exact:true}).click()
 await page.waitForURL(url=>url.hash==='#/catalog')
 await page.locator('.catalog-pack-rows a[href^="#/catalog/series/"]').first().waitFor()
 assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth))
 importedPackFixture=true
 await page.reload()
 const importedLink=page.locator('.catalog-pack-rows a[href^="#/catalog/packs/"]')
 await importedLink.waitFor()
 assert.equal(await page.getByRole('group',{name:'팩 종류'}).count(),0)
 for(const legacy of ['?tab=packs&scope=original','?tab=original','?tab=books']){
   await page.goto(root+'/#/catalog'+legacy)
   await importedLink.waitFor()
 }
 await page.locator('.catalog-controls input').fill('검수용')
 await page.getByRole('button',{name:'찾아보기',exact:true}).click()
 await importedLink.click()
 await page.waitForURL(url=>url.hash.startsWith('#/catalog/packs/'))
 await page.getByRole('link',{name:'공개 팩 목록으로 돌아가기',exact:true}).click()
 await page.waitForURL(url=>new URLSearchParams(url.hash.split('?')[1]).get('q')==='검수용')
 assert.equal(await page.locator('.catalog-controls input').inputValue(),'검수용')
 importedPackFixture=false
 await page.getByRole('button',{name:'카드찾기',exact:true}).click()
 await page.waitForURL(url=>url.hash==='#/catalog?tab=cards')
 assert.equal(await page.getByRole('heading',{name:'공개 도감',exact:true}).count(),1)
 await page.goto(root+'/#/collection')
 await page.waitForURL(url=>url.hash.startsWith('#/login'))
 sessionMember=member
 await page.reload()
 for(const width of [1280,435,390,320]) {
   await page.setViewportSize({width,height:900})
   await page.goto(root+'/#/');
   await page.locator('.first-pack-preview').waitFor();
   await page.getByRole('button',{name:'팩 미리보기',exact:true}).click();
   await page.getByRole('button',{name:'다시 불러오기',exact:true}).waitFor();
   assert.equal(await page.locator('.preview-pack-button').count(),0)
   await page.locator('.publishing-preview-cta small').getByText('아직 미리 볼 수 있는 카드가 없어요.',{exact:true}).waitFor();
   assert.equal(await page.locator('.preview-card.visible').count(),0);
   previewOriginalOnly=true
   const beforePreview=importedCardDetailReads
   const nextHomeBudget=homeBudget.length
   await page.goto(root+'/?home-budget=yes#/')
   await page.locator('.v16-feature-copy h3').waitFor()
   const homeOpen=page.getByRole('button',{name:'팩 미리보기',exact:true})
   const homeReplay=page.getByRole('button',{name:'다시 미리보기',exact:true})
   assert.equal(homeBudget.slice(nextHomeBudget).filter(path=>path.startsWith('/api/v1/packs?summary=true')).length,1)
   assert.ok(!homeBudget.slice(nextHomeBudget).some(path=>/^\/api\/v1\/(catalog\/preview-pool|me\/(transfers|collection))/.test(path)))
   await homeOpen.focus()
   await page.keyboard.press('Enter')
   await check('[data-preview-source="original"] .springfire-card',width)
   assert.ok(await homeReplay.evaluate(el=>document.activeElement===el))
   await page.keyboard.press('Enter')
   assert.ok(await homeOpen.evaluate(el=>document.activeElement===el))
   await page.keyboard.press('Enter')
   const keepFocus=page.getByRole('link',{name:'카드 도감 보기',exact:true})
   await keepFocus.focus()
   await check('[data-preview-source="original"] .springfire-card',width)
   assert.ok(await keepFocus.evaluate(el=>document.activeElement===el))
   assert.equal(importedCardDetailReads,beforePreview)
   assert.equal(homeBudget.slice(nextHomeBudget).filter(path=>path.startsWith('/api/v1/catalog/preview-pool')).length,1)
   previewOriginalOnly=false


   await page.goto(root+'/#/catalog')
   const catalogTabs=page.getByRole('group',{name:'도감 탐색 종류'})
   assert.deepEqual(await catalogTabs.getByRole('button').allTextContents(),['팩 둘러보기','카드찾기'])
   const modeGeometry=await catalogTabs.evaluate(group=>{const b=group.getBoundingClientRect(), kids=[...group.querySelectorAll('button')].map(e=>e.getBoundingClientRect());return {columns:kids.map(x=>x.width),heights:kids.map(x=>x.height),rightGap:b.right-kids.at(-1).right}})
   assert.ok(modeGeometry.heights.every(h=>h>=44)&&Math.abs(modeGeometry.columns[0]-modeGeometry.columns[1])<1&&Math.abs(modeGeometry.rightGap)<1)

   assert.equal(await catalogTabs.getByRole('button',{name:'팩 둘러보기',exact:true}).getAttribute('aria-pressed'),'true')
   const originalLink=page.locator('.catalog-pack-rows a[href^="#/catalog/series/"]')
   await originalLink.first().waitFor()
   assert.equal(await originalLink.count(),1)
   assert.equal(await originalLink.first().getAttribute('data-pack-list-variant'),'catalog')
   await originalLink.first().getByText('ORIGINAL SERIES 01',{exact:true}).waitFor()
   await originalLink.first().getByText('다시 나누는 봄',{exact:true}).waitFor()
   await originalLink.first().getByText(/1,000원 저축 기준 · 카드 3종/).waitFor()
   assert.equal(await originalLink.first().locator('.v16-row-action').count(),0)

   const catalogGeometry=await originalLink.first().evaluate(row=>{
    const box=row.getBoundingClientRect(), art=row.querySelector('.v16-pack-row-art').getBoundingClientRect(), copy=row.querySelector('.v16-pack-row-copy').getBoundingClientRect(), list=row.closest('.v16-pack-list').getBoundingClientRect()
    return {width:box.width,listWidth:list.width,artX:art.left-box.left,copyX:copy.left-box.left,artEndsBeforeCopy:art.right<copy.left}
   })
   assert.ok(catalogGeometry.artEndsBeforeCopy)
   await originalLink.first().scrollIntoViewIfNeeded()
   await originalLink.first().locator('.pack-artwork img').waitFor()
   const artworkOffset=await originalLink.first().evaluate(async row=>{const img=row.querySelector('.pack-artwork img');await img?.decode().catch(()=>{});const box=row.getBoundingClientRect(),pic=img?.getBoundingClientRect();return pic?(pic.top+pic.bottom-box.top-box.bottom)/2:null})
   assert.ok(artworkOffset!==null&&Math.abs(artworkOffset)<=3,JSON.stringify(artworkOffset))
   assert.ok(Math.abs(catalogGeometry.listWidth-catalogGeometry.width)<1)
   await page.goto(root+'/#/oripa')
   const oripaRow=page.locator('.v16-pack-list .v16-pack-row').first()
   assert.equal(await oripaRow.getAttribute('data-pack-list-variant'),'oripa')
   await oripaRow.locator('.v16-row-action').getByText('팩 보기',{exact:true}).waitFor()
   assert.equal(await oripaRow.locator('.pack-list-series').count(),0)

   await oripaRow.waitFor()
   const oripaGeometry=await oripaRow.evaluate(row=>{
    const box=row.getBoundingClientRect(), art=row.querySelector('.v16-pack-row-art').getBoundingClientRect(), copy=row.querySelector('.v16-pack-row-copy').getBoundingClientRect()
    return {artX:art.left-box.left,copyX:copy.left-box.left}
   })
   assert.ok(oripaGeometry.artX>=0&&oripaGeometry.artX<oripaGeometry.copyX)
   assert.ok(catalogGeometry.copyX<oripaGeometry.copyX, "The catalog uses the narrower cover gutter without changing the Oripa row")
   await page.goto(root+'/#/catalog')
   await originalLink.first().waitFor()
   if(width===435)await page.screenshot({path:dir+'/catalog-oripa-rows-435.png'})
   assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true)
   await originalLink.first().click()
   await page.waitForURL(url=>url.hash.startsWith('#/catalog/series/springfire'))
   const seriesTrigger=page.getByRole('button',{name:'팩 미리 열어보기',exact:true})
   await seriesTrigger.click()
   const seriesPreview=page.getByRole('region',{name:'팩 미리보기 결과',exact:true})
   assert.ok(await seriesPreview.evaluate(el=>el.classList.contains('publishing-preview')))
   const previewCard=seriesPreview.locator('.springfire-card')
   assert.match(await previewCard.getAttribute('aria-label'),/SF01-\d{3}/)
   assert.ok(await seriesPreview.locator('.preview-result-title').evaluate(el=>document.activeElement===el))
   await seriesPreview.getByRole('button',{name:'다른 이야기 만나기',exact:true}).click()
   assert.match(await previewCard.getAttribute('aria-label'),/SF01-\d{3}/)
   await seriesPreview.getByRole('button',{name:'미리보기 닫기',exact:true}).click()
   assert.equal(await seriesPreview.count(),0)
   assert.ok(await seriesTrigger.evaluate(el=>document.activeElement===el))

   const seriesCover=page.locator('.v16-series-cover .pack-artwork')
   await seriesCover.locator('img').waitFor()
   const artOffset=await seriesCover.evaluate(stage=>{const s=stage.getBoundingClientRect(),a=stage.querySelector('img').getBoundingClientRect();return [Math.abs((s.left+s.right-a.left-a.right)/2),Math.abs((s.top+s.bottom-a.top-a.bottom)/2)]})
   assert.ok(artOffset.every(offset=>offset<1),JSON.stringify(artOffset))
   await seriesTrigger.click()
   await page.locator('.v16-series-navigation a[href^="#/catalog/series/snowfort"]').click()
   assert.equal(await seriesPreview.count(),0)
   await seriesTrigger.click()
   assert.match(await previewCard.getAttribute('aria-label'),/SF03-\d{3}/)
   await seriesPreview.getByRole('button',{name:'다른 이야기 만나기',exact:true}).click()
   assert.match(await previewCard.getAttribute('aria-label'),/SF03-\d{3}/)
   assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth))
   await seriesPreview.getByRole('button',{name:'미리보기 닫기',exact:true}).click()
   assert.ok(await seriesTrigger.evaluate(el=>document.activeElement===el))
   await page.getByRole('link',{name:'팩 목록으로 돌아가기',exact:true}).click()
   await page.waitForURL(url=>url.hash==='#/catalog?tab=packs')
   await page.goto(root+'/#/catalog?tab=original')
   assert.equal(await catalogTabs.getByRole('button',{name:'팩 둘러보기',exact:true}).getAttribute('aria-pressed'),'true')
   await page.goto(root+'/#/catalog?tab=books')
   assert.equal(await catalogTabs.getByRole('button',{name:'팩 둘러보기',exact:true}).getAttribute('aria-pressed'),'true')
   await catalogTabs.getByRole('button',{name:'카드찾기',exact:true}).click()
   await page.waitForURL(url=>url.hash==='#/catalog?tab=cards')
   await page.goto(root+'/#/catalog?tab=cards')
   const originalGrid=page.locator('.original-search .springfire-card')
   await originalGrid.nth(23).waitFor()
   assert.equal(await originalGrid.count(),24)
   assert.ok((await page.getByLabel('희귀도').locator('option').allTextContents()).includes('UR'))
   assert.equal((await page.getByLabel('언어').locator('option').allTextContents()).filter(x=>x==='한국어').length,1)
   await page.getByRole('button',{name:'오리지널 카드 더 보기',exact:true}).click()
   assert.equal(await originalGrid.count(),48)
   await page.getByLabel('언어').selectOption('ko')
   const search=page.locator('.catalog-controls input')
   await search.fill('SF01-001')
   await page.getByRole('button',{name:'찾아보기',exact:true}).click()
   await check('.original-search .springfire-card',width,'catalog')
   assert.equal(await page.locator('.original-search .springfire-card').count(),1)
   const queried=new URLSearchParams((await page.evaluate(()=>location.hash)).split('?')[1])
   assert.equal(queried.get('q'),'SF01-001')
   assert.equal(queried.get('language'),'ko')
   await page.reload()
   await page.locator('.original-search .springfire-card[aria-label*="SF01-001"]').waitFor()
   assert.equal(await page.locator('.original-search .springfire-card').count(),1)
   assert.equal(await page.getByLabel('언어').inputValue(),'ko')
   assert.equal(await page.locator('.catalog-controls input').inputValue(),'SF01-001')
   await page.goto(root+'/#/packs/'+packId)
   await check('.candidate-grid .springfire-card',width,'pack')
   const compactPackDetail=page.locator('.v16-pack-detail')
   assert.ok(await compactPackDetail.locator('.v16-pack-detail-art .pack-showcase').evaluate(el=>el.getBoundingClientRect().height<=201))
   const odds=compactPackDetail.locator('details.probability-summary')
   await odds.locator('summary').first().click()
   assert.equal(await odds.evaluate(el=>el.open),true)
   await odds.locator('summary').first().click()
   const about=compactPackDetail.locator('.v16-detail-about'), aboutSummary=about.locator('summary')
   assert.ok(await aboutSummary.evaluate(el=>el.getBoundingClientRect().height>=44))
   await aboutSummary.focus()
   await page.keyboard.press('Enter')
   assert.equal(await about.evaluate(el=>el.open),true)
   assert.ok(await about.locator('p').isVisible())
   await page.keyboard.press('Enter')
   assert.equal(await about.evaluate(el=>el.open),false)
   assert.equal(await page.locator('.mock-banner,.pack-open-button,.test-controls').count(),0)
   await page.goto(root+'/#/collection')
   await check('.springfire-card',width,'binder')
   await page.goto(root+'/#/transaction/'+oid)
   await check('.springfire-card',width,'receipt')
 }
 await page.goto(root+'/?binder=one#/');await page.getByRole('navigation',{name:'주 메뉴'}).getByRole('link',{name:'내 도감',exact:true}).click()
 await page.waitForURL(url=>url.hash==='#/collection')
 const ownedPocket=page.locator('.v16-pocket[data-pocket=owned]').first()
 await ownedPocket.waitFor()
 for(const width of [1280,320,390]){
  await page.setViewportSize({width,height:900})
  const grid=page.locator('.v16-pocket-grid')
  assert.equal(await grid.evaluate(el=>getComputedStyle(el).gridTemplateColumns.split(' ').length),3)
  const geometry=await grid.locator('.v16-pocket').evaluateAll(elements=>elements.map(e=>[e.offsetLeft,e.offsetTop]))
  assert.equal(geometry.length,9)
  assert.equal(new Set(geometry.map(([x])=>x)).size,3)
  assert.equal(new Set(geometry.map(([,y])=>y)).size,3)
  assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth))
  const frame=ownedPocket.locator('.v16-pocket-face').first(),missing=grid.locator('[data-pocket=missing]').first()
  await missing.waitFor()
  const [firstBox,otherBox]=await Promise.all([ownedPocket.boundingBox(),missing.boundingBox()])
  assert.ok(firstBox&&otherBox&&firstBox.y===otherBox.y&&Math.abs(firstBox.width-otherBox.width)<1&&Math.abs(firstBox.height-otherBox.height)<1)
  assert.equal(await missing.locator('button,a,[tabindex]').count(),0)
  assert.equal(await grid.locator('.v16-pocket-caption').count(),0)
  assert.ok(await ownedPocket.getByRole('button').getAttribute('aria-label'))
  const buttonBox=await ownedPocket.getByRole('button').boundingBox(),faceBox=await frame.boundingBox()
  assert.ok(buttonBox&&faceBox&&Math.abs(buttonBox.height-faceBox.height)<2)
  const image=ownedPocket.locator('.springfire-card');const [face,card]=await Promise.all([frame.boundingBox(),image.boundingBox()])
  assert.ok(face&&card&&Math.abs(card.width/card.height-63/88)<.025&&Math.abs(face.width-card.width)<2)
  if(width===320){
   for(const selector of ['.v16-binder-index']){
    const rail=page.locator(selector)
    const scroller=rail.locator('.binder-index-viewport')
    const first=rail.locator('.binder-index-tab').first()
    const last=rail.locator('.binder-index-tab').last()
    const back=rail.locator('.binder-index-arrow--back')
    const next=rail.locator('.binder-index-arrow:not(.binder-index-arrow--back)')
    const scroll=async()=>scroller.evaluate(el=>el.scrollLeft)
    const fill=await rail.locator('.binder-index-tab').evaluateAll(tabs=>tabs.map((el,i)=>{
     const text=el.textContent
     el.textContent='폭이 긴 시리즈 또는 등급 표시 이름 '+i
     return text
    }))
    await next.waitFor()
    assert.equal(await back.isDisabled(),true)
    assert.equal(await first.getAttribute('aria-pressed'),'true')
    await next.press('Enter')
    await page.waitForFunction(sel=>document.querySelector(sel+' .binder-index-viewport').scrollLeft>1,selector)
    assert.equal(await first.getAttribute('aria-pressed'),'true')
    await page.waitForFunction(sel=>!document.querySelector(sel+' .binder-index-arrow--back').disabled,selector)
    await last.focus()
    await page.waitForFunction(sel=>document.querySelector(sel+' .binder-index-arrow:not(.binder-index-arrow--back)').disabled,selector)
    assert.ok(await scroll()>0)
    assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true)
    await rail.locator('.binder-index-tab').evaluateAll((tabs,initial)=>tabs.forEach((el,i)=>el.textContent=initial[i]),fill)
    await scroller.evaluate(el=>{el.scrollLeft=0})
   }
  }
  await page.screenshot({path:dir+'/sc10-binder-one-'+width+'.png'})
 }
 await page.locator('.v16-binder-index [data-series=SF01]').press('Enter')
 assert.equal(await page.locator('.v16-binder-index [data-series=SF01]').getAttribute('aria-pressed'),'true')
 assert.equal(await page.locator('.v16-book-progress progress').getAttribute('value'),'1')
 assert.equal(await page.locator('[data-pocket=missing]').count(),8)
 const ownedButton=ownedPocket.getByRole('button'),md03=page.locator('.collection-card-dialog[open]')
 await ownedButton.click();await md03.waitFor();assert.equal(await md03.getByRole('link',{name:/전체 저축 기록 보기/}).getAttribute('href'),'#/history');await page.keyboard.press('Escape');await md03.waitFor({state:'detached'})
 await page.waitForFunction(()=>document.activeElement?.classList.contains('v16-pocket-button'))
 await ownedButton.click();await md03.getByRole('button',{name:'중복 강화 확인',exact:true}).click()
 assert.equal(await md03.count(),0)
 await page.getByRole('button',{name:'재료 사용 확정',exact:true}).click()
 await page.locator('.v16-upgrade-dialog[open]').waitFor({state:'detached'})
 await ownedButton.click();await md03.getByRole('button',{name:'마지막 강화 되돌리기',exact:true}).click()
 await page.getByRole('button',{name:'되돌리기 확정',exact:true}).click()
 await page.locator('.v16-upgrade-dialog[open]').waitFor({state:'detached'})
 await page.waitForFunction(()=>document.activeElement?.classList.contains('v16-pocket-button'))
 for(const mode of ['zero','many','external']){
   collectionMode=mode;await page.goto(root+'/?binder='+mode+'#/collection')
   const grid=page.locator('.v16-pocket-grid');await grid.waitFor()
   const progress=page.getByRole('progressbar',{name:'카드 수집율'})
   assert.equal(await progress.getAttribute('max'),mode==='external'?'151':'150')
   assert.equal(await progress.getAttribute('value'),mode==='external'?'1':mode==='many'?'15':'0')
   if(mode==='zero'){assert.equal(await grid.locator('[data-pocket=owned]').count(),0);assert.equal(await page.getByText('아직 모은 카드가 없어요.',{exact:true}).count(),1)}
   if(mode==='many'){
    assert.equal(await grid.locator('[data-pocket=owned]').count(),9)
    await page.screenshot({path:dir+'/sc10-binder-many-owned-390.png'})
    const first=await grid.locator('[data-pocket=owned]').evaluateAll(els=>els.map(e=>e.dataset.pocketKey))
    await page.getByRole('button',{name:'다음',exact:true}).click()
    assert.equal(await grid.locator('[data-pocket=owned]').count(),6)
    const second=await grid.locator('[data-pocket=owned]').evaluateAll(els=>els.map(e=>e.dataset.pocketKey))
    assert.equal(new Set([...first,...second]).size,15)
    await page.getByRole('button',{name:'이전',exact:true}).click()
    assert.deepEqual(await grid.locator('[data-pocket=owned]').evaluateAll(els=>els.map(e=>e.dataset.pocketKey)),first)
    await page.getByRole('button',{name:'다음',exact:true}).click()
    assert.equal(await progress.getAttribute('value'),'15')
    await page.getByRole('button',{name:'레어도',exact:true}).click()
    await page.locator('#binder-rarity-options').getByRole('button',{name:'N',exact:true}).click()
    assert.equal(await progress.getAttribute('value'),'15')
    assert.equal(await progress.getAttribute('max'),'150')
    await page.locator('.v16-binder-index [data-series=SF02]').click()
    assert.equal(await progress.getAttribute('value'),'0')
    assert.equal(await progress.getAttribute('max'),'50')
    assert.equal(await grid.locator('[data-pocket=owned]').count(),0)
    assert.equal(await page.getByText('선택한 조건에 맞는 카드가 없어요.',{exact:true}).count(),1)
    assert.equal(await page.getByRole('button',{name:'이전',exact:true}).isDisabled(),true)
   }
   if(mode==='external'){
    await page.locator('.v16-binder-index [data-series=catalog]').click()
    assert.equal(await progress.getAttribute('value'),'1')
    assert.equal(await progress.getAttribute('max'),'1')
    assert.equal(await grid.locator('[data-pocket=owned]').count(),1)
    assert.equal(await grid.locator('[data-pocket=missing]').count(),0)
    assert.equal(await grid.locator('[data-pocket=empty]').count(),8)
    await grid.getByRole('button',{name:'외부 검수 카드 카드 상세 보기',exact:true}).waitFor()
   }
   await page.screenshot({path:dir+'/sc10-binder-'+mode+'-390.png'})
 }
 collectionMode='one'
 await page.goto(root+'/?binder=restored#/collection')
 openingState='UNKNOWN';transferState='DEBIT_ONLY'
 await page.goto(root+'/#/transaction/'+oid)
 await page.locator('.v16-transfer-steps').getByText('확인 완료').waitFor()
 await page.locator('.layout-topbar h1').getByText('보낸 쪽만 확인됐어요').waitFor()
 await page.getByRole('button',{name:'결과 다시 확인하기',exact:true}).click()
 assert.equal(await page.locator('.v16-transfer-steps').getByText('카드 준비').count(),1)
 assert.equal(await page.locator('.springfire-card').count(),0)
 openingState='GRANTED';transferState='SUCCEEDED'
 await page.goto(root+'/#/collection')
 await page.goto(root+'/#/transaction/'+oid)
 await page.locator('[data-transaction-stage=sealed]').waitFor()
 assert.equal(await page.locator('details.v16-transaction-detail-panel').getAttribute('open'),null)
 await page.setViewportSize({width:390,height:900})
 const openCardButton=page.getByRole('button',{name:'내 카드 열어보기',exact:true})
 assert.equal(await openCardButton.count(),1)
 assert.equal((await page.locator('.v16-unwrap-amount').innerText()).replace(/\s+/g,' '),'이체 금액 1,000원')
 assert.equal(await page.locator('.v16-unwrap-amount').evaluate(el=>el.closest('button')===null),true)
 assert.equal((await openCardButton.locator('.unwrap-invitation').innerText()).replace(/\s+/g,' '),'내 카드 열어보기 ↗')
 await page.screenshot({path:dir+'/sealed-single-action-390.png'})
 await openCardButton.locator('.unwrap-packet').click({force:true})
 await page.locator('[data-transaction-stage=receipt]').waitFor()
 for(const entry of ['keyboard','caption']){
  openingState='GRANTED'
  await page.goto(root+'/?single-open='+entry+'#/transaction/'+oid)
  await openCardButton.waitFor()
  assert.equal(await openCardButton.count(),1)
  if(entry==='keyboard'){
   await page.locator('.layout-back').focus()
   await page.keyboard.press('Tab')
   assert.equal(await openCardButton.evaluate(el=>document.activeElement===el),true)
   await page.keyboard.press('Enter')
  }else{
   await openCardButton.locator('.unwrap-invitation').click()
  }
  await page.locator('[data-transaction-stage=receipt]').waitFor()
  if(entry==='keyboard')await page.waitForFunction(()=>document.activeElement?.textContent==='카드 획득')
 }
 await page.getByText('+2 포인트',{exact:false}).waitFor()
 await check('.springfire-card',320,'post-upgrade-receipt')
 assert.equal(upgradeLevel,0)
 const layoutRects=new Map()
 async function measureLayout(name,route,width){
  const header=page.locator('.layout-topbar'),main=page.locator('.layout-main');
  const rect=loc=>loc.evaluate(el=>{const r=el.getBoundingClientRect();return [r.x,r.y,r.width,r.height]})
  assert.equal(await header.count(),1,name);assert.equal(await page.getByRole('heading',{level:1}).count(),1,name)
  const hr=await rect(header),mr=await rect(main);assert.equal(hr[3],64,name);assert.equal(hr[0],mr[0],name);assert.equal(hr[2],mr[2],name)
  if(['/','/oripa','/my','/collection','/catalog','/collectors/today'].includes(route)){
   const g=[hr,await rect(header.locator('.v16-wordmark')),await rect(header.locator('.member-avatar'))]
   assert.equal(g[2][2],44);assert.equal(g[2][3],44)
   if(layoutRects.has(width))assert.deepEqual(g,layoutRects.get(width),name);else layoutRects.set(width,g)
  }
 }
 const publishingRoutes=[
  ['home','/','.v16-month.binder-page'],['packs','/oripa','.v16-pack-list .v16-pack-row'],
  ['packdetail','/packs/'+packId,'.v16-pack-detail.binder-page'],['catalog','/catalog','.catalog-pack-rows'],
  ['series','/catalog/series/springfire','.v16-series-intro.binder-page'],['my','/my','.v16-my-links'],
  ['rank','/collectors/today','.collector-page .v16-menu-intro'],['history','/history','.v16-history-filters'],['collection','/collection','.collection-book.binder-page']
 ]
 for(const width of [320,390,1280]){
  await page.setViewportSize({width,height:844})
  for(const [name,route,selector] of publishingRoutes){
   await page.goto(root+'/#'+route)
   await page.locator(selector).first().waitFor({timeout:10000})
   assert.equal(await page.locator('.bottom-nav>a').count(),4,name)
   await measureLayout(name,route,width)
   if(name==='my'){
    const rows=page.locator('.v16-my-links').locator(':scope > a,:scope > button')
    assert.equal(await rows.count(),4)
    const sizes=await rows.evaluateAll(els=>els.map(e=>[e.tagName,Math.round(e.getBoundingClientRect().width),e.getBoundingClientRect().height]))
    assert.ok(sizes.every(([,w,h])=>w===sizes[0][1]&&h>=55))
    assert.equal(sizes[3][0],'BUTTON')
    assert.equal(await rows.nth(2).getAttribute('href'),'#/account/security')
   }
   if(name==='collection'){
    const controls=page.locator('.binder-rarity-options')
    const rarityControl=page.getByRole('button',{name:'레어도',exact:true})
    assert.equal(await rarityControl.getAttribute('aria-expanded'),'false')
    assert.equal(await controls.isVisible(),false)
    const right=await rarityControl.evaluate(el=>{const x=el.getBoundingClientRect(),p=el.parentElement.querySelector('.v16-book-progress').getBoundingClientRect();return x.left>=p.right&&x.height>=44})
    assert.ok(right)
    await rarityControl.press('Enter')
    assert.equal(await controls.isVisible(),true)
    const index=page.getByRole('group',{name:'도감 시리즈'})
    const indexGeometry=await index.evaluate(el=>{const edge=el.nextElementSibling.getBoundingClientRect();return {top:edge.top,bottom:el.getBoundingClientRect().bottom,taps:[...el.querySelectorAll('[data-series]')].map(b=>b.getBoundingClientRect().height)}})
    assert.equal(indexGeometry.top,indexGeometry.bottom)
    assert.ok(indexGeometry.taps.length>=4&&indexGeometry.taps.every(h=>h>=44))
    assert.equal(await index.getByRole('button',{pressed:true}).count(),1)
    assert.equal(await controls.getByRole('combobox').count(),0)
    assert.equal(await page.getByRole('link',{name:/전체 저축 기록 보기/}).count(),0)
    assert.ok(await controls.getByRole('button',{pressed:true}).count()===1)
    await controls.getByRole('button',{pressed:true}).press('Escape')
    await page.waitForFunction(()=>document.activeElement.classList.contains('binder-rarity-trigger'))
    assert.equal(await controls.isVisible(),false)
   }

   if(name==='collection'){
    assert.equal(await page.locator('.layout-tabs a[href="#/collection"]').getAttribute('aria-current'),'page')
    assert.equal(await page.locator('.layout-tabs .selected').count(),1)
   }
   if(name==='home'){
    await page.locator('.v16-feature-copy h3').waitFor()
    assert.equal(await page.locator('.v16-month .brush-mark,#recommend-title.brush-mark,.v16-feature-copy h3.brush-mark').count(),0)
    assert.equal(await page.locator('.v16-home-amounts [aria-pressed=true]').count(),1)
    assert.equal(await page.locator('.v16-feature-copy .v16-price').count(),1)
   }
   const overflow=await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth?[]:[...document.querySelectorAll('body *')].filter(el=>el.getBoundingClientRect().right>innerWidth+1).slice(0,12).map(el=>[String(el.className),Math.round(el.getBoundingClientRect().right)])); assert.deepEqual(overflow,[],name+' '+width)
   if(width===390){await page.evaluate(()=>window.scrollTo(0,0));await page.screenshot({path:dir+'/publishing-'+name+'-390.png'})}
  }
 }
 const memberRoutes=[
  ['SC-01','/','.first-pack-preview'],['SC-02','/oripa','.pack-grid'],
  ['SC-03','/packs/'+packId,'.candidate-grid'],['SC-04','/accounts','.bank-unavailable'],
  ['SC-08','/my','.my-summary'],['SC-09','/history','.history-controls'],
  ['SC-10','/collection','.collection-grid'],['SC-11','/accounts/linked','.bank-unavailable'],
  ['SC-18','/account/security','.account-security'],['SC-19','/catalog','.catalog-pack-rows'],
  ['SC-20','/catalog/packs/'+packId,'.catalog-controls'],['SC-21','/catalog/series/springfire','.springfire-checklist'],
  ['SC-22','/catalog/series/moonharbor','.springfire-checklist'],['SC-23','/catalog/series/snowfort','.springfire-checklist'],
  ['SC-24','/packs/'+packId+'/source/'+packId,'.candidate-grid'],
  ['SC-25','/accounts/linked','.bank-unavailable'],['SC-26','/accounts/linked?configure=savings','#savings-availability-title'],
 ]
 async function routeMatrix(routes){
  for(const [id,path,selector] of routes){
   await page.goto(root+'/#'+path)
   await page.locator(selector).first().waitFor({timeout:12000}).catch(e=>{throw Error(id+' '+path+' '+selector,{cause:e})})
   assert.equal(await page.locator('.mock-banner,.test-controls').count(),0,id)
   const marks=await page.locator('h1,h2,h3').evaluateAll(headings=>headings.filter(h=>['::before','::after'].some(p=>{const c=getComputedStyle(h,p);return c.content==='""'&&parseFloat(c.height)>0&&parseFloat(c.height)<=7&&parseFloat(c.width)>12&&c.position==='absolute'})).map(h=>h.textContent))
   assert.deepEqual(marks,[],id)

  }
 }
 await page.setViewportSize({width:390,height:900})
 await routeMatrix(memberRoutes)
 mailAvailable=false
 await page.goto(root+'/?mail-fixture=disabled#/my')
 await page.getByRole('link',{name:'내 계정과 이메일 관리',exact:true}).click()
 await page.waitForURL(url=>url.hash==='#/account/security')
 await page.locator('.account-security').waitFor()
 mailAvailable=true
 historyFixture=true; openingState='UNKNOWN';transferState='DEBIT_ONLY'
 const sampleMonth=new Intl.DateTimeFormat('sv-SE',{timeZone:'Asia/Seoul',year:'numeric',month:'2-digit'}).format(new Date())
 await page.goto(root+'/?history-fixture=debit#/history?month='+sampleMonth+'&status=PENDING')
 const historyRow=page.locator('.history-row')
 await historyRow.locator('.badge.debit_only').waitFor()
 assert.match(await historyRow.innerText(),/출금만 확인/)
 const countBefore=historyReads
 await historyRow.click()
 await page.getByRole('heading',{name:'보낸 쪽만 확인됐어요'}).waitFor()
 assert.equal(historyReads,countBefore)
 assert.equal(await page.locator('.layout-back').getAttribute('href'),'#/history?month='+sampleMonth+'&status=PENDING')
 await page.locator('.layout-back').click()
 await page.getByRole('button',{name:'확인 중',exact:true}).waitFor()
 assert.equal(await page.getByRole('button',{name:'확인 중',exact:true}).getAttribute('aria-pressed'),'true')
 historyFixture=false
 await page.setViewportSize({width:320,height:900})
 await page.goto(root+'/#/')
 const avatar=page.locator('.layout-topbar .member-avatar')
 await avatar.waitFor()
 assert.equal(await avatar.getAttribute('aria-label'),'내 기록')
 assert.equal(await avatar.getAttribute('href'),'#/my')
 assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true)
 assert.deepEqual(await page.locator('.bottom-nav a').allTextContents(),['홈','오리파','내 도감','오늘의 콜렉터'])
 await avatar.click()
 await page.waitForURL(url=>url.hash==='#/my')
 await page.locator('.v16-my-links').waitFor()
 assert.equal(await page.locator('.v16-my-links a[href="#/collectors/today"]').count(),0)
 assert.equal(await page.locator('.v16-my-links a[href="#/collection"]').count(),0)
 const collectionTab=page.getByRole('navigation',{name:'주 메뉴'}).getByRole('link',{name:'내 도감'})
 await collectionTab.click()
 await page.waitForURL(url=>url.hash==='#/collection')
 await page.getByRole('heading',{name:'내 도감',exact:true}).waitFor()
 assert.equal(await collectionTab.getAttribute('aria-current'),'page')
 const collectorTab=page.getByRole('navigation',{name:'주 메뉴'}).getByRole('link',{name:'오늘의 콜렉터'})
 await collectorTab.click()
 await page.waitForURL(url=>url.hash==='#/collectors/today')
 await page.getByRole('heading',{name:'오늘의 콜렉터',exact:true}).waitFor()
 assert.equal(await collectorTab.getAttribute('aria-current'),'page')
 assert.equal(await page.locator('.layout-topbar').getAttribute('data-header'),'brand')
 await page.goto(root+'/#/packs/'+packId+'?amount=1000&from=home')
 const back=page.locator('.layout-back')
 await back.waitFor()
 assert.equal(await back.getAttribute('aria-label'),'홈으로 돌아가기')
 assert.equal(await back.getAttribute('href'),'#/?amount=1000')
 await page.goto(root+'/#/packs/'+packId+'/source/'+packId+'?from=catalog&origin='+packId)
 assert.equal(await back.getAttribute('aria-label'),'공개 팩으로 돌아가기')
 assert.equal(await back.getAttribute('href'),'#/catalog/packs/'+packId)
 await page.goto(root+'/#/packs/'+packId+'?from=series&series=springfire')
 assert.equal(await back.getAttribute('aria-label'),'원본 시리즈로 돌아가기')
 assert.equal(await back.getAttribute('href'),'#/catalog/series/springfire')
 await page.goto(root+'/#/packs/'+packId+'/source/'+packId+'?from=catalog&origin=https%3A%2F%2Fexample.invalid')
 assert.equal(await back.getAttribute('aria-label'),'팩 목록으로 돌아가기')
 assert.equal(await back.getAttribute('href'),'#/oripa')
 for(const width of [320,390,1280]){
  await page.setViewportSize({width,height:900})
  await page.goto(root+'/?v16=catalog-pack-'+width+'#/catalog/packs/'+packId)
  await page.locator('.v16-catalog-pack .catalog-saving').waitFor()
  assert.equal(await page.locator('.v16-catalog-pack .catalog-saving').getAttribute('href'),'#/packs/'+packId+'/source/'+packId+'?from=catalog&origin='+packId)
  assert.equal(await page.locator('.v16-catalog-pack-cards h2').innerText(),'이 팩의 구성 카드')
  assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true)
  await page.screenshot({path:dir+'/catalog-pack-'+width+'.png'})
 }
 await page.setViewportSize({width:390,height:900})
 await page.goto(root+'/#/packs/'+packId)
 await page.locator('.probability-summary__toggle').click({timeout:7000})
 await page.locator('.probability-summary[open]').waitFor({timeout:7000})
 await page.goto(root+'/#/collection')
 await page.locator('.card-open').first().click()
 await page.locator('.collection-card-dialog[open]').waitFor({timeout:7000})
 await page.keyboard.press('Escape')
 await page.locator('.collection-card-dialog[open]').waitFor({state:'detached',timeout:7000})
 await page.locator('.terms-footer__link').click()
 await page.locator('#oripa-terms-dialog[open]').waitFor({timeout:7000})
 await page.keyboard.press('Escape')
 await page.locator('#oripa-terms-dialog[open]').waitFor({state:'detached',timeout:7000})
 await page.goto(root+'/#/collectors/today')
 await page.getByText('아직 오늘의 콜렉터를 이용할 수 없어요.',{exact:true}).waitFor({timeout:7000})
 assert.equal(await page.locator('.collector-page table,.collector-empty-board').count(),0)
 assert.equal(await page.locator('#collector-nickname').count(),0)
 collectorAvailable=true
 await page.goto(root+'/?rank-fixture=available#/collectors/today')
 await page.getByText('오늘은 아직 순위가 없어요',{exact:true}).waitFor()
 assert.equal(await page.locator('.collector-page table').count(),0)
 const emptyPreview=page.locator('.collector-empty-mock')
 assert.equal(await emptyPreview.getAttribute('aria-hidden'),'true')
 assert.equal(await emptyPreview.evaluate(el=>el.inert),true)
 assert.equal(await emptyPreview.locator('a,button,input,[tabindex]').count(),0)
 assert.equal(await emptyPreview.locator('.collector-empty-row').count(),4)
 for(const width of [320,390,1280]){
  await page.setViewportSize({width,height:900})
  assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth),width)
  await page.screenshot({path:dir+'/collectors-empty-'+width+'.png'})
 }
 await page.setViewportSize({width:390,height:900})
 await page.getByRole('button',{name:'첫 페이지 / 새로고침',exact:true}).click()
 await emptyPreview.waitFor()
 collectorError=true
 await page.goto(root+'/?rank-fixture=error#/collectors/today')
 await page.locator('.collector-panel [role=alert]').waitFor()
 assert.equal(await page.locator('.collector-panel table,.collector-empty').count(),0)
 collectorError=false
 await page.locator('.collector-panel').first().getByRole('button').click()
 await page.locator('.collector-empty').waitFor()

 assert.equal(collectorProfileReads,0)
 assert.equal(await page.locator('.collector-page #collector-nickname').count(),0)
 await page.goto(root+'/#/account/security')
 await page.locator('.account-collector-settings summary').waitFor()
 assert.equal(await page.locator('#collector-nickname').count(),0)
 await page.locator('.account-collector-settings summary').click()
 await page.locator('#collector-nickname').fill('FixtureOwner')
 const settings=page.locator('.account-collector-settings')
 assert.equal(await settings.locator('button.primary').isDisabled(),true)
 await settings.locator('input[type=checkbox]').check()
 await settings.locator('button.primary').click()
 await settings.locator('.collector-profile-state').waitFor()
 await page.waitForFunction(()=>document.querySelectorAll('.account-collector-settings .collector-actions button').length===2)
 assert.equal(collectorName,'FixtureOwner')
 collectorRows=true
 await page.goto(root+'/#/collectors/today')
 await page.getByText('FixtureOwner',{exact:true}).waitFor()
 assert.equal(await page.locator('.collector-page #collector-nickname').count(),0)
 assert.equal(await page.locator('.collector-promotion .original-series-link').count(),3)
 assert.equal(await page.locator('.collector-page tbody tr').count(),7)
 for(const width of [320,390,1280]){
   await page.setViewportSize({width,height:900})
   const scroller=page.locator('.collector-table-window.is-scrollable')
   const markers=await scroller.evaluate(el=>{
    const rows=[...el.querySelectorAll('tbody tr')],bounds=el.getBoundingClientRect()
    el.scrollTop=0
    return {fifth:rows[4].getBoundingClientRect().bottom-bounds.bottom,sixth:rows[5].getBoundingClientRect().top-bounds.bottom,overflow:el.scrollHeight>el.clientHeight}
   })
   assert.ok(markers.fifth<=1&&markers.sixth>=-1&&markers.overflow,JSON.stringify({width,...markers}))
   await scroller.focus()
   await page.keyboard.press('End')
   await page.waitForFunction(()=>document.querySelector('.collector-table-window').scrollTop>0)
   assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth))
 }
 await page.goto(root+'/#/account/security')
 await page.locator('.account-collector-settings summary').click()
 await page.locator('.account-collector-settings .collector-actions button[type=button]').click()
 await page.waitForFunction(()=>document.querySelector('.account-collector-settings input[type=checkbox]'))
 assert.equal(collectorName,null)
 for(const width of [320,390,1280]){
  await page.setViewportSize({width,height:900})
  for(const [route,selector] of [['/history','.record-overview'],['/accounts/linked','.bank-state-panel'],['/account/security','.v16-security-heading']]){
   await page.goto(root+'/#'+route)
   await page.locator(selector).waitFor()
   assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),route+' overflow at '+width)
   if(route==='/history')assert.equal(await page.locator('input[type=month]').count(),1)
   if(route==='/accounts/linked')assert.equal(await page.locator('.bank-register button,.bank-add').count(),0)
   if(route==='/account/security')assert.equal(await page.locator('.v16-security-email strong').textContent(),member.email)
   await page.screenshot({path:dir+'/my-'+route.replaceAll('/','-').slice(1)+'-'+width+'.png'})
  }
 }
 for(const width of [320,390,1280]){
   await page.setViewportSize({width,height:900})
   await page.goto(root+'/#/accounts/linked')
   const link=page.locator('.bank-savings-entry')
   await link.click()
   await page.waitForURL(u=>u.hash==='#/accounts/linked?configure=savings')
   const panel=page.locator('.v16-savings-settings')
   await panel.locator('.savings-role-status').waitFor()
   assert.deepEqual(await panel.locator('dt').allTextContents(),['출금 계좌','입금 계좌'])
   assert.deepEqual(await panel.locator('dd').allTextContents(),['선택된 계좌 없음','선택된 계좌 없음'])
   assert.match(await panel.innerText(),/아직 실제 계좌를 연결할 수 없어요/)
   assert.equal(await panel.locator('form,select,button').count(),0)
   assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth))
   await panel.getByRole('link',{name:'계좌 연결·관리로 돌아가기'}).click()
   await page.waitForURL(u=>u.hash==='#/accounts/linked')
 }
 qaProfileFailed=true
 await page.locator('.bank-savings-entry').click()
 const savingsPanel=page.locator('.v16-savings-settings')
 await savingsPanel.getByRole('alert').waitFor()
 assert.deepEqual(await savingsPanel.locator('dd').allTextContents(),['확인할 수 없음','확인할 수 없음'])
 qaProfileFailed=false
 await savingsPanel.getByRole('button',{name:'계좌 정보 다시 확인'}).click()
 await savingsPanel.getByText('선택된 계좌 없음',{exact:true}).first().waitFor()
 assert.equal(await savingsPanel.getByRole('alert').count(),0)
 canonicalSummaryReady=true
 await page.goto(root+'/?canonical-ready=1#/')
 await page.locator('.v16-month').getByText('2,000원',{exact:true}).waitFor()
 await page.goto(root+'/?canonical-ready=2#/history?month='+previousSummaryMonth)
 await page.locator('.record-overview').getByText('1,000원',{exact:true}).waitFor()
 assert.equal(canonicalSummaryReads.at(-1),previousSummaryMonth)
 const monthPicker=page.getByLabel('기록 월 선택',{exact:true})
 const activeMonth=await monthPicker.getAttribute('max')
 assert.equal(await monthPicker.inputValue(),previousSummaryMonth)
 assert.equal(await page.locator('.v16-history-controls>.v16-month-picker').count(),0)
 const monthGroup=page.getByRole('group',{name:'기록 월 이동'})
 for(const width of [320,409,1280]){
  await page.setViewportSize({width,height:850})
  const geometry=await monthPicker.evaluate(input=>{
   const rect=input.getBoundingClientRect(),arrowA=input.parentElement.previousElementSibling.getBoundingClientRect(),arrowB=input.parentElement.nextElementSibling.getBoundingClientRect()
   return {fits:rect.left>=arrowA.right&&rect.right<=arrowB.left,touch:rect.height>=44,noOverflow:document.documentElement.scrollWidth<=innerWidth}
  })
  assert.deepEqual(geometry,{fits:true,touch:true,noOverflow:true})
 }
 assert.equal(await monthGroup.locator('input[type=month]').count(),1)
 await monthPicker.focus()
 assert.equal(await monthPicker.evaluate(el=>document.activeElement===el),true)
 await monthPicker.fill(activeMonth)
 await page.locator('.record-overview').getByText('2,000원',{exact:true}).waitFor()
 assert.equal(canonicalSummaryReads.at(-1),activeMonth)
 assert.equal(await monthGroup.getByRole('button',{name:'다음 달',exact:true}).isDisabled(),true)
 await monthGroup.getByRole('button',{name:'이전 달',exact:true}).click()
 await page.locator('.record-overview').getByText('1,000원',{exact:true}).waitFor()
 assert.equal(await monthPicker.inputValue(),previousSummaryMonth)
 await page.goto(root+'/?canonical-ready=3#/my')
 await page.getByText('3,000원',{exact:true}).first().waitFor()
 canonicalSummaryReady=false
 await page.goto(root+'/?canonical-unavailable=1#/')
 await page.locator('.v16-month [data-kind=empty],.v16-month [data-kind=unavailable]').waitFor()
 assert.equal(await page.locator('.v16-month [data-kind=amount]').count(),0)
 qaAvailable=true
 await page.goto(root+'/?qa-fixture=available#/packs/'+packId)
 const packButton=page.locator('.pack-open-button')
 await packButton.click({timeout:10000})
 await page.locator('.confirm-sheet[open]').waitFor({timeout:10000})
 await page.getByRole('button',{name:'계좌 설정 변경',exact:true}).click()
 await page.locator('.v16-savings-settings select').first().selectOption(qaSourceSecond.id)
 await page.getByRole('button',{name:'저장하고 팩으로 돌아가기',exact:true}).click()
 await page.waitForURL(url=>url.hash==='#/packs/'+packId)
 for(const width of [320,390,1280]){
   await page.setViewportSize({width,height:900})
   await packButton.click({timeout:10000})
   const sheet=page.locator('.confirm-sheet[open]')
   await sheet.getByRole('heading',{name:'이체 정보 확인',exact:true}).waitFor()
   assert.equal(await page.locator('.v16-qa-accounts select').first().inputValue(),qaSourceSecond.id)
   assert.equal(await page.locator('.test-controls,.mock-banner').count(),0)
   assert.equal(await sheet.getByText(qaSourceSecond.mask,{exact:true}).count(),1)
   assert.equal(await sheet.getByText(qaTarget.mask,{exact:true}).count(),1)
   assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true)
   await sheet.screenshot({path:dir+'/confirm-'+width+'.png'})
   await sheet.getByRole('button',{name:'취소',exact:true}).click()
   await sheet.waitFor({state:'detached'})
   await page.waitForFunction(()=>document.activeElement?.classList.contains('pack-open-button'))
 }
 await packButton.click({timeout:10000})
 await page.getByRole('button',{name:'이체하기',exact:true}).click()
 await page.waitForURL(url=>url.hash==='#/transaction/'+oid)
 await page.locator('.v16-transfer-confirmed').getByText('이체 완료').waitFor()
 linkedFixture=true
 await page.setViewportSize({width:320,height:900})
 await page.goto(root+'/#/accounts/linked')
 await page.locator('.bank-account-manage summary').first().click()
 await page.locator('.bank-unlink').first().click()
 const unlink=page.locator('.bank-unlink-dialog[open]')
 await unlink.getByRole('heading').waitFor()
 await unlink.screenshot({path:dir+'/unlink-320.png'})
 await unlink.getByRole('button',{name:'취소',exact:true}).click()
 await unlink.waitFor({state:'detached'})
 await page.locator('.bank-unlink').first().click()
 await unlink.locator('.bank-danger').click()
 await unlink.getByRole('alert').waitFor()
 assert.equal(await page.locator('.bank-account').count(),1)
 assert.equal(await page.locator('.bank-account--inactive').count(),0)
 unlinkFailure=false
 await unlink.locator('.bank-danger').click()
 await unlink.waitFor({state:'detached'})
 assert.equal(await page.locator('.bank-account').count(),0)
 await page.goto(root+'/?logout-fixture=yes#/my')
 assert.equal(await page.locator('.layout-topbar').getByRole('button',{name:'로그아웃',exact:true}).count(),0)
 const launchLogout=page.locator('.v16-my-links').getByRole('button',{name:'로그아웃',exact:true})
 const logoutModal=page.getByRole('dialog',{name:'로그아웃할까요?',exact:true})
 const cancelLogout=logoutModal.getByRole('button',{name:'취소',exact:true})
 const countLogout=()=>permittedFixtureWrites.filter(path=>path==='/auth/logout').length
 for(const [width,action] of [[320,'cancel'],[1280,'escape'],[409,'backdrop']]){
  await page.setViewportSize({width,height:850})
  await launchLogout.click()
  await logoutModal.waitFor()
  await page.waitForFunction(()=>document.activeElement?.hasAttribute('data-dialog-cancel'))
  assert.equal(countLogout(),0)
  if(action==='cancel') await cancelLogout.click()
  if(action==='escape') await page.keyboard.press('Escape')
  if(action==='backdrop') await page.mouse.click(5,5)
  await logoutModal.waitFor({state:'hidden'})
  await page.waitForFunction(()=>document.activeElement?.classList.contains('v16-my-signout'))
  assert.equal(countLogout(),0)
 }
 await launchLogout.click()
 await logoutModal.getByRole('button',{name:'로그아웃',exact:true}).click()
 const pendingLogout=logoutModal.getByRole('button',{name:/로그아웃 중/})
 await pendingLogout.waitFor()
 assert.equal(await pendingLogout.isDisabled(),true)
 assert.equal(await cancelLogout.isDisabled(),true)
 await page.keyboard.press('Escape')
 assert.equal(await logoutModal.isVisible(),true)
 await pendingLogout.evaluate(el=>el.click())
 assert.equal(countLogout(),1)
 finishLogoutFixture()
 await page.waitForURL(url=>url.hash==='#/')
 const guestLogin=page.locator('.layout-topbar').getByRole('link',{name:'로그인',exact:true})
 for(const path of ['/', '/oripa', '/packs/'+packId+'?amount=1000&from=home']){
   await page.goto(root+'/?auth-fixture=anonymous#'+path)
   assert.equal(await guestLogin.innerText(),'로그인')
   assert.equal(await guestLogin.locator('svg').count(),0)
   const bounds=await guestLogin.boundingBox()
   assert.ok(bounds.width>=44&&bounds.height>=44)
   await guestLogin.click()
   await page.waitForURL(url=>url.hash.startsWith('#/login?'))
   assert.equal(new URLSearchParams(new URL(page.url()).hash.slice('#/login?'.length)).get('returnTo'),path)
   assert.equal(await guestLogin.count(),0)
   await page.goBack()
   await page.waitForURL(url=>url.hash==='#'+path)
   assert.ok(await guestLogin.isVisible())
 }
 assert.equal(await page.locator('.layout-topbar .member-avatar').count(),0)
 sessionMember=null
 await page.goto(root+'/?auth-fixture=anonymous#/'); assert.equal(await page.locator('.member-avatar').count(),0); await page.getByRole('navigation',{name:'주 메뉴'}).getByRole('link',{name:'오늘의 콜렉터'}).click()
 await page.waitForURL(/#\/login/)
 assert.equal(new URL(page.url()).hash.includes('returnTo=/collectors/today'),true)
 await page.goto(root+'/?auth-fixture=anonymous-new#/');await page.getByRole('navigation',{name:'주 메뉴'}).getByRole('link',{name:'내 도감'}).click()
 await page.waitForURL(/#\/login/)
 assert.equal(new URL(page.url()).hash.includes('returnTo=/collection'),true)
 await page.getByText('내 도감은 로그인하면 볼 수 있어요.',{exact:true}).waitFor()
 await page.getByRole('link',{name:'비밀번호를 잊으셨나요?',exact:true}).click()
 await page.waitForURL(u=>u.hash.startsWith('#/forgot-password')&&u.hash.includes('returnTo=/collection'))
 await page.getByRole('link',{name:'로그인으로 돌아가기',exact:true}).click()
 await page.waitForURL(u=>u.hash.startsWith('#/login')&&u.hash.includes('returnTo=/collection'))
 await page.goto(root+'/#/login?returnTo=%2Fhistory')
 await page.getByText('저축 기록은 로그인하면 볼 수 있어요.',{exact:true}).waitFor()
 await page.goto(root+'/#/login?returnTo=%2Fcollectors%2Ftoday')
 await page.getByText('오늘의 콜렉터는 로그인하면 볼 수 있어요.',{exact:true}).waitFor()
 for(const path of ['/register','/forgot-password','/reset-password','/verify-email']){
  await page.goto(root+'/#'+path);await page.getByRole('heading',{level:1}).waitFor();assert.deepEqual(await page.locator('.layout-tabs a').allTextContents(),['홈','오리파','내 도감','오늘의 콜렉터'],path)
 }
 await routeMatrix([['SC-14','/register','.auth-panel'],['SC-15','/verify-email','.email-actions'],['SC-16','/forgot-password','.email-actions'],['SC-17','/reset-password','.email-actions'],['SC-13','/login','.auth-panel']])
 assert.deepEqual(await page.locator('.layout-tabs a').allTextContents(),['홈','오리파','내 도감','오늘의 콜렉터'])
 const email=page.locator('.auth-panel input[type=email]');await email.fill('layout@example.invalid')
 await page.locator('.layout-tabs').getByRole('link',{name:'내 도감',exact:true}).click()
 await page.waitForURL(u=>u.hash.includes('returnTo=/collection'))
 assert.equal(await email.inputValue(),'layout@example.invalid')
 await page.locator('.layout-tabs').getByRole('link',{name:'오늘의 콜렉터',exact:true}).click()
 await page.waitForURL(u=>u.hash.includes('returnTo=/collectors/today'))
 assert.equal(await email.inputValue(),'layout@example.invalid')
 const password=page.locator('input[autocomplete="current-password"]')
 await password.waitFor()
 await page.getByRole('button',{name:'비밀번호 보기',exact:true}).click()
 assert.equal(await password.getAttribute('type'),'text')
 await page.getByRole('button',{name:'비밀번호 숨기기',exact:true}).click()
 assert.equal(await password.getAttribute('type'),'password')
 assert.deepEqual(errors,[]);assert.deepEqual(writes,[])
 assert.deepEqual(permittedFixtureWrites.map(p=>p.split('/').at(-1)),['upgrade','undo','revealed','revealed','revealed','collector-profile','collector-profile','opening','unlink','unlink','logout'])
 console.log('22 route/category/state smoke rows, plus selected dialogs and safe financial gates. Catalogue, pack candidates, binder, receipt: full 63:88 card with frame/name/code at 1280, 390 and 320; empty preview and password toggle; only explicitly isolated fixture mutations')
} finally {await browser.close()}
