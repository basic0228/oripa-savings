import fs from 'node:fs/promises';
import path from 'node:path';
import crypto from 'node:crypto';
import {chromium} from 'playwright-core';

// Generates presentation copies. Frozen reward URLs and original files stay intact.
const root=path.resolve('apps/mobile/public'),out=path.join(root,'assets/optimized');
const files=await fs.readdir(path.join(root,'assets/originals'),{recursive:true});
const browser=await chromium.launch({executablePath:process.env.ORIPA_IMAGE_BROWSER??'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',headless:true});
const mapping={},cache=new Map(),rows=[];await fs.mkdir(out,{recursive:true});
try{
 const coverHashes=new Set();
 for(const name of files.filter(n=>/pack-front.*\.png$/.test(n)))coverHashes.add(crypto.createHash('sha256').update(await fs.readFile(path.join(root,'assets/originals',name))).digest('hex'));
 const page=await browser.newPage();
 for(const name of files.filter(n=>n.endsWith('.png')).sort()){
  const file=path.join(root,'assets/originals',name),bytes=await fs.readFile(file),source='/assets/originals/'+name.replaceAll('\\','/'),hash=crypto.createHash('sha256').update(bytes).digest('hex');
  let result=cache.get(hash);
  if(!result){
   result=await page.evaluate(async ({base64,isCover})=>{
    const blob=await(await fetch('data:image/png;base64,'+base64)).blob(),im=await createImageBitmap(blob);
    // Pack covers are displayed at <=253 CSS pixels high. 900px keeps fine print crisp at 3x.
    const max=isCover?900:Math.max(im.width,im.height),scale=Math.min(1,max/Math.max(im.width,im.height));
    const c=document.createElement('canvas');c.width=Math.round(im.width*scale);c.height=Math.round(im.height*scale);
    const ctx=c.getContext('2d');ctx.imageSmoothingQuality='high';ctx.drawImage(im,0,0,c.width,c.height);
    const data=c.toDataURL('image/webp',0.9);if(!data.startsWith('data:image/webp;'))throw new Error('WebP encoder unavailable');
    return {data:data.split(',')[1],width:c.width,height:c.height,sourceWidth:im.width,sourceHeight:im.height};
   },{base64:bytes.toString('base64'),isCover:coverHashes.has(hash)});
   const encoded=Buffer.from(result.data,'base64');delete result.data;
   if(encoded.length>=bytes.length)throw new Error('Optimization did not reduce '+source);
   result.url='/assets/optimized/'+crypto.createHash('sha256').update(encoded).digest('hex')+'.webp';result.bytes=encoded.length;
   await fs.writeFile(path.join(root,result.url),encoded);cache.set(hash,result);
  }
  mapping[source]=result.url;rows.push({source,sourceBytes:bytes.length,...result});
 }
 await fs.writeFile('apps/mobile/src/data/optimized-images.json',JSON.stringify(mapping,null,2)+'\n');
 await fs.mkdir('test-results/image-loading',{recursive:true});
 await fs.writeFile('test-results/image-loading/assets.json',JSON.stringify({at:new Date().toISOString(),encoder:await browser.version(),quality:0.9,rows},null,2));
 console.log(JSON.stringify({sourceFiles:rows.length,uniqueOutputs:cache.size,sourceBytes:rows.reduce((n,r)=>n+r.sourceBytes,0),optimizedBytes:rows.reduce((n,r)=>n+r.bytes,0)}));
}finally{await browser.close()}
