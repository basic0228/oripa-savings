<script setup lang="ts">
import LayoutHeading from '../components/LayoutHeading.vue'
import { ApiError } from '../api/mock.js'
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { currentMemberId } from '../api/http.js'
import { ServerSavingsApi } from '../api/server.js'
import type { Scenario, Pack, DailyRewardQuota }  from '../../../../packages/contracts/index.js'
import { api, serverMode, useDemo } from '../stores/demo.js'
import GeoCard from '../components/GeoCard.vue'
import ProbabilitySummary from '../components/ProbabilitySummary.vue'
import PackShowcase from '../components/PackShowcase.vue'
import { userMessage, accountMessage } from '../api/ux-copy.js'
import { useAuth } from '../stores/auth.js'
import {readSavingsPreferences,saveSavingsPreferences} from '../api/savings-preferences.js'
import { loginLocation } from '../api/navigation.js'
import ModalDialog from '../components/ModalDialog.vue'
import {simulationControlsEnabled} from '../api/mode.js'
import SandboxBankPanel from '../components/SandboxBankPanel.vue'
import {packCardsByRarity,cardProbability} from '../api/card-order.js'
import UiIcon from '../components/UiIcon.vue'
const bankMode=ref(false),bankPanel=ref<InstanceType<typeof SandboxBankPanel>>()
function accountSettings(){confirm.value=false;void router.push({path:'/accounts/linked',query:{configure:'savings',returnTo:route.path==='/accounts'?'/oripa':route.fullPath}})}
async function openPack(){if(!openingAvailable.value)return;if(bankMode.value){await bankPanel.value?.openConfirm();return}if(personal.value&&(!source.value||!target.value)){accountSettings();return}await openConfirm()}
const route = useRoute(), router = useRouter(), store = useDemo(), auth = useAuth()
const personal = computed(() => !serverMode || !!auth.member)
const packs = computed(() => store.packs), accounts = computed(() => store.accounts)
const qaIds=ref<string[]>([])
const knownQaIds=computed(()=>new Set(qaIds.value))
const qaSources=computed(()=>accounts.value.filter(a=>knownQaIds.value.has(a.id)&&a.role==='SOURCE'))
const qaTargets=computed(()=>accounts.value.filter(a=>knownQaIds.value.has(a.id)&&a.role==='TARGET'&&a.depositCapability==='ELIGIBLE'))
const qaAvailable=computed(()=>qaSources.value.length>0&&qaTargets.value.length>0)
const openingAvailable=computed(()=>qaAvailable.value||simulationControlsEnabled)
async function loadQaAvailability(){
 if(!(api instanceof ServerSavingsApi)||!currentMemberId())return
 const owner=currentMemberId()
 try{const {data}=await api.qaAccounts();if(!disposed&&owner===currentMemberId())qaIds.value=data.available?data.accountIds:[]}
 catch{if(!disposed&&owner===currentMemberId())qaIds.value=[]}
}
const detail=ref<Pack>(), detailLoading=ref(true), detailReady=ref(false), candidateLimit=ref(12)
let detailRun=0,previewRun=0,disposed=false
let previewFlight:{key:string;promise:Promise<void|false>}|undefined
const pack = computed(() => detail.value?.id===route.params.id?detail.value:(packs.value.find(p => p.id === route.params.id) ?? (route.params.id?undefined:packs.value[0]))!)
const targetKey = serverMode ? currentMemberId() ? `oripa.server.target.v2.${currentMemberId()}` : '' : 'oripa.mock.target'
const savedPreferences=readSavingsPreferences(localStorage,currentMemberId())
const sourceId=ref(serverMode?savedPreferences.mock.source:''),targetId=ref(serverMode?savedPreferences.mock.target:(targetKey?localStorage.getItem(targetKey)??'':''))
const source = computed(() => accounts.value.find(a=>a.id===sourceId.value)!)
const target = computed(() => accounts.value.find(a=>a.id===targetId.value)!)
const accountsOnly = computed(() => route.path === '/accounts')
const submitting=ref(false)
const confirm = ref(false), eligible = ref(false), reason = ref(''), error = ref('')
const dailyRewardQuota=ref<DailyRewardQuota>()
const scenario = ref<Scenario>('SUCCESS')
const candidateCards=computed(()=>pack.value?packCardsByRarity(pack.value):[])
const packDescription=computed(()=>pack.value?.description.replace(/[,，]\s*$/,'.'))
const contextBack=computed(()=>{
 const amount=Number(route.query.amount)
 const query=[1000,5000,10000].includes(amount)?{amount:String(amount)}:{}
 if(route.query.from==='home')return {to:{path:'/',query},label:'홈으로 돌아가기'}
 const catalogOrigin=route.query.origin
 if(route.query.from==='catalog'&&typeof catalogOrigin==='string'&&/^[a-zA-Z0-9-]{1,80}$/.test(catalogOrigin))
   return {to:{path:'/catalog/packs/'+catalogOrigin},label:'공개 팩으로 돌아가기'}
 const series=route.query.series
 if(route.query.from==='series'&&typeof series==='string'&&['springfire','moonharbor','snowfort'].includes(series))
   return {to:{path:'/catalog/series/'+series},label:'원본 시리즈로 돌아가기'}
 return {to:{path:'/oripa',query},label:'팩 목록으로 돌아가기'}
})
const cardChance=(id:string)=>{const value=cardProbability(pack.value,id);return value===undefined?'확인 중':(value*100).toLocaleString('ko-KR',{maximumFractionDigits:6})+'%'}
const money = (n: number) => `${n.toLocaleString('ko-KR')}원`
const payload = () => ({ packId: pack.value.id, packVersionId: pack.value.versionId, sourceAccountId: sourceId.value, targetAccountId: targetId.value, ...(pack.value.catalogPackId?{catalogPackId:pack.value.catalogPackId}:{}),...(pack.value.probabilityVersionId?{probabilityVersionId:pack.value.probabilityVersionId}:{}) })
async function preview() {
  if(!openingAvailable.value || (qaAvailable.value&&(!qaSources.value.some(a=>a.id===sourceId.value)||!qaTargets.value.some(a=>a.id===targetId.value)))) return false
  if(!personal.value || !store.preparationReady || !detailReady.value || !pack.value || !source.value || !target.value) return
  const input=payload(),key=JSON.stringify(input)
  if(previewFlight?.key===key)return previewFlight.promise
  const run=++previewRun,detailVersion=detailRun,owner=currentMemberId()
  error.value=''
  const current=()=>!disposed&&run===previewRun&&detailVersion===detailRun && owner===currentMemberId() && input.packId===pack.value?.id && input.packVersionId===pack.value?.versionId && input.probabilityVersionId===pack.value?.probabilityVersionId && input.sourceAccountId===sourceId.value && input.targetAccountId===targetId.value
  const promise=(async()=>{try {
    const v=(await api.preview(input)).data
    if(!current())return
    if(v.pack.versionId!==input.packVersionId||v.pack.probabilityVersionId!==input.probabilityVersionId){detail.value=v.pack;eligible.value=false;confirm.value=false;error.value='팩 구성이 변경됐어요. 확률을 확인하고 다시 진행해 주세요.';return}
    dailyRewardQuota.value=v.dailyRewardQuota
    eligible.value=v.allowed;reason.value=v.allowed?'':v.reasonCode==='DAILY_REWARD_LIMIT_REACHED'?userMessage({code:v.reasonCode}):accountMessage(v.reason)
  } catch(e){if(current()){eligible.value=false;confirm.value=false;if(e instanceof ApiError&&e.code==='PACK_VERSION_CHANGED'){const reloadRun=detailRun+1,routeId=route.params.id;await loadDetail();if(!disposed&&reloadRun===detailRun&&owner===currentMemberId()&&routeId===route.params.id&&detailReady.value)error.value='팩 구성이 변경됐어요. 새 확률을 확인하고 다시 팩 열기를 눌러 주세요.'}else error.value=userMessage(e)}return false as const}finally{if(run===previewRun)previewFlight=undefined}})()
  previewFlight={key,promise};return promise
}
watch(targetId,()=>{if(!serverMode&&targetKey&&target.value)localStorage.setItem(targetKey,targetId.value)})
watch(()=>accounts.value,()=>{
  if(!accounts.value.length)return
  if(!sourceId.value)sourceId.value=accounts.value.find(a=>a.role==='SOURCE')?.id??''
  if(!targetId.value)targetId.value=accounts.value.find(a=>a.role==='TARGET'&&a.depositCapability==='ELIGIBLE')?.id??''
},{immediate:true,flush:'sync'})
watch([sourceId,targetId,detailReady,()=>pack.value?.versionId,()=>pack.value?.probabilityVersionId,()=>pack.value?.catalogPackId,()=>store.preparationReady],()=>{
  previewRun++;previewFlight=undefined;eligible.value=false;reason.value='';dailyRewardQuota.value=undefined;confirm.value=false;void preview()
},{flush:'sync'})
watch([qaSources,qaTargets],([sources,targets])=>{
 if(!sources.length||!targets.length)return
 if(!sources.some(a=>a.id===sourceId.value))sourceId.value=sources[0].id
 if(!targets.some(a=>a.id===targetId.value))targetId.value=targets[0].id
})
watch([sourceId,targetId],([source,target])=>{
 if(!qaAvailable.value||!qaSources.value.some(a=>a.id===source)||!qaTargets.value.some(a=>a.id===target)||source===target)return
 const owner=currentMemberId();if(!owner)return
 try {const saved=readSavingsPreferences(localStorage,owner);saveSavingsPreferences(localStorage,owner,{...saved,mock:{source,target}})}catch{/* store is optional */}
})
onMounted(async () => {
  void loadQaAvailability()
  if(serverMode&&(accountsOnly.value||route.query.settings==='accounts')){accountSettings();return}
  try {
    if(route.params.id)await Promise.all([loadDetail(),personal.value?store.prepare():Promise.resolve()])
    else {await store.loadCatalog();await Promise.all([loadDetail(),personal.value?store.prepare():Promise.resolve()])}
  } catch (e) { if(!disposed&&!store.preparationError)error.value = userMessage(e) }
})
async function loadDetail(){
  const run=++detailRun;confirm.value=false;detailLoading.value=true;detailReady.value=false;eligible.value=false;candidateLimit.value=12;error.value='';
  try{const id=String(route.params.id??packs.value[0]?.id??'');if(!id)return;const result=(await api.getPack(id,route.params.catalogPackId?String(route.params.catalogPackId):undefined)).data;if(disposed||run!==detailRun)return;detail.value=result;detailReady.value=true}catch(e){if(!disposed&&run===detailRun)error.value=userMessage(e)}finally{if(!disposed&&run===detailRun)detailLoading.value=false}
}
async function reloadSandboxPack(){
  const owner=currentMemberId(),routeId=route.params.id,reloadRun=detailRun+1
  confirm.value=false;eligible.value=false;previewRun++;previewFlight=undefined
  await loadDetail()
  if(!disposed&&reloadRun===detailRun&&owner===currentMemberId()&&routeId===route.params.id&&detailReady.value)error.value='팩 구성이 변경됐어요. 새 확률을 확인하고 다시 팩 열기를 눌러 주세요.'
}
watch(()=>[route.params.id,route.params.catalogPackId],()=>void loadDetail())
async function chooseSource(event:Event){const id=(event.target as HTMLSelectElement).value;if(pack.value&&id)await router.replace({path:'/packs/'+pack.value.id+'/source/'+id,query:route.query})}
async function openConfirm() { if (!openingAvailable.value) return; if (!personal.value) { await router.push(loginLocation(route.fullPath)); return }; if(!detailReady.value||detailLoading.value||!store.preparationReady||store.pending)return;const key=JSON.stringify(payload()),detailVersion=detailRun;const result=await preview();if(result===false||detailVersion!==detailRun||disposed||!store.preparationReady||store.pending||key!==JSON.stringify(payload()))return;confirm.value=true }
function closeConfirm() { if(!store.busy&&!submitting.value) {confirm.value=false} }
async function submitTransfer() {
  if (!openingAvailable.value || !personal.value || submitting.value || store.busy || !eligible.value || store.pending || !store.preparationReady || !detailReady.value || detailLoading.value) {return}
  submitting.value=true
  const owner=currentMemberId(),run=detailRun,input=payload(),routeId=route.params.id
  const current=()=>!disposed&&owner===currentMemberId()&&run===detailRun&&routeId===route.params.id&&input.packId===pack.value?.id&&input.packVersionId===pack.value?.versionId&&input.probabilityVersionId===pack.value?.probabilityVersionId
  try { if(!qaAvailable.value&&simulationControlsEnabled)await api.setScenario(scenario.value); const v=await store.submit(input,qaAvailable.value); if(v&&current()) await router.replace(`/transaction/${v.opening.id}`) }
  catch(e) {
    if(!current())return
    if(e instanceof ApiError && e.code==='PACK_VERSION_CHANGED'){
      confirm.value=false;eligible.value=false;previewRun++;previewFlight=undefined
      const reloadRun=detailRun+1
      await loadDetail()
      if(!disposed&&reloadRun===detailRun&&owner===currentMemberId()&&routeId===route.params.id)error.value=detailReady.value?'팩 구성이 변경됐어요. 새 확률을 확인하고 다시 팩 열기를 눌러 주세요.':error.value
    }else error.value=userMessage(e)
  }finally{submitting.value=false}
}
onBeforeUnmount(()=>{disposed=true;detailRun++;previewRun++;previewFlight=undefined})
</script>
<template>
  <LayoutHeading :title="accountsOnly?'이체 계좌 선택':pack ? (pack.catalogPackName??pack.name) : '팩 상세'" :back="accountsOnly?'/my':contextBack.to" :back-label="accountsOnly?'내 기록으로 돌아가기':contextBack.label"/>
  <section v-if="error && !pack"><p class="alert" role="alert">{{error}}</p></section>
  <div v-if="pack">
    <section v-if="!accountsOnly" class="v16-pack-detail binder-page binding-top" aria-labelledby="layout-page-title">
      <div class="v16-pack-detail-art"><PackShowcase :pack="pack"/><img class="v16-detail-moa" src="/assets/brand/moa.webp" width="58" height="58" alt=""/></div>
      <div class="v16-pack-detail-copy">
       <strong class="v16-price">{{money(pack.amountKrw)}}</strong><span class="v16-detail-card-count"><UiIcon name="collection"/> 카드 {{pack.cardCount??pack.cards.length}}장</span>
      </div>
      <section v-if="(pack.sourcePacks?.length??0)>1" class="reward-source-picker">
       <label>도감 팩 선택<select :value="pack.catalogPackId" @change="chooseSource" :disabled="detailLoading||!detailReady||store.busy||!!store.pending" aria-label="도감 팩 선택"><option v-for="p in pack.sourcePacks" :key="p.id" :value="p.id">{{p.name}}</option></select></label>
      </section>
      <div class="v16-detail-account-block">
       <h2>이체 계좌</h2>
       <div v-if="qaAvailable" class="v16-qa-accounts"><label><span><UiIcon name="accounts"/> 출금 계좌</span><select v-model="sourceId"><option v-for="a in qaSources" :key="a.id" :value="a.id">{{a.label}} · {{a.mask}}</option></select></label><label><span><UiIcon name="savings"/> 수취 계좌</span><select v-model="targetId"><option v-for="a in qaTargets" :key="a.id" :value="a.id" :disabled="a.id===sourceId">{{a.label}} · {{a.mask}}</option></select></label></div>
       <p v-else class="small-note" role="status">계좌 이체를 준비하고 있어요. 팩 구성은 아래에서 볼 수 있어요.</p>
       <button v-if="!openingAvailable&&serverMode&&personal" type="button" class="text-link account-settings-link" @click="accountSettings">저축 계좌 확인</button>
      </div>
      <ProbabilitySummary v-if="detailReady" :pack="pack" collapsible />
      <button v-if="openingAvailable" class="primary pack-open-button" @click="openPack" :disabled="detailLoading||!detailReady||(personal&&(!store.preparationReady||!!store.pending))">{{personal?'이체 정보 확인':'로그인하고 팩 열기'}} <span aria-hidden="true">›</span></button>
      <button v-else class="secondary pack-opening-disabled" type="button" disabled>이체 준비 중</button>
      <RouterLink v-if="store.pending" :to="`/transaction/${store.pending.opening.id}`" class="text-link">진행 기록 이어보기 →</RouterLink>
      <p class="small-note v16-detail-explanation">저축 계좌에 입금이 확인되면 팩을 열 수 있어요.</p>
      <details v-if="packDescription" class="v16-detail-about"><summary>팩 소개</summary><p>{{packDescription}}</p></details>
    </section>
    <p v-if="error" class="alert" role="alert">{{error}}</p><p v-if="detailLoading" role="status">팩 속 카드를 불러오고 있어요.</p>
    <SandboxBankPanel ref="bankPanel" @settings="accountSettings" @stale="reloadSandboxPack" v-if="simulationControlsEnabled&&!qaAvailable&&serverMode&&personal&&!accountsOnly&&detailReady" :pack="pack" :pending="!!store.pending" :preparing="!store.preparationReady" @mode="bankMode=$event" @created="id=>router.replace('/transaction/'+id)"/>
    <div v-if="simulationControlsEnabled&&personal&&!store.preparationReady" class="preparation-status" :role="store.preparationError?'alert':'status'"><p>{{store.preparationError||'계좌와 진행 중인 기록을 확인하고 있어요.'}}</p><button v-if="store.preparationError" class="secondary" :disabled="store.preparationLoading" @click="store.prepare().catch(()=>{})">계좌 다시 불러오기</button></div>
    <section v-if="simulationControlsEnabled && accountsOnly && !bankMode && personal && source && target" class="account-section">
      <div class="section-head"><h2>보내고 받을 체험 계좌</h2></div>
      <div class="account-panel">
        <div class="account-grid"><label class="account-box"><span>보낼 계좌</span><select v-model="sourceId" aria-label="보낼 체험 계좌"><option v-for="a in accounts.filter(a=>a.role==='SOURCE')" :key="a.id" :value="a.id">{{a.label}} · {{a.mask}}</option></select><small>이 계좌에서 모의저축 금액을 보내요.</small></label><label class="account-box"><span>받을 계좌</span><select v-model="targetId" aria-label="받을 체험 계좌"><option v-for="a in accounts.filter(a=>a.role==='TARGET')" :key="a.id" :value="a.id">{{a.label}} · {{a.mask}}</option></select><small>{{target.depositCapability==='ELIGIBLE'?'이 체험 계좌로 받을 수 있어요.':'이 계좌는 받을 수 있는지 확인되지 않았어요.'}}</small></label></div>
        <p v-if="reason" class="alert" role="alert">{{reason}}</p><p class="small-note">실제 은행과 연결되지 않은 체험 계좌예요.</p>
        <p v-if="dailyRewardQuota" class="small-note reward-quota">카드 보상은 회원당 하루 {{dailyRewardQuota.limit}}회 · 오늘 {{dailyRewardQuota.remaining}}회 남았어요.<br>저축 시작일 기준 · 한국 시간 자정에 새로 시작해요.</p>
        <RouterLink v-if="accountsOnly" to="/oripa" class="primary">마음에 드는 팩 고르기 →</RouterLink>

      </div>
    </section>
    <section v-if="!accountsOnly&&detailReady" class="candidate-section" aria-labelledby="candidate-heading">
      <header class="candidate-heading"><div><p class="eyebrow">팩 속 작은 발견</p><h2 id="candidate-heading">이 팩에서 만날 카드</h2><p>{{pack.cards.length}}종 · 높은 등급부터 보여드려요.</p></div><span class="candidate-count">{{Math.min(candidateLimit,candidateCards.length)}} / {{candidateCards.length}}</span></header>
      <div class="collection-grid candidate-grid"><article v-for="card in candidateCards.slice(0,candidateLimit)" :key="card.id" :data-card-id="card.id" :data-rarity="card.rarity"><GeoCard :card="card" compact/><div class="candidate-card-caption"><span class="candidate-rarity">{{card.rarity}}</span><h3>{{card.name}}</h3><p>나올 확률 {{cardChance(card.id)}}</p></div></article></div>
      <button v-if="candidateLimit<candidateCards.length" class="secondary candidate-more" @click="candidateLimit+=24">카드 더 보기 <span>{{candidateCards.length-Math.min(candidateLimit,candidateCards.length)}}장 남음</span><UiIcon name="plus"/></button>
      <p v-if="pack.catalogPackId" class="small-note">이 가상 수집 확률은 실제 상품의 봉입 확률과 달라요.</p>
    </section>
    <ModalDialog v-if="openingAvailable && !bankMode && personal && source && target" v-model:open="confirm" title="이체 정보 확인" labelled-by="confirm-title" :locked="store.busy||submitting" class="confirm-sheet">
      <div class="v16-confirm-hero"><img src="/assets/brand/moa.webp" width="48" height="48" alt=""/><div><p>{{pack.catalogPackName??pack.name}}</p><strong class="confirm-amount">{{money(pack.amountKrw)}}</strong></div></div>
      <dl class="confirm-accounts"><div><dt><UiIcon name="accounts"/> 출금 계좌</dt><dd><strong>{{source.label}}</strong><span>{{source.mask}}</span></dd></div><div><dt><UiIcon name="accounts"/> 수취 계좌</dt><dd><strong>{{target.label}}</strong><span>{{target.mask}}</span></dd></div></dl>
      <button class="text-link account-settings-link" :disabled="store.busy||submitting" @click="accountSettings">계좌 설정 변경</button><p v-if="!qaAvailable" class="mock-notice">모의 송금 · 실제 돈이 이동하지 않습니다</p><p class="small-note">도착이 확인되면 카드 한 장이 저장돼요.</p>
      <details class="confirm-probability"><summary>팩 확률 보기</summary><ProbabilitySummary :pack="pack" /><ul><li v-for="w in pack.weights" :key="w.cardId">{{pack.cards.find(c=>c.id===w.cardId)?.name}} · {{cardChance(w.cardId)}}</li></ul></details>
      <p v-if="dailyRewardQuota" class="small-note reward-quota">카드 보상은 회원당 하루 {{dailyRewardQuota.limit}}회 · 오늘 {{dailyRewardQuota.remaining}}회 남았어요.<br>저축 시작일 기준 · 한국 시간 자정에 새로 시작해요.</p>
      <p v-if="reason" class="alert">{{reason}}</p><p v-if="error" class="alert" role="alert">{{error}}</p>
      <details v-if="simulationControlsEnabled&&!qaAvailable" class="test-controls"><summary>체험 결과 선택</summary><label>어떤 결과를 살펴볼까요?<select v-model="scenario"><option value="SUCCESS">도착 완료</option><option value="FAILED">보내기 실패</option><option value="UNKNOWN">결과 확인 중</option><option value="DEBIT_ONLY">출금만 확인됨</option><option value="GRANT_DELAY">도착 후 카드 준비가 늦어짐</option></select></label><small>체험 결과를 고르는 메뉴예요. 실제 은행과는 연결되지 않아요.</small></details>
      <template #actions>
        <button class="primary confirm-transfer" type="button" :disabled="!eligible||store.busy||submitting||!!store.pending" @click="submitTransfer">{{submitting?'이체 요청 중…':'이체하기'}}</button>
        <button class="secondary confirm-cancel" type="button" :disabled="store.busy||submitting" @click="closeConfirm">취소</button>
      </template>
    </ModalDialog>
  </div>
