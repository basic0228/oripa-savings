import {test,afterEach} from 'node:test'
import assert from 'node:assert/strict'
import {apiRequest,currentMemberId,setMemberId} from '../.test-build/apps/mobile/src/api/http.js'
const original=globalThis.fetch
afterEach(()=>{globalThis.fetch=original;setMemberId(null)})
test('private transport rejects an anonymous request before fetching or reading a legacy ledger',async()=>{
 setMemberId(null);let calls=0;globalThis.fetch=async()=>{calls++;throw Error('must not fetch')}
 await assert.rejects(apiRequest('/me/collection'),e=>e.code==='AUTH_REQUIRED');assert.equal(calls,0)
})
test('late A response after member B login is discarded and cannot overwrite B context',async()=>{
 const a='00000000-0000-4000-8000-0000000000a1',b='00000000-0000-4000-8000-0000000000b1'
 setMemberId(a);let release;globalThis.fetch=()=>new Promise(resolve=>{release=resolve})
 const request=apiRequest('/me/transfers');setMemberId(b)
 release(new Response(JSON.stringify({meta:{mode:'MOCK',realMoneyMoved:false,memberId:a},data:{items:[{private:'A'}]}}),{status:200}))
 await assert.rejects(request,e=>e.code==='STALE_RESPONSE');assert.equal(currentMemberId(),b)
})

test('transfer preview remains private even though the pack description is public',async()=>{
 setMemberId(null);let calls=0;globalThis.fetch=async()=>{calls++;throw Error('must not fetch')}
 await assert.rejects(apiRequest('/packs/30000000-0000-4000-8000-000000000001/transfer-preview?sourceAccountId=a&targetAccountId=b'),e=>e.code==='AUTH_REQUIRED');assert.equal(calls,0)
})
