import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';

test('Optimized presentation URLs ship the matching smaller WebP without replacing frozen artwork',()=>{
 const root=path.resolve('apps/mobile/public'),mapping=JSON.parse(fs.readFileSync('apps/mobile/src/data/optimized-images.json'));
 const sources=fs.readdirSync(path.join(root,'assets/originals'),{recursive:true})
  .filter(name=>name.endsWith('.png')).map(name=>'/assets/originals/'+name.replaceAll('\\','/'));
 assert.deepEqual(Object.keys(mapping).sort(),sources.sort());
 for(const [source,url] of Object.entries(mapping)){
  assert.match(source,/^\/assets\/originals\/[a-z0-9/-]+\.png$/);assert.match(url,/^\/assets\/optimized\/[a-f0-9]{64}\.webp$/);
  const original=fs.readFileSync(path.join(root,source)),display=fs.readFileSync(path.join(root,url));
  assert.ok(display.length<original.length,source);assert.equal(display.toString('ascii',0,4),'RIFF');assert.equal(display.toString('ascii',8,12),'WEBP');
  assert.equal(path.basename(url,'.webp'),crypto.createHash('sha256').update(display).digest('hex'));
 }
});
