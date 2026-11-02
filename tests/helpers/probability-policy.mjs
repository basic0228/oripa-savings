import assert from 'node:assert/strict';
export function assertProbabilityPolicy(pack){
 const mapping={C:'BASIC',U:'BASIC',R:'RARE',RR:'RARE',RRR:'RARE',SR:'SPECIAL',AR:'SPECIAL',CHR:'SPECIAL',SAR:'TOP',UR:'TOP',HR:'TOP',CSR:'TOP',MUR:'TOP',BWR:'TOP'},mass={BASIC:70,RARE:20,SPECIAL:8,TOP:2};
 const groups=pack.cards.map(c=>mapping[(c.originalRarity??c.rarity??'').trim().toUpperCase()]);const counts=Object.fromEntries(Object.keys(mass).map(g=>[g,groups.filter(x=>x===g).length]));const total=Object.keys(mass).filter(g=>counts[g]>0).reduce((n,g)=>n+mass[g],0),weighted=pack.probabilityPolicy==='RARITY_GROUP_V1';
 assert.equal(pack.weights.length,pack.cards.length);assert.equal(new Set(pack.weights.map(w=>w.cardId)).size,pack.cards.length);assert.ok(Math.abs(pack.weights.reduce((n,w)=>n+Number(w.probability),0)-1)<1e-10);
 if(pack.probabilityVersionId)assert.equal(weighted,groups.every(Boolean));
 for(let i=0;i<pack.cards.length;i++){const w=pack.weights.find(w=>w.cardId===pack.cards[i].id);assert.ok(w);const expected=weighted?mass[groups[i]]/(total*counts[groups[i]]):1/pack.cards.length;assert.ok(Math.abs(Number(w.probability)-expected)<1e-10);if(w.numerator!=null)assert.ok(Math.abs(w.numerator/w.denominator-expected)<1e-10);}
}
