import test from 'node:test';import assert from 'node:assert/strict';
import {packCardsByRarity} from '../.test-build/apps/mobile/src/api/card-order.js';

test('Original candidates start with high design grades without mutating the saved draw pool',()=>{
 const cards=Object.freeze([{id:'n',rarity:'N'},{id:'r',rarity:'R'},{id:'sr',rarity:'SR'},{id:'ur',rarity:'UR'}].map(Object.freeze));
 const weights=Object.freeze(cards.map(card=>Object.freeze({cardId:card.id,weight:1,probability:.25})));const pack=Object.freeze({cards,weights});
 assert.deepEqual(packCardsByRarity(pack).map(c=>c.id),['ur','sr','r','n']);assert.deepEqual(cards.map(c=>c.id),['n','r','sr','ur']);assert.ok(weights.every(w=>w.probability===.25));
});
test('Catalog candidates honor the app probability groups even for an unfamiliar printed rarity',()=>{
 const pack={cards:[{id:'basic',rarity:'UR'},{id:'top',rarity:'unclassified'},{id:'rare',rarity:'R'},{id:'special',rarity:'SR'}],weights:[{cardId:'basic',group:'BASIC'},{cardId:'top',group:'TOP'},{cardId:'rare',group:'RARE'},{cardId:'special',group:'SPECIAL'}]};
 assert.deepEqual(packCardsByRarity(pack).map(c=>c.id),['top','special','rare','basic']);
});
test('Equal or unknown grades keep their source order and no candidate is lost',()=>{
 const cards=[{id:'one',rarity:'SR'},{id:'unknown-a',rarity:''},{id:'two',rarity:'SR'},{id:'unknown-b',rarity:'PROMO'}];
 assert.deepEqual(packCardsByRarity({cards}).map(c=>c.id),['one','two','unknown-a','unknown-b']);assert.deepEqual(packCardsByRarity({cards:[]}),[]);
});
