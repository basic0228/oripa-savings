import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { readFileSync,writeFileSync,openSync,closeSync } from 'node:fs'
const base='http://127.0.0.1:8087/api/v1'
const report={at:new Date().toISOString(),scope:'Actual PostgreSQL/API restart recovery and durable outbox, test DB only',checks:[]}
function check(name){report.checks.push({name,result:'PASS'});console.log('PASS',name);writeFileSync('test-results/postgres-restart.json',JSON.stringify(report,null,2))}
function shell(file,args=[]){const out='.local/restart-control.stdout.log',err='.local/restart-control.stderr.log',o=openSync(out,'w'),e=openSync(err,'w');let r;try{r=spawnSync('pwsh.exe',['-NoProfile','-File','scripts/'+file,...args],{stdio:['ignore',o,e],windowsHide:true,timeout:45000})}finally{closeSync(o);closeSync(e)}assert.ifError(r.error);assert.equal(r.status,0,readFileSync(out,'utf8')+readFileSync(err,'utf8'));console.log(readFileSync(out,'utf8').trim())}
async function api(path,body,statuses=[200]){const r=await fetch(base+path,{method:body===undefined?'GET':'POST',headers:{Connection:'close','X-Oripa-Demo':'local-only',...(body===undefined?{}:{'Content-Type':'application/json'})},...(body===undefined?{}:{body:JSON.stringify(body)})});const j=await r.json();assert.ok(statuses.includes(r.status),path+' '+r.status+' '+j.error?.code);assert.equal(j.meta.mode,'MOCK');assert.equal(j.meta.realMoneyMoved,false);return j.data??j.error}
async function wait(id,status){for(let i=0;i<120;i++){const v=await api('/openings/'+id);if(v.openingStatus===status)return v;await new Promise(r=>setTimeout(r,250))}throw Error('State timeout '+id)}
assert.equal((await api('/mock/health')).database,'oripa_mock_test')
const pending=(await api('/me/transfers?limit=100')).items.filter(v=>['CREATED','REQUESTED','PROCESSING','UNKNOWN'].includes(v.opening.status))
assert.equal(pending.length,1);const existing=pending[0];assert.equal(existing.opening.status,'UNKNOWN')
const pid=readFileSync('.local/postgres-data/postmaster.pid','utf8').split(/\r?\n/),app=JSON.parse(readFileSync('.local/app-processes.json','utf8'))
assert.ok(Date.parse(existing.opening.createdAt)<Number(pid[2])*1000,'Opening must predate actual PostgreSQL process start')
assert.ok(Date.parse(existing.opening.createdAt)<Date.parse(app.startedAt),'Opening must predate actual API process start')
let diag=await api(`/mock/openings/${existing.opening.id}/diagnostics`);assert.equal(diag.provider_submissions,1);assert.equal(diag.grants,0)
const replay=await Promise.all(Array.from({length:10},()=>api('/openings',existing.opening.request)))
assert.equal(new Set(replay.map(v=>v.openingId)).size,1);assert.equal(replay[0].openingId,existing.opening.id)
report.restart={persistedOpeningId:existing.opening.id,openingCreatedAt:existing.opening.createdAt,postgresPid:Number(pid[0]),postgresStartedAt:new Date(Number(pid[2])*1000).toISOString(),apiPid:app.apiPid,apiStartedAt:app.startedAt,providerSubmissions:1}
check('Persisted UNKNOWN predates current PostgreSQL and API processes; ten replays retain one transfer and no card')
const input={...existing.opening.request,clientRequestId:crypto.randomUUID()}
assert.equal((await api('/openings',input,[409])).code,'OPENING_IN_PROGRESS')
const ui=JSON.parse(readFileSync('test-results/postgres-ui.json','utf8')),saved=await api('/openings/'+ui.successOpeningId)
assert.equal(saved.grant.id,ui.successGrantId);assert.equal(saved.openingStatus,'REVEALED')
await api(`/mock/openings/${existing.opening.id}/events`,{fixtureEventCode:'SUCCESS'});await wait(existing.opening.id,'GRANTED');diag=await api(`/mock/openings/${existing.opening.id}/diagnostics`);assert.equal(diag.grants,1);assert.equal(diag.provider_submissions,1)
check('Post-restart new debit remains blocked; saved reveal is unchanged and existing UNKNOWN resolves without resubmission')
shell('Local-App.ps1',['-Action','Stop']);shell('Local-App.ps1',['-Action','Start','-Database','test','-PauseWorker'])
await api('/mock/scenario',{fixtureEventCode:'SUCCESS'})
const created=await api('/openings',{...input,clientRequestId:crypto.randomUUID()},[202]);assert.equal(created.openingStatus,'CREATED');assert.equal(created.transferStatus,'READY')
diag=await api(`/mock/openings/${created.openingId}/diagnostics`);assert.equal(diag.provider_submissions,0);assert.equal(diag.grants,0)
report.outboxBeforeRestart={openingId:created.openingId,...diag}
shell('Local-App.ps1',['-Action','Stop']);shell('Local-App.ps1',['-Action','Start','-Database','test'])
await wait(created.openingId,'GRANTED');diag=await api(`/mock/openings/${created.openingId}/diagnostics`);for(const key of ['openings','transfers','draws','grants','provider_submissions'])assert.equal(diag[key],1)
report.outboxAfterRestart=diag;check('Real API restart resumes committed CREATED/READY/outbox and converges to exactly one submit/draw/grant')
shell('Local-App.ps1',['-Action','Stop']);shell('Local-App.ps1',['-Action','Start','-Database','dev'])
const health=await api('/mock/health');assert.equal(health.database,'oripa_mock_dev');assert.equal(health.databaseRole,'oripa_app')
assert.equal((await api('/me/transfers')).items.length,0);assert.equal((await api('/me/collection')).items.length,0)
report.finalHealth=health;check('Final API/UI runs on isolated dev DB with seed only and zero test transfers/cards')
