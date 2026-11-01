import { spawnSync } from 'node:child_process'
import { existsSync, mkdirSync, writeFileSync } from 'node:fs'
import assert from 'node:assert/strict'
const jar='backend/target/oripa-mock-backend-0.2.0.jar'
assert.ok(existsSync(jar),'Build the backend JAR first')
const priorData=existsSync('.local/postgres-data'),priorPrivate=existsSync('.local/private')
const checks=[]
const cases=[
 ['LIVE provider rejected',{FINANCE_PROVIDER:'LIVE'},'LIVE_DISABLED'],
 ['Live transfers rejected',{ALLOW_LIVE_TRANSFERS:'true'},'LIVE_DISABLED'],
 ['Bank URL rejected before networking',{FINANCE_API_BASE_URL:'https://example.invalid'},'LIVE_DISABLED'],
 ['Missing DB credentials rejected before connection',{},'ORIPA_DB_PASSWORD required'],
]
for(const [name,override,expected] of cases){
 const env={...process.env}
 for(const key of ['FINANCE_PROVIDER','ALLOW_LIVE_TRANSFERS','FINANCE_API_BASE_URL','FINANCE_API_KEY','FINANCE_CREDENTIAL_REF','ORIPA_DB_PASSWORD','ORIPA_DB_URL'])delete env[key]
 Object.assign(env,{FINANCE_PROVIDER:'MOCK',ALLOW_LIVE_TRANSFERS:'false',ORIPA_DB_URL:'jdbc:postgresql://127.0.0.1:55437/oripa_mock_dev'},override)
 const result=spawnSync('java',['-jar',jar],{env,encoding:'utf8',timeout:20000,windowsHide:true})
 assert.ifError(result.error)
 const output=result.stdout+result.stderr
 assert.notEqual(result.status,0,name)
 assert.ok(output.includes(expected),name+' expected rejection missing')
 assert.equal(output.includes('HikariPool'),false,name+' reached DB initialization')
 checks.push({name,result:'PASS',exitCode:result.status,databaseConnected:false})
 console.log('PASS',name)
}
assert.equal(existsSync('.local/postgres-data'),priorData)
assert.equal(existsSync('.local/private'),priorPrivate)
mkdirSync('test-results',{recursive:true})
writeFileSync('test-results/backend-startup.json',JSON.stringify({scope:'Packaged JAR startup guard only; no database or credentials created',checks},null,2))
