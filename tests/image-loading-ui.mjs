import fs from 'node:fs';
import assert from 'node:assert/strict';
import {uiGuideFixture} from './helpers/ui-guide-fixture.mjs';

const f=await uiGuideFixture(),{page,state,own,go,painted}=f,dir='test-results/image-loading';fs.mkdirSync(dir,{recursive:true});
const report={at:new Date().toISOString(),checks:[],screens:[],writes:0},images=[];
page.on('request',r=>{if(r.resourceType()==='image')images.push(r.url())});
async function shot(name){await painted();const file=dir+'/'+name+'.png';await page.screenshot({path:file,fullPage:true});report.screens.push(file)}
try{
 await page.setViewportSize({width:390,height:900});await go('/oripa','.pack-grid');
 await page.waitForFunction(()=>document.querySelectorAll('.pack-item').length===124);
 const initial=await page.locator('.pack-grid .catalog-art').evaluateAll(els=>({count:els.length,loaded:els.filter(el=>el.querySelector('img[src],image[href]')).length}));
 assert.equal(initial.count,124);assert.ok(initial.loaded<20,JSON.stringify(initial));
 const last=page.locator('.pack-grid .pack-item:has(.original-pack-cover)').last();assert.equal(await last.locator('img[src],image[href]').count(),0);
 await last.scrollIntoViewIfNeeded();await last.locator('img[src],image[href]').waitFor({state:'attached'});report.checks.push('124개 팩 중 화면 근처만 요청하고 화면 밖 오리지널 팩은 스크롤 시 로드');
 await go('/packs/'+own.id,'.detail-stage');await page.locator('.detail-stage .catalog-art[aria-busy=false]').waitFor();
 const detail=page.locator('.detail-stage img,.detail-stage image').first(),url=await detail.evaluate(el=>el.getAttribute('src')??el.getAttribute('href'));
 assert.match(url,/^\/assets\/optimized\/[a-f0-9]{64}\.webp$/);assert.equal(await detail.getAttribute('fetchpriority'),'high');report.checks.push('상세 팩은 WebP 표시본을 우선 요청하고 원래 팩 비율 유지');
 for(const width of [1280,390,320]){await page.setViewportSize({width,height:1000});await painted();assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);await shot('pack-'+width)}report.checks.push('1280·390·320px 팩 이미지·배경·내부 원 배치 유지');
 await page.setViewportSize({width:390,height:900});await go('/catalog/series/moonharbor','.springfire-card-grid .springfire-card');
 const cards=page.locator('.springfire-card-grid .springfire-card');assert.equal(await cards.count(),50);
 const loaded=await cards.evaluateAll(els=>els.filter(el=>el.querySelector('image[href],img[src]')||el.querySelector('.springfire-card__scene')?.style.backgroundImage).length);assert.ok(loaded<20,'Offscreen original artwork was loaded eagerly');
 await cards.last().scrollIntoViewIfNeeded();await page.waitForFunction(()=>!![...document.querySelectorAll('.springfire-card-grid .springfire-card')].at(-1)?.querySelector('.springfire-card__scene')?.style.backgroundImage);
 const background=await cards.last().locator('.springfire-card__scene').evaluate(el=>el.style.backgroundImage);assert.match(background,/\/assets\/optimized\/[a-f0-9]{64}\.webp/);await shot('original-cards');report.checks.push('오리지널 카드의 SVG·CSS 배경도 화면 진입 시 로드하며 가벼운 표시본 사용');
 await page.route('**/assets/optimized/**',route=>route.abort());await go('/packs/'+own.id,'.detail-stage');await page.locator('.detail-stage .catalog-art[aria-busy=false]').waitFor();
 const fallback=await page.locator('.detail-stage img,.detail-stage image').first().evaluate(el=>el.getAttribute('src')??el.getAttribute('href'));assert.match(fallback,/\/assets\/originals\//);assert.equal(await page.locator('.detail-stage .catalog-image-fallback').count(),0);report.checks.push('WebP 로딩 실패 시 원본으로 한 번 복구하여 이미지 누락 방지');
 assert.deepEqual(state.errors,[]);assert.deepEqual(state.unexpected,[]);assert.deepEqual(state.writes,[]);report.initial=initial;report.status='PASS';console.log(JSON.stringify({status:report.status,checks:report.checks.length,initial}));
}catch(e){report.status='FAIL';report.failure=e.stack;console.error(e);process.exitCode=1;await shot('failure').catch(()=>{})}
finally{report.requests=images;report.pageErrors=state.errors;await f.close();fs.writeFileSync(dir+'/ui.json',JSON.stringify(report,null,2))}
