import assert from 'node:assert/strict';
import fs from 'node:fs/promises';
import {createHash} from 'node:crypto';
import path from 'node:path';

const root=process.cwd();
const input='backend/src/main/resources/db/public/V5__publish_catalog.sql';
const text=await fs.readFile(path.join(root,input),'utf8');
const policy=JSON.parse(await fs.readFile(path.join(root,'docs/image-rights-policy.json'),'utf8'));
const source=[];
for(const line of text.split(/\r?\n/)){
 const match=line.match(/^\('((?:[^']|'')*)'::jsonb\)[,;]$/);
 if(match)source.push(JSON.parse(match[1].replaceAll("''","'")));
}
const data=Object.fromEntries(['cards','packs','boxes','series','inclusions'].map(type=>[type,source.filter(x=>x.type===type)]));
assert.deepEqual(Object.fromEntries(Object.entries(data).map(([k,v])=>[k,v.length])),{cards:10896,packs:142,boxes:144,series:144,inclusions:10896},'Published input changed; review its scope before regenerating rights records');
const snapshot=text.match(/SELECT '([a-f0-9-]{36})','([a-f0-9]{64})','TRADING_CARD_MANAGER'/);
assert.ok(snapshot);
const [snapshotId,sourceHash]=snapshot.slice(1);
const hosts=new Set(['cards.image.pokemonkorea.co.kr','data1.pokemonkorea.co.kr','pokemonkorea.co.kr','www.pokemonkorea.co.kr']);
function image(value){
 if(!value)return null;
 const url=new URL(value);
 assert.ok(['https:','http:'].includes(url.protocol)&&hosts.has(url.hostname)&&!url.username&&!url.password&&!url.port,'Unreviewed image origin');
 url.protocol='https:';url.search='';url.hash='';return url.href;
}
function uuid(type,id){const x=createHash('md5').update('TCM:'+type+':'+id).digest('hex');return [x.slice(0,8),x.slice(8,12),x.slice(12,16),x.slice(16,20),x.slice(20)].join('-');}
const nonemptyBoxes=new Set(data.inclusions.map(x=>x.boxId));
const visiblePacks=data.packs.filter(x=>nonemptyBoxes.has(x.boxId));
const visibleBoxes=new Set(visiblePacks.map(x=>x.boxId));
const rewardCards=new Set(data.inclusions.filter(x=>visibleBoxes.has(x.boxId)).map(x=>x.cardId));
const boxesById=new Map(data.boxes.map(x=>[x.id,x]));
assert.equal(visiblePacks.length,121);assert.equal(rewardCards.size,10413);
const rows=[];
for(const [type,group] of [['cards','POKEMON_CARD_ART'],['packs','POKEMON_PACK_ART'],['boxes','POKEMON_BOX_METADATA_ART']]){
 assert.match(policy.groups[group].reviewStatus,/^PENDING/);assert.deepEqual(policy.groups[group].evidence,[]);
 for(const record of data[type]){
  const parent=type==='packs'?boxesById.get(record.boxId):null;
  const sourceUrl=record.sourceUrl??parent?.sourceUrl??null;
  rows.push({kind:type,catalogId:uuid(type,record.id),sourceRecordId:record.id,name:record.name,sourceProvider:record.sourceProvider??parent?.sourceProvider??null,originalSourceUrl:record.sourceUrl??null,sourceUrl,sourceUrlProvenance:record.sourceUrl?'PUBLISHED_RECORD':parent?.sourceUrl?'PUBLISHED_PARENT_BOX':null,imageUrl:image(record.imageUrl),policyGroup:group,rightsReviewStatus:policy.groups[group].reviewStatus,persistedRightsStatus:policy.groups[group].databaseRightsStatus,permissionEvidence:[],catalogVisible:type==='cards'||type==='packs'&&nonemptyBoxes.has(record.boxId),rewardCandidate:type==='cards'&&rewardCards.has(record.id)});
 }
}
const summary={checkedAt:new Date().toISOString(),reviewDateKst:policy.reviewDateKst,input,inputSha256:createHash('sha256').update(text).digest('hex'),snapshotId,sourceHash,sourceCounts:Object.fromEntries(Object.entries(data).map(([k,v])=>[k,v.length])),publicCards:10896,publicPacks:121,rewardCandidateCards:10413,originalDemoMediaAssets:3,externalUpgradeNames:policy.groups.UPGRADE_EFFECT_NAMING.labels,permissionEvidenceRecorded:false,rightsStatusesChanged:false,productionDatabaseWrites:0,imageBinaryDownloads:0,groups:{}};
for(const [type,group] of [['cards','POKEMON_CARD_ART'],['packs','POKEMON_PACK_ART'],['boxes','POKEMON_BOX_METADATA_ART']]){
 const list=rows.filter(x=>x.kind===type);const counts={};
 for(const item of list){const host=item.imageUrl?new URL(item.imageUrl).hostname:'NO_IMAGE';counts[host]=(counts[host]??0)+1;}
 summary.groups[group]={records:list.length,withImage:list.filter(x=>x.imageUrl).length,withoutImage:list.filter(x=>!x.imageUrl).length,uniqueImageUrls:new Set(list.map(x=>x.imageUrl).filter(Boolean)).size,withSourcePage:list.filter(x=>x.sourceUrl).length,hostCounts:counts};
}
summary.allDistinctExternalImageUrls=new Set(rows.map(x=>x.imageUrl).filter(Boolean)).size;
summary.externalMetadataRecords=rows.length;
const ownSeed=await fs.readFile(path.join(root,'backend/src/main/resources/db/public/V2__mock_provider_and_seed.sql'),'utf8');
for(const [i,shape,name] of [[1,'orbit','고요한 궤도'],[2,'prism','새벽의 프리즘'],[3,'bloom','빛의 정원']]){
 const assetId='50000000-0000-4000-8000-'+String(i).padStart(12,'0');
 assert.ok(ownSeed.includes("'"+assetId+"','own:geometry-"+shape+"','image/svg+xml','APPROVED'"));
 rows.push({kind:'own-geometry',assetId,name,policyGroup:'OWN_GEOMETRY_DEMO',rightsReviewStatus:policy.groups.OWN_GEOMETRY_DEMO.reviewStatus,persistedRightsStatus:'APPROVED',implementationEvidence:policy.groups.OWN_GEOMETRY_DEMO.evidence});
}
const upgradeCode=await fs.readFile(path.join(root,'apps/mobile/src/components/CollectionUpgrade.vue'),'utf8');
for(const name of policy.groups.UPGRADE_EFFECT_NAMING.labels){assert.ok(upgradeCode.includes(name));rows.push({kind:'ui-effect-label',name,policyGroup:'UPGRADE_EFFECT_NAMING',rightsReviewStatus:policy.groups.UPGRADE_EFFECT_NAMING.reviewStatus,persistedRightsStatus:null,permissionEvidence:[],implementationEvidence:policy.groups.UPGRADE_EFFECT_NAMING.implementationEvidence});}
summary.totalRegisterRows=rows.length;
if(process.argv.includes('--verify-public')){
 const origin='https://oripa-app-production.up.railway.app';
 const get=async endpoint=>{const response=await fetch(origin+'/api/v1'+endpoint,{signal:AbortSignal.timeout(20000)});assert.equal(response.status,200);const json=await response.json();assert.equal(json.meta.realMoneyMoved,false);return json.data;};
 const [cards,packs]=await Promise.all([get('/catalog/cards?limit=1'),get('/catalog/packs?limit=1')]);
 assert.equal(cards.snapshotId,snapshotId);assert.equal(packs.snapshotId,snapshotId);assert.equal(cards.total,summary.publicCards);assert.equal(packs.total,summary.publicPacks);
 for(const card of cards.items){assert.equal(card.rightsStatus,'PENDING');const own=rows.find(x=>x.kind==='cards'&&x.catalogId===card.id);assert.ok(own);assert.equal(own.imageUrl,card.imageUrl);}
 for(const pack of packs.items){const own=rows.find(x=>x.kind==='packs'&&x.catalogId===pack.id);assert.ok(own);assert.equal(own.imageUrl,pack.imageUrl);}
 summary.publicCheck={ok:true,methods:['GET'],requests:2,snapshotMatchesPublishedSource:true,sampleImageReferencesMatch:true};
}
const output=path.join(root,'deliverables/image-rights-2026-11-03');await fs.mkdir(output,{recursive:true});
await fs.writeFile(path.join(output,'image-rights-register.jsonl'),rows.map(x=>JSON.stringify(x)).join('\n')+'\n');
await fs.writeFile(path.join(output,'image-rights-summary.json'),JSON.stringify(summary,null,2)+'\n');
await fs.mkdir(path.join(root,'test-results'),{recursive:true});
await fs.writeFile(path.join(root,'test-results/image-rights-audit_2026-11-03.json'),JSON.stringify(summary,null,2)+'\n');
console.log(JSON.stringify(summary,null,2));
