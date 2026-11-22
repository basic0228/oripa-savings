
import {test} from 'node:test'
import assert from 'node:assert/strict'
import {binderPage,binderPageSize,createBinderPockets,binderProgress} from '../.test-build/apps/mobile/src/data/collection-binder.js'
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
 assert.equal(binderPageSize,9)
 for(const count of [0,1,9,10,18,19,31]){
  const c=Array.from({length:count},(_,i)=>card('C'+i))
  const items=createBinderPockets([],c,c,'전체')
  const pages=Array.from({length:Math.max(1,Math.ceil(count/9))},(_,i)=>binderPage(items,i+1))
  assert.ok(pages.every(page=>page.length===9))
  assert.deepEqual(pages.flat().filter(x=>x.kind!=='empty').map(x=>x.key),items.map(x=>x.key))
  if(count>=10)assert.equal(pages[1][0].key,items[9].key)
  if(count===18)assert.ok(pages[1].every(x=>x.kind!=='empty'))
 }
})

test('progress counts distinct type identities across the selected binder series',()=>{
 const spring=[card('same'),card('unowned')]
 const moon=[card('moon')]
 const external=(id,source,count=1)=>({card:{...card(id),sourceCardId:source},count})
 const springOwned=[owned('spring-a','same',3,'R'),owned('spring-b','same'),owned('zero','unowned',0)]
 const retained=[external('old-x','same'),external('old-y','same'),owned('same',null)]
 assert.deepEqual(binderProgress([...springOwned,...retained],[...spring,...moon]),{owned:3,total:5})
 assert.deepEqual(binderProgress(springOwned,spring),{owned:1,total:2})
 assert.deepEqual(binderProgress([],moon),{owned:0,total:1})
 assert.deepEqual(binderProgress(retained.slice(0,2),[]),{owned:1,total:1})
 assert.deepEqual(binderProgress([],[]),{owned:0,total:0})
})
