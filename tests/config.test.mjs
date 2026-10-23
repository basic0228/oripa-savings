import test from 'node:test'
import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
for(const [name,env,pattern] of [
  ['LIVE provider',{FINANCE_PROVIDER:'LIVE'},/MOCK_ONLY/],
  ['live transfers enabled',{ALLOW_LIVE_TRANSFERS:'true'},/LIVE_DISABLED/],
  ['finance HTTP URL',{FINANCE_API_BASE_URL:'https://invalid.example.test'},/finance endpoint\/credentials forbidden/],
  ['finance credential reference',{FINANCE_CREDENTIAL_REF:'mock-key-must-also-be-rejected'},/finance endpoint\/credentials forbidden/]
])test(`startup rejects ${name}`,()=>{
  const result=spawnSync(process.execPath,['node_modules/vite/bin/vite.js','build','--config','apps/mobile/vite.config.ts'],{env:{...process.env,...env},encoding:'utf8',timeout:30000,windowsHide:true})
  assert.notEqual(result.status,0);assert.match(`${result.stdout}${result.stderr}`,pattern)
})
