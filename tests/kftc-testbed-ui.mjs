// Synthetic browser check: all APIs and the consent page are intercepted.
import assert from 'node:assert/strict'
import { createReadStream } from 'node:fs'
import {mkdir} from 'node:fs/promises'
import http from 'node:http'
import { createRequire } from 'node:module'
import path from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'

const repo = fileURLToPath(new URL('../', import.meta.url))
const mobile = path.join(repo, 'apps', 'mobile')
const localRequire = createRequire(path.join(repo, 'package.json'))
// Use this checkout by default; a sibling dependency cache may be specified for isolated worktrees.
const deps = process.env.ORIPA_UI_DEPS
  ? createRequire(path.resolve(process.env.ORIPA_UI_DEPS, 'package.json'))
  : localRequire
const load = specifier => import(pathToFileURL(deps.resolve(specifier)).href)
const { build } = await load('vite')
const { default: vue } = await load('@vitejs/plugin-vue')
const { chromium } = deps('playwright-core')
const output = await build({
  configFile: false,
  envDir: false,
  root: mobile,
  publicDir: path.join(mobile, 'public'),
  plugins: [vue()],
  resolve: { alias: {
    vue: deps.resolve('vue/dist/vue.runtime.esm-bundler.js'),
    pinia: path.join(path.dirname(deps.resolve('pinia/package.json')), 'dist/pinia.mjs'),
    'vue-router': path.join(path.dirname(deps.resolve('vue-router/package.json')), 'dist/vue-router.mjs'),
  } },
  define: {
    'import.meta.env.VITE_DATA_MODE': '"SERVER"',
    'import.meta.env.VITE_INTERNAL_QA': '"false"',
    'import.meta.env.VITE_FINANCE_PROVIDER': '"MOCK"',
    'import.meta.env.VITE_ALLOW_LIVE_TRANSFERS': '"false"',
  },
  build: { write: false, reportCompressedSize: false },
})
const files = new Map(output.output.map(entry => [
  '/' + entry.fileName, entry.type === 'chunk' ? entry.code : entry.source,
]))
const mime = {
  '.html': 'text/html; charset=utf-8', '.js': 'application/javascript',
  '.css': 'text/css', '.svg': 'image/svg+xml', '.webp': 'image/webp',
  '.png': 'image/png', '.jpg': 'image/jpeg', '.woff2': 'font/woff2',
}
const port = Number(process.env.ORIPA_UI_PORT ?? 5389)
const origin = 'http://127.0.0.1:' + port
const blockedLocal = []
const server = http.createServer((req, res) => {
  const url = new URL(req.url, origin)
  const name = url.pathname === '/' ? '/index.html' : url.pathname
  if (req.method !== 'GET' || name.startsWith('/api/')) {
    blockedLocal.push(req.method + ' ' + name)
    res.writeHead(403).end()
  } else if (files.has(name)) {
    res.writeHead(200, { 'Content-Type': mime[path.extname(name)] }).end(files.get(name))
  } else if (name.startsWith('/assets/')) {
    const publicRoot = path.join(mobile, 'public')
    const file = path.resolve(publicRoot, '.' + decodeURIComponent(name))
    if (!file.startsWith(publicRoot + path.sep)) { res.writeHead(403).end(); return }
    const stream = createReadStream(file)
    stream.on('open', () => {
      res.writeHead(200, { 'Content-Type': mime[path.extname(file)] ?? 'application/octet-stream' })
      stream.pipe(res)
    })
    stream.on('error', () => res.writeHead(404).end())
  } else {
    res.writeHead(404).end()
  }
})
await new Promise((resolve, reject) => {
  server.once('error', reject)
  server.listen(port, '127.0.0.1', resolve)
})

