import { test, beforeEach, afterEach } from 'node:test'
import assert from 'node:assert/strict'
import { ServerSavingsApi } from '../.test-build/apps/mobile/src/api/server.js'

import { setMemberId } from '../.test-build/apps/mobile/src/api/http.js'
const MEMBER = '00000000-0000-4000-8000-000000000099'
beforeEach(()=>setMemberId(MEMBER))
afterEach(()=>setMemberId(null))
const meta = { memberId: MEMBER, mode: 'MOCK', realMoneyMoved: false, requestId: crypto.randomUUID() }
const json = (data, status = 200) => new Response(JSON.stringify({ data, meta }), { status, headers: { 'Content-Type': 'application/json' } })
test('server adapter sends only five opening fields and cookie session credentials', async () => {
 const previous=globalThis.fetch
 try {
  let captured
  globalThis.fetch=async (url, options)=>{captured={url, options};return json({opening:{id:'test'}} ,202)}
  const input=Object.fromEntries(['packId','packVersionId','sourceAccountId','targetAccountId','clientRequestId'].map(k=>[k,crypto.randomUUID()]))
  await new ServerSavingsApi().createOpening(input)
  assert.equal(captured.url,'/api/v1/openings');assert.equal(captured.options.credentials,'same-origin');assert.equal(captured.options.headers['X-Oripa-Demo'],undefined)
  assert.deepEqual(JSON.parse(captured.options.body),input);assert.equal(Object.hasOwn(JSON.parse(captured.options.body),'amountKrw'),false)
 } finally {globalThis.fetch=previous}
})
test('server adapter uses opaque pagination and server totals', async () => {
 const previous=globalThis.fetch
 try {
  const urls=[];globalThis.fetch=async url=>{urls.push(url);return urls.length===1?json({items:[1],nextCursor:'opaque/+token',mockTotalKrw:1000,mockMonthTotalKrw:1000}):json({items:[2],mockTotalKrw:1000,mockMonthTotalKrw:1000})}
  const api=new ServerSavingsApi();assert.deepEqual((await api.listHistory()).data,[1,2]);assert.match(urls[1],/cursor=opaque%2F%2Btoken/);assert.deepEqual(api.totals,{total:1000,monthly:1000})
 } finally {globalThis.fetch=previous}
})
test('server adapter preserves conflict status and opening reference', async () => {
 const previous=globalThis.fetch
 try {
  globalThis.fetch=async ()=>new Response(JSON.stringify({meta,error:{code:'OPENING_IN_PROGRESS',message:'기존 거래 조회',openingId:'existing'}}),{status:409})
  await assert.rejects(new ServerSavingsApi().createOpening({}),e=>e.code==='OPENING_IN_PROGRESS'&&e.status===409&&e.openingId==='existing')
 } finally {globalThis.fetch=previous}
})
test('server adapter rejects LIVE responses without browser fallback', async () => {
 const previous=globalThis.fetch
 try {
  globalThis.fetch=async ()=>new Response(JSON.stringify({data:[],meta:{mode:'LIVE',realMoneyMoved:true}}),{status:200})
  await assert.rejects(new ServerSavingsApi().listAccounts(),/MOCK_ONLY/)
 } finally {globalThis.fetch=previous}
})
test('server adapter reports offline and invalid responses without changing browser storage', async () => {
 const previous=globalThis.fetch
 try {
  globalThis.fetch=async ()=>{throw new Error('offline')};await assert.rejects(new ServerSavingsApi().listHistory(),e=>e.code==='SERVER_UNAVAILABLE')
  globalThis.fetch=async ()=>new Response('',{status:502});await assert.rejects(new ServerSavingsApi().listHistory(),e=>e.code==='SERVER_UNAVAILABLE')
 } finally {globalThis.fetch=previous}
})

test('source pack identity is sent in create and preview without amount or user injection',async()=>{const previous=globalThis.fetch;try{const requests=[];globalThis.fetch=async(url,options)=>{requests.push({url,options});return json({opening:{id:'synthetic'}},url==='/api/v1/openings'?202:200)};const input=Object.fromEntries(['packId','packVersionId','sourceAccountId','targetAccountId','clientRequestId','catalogPackId'].map(k=>[k,crypto.randomUUID()]));const api=new ServerSavingsApi();await api.createOpening(input);await api.preview(input);assert.equal(JSON.parse(requests[0].options.body).catalogPackId,input.catalogPackId);assert.match(requests[1].url,new RegExp('catalogPackId='+input.catalogPackId));assert.equal('amountKrw' in JSON.parse(requests[0].options.body),false);assert.equal('userId' in JSON.parse(requests[0].options.body),false)}finally{globalThis.fetch=previous}})
