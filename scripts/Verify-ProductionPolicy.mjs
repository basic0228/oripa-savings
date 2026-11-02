import assert from 'node:assert/strict';
import {writeFile} from 'node:fs/promises';
import {assertProbabilityPolicy} from '../tests/helpers/probability-policy.mjs';

const phase=process.argv[2];
assert.ok(['compatibility','active'].includes(phase),'Specify compatibility or active');
const origin='https://oripa-app-production.up.railway.app';
const report={origin,phase,startedAt:new Date().toISOString(),methods:['GET'],productionBusinessWrites:0,ok:false};
async function get(path,status=200){
 const response=await fetch(origin+'/api/v1'+path,{method:'GET',signal:AbortSignal.timeout(30000)});
 const json=await response.json();
 assert.equal(response.status,status,path);
 assert.equal(json.meta.mode,'MOCK');assert.equal(json.meta.realMoneyMoved,false);
 return json.data??json.error;
}
try{
 const health=await get('/mock/health');assert.equal(health.status,'UP');assert.equal(health.database,undefined);
 const session=await get('/auth/session');assert.equal(session.authenticated,false);
 assert.deepEqual(session.mailCapabilities,{emailVerification:false,passwordReset:false,delivery:'DISABLED'});
 await get('/me/collection',401);await get('/me/transfers',401);
 const plans=(await get('/packs')).items;
 assert.deepEqual(plans.map(p=>p.amountKrw),[1000,5000,10000]);
 report.plans=[];report.samples={};
 for(const plan of plans){
  assert.equal(plan.sourcePacks.length,121);assert.equal(new Set(plan.sourcePacks.map(s=>s.id)).size,121);
  const counts={amountKrw:plan.amountKrw,sources:0,grouped:0,uniform:0,candidateRows:0};
  // At most three public reads in flight; no retry or mutation requests.
  for(let offset=0;offset<plan.sourcePacks.length;offset+=3){
   await Promise.all(plan.sourcePacks.slice(offset,offset+3).map(async source=>{
   const detail=await get('/packs/'+plan.id+'?catalogPackId='+source.id);
   assert.equal(detail.catalogPackId,source.id);assert.equal(detail.amountKrw,plan.amountKrw);
   assert.equal(detail.rightsStatus,'PENDING_EXTERNAL_VIRTUAL_REFERENCE');
   assertProbabilityPolicy(detail);
   if(phase==='active')assert.match(detail.probabilityVersionId,/^[a-f0-9-]{36}$/);
   else {assert.equal(detail.probabilityVersionId,undefined);assert.equal(detail.probabilityPolicy,'UNIFORM_CARD_WEIGHT_V1');}
   counts.sources++;counts.candidateRows+=detail.cards.length;
   const mode=detail.probabilityPolicy==='RARITY_GROUP_V1'?'grouped':'uniform';
   counts[mode]++;
   report.samples[mode]??={planId:plan.id,sourceId:source.id};
   }));
  }
  assert.equal(counts.grouped,phase==='active'?80:0);assert.equal(counts.uniform,phase==='active'?41:121);
  assert.equal(counts.candidateRows,10413);report.plans.push(counts);
 }
 report.health=health;report.mailCapabilities=session.mailCapabilities;report.ok=true;
}catch(error){report.error=error.message;process.exitCode=1;}
finally{
 report.finishedAt=new Date().toISOString();
 await writeFile('test-results/collection-policy-production-'+phase+'.json',JSON.stringify(report,null,2)+'\n');
 console.log(JSON.stringify(report,null,2));
}
