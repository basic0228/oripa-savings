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
const route = useRoute(), router = useRouter(), store = useDemo(), auth = useAuth()
const personal = computed(() => !serverMode || !!auth.member)
const packs = computed(() => store.packs), accounts = computed(() => store.accounts)
const detail=ref<Pack>(), detailLoading=ref(true), detailReady=ref(false), candidateLimit=ref(24)
let detailRun=0
const pack = computed(() => detail.value?.id===route.params.id?detail.value:(packs.value.find(p => p.id === route.params.id) ?? packs.value[0]!))
const targetKey = serverMode ? currentMemberId() ? `oripa.server.target.v2.${currentMemberId()}` : '' : 'oripa.mock.target'
const sourceId = ref(''), targetId = ref(targetKey ? localStorage.getItem(targetKey) ?? '' : '')
const source = computed(() => accounts.value.find(a=>a.id===sourceId.value)!)
const target = computed(() => accounts.value.find(a=>a.id===targetId.value)!)
const accountsOnly = computed(() => route.path === '/accounts')
const submitting=ref(false)
const confirm = ref(false), slider = ref(0), eligible = ref(false), reason = ref(''), error = ref('')
const scenario = ref<Scenario>('SUCCESS')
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
async function chooseSource(event:Event){const id=(event.target as HTMLSelectElement).value;if(pack.value&&id)await router.replace('/packs/'+pack.value.id+'/source/'+id)}
async function openConfirm() { if (!personal.value) { await router.push(loginLocation(route.path)); return }; if(!detailReady.value||detailLoading.value)return; await preview(); if(!eligible.value)return;confirm.value=true; slider.value=0 }
function closeConfirm() { if(!store.busy) {confirm.value=false;slider.value=0} }
async function completeSlider() {
  if (!personal.value || slider.value < 100 || submitting.value || store.busy || !eligible.value || store.pending || !detailReady.value || detailLoading.value) {slider.value=0;return}
  submitting.value=true
  try { await api.setScenario(scenario.value); const v=await store.submit(payload()); if(v) await router.replace(`/transaction/${v.opening.id}`) }
  catch(e) {error.value=userMessage(e);slider.value=0}finally{submitting.value=false}
}
</script>
<template>
  <p v-if="error && !pack" class="alert">{{error}}</p>
  <div v-if="pack">
  <RouterLink :to="accountsOnly ? '/my' : '/oripa'" class="back-link">← {{accountsOnly?'내 기록':'팩 목록'}}</RouterLink>
  <section v-if="accountsOnly" class="intro"><h1>어디에 차곡차곡 모아볼까요?</h1><p>준비된 체험 계좌만 골라 주세요. 실제 계좌번호는 입력하지 않아요.</p></section>
  <div v-else class="detail-grid"><div class="detail-stage" :style="!pack.catalogPackId?{background:pack.color+'66'}:undefined"><PackCover :pack="pack" /></div><div class="detail-copy"><h1>{{pack.catalogPackName??pack.name}}</h1><p>{{pack.description}}</p><div class="detail-amount"><small>체험으로 보낼 금액</small><strong>{{money(pack.amountKrw)}}</strong></div><p class="small-note">도착이 확인되면,<br>카드 한 장이 내 컬렉션에 담겨요.</p><button class="primary" @click="openConfirm" :disabled="!!store.pending||detailLoading||!detailReady">보낼 금액 확인 →</button><RouterLink v-if="store.pending" :to="`/transaction/${store.pending.opening.id}`" class="text-link">이전 결과 이어보기 →</RouterLink></div></div>
  <section v-if="!accountsOnly && pack.originalSeriesId" class="original-amount-picker"><h2>모의저축 금액 선택</h2><div class="chips"><RouterLink v-for="plan in packs.filter(p=>p.originalSeriesId===pack.originalSeriesId).sort((a,b)=>a.amountKrw-b.amountKrw)" :key="plan.id" :to="`/packs/${plan.id}`" class="secondary inline" :aria-current="plan.id===pack.id?'page':undefined">{{money(plan.amountKrw)}}</RouterLink></div><p class="small-note">모든 금액에서 한 장 · 50종 각각 2%예요. 금액을 높여도 지급 수량과 확률은 같아요.</p></section>
  <section v-if="!accountsOnly && pack.sourcePacks?.length" class="reward-source-picker"><label>어떤 팩을 열어볼까요?<select :value="pack.catalogPackId" @change="chooseSource" :disabled="detailLoading||!detailReady||store.busy||!!store.pending" aria-label="가상 수집 팩 선택"><option v-for="p in pack.sourcePacks" :key="p.id" :value="p.id">{{p.name}}</option></select></label><p>가상 카드 기록이 컬렉션에 담겨요. 실물 상품은 지급되지 않아요.</p></section>
  <p v-if="error" class="alert" role="alert">{{error}}</p><p v-if="detailLoading" role="status">팩 속 카드를 불러오고 있어요.</p>
  <section v-if="personal && source && target" class="account-section"><div class="section-head"><h2>보내고 받을 체험 계좌</h2></div><div class="account-grid"><label class="account-box"><span>보낼 계좌</span><select v-model="sourceId" aria-label="보낼 체험 계좌"><option v-for="a in accounts.filter(a=>a.role==='SOURCE')" :key="a.id" :value="a.id">{{a.label}} · {{a.mask}}</option></select></label><label class="account-box"><span>받을 계좌</span><select v-model="targetId" aria-label="받을 체험 계좌"><option v-for="a in accounts.filter(a=>a.role==='TARGET')" :key="a.id" :value="a.id">{{a.label}} · {{a.mask}}</option></select><small>{{target.depositCapability==='ELIGIBLE'?'이 체험 계좌로 받을 수 있어요.':'이 계좌는 받을 수 있는지 확인되지 않았어요.'}}</small></label></div><p v-if="reason" class="alert" role="alert">{{reason}}</p><p class="small-note">실제 은행과 연결되지 않은 체험 계좌예요.</p><RouterLink v-if="accountsOnly" to="/oripa" class="primary inline">마음에 드는 팩 고르기 →</RouterLink></section>
  <section v-if="!accountsOnly" class="candidate-section"><div class="section-head"><h2>어떤 조각을 만나게 될까요?</h2><span class="muted">{{pack.cards.length}}종 · {{pack.probabilityPolicy==='RARITY_GROUP_V1'?'그룹별 확률 적용':'카드마다 같은 확률'}}</span></div><ProbabilitySummary :pack="pack" /><div class="collection-grid"><article v-for="card in pack.cards.slice(0,candidateLimit)" :key="card.id"><GeoCard :card="card" compact/><h3>{{card.name}}</h3><p>{{card.rarity}} · {{cardChance(card.id)}}</p></article></div><button v-if="candidateLimit<pack.cards.length" class="secondary" @click="candidateLimit+=24">후보 카드 더 보기</button><p v-if="pack.catalogPackId" class="small-note">이 가상 수집 확률은 실제 상품의 봉입 확률과 달라요.</p></section>
  <div v-if="confirm && personal && source && target" class="scrim" @click.self="closeConfirm"><section role="dialog" aria-modal="true" aria-labelledby="confirm-title" class="confirm-sheet"><button class="close" @click="closeConfirm" :disabled="store.busy" aria-label="송금 확인 닫기">×</button><h2 id="confirm-title">{{pack.catalogPackName??pack.name}}</h2><p>체험으로 보낼 금액</p><h1>{{money(pack.amountKrw)}}</h1><div class="transfer-accounts"><div><small>보낼 계좌</small><strong>{{source.label}}</strong><span>{{source.mask}}</span></div><span>↓</span><div><small>받을 계좌</small><strong>{{target.label}}</strong><span>{{target.mask}}</span></div></div><p class="mock-notice">모의 송금 · 실제 돈이 이동하지 않습니다</p><details><summary>확정 전 가상 확률 확인</summary><ProbabilitySummary :pack="pack" /><ul><li v-for="w in pack.weights" :key="w.cardId">{{pack.cards.find(c=>c.id===w.cardId)?.name}} · {{(w.probability*100).toLocaleString('ko-KR',{maximumFractionDigits:6})}}%</li></ul></details><p v-if="reason" class="alert">{{reason}}</p><p v-if="error" class="alert" role="alert">{{error}}</p><details class="test-controls"><summary>체험 결과 선택</summary><label>어떤 결과를 살펴볼까요?<select v-model="scenario"><option value="SUCCESS">도착 완료</option><option value="FAILED">보내기 실패</option><option value="UNKNOWN">결과 확인 중</option><option value="DEBIT_ONLY">출금만 확인됨</option><option value="GRANT_DELAY">도착 후 카드 준비가 늦어짐</option></select></label><small>체험 결과를 고르는 메뉴예요. 실제 은행과는 연결되지 않아요.</small></details><div class="slider-wrap" :class="{disabled:!eligible||store.busy||store.pending}"><label for="transfer-slider">{{store.busy?'보내는 중이에요…':'밀어서 체험 송금하기 →'}}</label><input id="transfer-slider" type="range" min="0" max="100" step="1" v-model.number="slider" @change="completeSlider" :disabled="!eligible||store.busy||submitting||!!store.pending" aria-label="밀어서 체험 송금하기" /></div><small class="small-note">중간에 놓으면 보내지 않아요.</small></section></div>
  </div>
</template>

<style scoped>.original-amount-picker{margin:28px 0}.original-amount-picker h2{font-size:18px;margin-bottom:12px}.original-amount-picker a[aria-current=page]{background:#36543c;color:#fff}.reward-source-picker{margin:28px 0}.reward-source-picker label{display:grid;gap:10px;max-width:600px}.reward-source-picker select{max-width:100%;min-width:0;padding:12px;background:#fff;border:1px solid #c8d2c3;border-radius:8px}.reward-source-picker p{font-size:12px;line-height:1.7;margin-top:10px;color:#66755f}.candidate-section .muted{overflow-wrap:anywhere;white-space:normal}</style>
