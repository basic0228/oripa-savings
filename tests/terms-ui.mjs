import fs from 'node:fs'
import assert from 'node:assert/strict'
import { uiGuideFixture } from './helpers/ui-guide-fixture.mjs'

// Read-only local rendering fixtures. No production or bank API is called.
const dir='test-results/terms-ui'; fs.mkdirSync(dir,{recursive:true})
const checks=[]
for(const engine of ['chromium','webkit']) {
  const f=await uiGuideFixture({browser:engine,executablePath:engine==='webkit'?'C:/workspace/oripa-savings/.local/browsers/webkit-2215/Playwright.exe':undefined})
  const {page,state,go,oid}=f
  const trigger=()=>page.getByRole('button',{name:'이용약관',exact:true})
  const dialog=()=>page.getByRole('dialog',{name:'이용약관 · 세부 기준',exact:true})
  async function open() {
    await trigger().scrollIntoViewIfNeeded(); await trigger().focus(); await page.keyboard.press('Enter')
    await dialog().waitFor(); assert.equal(await trigger().getAttribute('aria-expanded'),'true')
    assert.equal(await page.evaluate(()=>document.activeElement?.id),'oripa-terms-title')
    assert.equal(await page.evaluate(()=>document.body.style.overflow),'hidden')
  }
  async function closed() {
    await dialog().waitFor({state:'hidden'})
    await page.waitForFunction(()=>document.body.style.overflow!=='hidden')
    assert.equal(await trigger().getAttribute('aria-expanded'),'false')
    assert.equal(await trigger().evaluate(e=>e===document.activeElement),true)
  }
  try {
    for(const [width,height] of [[320,640],[390,844],[768,1024],[1280,900],[844,390]]) {
      await page.setViewportSize({width,height}); await go('/','h1')
      await trigger().scrollIntoViewIfNeeded()
      const visible=await trigger().evaluate(e=>{const r=e.getBoundingClientRect(),nav=document.querySelector('.bottom-nav')?.getBoundingClientRect();return r.top>=0&&r.bottom<=innerHeight&&(!nav||r.bottom<=nav.top)})
      assert.ok(visible,'Footer trigger must clear fixed navigation')
      const writesBefore=state.writes.length, url=page.url()
      await open()
      assert.equal(await dialog().locator('table').count(),3)
      assert.equal(await dialog().locator('table caption').count(),3)
      assert.equal(await dialog().locator('thead th:not([scope="col"]),tbody th:not([scope="row"])').count(),0)
      assert.match(await dialog().innerText(),/검토용 초안/)
      assert.match(await dialog().innerText(),/미리보기.*미적용.*비활성/s)
      assert.match(await dialog().innerText(),/표기 없음/)
      assert.match(await dialog().innerText(),/미확인/)
      assert.equal(page.url(),url,'Opening the modal must not navigate')
      const layout=await dialog().evaluate(e=>{const r=e.getBoundingClientRect(),body=e.querySelector('.ui-dialog__body');return {inside:r.left>=0&&r.right<=innerWidth+1&&r.top>=0&&r.bottom<=innerHeight+1,bodyFits:body.scrollWidth<=body.clientWidth+1,pageFits:document.documentElement.scrollWidth<=innerWidth+1,scrollable:body.scrollHeight>body.clientHeight}})
      assert.ok(layout.inside&&layout.bodyFits&&layout.pageFits)
      assert.ok(layout.scrollable)
      await page.keyboard.press('Tab'); assert.ok(await dialog().locator('.ui-dialog__close').evaluate(e=>e===document.activeElement))
      await page.keyboard.press('Shift+Tab'); assert.ok(await dialog().getByRole('button',{name:'닫기',exact:true}).evaluate(e=>e===document.activeElement))
      await page.keyboard.press('Tab'); assert.ok(await dialog().locator('.ui-dialog__close').evaluate(e=>e===document.activeElement))
      await dialog().locator('.ui-dialog__body').evaluate(e=>e.scrollTop=e.scrollHeight)
      assert.ok(await dialog().getByRole('button',{name:'닫기',exact:true}).isVisible())
      await dialog().locator('.ui-dialog__body').evaluate(e=>e.scrollTop=0)
      await page.screenshot({path:`${dir}/${engine}-${width}x${height}.png`})
      await page.keyboard.press('Escape'); await closed(); assert.equal(page.url(),url)
      await open(); await dialog().getByRole('button',{name:'닫기',exact:true}).click(); await closed()
      await open(); await dialog().locator('.ui-dialog__close').click(); await closed()
      await open(); await page.mouse.click(1,1); await closed()
      assert.equal(state.writes.length,writesBefore)
      checks.push({engine,width,height,check:'footer clear of nav, tables, overflow, focus trap/restore, ESC, close, backdrop, repeat, no writes'})
    }
    for(const [route,signed,selector] of [['/oripa',false,'.pack-grid'],['/login',false,'.auth-panel'],['/my',true,'.my-summary'],['/transaction/'+oid,true,'.transaction-page']]) {
      state.signed=signed;state.transaction=route.startsWith('/transaction');state.result='REVEALED'
      await go(route,selector);await open();await page.keyboard.press('Escape');await closed()
      checks.push({engine,route,check:'footer available to guest/member and transaction/auth screens'})
    }
    state.signed=false;state.transaction=false
    await go('/','h1'); await page.evaluate(()=>location.hash='/oripa'); await page.locator('.pack-grid').waitFor()
    await open();await page.goBack();await page.waitForURL('**#/');await dialog().waitFor({state:'hidden'})
    assert.notEqual(await page.evaluate(()=>document.body.style.overflow),'hidden')
    await open();await page.goForward();await page.waitForURL('**#/oripa');await dialog().waitFor({state:'hidden'})
    assert.notEqual(await page.evaluate(()=>document.body.style.overflow),'hidden')
    await open();await page.keyboard.press('Escape');await closed()
    assert.deepEqual(state.errors,[]);assert.deepEqual(state.unexpected,[]);assert.deepEqual(state.writes,[])
    checks.push({engine,check:'Back/Forward closes modal, focus/scroll recovers, no API mutations or console errors'})
  } finally { await f.close() }
}
fs.writeFileSync(dir+'/result.json',JSON.stringify({status:'PASS',checks,productionApplicationWrites:0,realBankCalls:0},null,2))
console.log(JSON.stringify({status:'PASS',checks:checks.length}))