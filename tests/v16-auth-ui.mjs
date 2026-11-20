import { chromium } from 'playwright-core'
import assert from 'node:assert/strict'
import fs from 'node:fs/promises'
const root='http://127.0.0.1:5196'
const browser=await chromium.launch({executablePath:'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',headless:true})
const dir='test-results/v16-auth'
await fs.mkdir(dir,{recursive:true})
const email='flow-fixture@example.invalid', first='Fixture-pass-123', next='Second-pass-987'
let member=null, account=null, password='', verificationToken=null, resetToken=null, choosingPublic=false
const mail={delivery:'LOCAL_STUB',emailVerification:true,passwordReset:true}
const attempts=[],external=[]
try{
 const page=await browser.newPage({viewport:{width:320,height:900}})
 const errors=[]
 page.on('pageerror',e=>errors.push(e.message))
 await page.route('**/*',async route=>{
  const request=route.request(),u=new URL(request.url())
  if(u.origin!==root){external.push(u.origin);return route.abort()}
  if(!u.pathname.startsWith('/api/v1/'))return request.method()==='GET'?route.continue():route.abort()
  const path=u.pathname.slice(7),body=request.postDataJSON()
  const envelope=data=>({data,meta:{mode:'MOCK',realMoneyMoved:false,memberId:member?.id}})
  const error=(status,code,message)=>route.fulfill({status,json:{error:{code,message}}})
  const reply=(data,status=200)=>route.fulfill({status,json:envelope(data)})
  if(path==='/auth/session')return reply({member,mailCapabilities:mail})
  if(path==='/auth/register'){
   attempts.push(path);assert.equal(body.email,email);assert.equal(body.password,first);assert.equal(body.collectorParticipation,choosingPublic?true:undefined)
   account={id:'dddddddd-dddd-4ddd-8ddd-dddddddddddd',email,nickname:body.nickname,emailVerified:false}
   password=body.password;verificationToken='v'.repeat(43)
   return reply({...account,verificationRequested:true},201)
  }
  if(path==='/auth/login'){
   attempts.push(path)
   if(body.email!==email||body.password!==password)return error(401,'BAD_CREDENTIALS','이메일 또는 비밀번호를 확인해 주세요.')
   member=account;return reply(member)
  }
  if(path==='/auth/email-verification/confirm'){
   attempts.push(path)
   if(body.token!==verificationToken||!verificationToken)return error(400,'INVALID_OR_EXPIRED_TOKEN','인증 링크가 만료됐어요.')
   verificationToken=null;account.emailVerified=true;return reply({completed:true})
  }
  if(path==='/auth/password-reset/request'){
   attempts.push(path)
   if(body.email===email)resetToken='r'.repeat(43)
   return reply({accepted:true})
  }
  if(path==='/auth/password-reset/confirm'){
   attempts.push(path)
   if(body.token!==resetToken||!resetToken)return error(400,'INVALID_OR_EXPIRED_TOKEN','재설정 링크가 만료됐어요.')
   assert.equal(body.newPassword,next)
   resetToken=null;password=body.newPassword;member=null;return reply({completed:true})
  }
  if(request.method()!=='GET')throw Error('Unexpected request '+path)
  if(path==='/packs'||path==='/me/collection'||path==='/me/transfers')return reply({items:[]})
  if(path==='/me/savings-preparation')return reply({accounts:[]})
  return reply(null)
 })
 const open=async path=>page.goto(root+'/#'+path)
 const userEmail=()=>page.locator('input[autocomplete="username"]')
 await open('/register?returnTo=/collection')
 await userEmail().fill(email)
 await page.locator('input[autocomplete="nickname"]').fill('테스트 수집가')
 await page.locator('input[autocomplete="new-password"]').fill(first)
 await page.getByRole('button',{name:'비밀번호 보기',exact:true}).click()
 assert.equal(await page.locator('input[autocomplete="new-password"]').getAttribute('type'),'text')
 await page.getByRole('button',{name:'비밀번호 숨기기',exact:true}).click()
 await page.screenshot({path:dir+'/signup-320.png'})
 const rankChoice=page.getByRole('checkbox',{name:/오늘의 콜렉터/})
 assert.equal(await rankChoice.isChecked(),false)
 await page.locator('form button[type=submit]').click()
 await page.waitForURL(u=>u.hash.startsWith('#/login'))
 await page.setViewportSize({width:390,height:900})
 await open('/register?returnTo=/collection')
 await userEmail().fill(email)
 const signupNickname=page.locator('input[autocomplete="nickname"]')
 await signupNickname.fill('abcdefghijklmnopqrst')
 await page.locator('input[autocomplete="new-password"]').fill(first)
 await rankChoice.check()
 await page.locator('form button[type=submit]').click()
 await page.getByRole('alert').waitFor()
 assert.equal(attempts.filter(a=>a==='/auth/register').length,1)
 await signupNickname.fill('Fixture Name')
 choosingPublic=true
 await page.screenshot({path:dir+'/signup-collector-choice-390.png'})
 await page.locator('form button[type=submit]').click()
 await page.waitForURL(u=>u.hash.startsWith('#/login'))
 await open('/verify-email?token='+verificationToken)
 await page.getByRole('button',{name:'이메일 인증 완료하기',exact:true}).click()
 await page.getByText('이메일 확인을 마쳤어요.',{exact:true}).waitFor()
 assert.equal(member,null)
 await open('/login?returnTo=/collection')
 await userEmail().fill(email)
 await page.locator('input[autocomplete="current-password"]').fill(first)
 await page.locator('form button[type=submit]').click()
 await page.waitForURL(u=>u.hash==='#/collection')
 assert.equal(member.emailVerified,true)
 // Start password recovery in a fresh, signed-out browser view.
 member=null
 await page.goto(root+'/?auth-fixture=reset#/forgot-password')
 await userEmail().fill(email)
 await page.locator('form button.primary').click()
 assert.ok(resetToken)
 await open('/reset-password?token='+resetToken)
 const fields=page.locator('input[autocomplete="new-password"]')
 await fields.nth(0).fill(next);await fields.nth(1).fill(next)
 await page.getByRole('button',{name:'새 비밀번호 보기',exact:true}).click()
 assert.deepEqual([await fields.nth(0).getAttribute('type'),await fields.nth(1).getAttribute('type')],['text','password'])
 await page.setViewportSize({width:390,height:900})
 await page.getByRole('button',{name:'새 비밀번호 숨기기',exact:true}).click()
 await page.screenshot({path:dir+'/reset-390.png'})
 await page.locator('form button.primary').click()
 await page.waitForURL(u=>u.hash==='#/login')
 await userEmail().fill(email);await page.locator('input[autocomplete="current-password"]').fill(first)
 await page.locator('form button[type=submit]').click()
 await page.getByRole('alert').waitFor()
 await page.locator('input[autocomplete="current-password"]').fill(next)
 await page.locator('form button[type=submit]').click()
 await page.waitForURL(u=>u.hash==='#/my')
 assert.equal(member.emailVerified,true)
 assert.deepEqual(errors,[])
 assert.deepEqual(external,[])
 assert.deepEqual(attempts,['/auth/register','/auth/register','/auth/email-verification/confirm','/auth/login','/auth/password-reset/request','/auth/password-reset/confirm','/auth/login','/auth/login'])
 console.log('Browser auth UI: signup, verify, login, reset, reject old password, login; entirely isolated fixture')
}finally{await browser.close()}
