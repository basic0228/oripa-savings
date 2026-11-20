
import {test} from 'node:test'
import assert from 'node:assert/strict'
import {binderPage,binderPageSize,createBinderPockets} from '../.test-build/apps/mobile/src/data/collection-binder.js'
const card=(id,rarity='N')=>({id,name:id,rarity})
const owned=(id,original,count=1,rarity='N')=>({card:{...card(id,rarity),...(original?{originalArt:{id:original}}:{})},count})
test('binder uses known IDs and keeps distinct owned grant identities in stable order',()=>{
 const catalog=[card('A'),card('B'),card('C')]
 const items=createBinderPockets([owned('z','B',2),owned('external',null),owned('a','B'),owned('x','A',0)],catalog,catalog,'전체')
 assert.deepEqual(items.map(i=>i.key),['owned:a','owned:z','owned:external','missing:A','missing:C'])
 assert.deepEqual(items.slice(0,2).map(i=>i.entry.count),[1,2])
})
test('binder filters owned and approved missing data without inventing external inventory',()=>{
 const c=[card('A','N'),card('B','R')]
 assert.deepEqual(createBinderPockets([owned('a','A')],c,c,'R').map(i=>i.key),['missing:B'])
 const page=binderPage(createBinderPockets([owned('external',null)],c,[],'전체'),1)
 assert.equal(page.filter(i=>i.kind==='empty').length,8)
 assert.equal(page.filter(i=>i.kind==='missing').length,0)
})
test('binder pages bounded slots without repeating or dropping actual items',()=>{
 const c=Array.from({length:31},(_,i)=>card('C'+i))
 const items=createBinderPockets([],c,c,'전체')
 const pages=[1,2,3].flatMap(p=>binderPage(items,p))
 assert.equal(binderPage(items,1).length,binderPageSize)
 assert.equal(binderPage(items,3).length,9)
 assert.deepEqual(pages.filter(x=>x.kind!=='empty').map(x=>x.key),items.map(x=>x.key))
})