let browser
try {
  browser = await chromium.launch({
    executablePath: process.env.ORIPA_BROWSER_PATH ??
      (process.platform === 'win32' ? 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe' : undefined),
    headless: true,
    args: ['--disable-background-networking'],
  })
  const context = await browser.newContext({
    viewport: { width: 390, height: 844 }, isMobile: true, hasTouch: true,
    serviceWorkers: 'block',
  })
  const member = {
    id: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
    email: 'kftc-ui@example.invalid', nickname: '합성 화면 검수', emailVerified: true,
  }
  const account = {
    id: '11111111-1111-4111-8111-111111111121',
    bankCode: '004', bankName: '검수 은행', label: '합성 조회 계좌',
    mask: '****1001', status: 'ACTIVE', selected: true, depositCapability: 'UNKNOWN',
  }
  const consentUrl = 'https://testapi.openbanking.or.kr/oripa-kftc-testbed-ui-fixture'
  const ticket = 'synthetic-consent-completion'
  const requests = [], denied = [], external = [], errors = []
  let environment = 'SANDBOX', accounts = [], authorizationUrl = consentUrl
  const snapshot = () => ({
    available: true, provider: 'KFTC', environment, transferSupported: false,
    transferConsentEnabled: false, queriesAvailable: true, registrationAvailable: true, accounts,
  })
  const respond = (route, data) => route.fulfill({
    json: { meta: { memberId: member.id, mode: 'MOCK', realMoneyMoved: false }, data },
  })
  await context.route('**/*', async route => {
    const req = route.request(), url = new URL(req.url()), method = req.method()
    if (url.origin !== origin) {
      external.push(req.url())
      if (method === 'GET' && req.url() === consentUrl) {
        return route.fulfill({
          contentType: 'text/html; charset=utf-8',
          body: '<a href="' + origin + '/#/accounts/linked?complete=' + ticket + '">Return to app fixture</a>',
        })
      }
      return route.abort()
    }
    if (!url.pathname.startsWith('/api/') && method === 'GET') return route.continue()
    const key = method + ' ' + url.pathname
    requests.push(key)
    switch (key) {
      case 'GET /api/v1/auth/session':
        return respond(route, { member })
      case 'GET /api/v1/me/savings-preparation':
        return respond(route, { accounts: [] })
      case 'GET /api/v1/me/bank-links':
        return respond(route, snapshot())
      case 'POST /api/v1/me/bank-links/start':
        return respond(route, { authorizationUrl, expiresAt: '2099-01-01T00:00:00Z' })
      case 'POST /api/v1/me/bank-links/complete':
        if (req.postDataJSON()?.ticket === ticket) {
          accounts = [account]
          return respond(route, snapshot())
        }
        break
    }
    denied.push(key)
    return route.abort()
  })

  const page = await context.newPage()
  page.on('pageerror', error => errors.push(error.message))
  page.setDefaultTimeout(12000)
  let navigation = 0
  const go = () => page.goto(origin + '/?fixture=' + ++navigation + '#/accounts/linked')
  const openConsent = () => page.getByRole('button', { name: '계좌 연결하기 →', exact: true })
  await go()
  await page.getByText('금융결제원 테스트 환경', { exact: true }).waitFor()
  await page.getByText('조회 전용 · 실제 이체는 지원하지 않아요.', { exact: true }).waitFor()
  assert.equal(await openConsent().isEnabled(), true)

  // SANDBOX must refuse the production provider origin without even attempting navigation.
  authorizationUrl = 'https://openapi.openbanking.or.kr/oripa-kftc-testbed-ui-fixture'
  await openConsent().click()
  await page.getByRole('alert').waitFor()
  assert.deepEqual(external, [])
  assert.equal(new URL(page.url()).origin, origin)

  authorizationUrl = consentUrl
  await openConsent().click()
  await page.waitForURL(consentUrl)
  await page.getByRole('link', { name: 'Return to app fixture' }).click()
  await page.locator('.bank-account').getByText('****1001', { exact: true }).waitFor()
  await page.getByText('테스트 API가 제공한 마스킹 번호예요.', { exact: true }).waitFor()
  await page.waitForURL(url => url.origin === origin && url.hash === '#/accounts/linked')
  assert.deepEqual(external, [consentUrl])
  assert.equal(requests.filter(r => r.endsWith('/complete')).length, 1)
  await page.reload()
  await page.locator('.bank-account').getByText('합성 조회 계좌', { exact: true }).waitFor()
  assert.equal(requests.filter(r => r.endsWith('/complete')).length, 1)
  accounts = [account,{...account,id:'11111111-1111-4111-8111-111111111122',bankName:'다른 검수 은행',mask:'****1002',selected:false}]
  await go()
  await page.locator('.bank-account').nth(1).waitFor()
  await mkdir('test-results/bank-overview',{recursive:true})
  for (const width of [390, 320, 1280]) {
    await page.setViewportSize({ width, height: 844 })
    const toolbar=page.locator('.bank-connection-bar')
    assert.equal(await toolbar.getByRole('button',{name:'계좌 추가하기'}).count(),1)
    assert.equal(await toolbar.getByRole('link',{name:'저축 계좌 설정'}).count(),1)
    const first=page.locator('.bank-account--selected')
    const next=page.locator('.bank-account').nth(1)
    assert.ok((await next.getByRole('button',{name:'기본 계좌로 선택'}).boundingBox()).height>=44)
    await page.evaluate(()=>scrollTo(0,0))
    await page.screenshot({path:'test-results/bank-overview/accounts-'+width+'.png'})
    await first.getByRole('button',{name:'조회하기'}).click()
    const tabs=page.getByRole('tablist',{name:'계좌 조회 종류'})
    const balance=tabs.getByRole('tab',{name:'잔액',exact:true})
    await balance.focus()
    await balance.press('ArrowRight')
    assert.equal(await tabs.getByRole('tab',{name:'거래내역'}).getAttribute('aria-selected'),'true')
    await tabs.getByRole('tab',{name:'거래내역'}).press('ArrowRight')
    assert.equal(await tabs.getByRole('tab',{name:'등록·동의'}).getAttribute('aria-selected'),'true')
    await tabs.getByRole('tab',{name:'등록·동의'}).press('Home')
    await page.getByRole('button',{name:'잔액 확인',exact:true}).waitFor()
    await page.screenshot({path:'test-results/bank-overview/inquiry-'+width+'.png'})
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true)
  }

  // The same linked account returned in local TEST must not render without the QA flag.
  environment = 'TEST'
  await go()
  await page.locator('.bank-unavailable').waitFor()
  assert.equal(await page.locator('.bank-account').count(), 0)
  assert.equal(await page.locator('.bank-environment').count(), 0)
  assert.equal(await page.getByRole('button', { name: /계좌 연결하기|계좌 추가하기/ }).count(), 0)
  assert.deepEqual(requests.filter(r => !r.startsWith('GET ')), [
    'POST /api/v1/me/bank-links/start', 'POST /api/v1/me/bank-links/start',
    'POST /api/v1/me/bank-links/complete',
  ])
  assert.deepEqual(denied, [])
  assert.deepEqual(blockedLocal, [])
  assert.deepEqual(errors, [])
  console.log('PASS: mobile SANDBOX disclosure, masked linked account, exact-host consent and local callback; TEST hidden without QA; zero forwarded API/provider requests.')
} finally {
  await browser?.close()
  await new Promise(resolve => server.close(resolve))
}
