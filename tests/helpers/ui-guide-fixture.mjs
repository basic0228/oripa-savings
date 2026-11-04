import fs from 'node:fs'
import path from 'node:path'
import http from 'node:http'
import {chromium,webkit} from 'playwright-core'

/** Local-only rendering fixtures. No request is forwarded to an application API. */
export async function uiGuideFixture(options={}){
  const data=JSON.parse(fs.readFileSync('.local/pack-background-audit/public-fixtures.json'))
  const inventory=JSON.parse(fs.readFileSync('.local/pack-background-audit/inventory.json'))
  const catalog=JSON.parse(fs.readFileSync('test-results/fixed-price-before.json')).packs
  const images=new Map(inventory.map(p=>[p.url,p])),root=path.resolve('dist-server'),origin='http://127.0.0.1:5188'
  const mime={'.html':'text/html; charset=utf-8','.js':'application/javascript','.css':'text/css','.png':'image/png','.webp':'image/webp','.svg':'image/svg+xml','.jpg':'image/jpeg'}
  const server=http.createServer((req,res)=>{const u=new URL(req.url,origin),file=path.resolve(root,'.'+decodeURIComponent(u.pathname==='/'?'/index.html':u.pathname));if(req.method!=='GET'||!file.startsWith(root+path.sep)){res.writeHead(403);return res.end()}try{const body=fs.readFileSync(file);res.writeHead(200,{'Content-Type':mime[path.extname(file)]??'application/octet-stream'});res.end(body)}catch{res.writeHead(404);res.end()}})
  await new Promise((resolve,reject)=>{server.once('error',reject);server.listen(5188,'127.0.0.1',resolve)})
  const state={signed:false,result:'REVEALED',history:false,transaction:false,allowed:true,hold:undefined,reads:[],writes:[],errors:[],unexpected:[]}
  const own=data.plans.find(p=>p.originalSeriesId==='springfire'),moon=data.plans.find(p=>p.originalSeriesId==='moonharbor'),snow=data.plans.find(p=>p.originalSeriesId==='snowfort'),external=Object.values(data.details).find(p=>p.probabilityPolicy==='RARITY_GROUP_V1')
  let chosen=own
  const oid='bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb',member={id:'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',email:'ui@example.invalid',nickname:'화면검수'}
  const accounts=[{id:'11111111-1111-4111-8111-111111111111',label:'체험 입출금',mask:'****1001',role:'SOURCE',accountType:'DEMAND',depositCapability:'ELIGIBLE',sample:true},{id:'22222222-2222-4222-8222-222222222222',label:'체험 자유적금',mask:'****2001',role:'TARGET',accountType:'FREE_INSTALLMENT_SAVINGS',depositCapability:'ELIGIBLE',sample:true}]
  function view(status=state.result,id=oid,pack=chosen){const success=['TRANSFER_SUCCEEDED','GRANTED','REVEALED'].includes(status);return {opening:{id,userId:member.id,request:{packId:pack.id,packVersionId:pack.versionId,clientRequestId:id},packName:pack.name,originalSeriesId:pack.originalSeriesId,originalPackImageUrl:pack.imageUrl,amountKrw:pack.amountKrw,status:status==='DEBIT_ONLY'?'UNKNOWN':status,sourceSnapshot:'체험 입출금 ****1001',targetSnapshot:'체험 자유적금 ****2001',createdAt:'2026-11-03T09:00:00Z',...(success?{transferSucceededAt:'2026-11-03T09:00:01Z'}:{}),scenario:'SUCCESS'},transfer:{id,openingId:id,status:success?'SUCCEEDED':status==='DEBIT_ONLY'?'DEBIT_ONLY':status==='FAILED'?'FAILED':status==='REVERSED'?'REVERSED':status==='PROCESSING'?'PROCESSING':'UNKNOWN'},...(['GRANTED','REVEALED'].includes(status)?{grant:{id,openingId:id,card:pack.cards[0],status:'ACTIVE',grantedAt:'2026-11-03T09:00:01Z'}}:{})}}
  const collection=[{card:own.cards[0],count:3},{card:own.cards[28],count:1},{card:moon.cards[0],count:2}]
  const browser=options.browser==='webkit'?await webkit.launch({executablePath:options.executablePath,headless:true}):await chromium.launch({executablePath:'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',headless:true})
  const context=await browser.newContext({viewport:{width:1280,height:900},...options.context}),page=await context.newPage();page.setDefaultTimeout(15000);page.on('pageerror',e=>state.errors.push(e.message))
  const envelope=data=>({meta:{mode:'MOCK',realMoneyMoved:false,requestId:crypto.randomUUID(),...(state.signed?{memberId:member.id}:{})},data})
  await context.route('**/*',async route=>{const req=route.request(),u=new URL(req.url()),p=u.pathname.slice(7);let result
    if(u.origin!==origin){if(req.method()==='GET'&&images.has(req.url())){const im=images.get(req.url());return route.fulfill({body:fs.readFileSync(im.path),contentType:mime[path.extname(im.path)]??'image/jpeg'})}return route.abort()}
    if(!u.pathname.startsWith('/api/')){if(req.method()!=='GET')return route.abort();return route.continue()}
    if(req.method()!=='GET'){
      state.writes.push({path:p,body:req.postDataJSON()});if(state.hold)await state.hold
      if(p==='/mock/scenario')result={fixtureEventCode:req.postDataJSON().fixtureEventCode}
      else if(p==='/openings'){chosen=data.plans.find(p=>p.id===req.postDataJSON().packId);state.result='GRANTED';state.transaction=true;result=view()}
      else if(p==='/openings/'+oid+'/revealed'){state.result='REVEALED';result=view()}
      else{state.unexpected.push(req.method()+' '+p);return route.abort()}
      return route.fulfill({json:envelope(result)})
    }
    state.reads.push(p+u.search)
    if(p==='/auth/session')result={member:state.signed?member:undefined,mailCapabilities:{delivery:'DISABLED'}}
    else if(p==='/packs'){const start=u.searchParams.get('cursor')?100:0;result={items:data.plans.slice(start,start+100),nextCursor:start===0?'next100':undefined}}
    else if(p.startsWith('/packs/')&&p.endsWith('/transfer-preview'))result={pack:data.plans.find(p=>p.id===u.pathname.split('/')[4]),source:accounts[0],target:accounts[1],allowed:state.allowed,reason:state.allowed?undefined:'ACCOUNT_NOT_ELIGIBLE'}
    else if(p.startsWith('/packs/'))result=data.details[p.split('/')[2]]??data.plans.find(x=>x.id===p.split('/')[2])
    else if(p==='/me/accounts')result=accounts
    else if(p==='/me/savings-preparation')result={accounts,pending:state.transaction&&['CREATED','REQUESTED','PROCESSING','UNKNOWN'].includes(state.result)?view():undefined}
    else if(p==='/me/transfers')result={items:state.history?[view('REVEALED',oid,own),view('FAILED','cccccccc-cccc-4ccc-8ccc-cccccccccccc',moon),view('UNKNOWN','dddddddd-dddd-4ddd-8ddd-dddddddddddd',snow)]:[view(state.transaction?state.result:'REVEALED')],mockTotalKrw:1000,mockMonthTotalKrw:1000}
    else if(p==='/me/collection')result={items:collection}
    else if(p.startsWith('/openings/'))result=view()
    else if(p==='/catalog/filters')result={rarities:['N','R','SR','UR'],languages:['ko']}
    else if(p==='/catalog/preview-pool')result={ids:[]}
    else if(p==='/catalog/packs')result={items:catalog.slice(0,24),total:121,nextCursor:'next24'}
    else if(p.startsWith('/catalog/packs/'))result=catalog.find(x=>x.id===p.split('/')[3])
    else if(p==='/catalog/cards')result={items:external.cards.slice(0,2).map(c=>({...c,cardNumber:'001',language:'ko'})),total:2}
    else{state.unexpected.push('GET '+p);return route.abort()}
    return route.fulfill({json:envelope(result)})
  })
  let navigation=0
  async function go(route,selector){await page.goto(origin+'/?qa='+(++navigation)+'#'+route);await page.locator(selector).first().waitFor();await page.evaluate(()=>scrollTo(0,0))}
  async function painted(){await page.evaluate(async()=>{await Promise.all([...document.images].filter(i=>{const r=i.getBoundingClientRect();return i.checkVisibility()&&r.height>0&&r.bottom>0&&r.top<innerHeight}).map(i=>Promise.race([i.decode().catch(()=>{}),new Promise(resolve=>setTimeout(resolve,2000))])));await new Promise(r=>requestAnimationFrame(()=>requestAnimationFrame(r)))})}
  return {page,state,data,own,moon,snow,external,oid,collection,go,painted,close:async()=>{await browser.close();await new Promise(resolve=>server.close(resolve))}}
}
