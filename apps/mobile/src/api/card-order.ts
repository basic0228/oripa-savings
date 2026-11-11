import type {Card,Pack} from '../../../../packages/contracts/index.js'

// Display order follows the app's probability groups. It never changes draw weights.
const groups:Readonly<Record<string,number>>={TOP:4,SPECIAL:3,RARE:2,BASIC:1}
const rarities:Readonly<Record<string,number>>={MUR:130,UR:120,HR:115,SSR:110,SAR:105,SR:100,AR:90,ACE:85,RRR:80,RR:70,R:60,S:50,U:30,C:20,N:10}
export function packCardsByRarity(pack:Pick<Pack,'cards'|'weights'|'probabilityPolicy'|'applicationPoolBound'|'probabilityVersionId'|'rarityPolicyStatus'|'weightTotal'|'rarityTaxonomy'>):Card[]{
 if(isBoundProbabilityPolicy(pack)){const view=boundProbabilityPresentation(pack);return view?pack.cards.map((card,index)=>({card,index})).sort((a,b)=>b.card.rarityRank!-a.card.rarityRank!||a.index-b.index).map(row=>row.card):[...pack.cards]}
 const byId=new Map((pack.weights??[]).map(w=>[w.cardId,w.group]))
 return pack.cards.map((card,index)=>({card,index,group:groups[byId.get(card.id)??'']??0,rarity:rarities[card.rarity.trim().toUpperCase()]??0}))
  .sort((a,b)=>b.group-a.group||b.rarity-a.rarity||a.index-b.index).map(row=>row.card)
}

// Only immutable, application-bound policies use this path. Legacy ordering stays above.
type BoundPack=Pick<Pack,'cards'|'weights'|'probabilityPolicy'|'applicationPoolBound'|'probabilityVersionId'|'rarityPolicyStatus'|'weightTotal'|'rarityTaxonomy'>
export function isBoundProbabilityPolicy(pack:Pick<Pack,'probabilityPolicy'|'applicationPoolBound'>){return pack.applicationPoolBound===true||pack.probabilityPolicy==='PER_CARD_RARITY_RATIO_2_V1'}
export function boundProbabilityPresentation(pack:BoundPack){
 const t=pack.rarityTaxonomy,ws=pack.weights,cs=pack.cards,total=pack.weightTotal
 if(pack.probabilityPolicy!=='PER_CARD_RARITY_RATIO_2_V1'||pack.applicationPoolBound!==true||pack.rarityPolicyStatus!=='INTERNAL_OPT_IN'||!pack.probabilityVersionId||!t||t.status!=='READY'||t.applicationPoolBound!==true||t.probabilityVersionId!==pack.probabilityVersionId||!t.referenceVersion||!t.referenceHash||!t.sourceSnapshotId||!Array.isArray(t.unplaced)||t.unplaced.length||!Array.isArray(t.levels)||!Array.isArray(t.observed)||!cs.length||!ws||ws.length!==cs.length||!Number.isSafeInteger(total)||total!<=0)return undefined
 if(new Set(cs.map(c=>c.id)).size!==cs.length||new Set(ws.map(w=>w.cardId)).size!==cs.length||new Set(t.levels.map(l=>l.label)).size!==t.levels.length||new Set(t.levels.map(l=>l.rank)).size!==t.levels.length||!t.levels.length)return undefined
 const weights=new Map(ws.map(w=>[w.cardId,w]));let sum=0
 for(const c of cs){const w=weights.get(c.id),l=t.levels.find(l=>l.label===c.resolvedRarity);if(!w||!l||c.rarityResolutionStatus!=='FROZEN_APPLICATION_POLICY'||c.rarity!==c.resolvedRarity||c.rarityRank!==l.rank||!Number.isSafeInteger(l.rank)||l.rank<0||!Number.isSafeInteger(w.numerator)||w.numerator!<=0||w.denominator!==total||w.weight!==w.numerator||!Number.isFinite(w.probability)||Math.abs(w.probability-w.numerator!/total!)>1e-12)return undefined;sum+=w.numerator!}
 if(sum!==total)return undefined
 const rows=t.levels.map(l=>{const cards=cs.filter(c=>c.resolvedRarity===l.label);return {...l,count:cards.length,numerator:cards.reduce((n,c)=>n+weights.get(c.id)!.numerator!,0),denominator:total!}})
 if(rows.some(l=>l.count!==l.cardCount||!l.count)||t.observed.length!==rows.length||rows.some(l=>t.observed.filter(o=>o.label===l.label&&o.cardCount===l.count).length!==1))return undefined
 // q=.5 is per-card: each adjacent ascending rank halves the integer weight.
 const ranked=[...rows].sort((a,b)=>a.rank-b.rank)
 if(ranked[0]!.rank!==0||ranked.some((r,i)=>i>0&&(r.rank!==ranked[i-1]!.rank+1||weights.get(cs.find(c=>c.resolvedRarity===ranked[i-1]!.label)!.id)!.numerator!==2*weights.get(cs.find(c=>c.resolvedRarity===r.label)!.id)!.numerator!))||rows.some(r=>new Set(cs.filter(c=>c.resolvedRarity===r.label).map(c=>weights.get(c.id)!.numerator)).size!==1))return undefined
 return {rows:ranked.reverse(),weights,denominator:total!}
}
export function cardProbability(pack:BoundPack,id:string):number|undefined{
 if(isBoundProbabilityPolicy(pack)){const v=boundProbabilityPresentation(pack),w=v?.weights.get(id);return w?w.numerator!/w.denominator!:undefined}
 return pack.weights?.find(w=>w.cardId===id)?.probability??1/pack.cards.length
}
