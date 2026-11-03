<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { currentMemberId } from '../api/http.js'
import type { Scenario, Pack }  from '../../../../packages/contracts/index.js'
import { api, serverMode, useDemo } from '../stores/demo.js'
import GeoCard from '../components/GeoCard.vue'
import ProbabilitySummary from '../components/ProbabilitySummary.vue'
import PackCover from '../components/PackCover.vue'
import { userMessage, accountMessage } from '../api/ux-copy.js'
import { useAuth } from '../stores/auth.js'
import { loginLocation } from '../api/navigation.js'
import ModalDialog from '../components/ModalDialog.vue'
import {simulationControlsEnabled} from '../api/mode.js'
const route = useRoute(), router = useRouter(), store = useDemo(), auth = useAuth()
const personal = computed(() => !serverMode || !!auth.member)
const packs = computed(() => store.packs), accounts = computed(() => store.accounts)
const detail=ref<Pack>(), detailLoading=ref(true), detailReady=ref(false), candidateLimit=ref(24)
let detailRun=0
const pack = computed(() => detail.value?.id===route.params.id?detail.value:(packs.value.find(p => p.id === route.params.id) ?? (route.params.id?undefined:packs.value[0]))!)
const targetKey = serverMode ? currentMemberId() ? `oripa.server.target.v2.${currentMemberId()}` : '' : 'oripa.mock.target'
const sourceId = ref(''), targetId = ref(targetKey ? localStorage.getItem(targetKey) ?? '' : '')
const source = computed(() => accounts.value.find(a=>a.id===sourceId.value)!)
const target = computed(() => accounts.value.find(a=>a.id===targetId.value)!)
const accountsOnly = computed(() => route.path === '/accounts')
const submitting=ref(false)
const confirm = ref(false), slider = ref(0), eligible = ref(false), reason = ref(''), error = ref('')
const scenario = ref<Scenario>('SUCCESS')
const accountSection=ref<HTMLElement>(),candidateOpen=ref(false)
const listLocation=computed(()=>({path:'/oripa',query:route.query.amount?{amount:String(route.query.amount)}:{}}))
function showAccounts(){accountSection.value?.scrollIntoView({block:'start',behavior:matchMedia('(prefers-reduced-motion: reduce)').matches?'auto':'smooth'});accountSection.value?.querySelector<HTMLElement>('h2')?.focus({preventScroll:true})}
const cardChance=(id:string)=>((pack.value.weights?.find(w=>w.cardId===id)?.probability??1/pack.value.cards.length)*100).toLocaleString('ko-KR',{maximumFractionDigits:6})+'%'
const money = (n: number) => `${n.toLocaleString('ko-KR')}원`
const payload = () => ({ packId: pack.value.id, packVersionId: pack.value.versionId, sourceAccountId: sourceId.value, targetAccountId: targetId.value, ...(pack.value.catalogPackId?{catalogPackId:pack.value.catalogPackId}:{}),...(pack.value.probabilityVersionId?{probabilityVersionId:pack.value.probabilityVersionId}:{}) })
async function preview() {
  if(!personal.value || !detailReady.value || !pack.value || !sourceId.value || !targetId.value) return
  const input=payload(),run=detailRun,owner=currentMemberId()
  const current=()=>run===detailRun && owner===currentMemberId() && input.packId===pack.value.id && input.packVersionId===pack.value.versionId && input.sourceAccountId===sourceId.value && input.targetAccountId===targetId.value
  try {
    const v=(await api.preview(input)).data
    if(!current())return
    if(v.pack.versionId!==input.packVersionId){detail.value=v.pack;eligible.value=false;confirm.value=false;error.value='팩 구성이 변경됐어요. 확률을 확인하고 다시 진행해 주세요.';return}
    eligible.value=v.allowed;reason.value=v.allowed?'':accountMessage(v.reason)
  } catch(e){if(current()){eligible.value=false;error.value=userMessage(e)}}
}
watch(targetId, () => { if (targetKey) localStorage.setItem(targetKey,targetId.value); void preview() })
watch(sourceId,()=>void preview())
watch(confirm,open=>{if(!open)slider.value=0})
onMounted(async () => {
  try {
    await store.loadCatalog()
    await loadDetail()
    if (!personal.value) return
    sourceId.value = accounts.value.find(a => a.role === 'SOURCE')?.id ?? ''
    if (!accounts.value.some(a => a.id === targetId.value)) targetId.value = accounts.value.find(a => a.role === 'TARGET' && a.depositCapability === 'ELIGIBLE')?.id ?? ''
    await preview()
  } catch (e) { error.value = userMessage(e) }
})
async function loadDetail(){
  const run=++detailRun;confirm.value=false;slider.value=0;detailLoading.value=true;detailReady.value=false;eligible.value=false;candidateLimit.value=24;error.value='';
  try{const id=String(route.params.id??packs.value[0]?.id??'');if(!id)return;const result=(await api.getPack(id,route.params.catalogPackId?String(route.params.catalogPackId):undefined)).data;if(run!==detailRun)return;detail.value=result;detailReady.value=true;await preview()}catch(e){if(run===detailRun)error.value=userMessage(e)}finally{if(run===detailRun)detailLoading.value=false}
}
watch(()=>[route.params.id,route.params.catalogPackId],()=>void loadDetail())
async function chooseSource(event:Event){const id=(event.target as HTMLSelectElement).value;if(pack.value&&id)await router.replace({path:'/packs/'+pack.value.id+'/source/'+id,query:route.query})}
async function openConfirm() { if (!personal.value) { await router.push(loginLocation(route.path)); return }; if(!detailReady.value||detailLoading.value)return; await preview(); if(!eligible.value)return;confirm.value=true; slider.value=0 }
function closeConfirm() { if(!store.busy&&!submitting.value) {confirm.value=false;slider.value=0} }
async function completeSlider() {
  if (!personal.value || slider.value < 100 || submitting.value || store.busy || !eligible.value || store.pending || !detailReady.value || detailLoading.value) {slider.value=0;return}
  submitting.value=true
  try { if(simulationControlsEnabled)await api.setScenario(scenario.value); const v=await store.submit(payload()); if(v) await router.replace(`/transaction/${v.opening.id}`) }
  catch(e) {error.value=userMessage(e);slider.value=0}finally{submitting.value=false}
}
</script>
<template>
  <section v-if="error && !pack"><RouterLink :to="listLocation" class="back-link">← 팩 목록</RouterLink><p class="alert" role="alert">{{error}}</p></section>
  <div v-if="pack">
    <RouterLink :to="accountsOnly ? '/my' : listLocation" class="back-link">← {{accountsOnly?'내 기록':'팩 목록'}}</RouterLink>
    <section v-if="accountsOnly" class="intro"><h1>어디에 차곡차곡 모아볼까요?</h1><p>준비된 체험 계좌만 골라 주세요. 실제 계좌번호는 입력하지 않아요.</p></section>
    <template v-else>
      <ol class="flow-steps" aria-label="모의저축 준비 순서"><li>1. 팩 확인</li><li>2. 계좌 선택</li><li>3. 최종 확인</li></ol>
      <div class="detail-grid">
        <div class="detail-stage" :style="!pack.catalogPackId&&!pack.originalSeriesId?{background:pack.color+'66'}:undefined"><PackCover :pack="pack" /></div>
        <div class="detail-copy"><h1>{{pack.catalogPackName??pack.name}}</h1><p>{{pack.description}}</p><div class="detail-amount"><small>이 팩의 모의저축 금액</small><strong>{{money(pack.amountKrw)}}</strong></div><p class="small-note">도착 확인 후 카드 한 장이 내 컬렉션에 담겨요.<br>{{pack.cards.length}}종 · 같은 카드가 다시 나올 수 있어요.</p><button v-if="personal" class="secondary" @click="showAccounts" :disabled="detailLoading||!detailReady">계좌 선택하기 ↓</button><button v-else class="primary" @click="openConfirm" :disabled="detailLoading||!detailReady">로그인하고 계좌 확인 →</button></div>
      </div>
    </template>
    <section v-if="!accountsOnly && (pack.sourcePacks?.length??0)>1" class="reward-source-picker"><label>어떤 팩을 열어볼까요?<select :value="pack.catalogPackId" @change="chooseSource" :disabled="detailLoading||!detailReady||store.busy||!!store.pending" aria-label="가상 수집 팩 선택"><option v-for="p in pack.sourcePacks" :key="p.id" :value="p.id">{{p.name}}</option></select></label><p>가상 카드 기록이 컬렉션에 담겨요. 실물 상품은 지급되지 않아요.</p></section>
    <p v-if="error" class="alert" role="alert">{{error}}</p><p v-if="detailLoading" role="status">팩 속 카드를 불러오고 있어요.</p>
    <section v-if="personal && source && target" ref="accountSection" class="account-section">
      <div class="section-head"><h2 tabindex="-1">보내고 받을 체험 계좌</h2></div>
      <div class="account-panel">
        <div class="account-grid"><label class="account-box"><span>보낼 계좌</span><select v-model="sourceId" aria-label="보낼 체험 계좌"><option v-for="a in accounts.filter(a=>a.role==='SOURCE')" :key="a.id" :value="a.id">{{a.label}} · {{a.mask}}</option></select><small>이 계좌에서 모의저축 금액을 보내요.</small></label><label class="account-box"><span>받을 계좌</span><select v-model="targetId" aria-label="받을 체험 계좌"><option v-for="a in accounts.filter(a=>a.role==='TARGET')" :key="a.id" :value="a.id">{{a.label}} · {{a.mask}}</option></select><small>{{target.depositCapability==='ELIGIBLE'?'이 체험 계좌로 받을 수 있어요.':'이 계좌는 받을 수 있는지 확인되지 않았어요.'}}</small></label></div>
        <p v-if="reason" class="alert" role="alert">{{reason}}</p><p class="small-note">실제 은행과 연결되지 않은 체험 계좌예요.</p>
        <RouterLink v-if="accountsOnly" to="/oripa" class="primary">마음에 드는 팩 고르기 →</RouterLink>
        <div v-else class="transfer-ready"><div class="transfer-ready__summary"><span>{{pack.name}}</span><strong>{{money(pack.amountKrw)}} <small>모의저축</small></strong></div><button class="primary" @click="openConfirm" :disabled="!!store.pending||detailLoading||!detailReady||!eligible">보낼 금액 확인 →</button><RouterLink v-if="store.pending" :to="`/transaction/${store.pending.opening.id}`" class="text-link">이전 결과 이어보기 →</RouterLink></div>
      </div>
    </section>
    <details v-if="!accountsOnly" class="candidate-section" @toggle="candidateOpen=($event.target as HTMLDetailsElement).open">
      <summary><strong>카드 구성과 정확한 확률 보기</strong><span>{{pack.cards.length}}종 · {{pack.probabilityPolicy==='RARITY_GROUP_V1'?'그룹별 확률':'카드마다 같은 확률'}}</span></summary>
      <template v-if="candidateOpen"><ProbabilitySummary :pack="pack" /><div class="collection-grid"><article v-for="card in pack.cards.slice(0,candidateLimit)" :key="card.id"><GeoCard :card="card" compact/><h3>{{card.name}}</h3><p>{{card.rarity}} · {{cardChance(card.id)}}</p></article></div><button v-if="candidateLimit<pack.cards.length" class="secondary" @click="candidateLimit+=24">후보 카드 더 보기</button><p v-if="pack.catalogPackId" class="small-note">이 가상 수집 확률은 실제 상품의 봉입 확률과 달라요.</p></template>
    </details>
    <ModalDialog v-if="personal && source && target" v-model:open="confirm" :title="pack.catalogPackName??pack.name" labelled-by="confirm-title" :locked="store.busy||submitting" class="confirm-sheet">
      <p class="muted">체험으로 보낼 금액</p><strong class="confirm-amount">{{money(pack.amountKrw)}}</strong>
      <dl class="confirm-accounts"><div><dt>보낼 계좌</dt><dd><strong>{{source.label}}</strong><span>{{source.mask}}</span></dd></div><div><dt>받을 계좌</dt><dd><strong>{{target.label}}</strong><span>{{target.mask}}</span></dd></div></dl>
      <p class="mock-notice">모의 송금 · 실제 돈이 이동하지 않습니다</p><p class="small-note">도착이 확인되면 카드 한 장이 저장돼요.</p>
      <details class="confirm-probability"><summary>확정 전 가상 확률 확인</summary><ProbabilitySummary :pack="pack" /><ul><li v-for="w in pack.weights" :key="w.cardId">{{pack.cards.find(c=>c.id===w.cardId)?.name}} · {{(w.probability*100).toLocaleString('ko-KR',{maximumFractionDigits:6})}}%</li></ul></details>
      <p v-if="reason" class="alert">{{reason}}</p><p v-if="error" class="alert" role="alert">{{error}}</p>
      <details v-if="simulationControlsEnabled" class="test-controls"><summary>체험 결과 선택</summary><label>어떤 결과를 살펴볼까요?<select v-model="scenario"><option value="SUCCESS">도착 완료</option><option value="FAILED">보내기 실패</option><option value="UNKNOWN">결과 확인 중</option><option value="DEBIT_ONLY">출금만 확인됨</option><option value="GRANT_DELAY">도착 후 카드 준비가 늦어짐</option></select></label><small>체험 결과를 고르는 메뉴예요. 실제 은행과는 연결되지 않아요.</small></details>
      <template #actions><div class="slider-wrap" :class="{disabled:!eligible||store.busy||store.pending}"><label for="transfer-slider">{{store.busy?'보내는 중이에요…':'밀어서 체험 송금하기 →'}}</label><input id="transfer-slider" type="range" min="0" max="100" step="1" v-model.number="slider" @change="completeSlider" :disabled="!eligible||store.busy||submitting||!!store.pending" aria-label="밀어서 체험 송금하기" /></div><small class="small-note">중간에 놓으면 보내지 않아요.</small></template>
    </ModalDialog>
  </div>
</template>

<style scoped>.reward-source-picker{margin:28px 0}.reward-source-picker label{display:grid;gap:10px;max-width:600px}.reward-source-picker select{max-width:100%;min-width:0;padding:12px;background:#fff;border:1px solid #c8d2c3;border-radius:8px}.reward-source-picker p{font-size:12px;line-height:1.7;margin-top:10px;color:#66755f}.candidate-section .muted{overflow-wrap:anywhere;white-space:normal}</style>
