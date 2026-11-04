import type {Card,Pack} from '../../../../packages/contracts/index.js'

// Display order follows the app's probability groups. It never changes draw weights.
const groups:Readonly<Record<string,number>>={TOP:4,SPECIAL:3,RARE:2,BASIC:1}
const rarities:Readonly<Record<string,number>>={MUR:130,UR:120,HR:115,SSR:110,SAR:105,SR:100,AR:90,ACE:85,RRR:80,RR:70,R:60,S:50,U:30,C:20,N:10}
export function packCardsByRarity(pack:Pick<Pack,'cards'|'weights'>):Card[]{
 const byId=new Map((pack.weights??[]).map(w=>[w.cardId,w.group]))
 return pack.cards.map((card,index)=>({card,index,group:groups[byId.get(card.id)??'']??0,rarity:rarities[card.rarity.trim().toUpperCase()]??0}))
  .sort((a,b)=>b.group-a.group||b.rarity-a.rarity||a.index-b.index).map(row=>row.card)
}
