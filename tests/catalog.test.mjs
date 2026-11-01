import {test} from 'node:test';
import assert from 'node:assert/strict';
import {choosePreviewId} from '../.test-build/packages/contracts/catalog.js';
import {publicBrowsePath,safeReturnTo} from '../.test-build/apps/mobile/src/api/navigation.js';
test('Preview chooses once from the complete supplied pool, allows repeats and handles empty pools',()=>{
 const pool=['source-1','source-2','source-3'];assert.equal(choosePreviewId([],()=>0),undefined);
 assert.equal(choosePreviewId(pool,()=>0),'source-1');assert.equal(choosePreviewId(pool,()=>0.5),'source-2');assert.equal(choosePreviewId(pool,()=>0.999999),'source-3');assert.equal(choosePreviewId(pool,()=>0.5),choosePreviewId(pool,()=>0.5));assert.deepEqual(pool,['source-1','source-2','source-3']);
 for(const invalid of [NaN,-1,1,Infinity])assert.throws(()=>choosePreviewId(pool,()=>invalid));
});
test('Imported catalog is public navigation without weakening safe internal return destinations',()=>{
 assert.ok(publicBrowsePath('/catalog'));assert.ok(publicBrowsePath('/catalog/packs/source-1'));assert.equal(safeReturnTo('/catalog'),'/catalog');assert.equal(safeReturnTo('https://evil.invalid/catalog'),'/my');assert.equal(safeReturnTo('//evil.invalid'),'/my');assert.equal(publicBrowsePath('/me/accounts'),false);
});
