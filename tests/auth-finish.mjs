import {chromium} from 'playwright-core'
import {spawn} from 'node:child_process'
import {readFileSync,writeFileSync,openSync,closeSync} from 'node:fs'
import assert from 'node:assert/strict'
const origin='http://127.0.0.1:5176',report=JSON.parse(readFileSync('test-results/auth-ui.json','utf8'))
assert.equal(report.checks.length,6)
function check(name){report.checks.push({name,result:'PASS'});console.log('PASS',name);writeFileSync('test-results/auth-ui.json',JSON.stringify(report,null,2))}
async function shell(file,args=[]){const o=openSync('.local/auth-control.stdout.log','w'),e=openSync('.local/auth-control.stderr.log','w');try{await new Promise((resolve,reject)=>{const p=spawn('pwsh.exe',['-NoProfile','-File','scripts/'+file,...args],{stdio:['ignore',o,e],windowsHide:true});const t=setTimeout(()=>{p.kill();reject(Error('Control outcome uncertain; inspect process state before retry'))},120000);p.on('error',x=>{clearTimeout(t);reject(x)});p.on('exit',code=>{clearTimeout(t);code===0?resolve():reject(Error('App control failed; inspect .local/auth-control.stderr.log'))})})}finally{closeSync(o);closeSync(e)}}
const browser=await chromium.launch({executablePath:process.env.ORIPA_BROWSER_PATH??'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',headless:true})
let context,page
async function fresh(){context=await browser.newContext({viewport:{width:1280,height:1000}});page=await context.newPage();page.setDefaultTimeout(20000);page.on('pageerror',e=>report.pageErrors.push(e.message))}
async function api(path,body,status=200){const csrf=(await context.cookies()).find(c=>c.name==='ORIPA_XSRF')?.value;const r=body===undefined?await page.request.get(origin+'/api/v1'+path):await page.request.post(origin+'/api/v1'+path,{headers:{'X-ORIPA-CSRF':csrf??''},data:body});const j=await r.json();assert.equal(r.status(),status,path+' '+j.error?.code);return j.data??j.error}
async function login(email,password){await page.goto(origin+'/#/login');await page.getByLabel('이메일',{exact:true}).fill(email);await page.getByLabel('비밀번호',{exact:true}).fill(password);await page.getByRole('button',{name:'로그인',exact:true}).click();await page.locator('.member-tools').waitFor()}
try{
 await fresh();assert.equal((await api('/mock/health')).database,'oripa_mock_test')
 const email='expiry.'+crypto.randomUUID()+'@example.invalid',password=crypto.randomUUID()+'!aA9'
 await page.goto(origin+'/#/register');await page.getByLabel('이메일',{exact:true}).fill(email);await page.getByLabel('닉네임',{exact:true}).fill('만료검수');await page.getByLabel('비밀번호',{exact:true}).fill(password);await page.getByRole('button',{name:'회원가입',exact:true}).click();await page.waitForURL(/#\/login/);await login(email,password)
 const id=(await api('/auth/session')).member.id,pack=(await api('/packs')).items[0]
 await page.evaluate(id=>{location.hash='#/packs/'+id},pack.id);await page.getByRole('button',{name:/보낼 금액 확인/}).click();await page.getByRole('slider').press('End');await page.waitForURL(/transaction\//);const opening=page.url().split('/transaction/')[1]
 let view;for(let i=0;i<80;i++){view=await api('/openings/'+opening);if(view.openingStatus==='GRANTED')break;await new Promise(r=>setTimeout(r,200))}assert.equal(view.openingStatus,'GRANTED');const grant=view.grant.id
 await page.locator('.sealed-pack').click();await new Promise(r=>setTimeout(r,4500));await page.reload();await page.waitForURL(/#\/login/);await page.getByText(/로그인 시간이 지났/).first().waitFor();await login(email,password);assert.equal((await api('/auth/session')).member.id,id)
 await context.close();await shell('Local-App.ps1',['-Action','Stop']);await shell('Local-App.ps1',['-Action','Start','-Database','test'])
 await fresh();await login(email,password);assert.equal((await api('/openings/'+opening)).grant.id,grant)
 report.expiryFixtureMemberId=id;report.persistedOpeningId=opening
 check('Real short-session UI expiry shows login notice; relogin and server restart preserve the same member/card')
 await context.close();await shell('Local-App.ps1',['-Action','Stop']);await shell('Local-App.ps1',['-Action','Start','-Database','dev'])
 await fresh();await page.goto(origin+'/#/');await page.waitForURL(/#\/login/);assert.equal((await api('/mock/health')).database,'oripa_mock_dev');await page.screenshot({path:'test-results/auth-ready-login.png',fullPage:true});await context.close();context=undefined
 assert.deepEqual(report.pageErrors,[]);assert.deepEqual(report.externalRequests,[]);report.finalDatabase='oripa_mock_dev'
 check('Final dev server presents signup/login without seeded login credentials; no page errors or external requests')
}finally{await browser.close();writeFileSync('test-results/auth-ui.json',JSON.stringify(report,null,2))}