</template>

<style scoped>.reward-source-picker{margin:28px 0}.reward-source-picker label{display:grid;gap:10px;max-width:600px}.reward-source-picker select{max-width:100%;min-width:0;padding:12px;background:#fff;border:1px solid #c8d2c3;border-radius:8px}.reward-source-picker p{font-size:12px;line-height:1.7;margin-top:10px;color:#66755f}.candidate-section .muted{overflow-wrap:anywhere;white-space:normal}</style>

<style scoped>
.pack-flow-header{display:flex;justify-content:space-between;align-items:center;gap:16px;margin:16px 0 20px}
.pack-flow-header .back-link{display:inline-flex;align-items:center;min-height:44px;margin:0;font-size:14px}
.flow-steps{align-items:center;gap:12px;margin:0;padding:0;font-size:13px;white-space:nowrap}
.flow-steps li{display:flex;align-items:center;gap:8px}
.flow-steps li:not(:last-child)::after{content:'';width:20px;height:1px;background:#d3ddcd;margin-left:6px}
.flow-step-number{display:grid;place-items:center;width:22px;height:22px;flex-shrink:0;border-radius:50%;background:#e8ece3;color:#5b6b5b;font-size:11px;font-weight:600}
.flow-steps [aria-current=step]{color:#314f3d;font-weight:600}.flow-steps [aria-current=step] .flow-step-number{background:#314f3d;color:#fff}
.pack-detail-panel{gap:36px;padding:24px;border:1px solid #dce2d4;border-radius:24px;background:#fbfbf6;box-shadow:0 8px 28px #314f3d04}
.pack-detail-panel .detail-stage{position:relative;isolation:isolate;min-height:320px;border-radius:18px;background:#edf1e6}
.pack-detail-panel .detail-stage::before{content:'';position:absolute;left:50%;top:50%;width:min(248px,80%);aspect-ratio:1;border-radius:50%;background:#dce6cf;transform:translate(-50%,-50%);pointer-events:none;z-index:0}
.pack-detail-panel .detail-stage>*{position:relative;z-index:1}
.detail-category{font-size:12px;font-weight:600;letter-spacing:.04em;color:#5b6b5b}
.pack-detail-panel .detail-copy h1{font-size:clamp(30px,3vw,38px);line-height:1.3;letter-spacing:-1.4px;margin:10px 0 12px}
.pack-detail-panel .detail-copy>p{font-size:14px;line-height:1.85}
.detail-facts{display:flex;flex-wrap:wrap;gap:8px;list-style:none;margin:20px 0;padding:0}
.detail-facts li{display:flex;gap:6px;align-items:center;padding:7px 11px;border-radius:8px;background:#eef1e8;font-size:13px;color:#5b6b5b}.detail-facts strong{font-size:14px;color:#314f3d}
.pack-detail-panel .detail-amount{display:flex;justify-content:space-between;align-items:center;gap:16px;margin:0;padding:16px 18px;border:1px solid #dae2d0;border-radius:12px;background:#eaf0e2}
.pack-detail-panel .detail-amount small{min-width:0;line-height:1.6;color:#52674e}.pack-detail-panel .detail-amount strong{flex-shrink:0;font-size:32px;line-height:1.3;letter-spacing:-1px;color:#253a2e;white-space:nowrap}
.pack-detail-panel .small-note{margin-top:16px!important}.pack-detail-panel .primary{margin-top:18px}
@media(max-width:700px){.pack-flow-header{align-items:flex-start;flex-direction:column;gap:8px;margin:8px 0 20px}.flow-steps{width:100%;justify-content:space-between;gap:8px}.flow-steps li{gap:6px}.flow-steps li:not(:last-child)::after{width:12px;margin-left:4px}.pack-detail-panel{grid-template-columns:minmax(0,1fr);gap:24px;padding:20px}.pack-detail-panel .detail-stage{min-height:296px}}
@media(max-width:540px){.flow-steps{font-size:12px}.flow-step-number{width:20px;height:20px}.flow-steps li:not(:last-child)::after{width:10px;margin-left:2px}.pack-detail-panel{padding:16px;border-radius:20px}.pack-detail-panel .detail-stage{min-height:260px;border-radius:14px}.pack-detail-panel .detail-copy h1{font-size:30px;margin-top:8px}.detail-facts{margin:16px 0}.pack-detail-panel .detail-amount{padding:16px;gap:12px}.pack-detail-panel .detail-amount strong{font-size:30px}}
</style>
<style scoped>
.detail-grid.pack-detail-panel{gap:52px;padding:0;border:0;border-radius:0;box-shadow:none;background:transparent;align-items:center}.pack-detail-panel .detail-stage{min-height:370px;border:1px solid #d9e1df;border-radius:24px;background:radial-gradient(circle at 50% 40%,#f5f7fa,#e7edf4);overflow:hidden}.pack-detail-panel .detail-stage::before{width:min(282px,80%);background:linear-gradient(145deg,#dce6ed,#d5dfec);box-shadow:0 0 0 18px #f9fbfd70;border:1px solid #c7d4df6b}.pack-detail-panel .detail-stage--moon{background:radial-gradient(circle at 50% 40%,#f2f7fa,#e0eaf1)}.pack-detail-panel .detail-stage--snow{background:radial-gradient(circle at 50% 40%,#f8fbfc,#e7eff1)}.pack-detail-panel .detail-copy{padding:10px 0}.detail-category{display:inline-flex;align-items:center;gap:7px;color:#64758a;font-size:12px;font-weight:500;letter-spacing:.04em}.detail-category::before{content:'';width:5px;height:5px;border-radius:50%;background:#8ca0b7}.pack-detail-panel .detail-copy h1{font-size:clamp(31px,3.5vw,43px);line-height:1.3;letter-spacing:-1.8px;margin:14px 0;color:#293b45}.pack-detail-panel .detail-copy>p{font-size:15px;line-height:1.9;max-width:45ch}.detail-facts{gap:0;margin:20px 0 18px}.detail-facts li{padding:0 16px 0 0;background:transparent;border-radius:0;font-size:13px;color:var(--ui-muted)}.detail-facts li+li{border-left:1px solid #ccd5c6;padding-left:16px}.detail-facts strong{font-weight:600}.pack-detail-panel .detail-amount{align-items:baseline;justify-content:flex-start;flex-wrap:wrap;gap:8px 18px;margin:0;padding:20px 0;border:0;border-block:1px solid #d9e1d2;border-radius:0;background:transparent}.pack-detail-panel .detail-amount strong{font-size:36px;letter-spacing:-1.2px;color:#2e4e3b}.pack-detail-panel .detail-amount small{font-size:13px}.pack-detail-panel .small-note{font-size:14px!important;line-height:1.9}.pack-detail-panel .primary{border-radius:12px;min-height:50px;margin-top:20px}.candidate-section{padding:36px 0 0;margin-top:36px;border-top:1px solid #d5ddcd}.candidate-heading{display:flex;align-items:center;justify-content:space-between;gap:18px;margin-bottom:20px}.candidate-heading .eyebrow{font-size:12px;letter-spacing:.06em;color:#718365;margin:0 0 8px}.candidate-heading h2{font-size:26px;letter-spacing:-.8px;line-height:1.4;margin:0 0 8px}.candidate-heading p:last-child{font-size:14px;color:var(--ui-muted);line-height:1.7;margin:0}.candidate-count{flex-shrink:0;font-size:13px;font-variant-numeric:tabular-nums;color:#5b7251;padding:7px 12px;background:#eaf0e1;border-radius:20px}.candidate-section>.probability-summary{padding:18px 22px;margin:0 0 28px;border:1px solid #dbe3d2;border-radius:14px;background:#edf1e7}.candidate-grid{align-items:start;gap:32px 24px}.candidate-grid>article{min-width:0;text-align:left}.candidate-card-caption{padding:14px 3px 0}.candidate-rarity{display:inline-block;font-size:11px;line-height:1.5;letter-spacing:.05em;color:#516846;background:#e8eddf;border:1px solid #d8e1cc;border-radius:5px;padding:2px 6px;margin-bottom:7px}.candidate-card-caption h3{font-size:16px;line-height:1.5;letter-spacing:-.3px;margin:0 0 4px}.candidate-card-caption p{font-size:12px;color:var(--ui-muted);line-height:1.6}.candidate-more{width:100%;gap:12px;margin-top:32px;min-height:52px;border:1px solid #cbd8c0;border-radius:12px;background:#eaf0e2}.candidate-more>span{font-size:12px;font-weight:400;color:#617658}.candidate-more>.ui-icon{width:18px;height:18px;margin-left:2px}@media(max-width:800px){.detail-grid.pack-detail-panel{gap:32px}}@media(max-width:700px){.detail-grid.pack-detail-panel{grid-template-columns:minmax(0,1fr);gap:24px}.pack-detail-panel .detail-stage{min-height:310px}.pack-detail-panel .detail-copy{padding:0}.pack-detail-panel .detail-copy h1{font-size:34px}.candidate-heading h2{font-size:24px}}@media(max-width:540px){.pack-detail-panel .detail-stage{min-height:280px;border-radius:20px}.pack-detail-panel .detail-stage::before{width:min(238px,78%);box-shadow:0 0 0 12px #f9fbfd70}.pack-detail-panel .detail-copy h1{font-size:31px;letter-spacing:-1.2px}.pack-detail-panel .detail-copy>p{font-size:14px}.pack-detail-panel .detail-amount{padding:18px 0;gap:8px 14px}.pack-detail-panel .detail-amount strong{font-size:32px}.candidate-section{padding-top:28px;margin-top:28px}.candidate-heading{gap:12px}.candidate-heading h2{font-size:22px}.candidate-heading .eyebrow{font-size:11px}.candidate-heading p:last-child{font-size:12px}.candidate-count{font-size:12px;padding:6px 10px}.candidate-section>.probability-summary{padding:16px;margin-bottom:24px;font-size:14px}.candidate-grid{gap:28px 16px}.candidate-card-caption{padding-top:12px}.candidate-card-caption h3{font-size:14px}.candidate-card-caption p{font-size:11px}.candidate-rarity{font-size:10px}.candidate-more{margin-top:28px}}@media(max-width:350px){.candidate-heading h2{font-size:20px}.candidate-count{font-size:11px;padding:5px 8px}.candidate-card-caption h3{font-size:13px}}
</style>

<style scoped>.pack-open-button{display:flex;justify-content:space-between;align-items:center;min-height:54px;margin-top:24px;border-radius:14px;padding:14px 22px;font-size:16px}.opening-settings{padding:24px;border:1px solid #d7dfcf;border-radius:18px;background:#f7f9f1;margin:28px 0 0}.opening-settings header{display:flex;align-items:center;justify-content:space-between;gap:20px}.opening-settings h2{margin:6px 0}.opening-settings .secondary{width:auto;margin:0;white-space:nowrap}.opening-settings>p{font-size:14px;line-height:1.8;color:var(--ui-muted)}.account-settings-link{min-height:44px;margin:8px 0 12px;color:var(--ui-brand);background:transparent}.sandbox-picker:has(> .sandbox-confirm:only-child){margin:0}</style>

<style scoped>
.pack-detail-panel .detail-stage{background:linear-gradient(118deg,#f0f2e9,#f8f5ed 61%,#e9edef)!important;border-color:#dce3d6!important}.pack-detail-panel .detail-stage::before,.pack-detail-panel .detail-stage::after{display:none}.pack-detail-panel .detail-copy h1{color:#293431}.detail-category,.pack-detail-panel .detail-copy>p{color:#71806b}.pack-detail-panel .detail-amount{border-color:#dce3d6}.pack-detail-panel .detail-amount strong{color:#425c47}.pack-open-button{background:#425c47}
</style>
