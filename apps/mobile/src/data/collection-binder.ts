
import type { CollectionEntry } from '../../../../packages/contracts/index.js'

type KnownCard = { id: string; name: string; rarity: string }
export type BinderPocket =
 | { key:string; kind:'owned'; entry:CollectionEntry }
 | { key:string; kind:'missing'; card:KnownCard }
 | { key:string; kind:'empty' }

export const binderPageSize = 9

/** Only official catalog IDs produce missing pockets. Owned cards always retain their separate grant/upgrade identity. */
export function createBinderPockets(entries: readonly CollectionEntry[], catalog: readonly KnownCard[], activeCatalog: readonly KnownCard[], rarity: string): BinderPocket[] {
 const order = new Map(catalog.map((card,index)=>[card.id,index]))
 const visible = entries.filter(entry=>entry.count>0&&(rarity==='전체'||entry.card.rarity===rarity))
 const ownedIds = new Set(entries.filter(entry=>entry.count>0).map(entry=>entry.card.originalArt?.id))
 const rank =(entry:CollectionEntry)=>order.get(entry.card.originalArt?.id??'')??Number.MAX_SAFE_INTEGER
 const owned = [...visible].sort((a,b)=>rank(a)-rank(b)||a.card.id.localeCompare(b.card.id))
 return [
  ...owned.map((entry):BinderPocket=>({key:'owned:'+entry.card.id,kind:'owned',entry})),
  ...activeCatalog.filter(card=>!ownedIds.has(card.id)&&(rarity==='전체'||card.rarity===rarity)).map((card):BinderPocket=>({key:'missing:'+card.id,kind:'missing',card})),
 ]
}

export function binderPage(items: readonly BinderPocket[], page: number): BinderPocket[] {
 const start=(page-1)*binderPageSize
 const next=items.slice(start,start+binderPageSize)
 for(let index=next.length;index<binderPageSize;index++)next.push({key:'empty:'+page+':'+index,kind:'empty'})
 return next
}

/** Count types in the selected binder series, not copies, rarity-filtered rows or pages. */
export function binderProgress(entries: readonly CollectionEntry[], catalogue: readonly KnownCard[]) {
 const owned = new Set(entries.filter(entry=>entry.count>0).map(({card})=>
  card.originalArt?.id ? 'original:'+card.originalArt.id :
  card.sourceCardId ? 'source:'+card.sourceCardId : 'card:'+card.id))
 // Keep owned legacy types in this member's binder without reviving any unavailable unowned cards.
 const total = new Set([...catalogue.map(card=>'original:'+card.id),...owned]).size
 return {owned:owned.size,total}
}
