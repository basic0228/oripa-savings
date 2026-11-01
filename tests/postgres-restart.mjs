import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { readFileSync,writeFileSync,existsSync,openSync,closeSync } from 'node:fs'
const base='http://127.0.0.1:8087/api/v1'
const report={at:new Date().toISOString(),scope:'Actual API and dedicated PostgreSQL process restart, test DB only',checks:[]}
const check=name=>{report.checks.push({name,result:'PASS'});console.log('PASS',name)}
function shell(file,args=[]){
 const out='.local/restart-control.stdout.log',err='.local/restart-control.stderr.log';
 const stdout=openSync(out,'w'),stderr=openSync(err,'w');let r;
 try{r=spawnSync(process.env.ORIPA_POWERSHELL_PATH??'pwsh.exe',['-NoProfile','-File','scripts/'+file,...args],{stdio:['ignore',stdout,stderr],windowsHide:true,timeout:45000})}finally{closeSync(stdout);closeSync(stderr)}
 const output=readFileSync(out,'utf8'),errors=readFileSync(err,'utf8');
 assert.ifError(r.error);assert.equal(r.status,0,file+': '+output+errors);console.log(output.trim());
}
async function api(path,body,allowed=[200]){const r=await fetch(base+path,{method:body===undefined?'GET':'POST',headers:{Connection:'close','X-Oripa-Demo':'local-only',...(body===undefined?{}:{'Content-Type':'application/json'})},...(body===undefined?{}:{body:JSON.stringify(body)})});const j=await r.json();assert.ok(allowed.includes(r.status),path+' '+r.status+' '+(j.error?.code??''));assert.equal(j.meta.mode,'MOCK');assert.equal(j.meta.realMoneyMoved,false);return {status:r.status,value:j.data??j.error}}
async function get(path){return (await api(path)).value}
async function post(path,body,statuses=[200]){return (await api(path,body,statuses)).value}
async function wait(id,status){for(let i=0;i<120;i++){const v=await get('/openings/'+id);if(v.openingStatus===status)return v;await new Promise(r=>setTimeout(r,250))}throw Error('Opening state timeout '+id)}
assert.equal((await get('/mock/health')).database,'oripa_mock_test')
const ui=JSON.parse(readFileSync('test-results/postgres-ui.json','utf8'));assert.equal(ui.checks.length,8)
const pack=(await get('/packs')).items[0],accounts=await get('/me/accounts')
const request=()=>({packId:pack.id,packVersionId:pack.versionId,sourceAccountId:accounts.find(a=>a.role==='SOURCE').id,targetAccountId:accounts.find(a=>a.role==='TARGET'&&a.depositCapability==='ELIGIBLE').id,clientRequestId:crypto.randomUUID()})
// Resume a previous interrupted test only after inspecting authoritative DB state.
const prior=(await get('/me/transfers?limit=100')).items.filter(v=>['CREATED','REQUESTED','PROCESSING','UNKNOWN'].includes(v.opening.status));
if(prior.length){
 assert.equal(prior.length,1);const old=prior[0];assert.equal(old.opening.status,'UNKNOWN');assert.equal(old.opening.scenario,'UNKNOWN');
 const priorDiag=await get('/mock/openings/'+old.opening.id+'/diagnostics');assert.equal(priorDiag.provider_submissions,1);assert.equal(priorDiag.grants,0);
 await post('/mock/openings/'+old.opening.id+'/events',{fixtureEventCode:'SUCCESS'});await wait(old.opening.id,'GRANTED');await post('/openings/'+old.opening.id+'/revealed',{});
 report.resumedPriorAttempt={openingId:old.opening.id,providerSubmissions:1};
 check('Interrupted prior attempt recovered from actual DB without a fresh submit or reset');
}
await post('/mock/scenario',{fixtureEventCode:'UNKNOWN'})
const r=request();const replies=await Promise.all(Array.from({length:10},()=>api('/openings',r,[200,202])))
assert.equal(new Set(replies.map(x=>x.value.openingId)).size,1);assert.equal(replies.filter(x=>x.status===202).length,1)
const unknown=replies[0].value.openingId;await wait(unknown,'UNKNOWN')
let diag=await get(`/mock/openings/${unknown}/diagnostics`);assert.equal(diag.provider_submissions,1);assert.equal(diag.grants,0)
check('Ten concurrent real HTTP requests converge to one opening/transfer/provider submission')
const oldApp=JSON.parse(readFileSync('.local/app-processes.json','utf8'))
const oldPgPid=Number(readFileSync('.local/postgres-data/postmaster.pid','utf8').split(/\r?\n/)[0])
shell('Local-App.ps1',['-Action','Stop'])
shell('Stop-LocalDb.ps1');assert.equal(existsSync('.local/postgres-data/postmaster.pid'),false)
shell('Start-LocalDb.ps1')
shell('Local-App.ps1',['-Action','Start','-Database','test'])
const newApp=JSON.parse(readFileSync('.local/app-processes.json','utf8'))
const newPgPid=Number(readFileSync('.local/postgres-data/postmaster.pid','utf8').split(/\r?\n/)[0])
assert.notEqual(newApp.apiPid,oldApp.apiPid);assert.notEqual(newPgPid,oldPgPid)
assert.equal((await get('/mock/health')).database,'oripa_mock_test')
const restored=await get('/openings/'+unknown);assert.equal(restored.openingStatus,'UNKNOWN');diag=await get(`/mock/openings/${unknown}/diagnostics`);assert.equal(diag.provider_submissions,1);assert.equal(diag.grants,0)
const blocked=await post('/openings',request(),[409]);assert.equal(blocked.code,'OPENING_IN_PROGRESS')
await post(`/mock/openings/${unknown}/events`,{fixtureEventCode:'SUCCESS'});await wait(unknown,'GRANTED');diag=await get(`/mock/openings/${unknown}/diagnostics`);assert.equal(diag.provider_submissions,1);assert.equal(diag.grants,1)
const preserved=await get('/openings/'+ui.successOpeningId);assert.equal(preserved.grant.id,ui.successGrantId);assert.equal(preserved.openingStatus,'REVEALED')
report.restart={oldApiPid:oldApp.apiPid,newApiPid:newApp.apiPid,oldPgPid,newPgPid,unknownOpeningId:unknown,preservedGrantId:ui.successGrantId}
check('Actual API and DB restart preserve UNKNOWN, block fresh debit, and retain prior revealed grant')
shell('Local-App.ps1',['-Action','Stop'])
shell('Local-App.ps1',['-Action','Start','-Database','test','-PauseWorker'])
await post('/mock/scenario',{fixtureEventCode:'SUCCESS'})
const waiting=await post('/openings',request(),[202]);assert.equal(waiting.openingStatus,'CREATED');assert.equal(waiting.transferStatus,'READY')
diag=await get(`/mock/openings/${waiting.openingId}/diagnostics`);assert.equal(diag.provider_submissions,0);assert.equal(diag.grants,0)
shell('Local-App.ps1',['-Action','Stop'])
shell('Local-App.ps1',['-Action','Start','-Database','test'])
await wait(waiting.openingId,'GRANTED');diag=await get(`/mock/openings/${waiting.openingId}/diagnostics`)
for(const key of ['openings','transfers','draws','grants','provider_submissions'])assert.equal(diag[key],1)
report.outboxRecovery={openingId:waiting.openingId,...diag}
check('Committed CREATED/READY/outbox survives stopped worker and API restart, then submits and grants exactly once')
await post(`/openings/${waiting.openingId}/revealed`,{})
shell('Local-App.ps1',['-Action','Stop'])
shell('Local-App.ps1',['-Action','Start','-Database','dev'])
const final=await get('/mock/health');assert.equal(final.database,'oripa_mock_dev');assert.equal(final.databaseRole,'oripa_app')
assert.equal((await get('/me/transfers')).items.length,0);assert.equal((await get('/me/collection')).items.length,0)
report.finalHealth=final
check('Final running API/UI switched to fresh dedicated dev DB; test history remains isolated in test DB')
writeFileSync('test-results/postgres-restart.json',JSON.stringify(report,null,2))
