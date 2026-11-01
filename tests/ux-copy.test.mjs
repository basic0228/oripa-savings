import {test} from 'node:test'
import assert from 'node:assert/strict'
import {userMessage,statusText} from '../.test-build/apps/mobile/src/api/ux-copy.js'
test('uncertain and duplicate request copy never declares failure or invites another transfer',()=>{
 for(const code of ['MOCK_TEMPORARILY_UNAVAILABLE','SERVER_UNAVAILABLE','OPENING_IN_PROGRESS','IDEMPOTENCY_CONFLICT']){const message=userMessage({code,message:'raw provider details'});assert.match(message,/다시 보내지|새로 보내지/);assert.doesNotMatch(message,/실패했|성공했|raw|provider/)}
 assert.match(userMessage(new Error('internal credential information')),/확인/);assert.doesNotMatch(userMessage(new Error('internal credential information')),/credential/)
})
test('display labels keep debit-only distinct and do not change original state/error objects',()=>{
 const error={code:'INVALID_CREDENTIALS',message:'original contract message'};assert.equal(userMessage(error),'이메일이나 비밀번호가 맞지 않아요. 다시 확인해 주세요.');assert.equal(error.message,'original contract message');assert.equal(error.code,'INVALID_CREDENTIALS');assert.equal(statusText('DEBIT_ONLY'),'출금만 확인됨');assert.notEqual(statusText('UNKNOWN'),statusText('FAILED'));assert.equal(statusText('REVERSED'),'되돌려짐')
})
