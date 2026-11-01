<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { currentMemberId } from '../api/http.js'
import type { Scenario } from '../../../../packages/contracts/index.js'
import { api, serverMode, useDemo } from '../stores/demo.js'
import GeoCard from '../components/GeoCard.vue'
import { userMessage, accountMessage } from '../api/ux-copy.js'
import { useAuth } from '../stores/auth.js'
import { loginLocation } from '../api/navigation.js'
const route = useRoute(), router = useRouter(), store = useDemo(), auth = useAuth()
const personal = computed(() => !serverMode || !!auth.member)
const packs = computed(() => store.packs), accounts = computed(() => store.accounts)
const pack = computed(() => packs.value.find(p => p.id === route.params.id) ?? packs.value[0]!)
const targetKey = serverMode ? currentMemberId() ? `oripa.server.target.v2.${currentMemberId()}` : '' : 'oripa.mock.target'
const sourceId = ref(''), targetId = ref(targetKey ? localStorage.getItem(targetKey) ?? '' : '')
const source = computed(() => accounts.value.find(a=>a.id===sourceId.value)!)
const target = computed(() => accounts.value.find(a=>a.id===targetId.value)!)
const accountsOnly = computed(() => route.path === '/accounts')
const confirm = ref(false), slider = ref(0), eligible = ref(false), reason = ref(''), error = ref('')
const scenario = ref<Scenario>('SUCCESS')
const money = (n: number) => `${n.toLocaleString('ko-KR')}원`
const payload = () => ({ packId: pack.value.id, packVersionId: pack.value.versionId, sourceAccountId: sourceId.value, targetAccountId: targetId.value })
async function preview() { if(!personal.value || !pack.value || !sourceId.value || !targetId.value) return; try { const v = (await api.preview(payload())).data; eligible.value=v.allowed; reason.value=v.allowed ? '' : accountMessage(v.reason); } catch(e) {eligible.value=false; error.value=userMessage(e)} }
watch(targetId, () => { if (targetKey) localStorage.setItem(targetKey,targetId.value); void preview() })
onMounted(async () => {
  try {
    await store.loadCatalog()
    if (!personal.value) return
    sourceId.value = accounts.value.find(a => a.role === 'SOURCE')?.id ?? ''
    if (!accounts.value.some(a => a.id === targetId.value)) targetId.value = accounts.value.find(a => a.role === 'TARGET' && a.depositCapability === 'ELIGIBLE')?.id ?? ''
    await preview()
  } catch (e) { error.value = userMessage(e) }
})
async function openConfirm() { if (!personal.value) { await router.push(loginLocation(route.path)); return }; await preview(); confirm.value=true; slider.value=0 }
function closeConfirm() { if(!store.busy) {confirm.value=false;slider.value=0} }
async function completeSlider() {
  if (!personal.value || slider.value < 100 || store.busy || !eligible.value || store.pending) {slider.value=0;return}
  try { await api.setScenario(scenario.value); const v=await store.submit(payload()); if(v) await router.replace(`/transaction/${v.opening.id}`) }
  catch(e) {error.value=userMessage(e);slider.value=0}
}
</script>
<template>
  <p v-if="error && !pack" class="alert">{{error}}</p>
  <div v-if="pack">
  <RouterLink :to="accountsOnly ? '/my' : '/oripa'" class="back-link">← {{accountsOnly?'내 기록':'팩 목록'}}</RouterLink>
  <section v-if="accountsOnly" class="intro"><h1>어디에 차곡차곡 모아볼까요?</h1><p>준비된 체험 계좌만 골라 주세요. 실제 계좌번호는 입력하지 않아요.</p></section>
  <div v-else class="detail-grid"><div class="detail-stage" :style="{background:pack.color+'66'}"><GeoCard pack :color="pack.color" /></div><div class="detail-copy"><h1>{{pack.name}}</h1><p>{{pack.description}}</p><div class="detail-amount"><small>체험으로 보낼 금액</small><strong>{{money(pack.amountKrw)}}</strong></div><p class="small-note">도착이 확인되면,<br>카드 한 장이 내 컬렉션에 담겨요.</p><button class="primary" @click="openConfirm" :disabled="!!store.pending">보낼 금액 확인 →</button><RouterLink v-if="store.pending" :to="`/transaction/${store.pending.opening.id}`" class="text-link">이전 결과 이어보기 →</RouterLink></div></div>
  <section v-if="personal && source && target" class="account-section"><div class="section-head"><h2>보내고 받을 체험 계좌</h2></div><div class="account-grid"><label class="account-box"><span>보낼 계좌</span><select v-model="sourceId" aria-label="보낼 체험 계좌"><option v-for="a in accounts.filter(a=>a.role==='SOURCE')" :key="a.id" :value="a.id">{{a.label}} · {{a.mask}}</option></select></label><label class="account-box"><span>받을 계좌</span><select v-model="targetId" aria-label="받을 체험 계좌"><option v-for="a in accounts.filter(a=>a.role==='TARGET')" :key="a.id" :value="a.id">{{a.label}} · {{a.mask}}</option></select><small>{{target.depositCapability==='ELIGIBLE'?'이 체험 계좌로 받을 수 있어요.':'이 계좌는 받을 수 있는지 확인되지 않았어요.'}}</small></label></div><p v-if="reason" class="alert" role="alert">{{reason}}</p><p class="small-note">실제 은행과 연결되지 않은 체험 계좌예요.</p><RouterLink v-if="accountsOnly" to="/oripa" class="primary inline">마음에 드는 팩 고르기 →</RouterLink></section>
  <section v-if="!accountsOnly" class="candidate-section"><div class="section-head"><h2>어떤 조각을 만나게 될까요?</h2><span class="muted">체험용 카드 3종 · 각각 1/3</span></div><div class="collection-grid"><article v-for="card in pack.cards" :key="card.id"><GeoCard :card="card" compact/><h3>{{card.name}}</h3><p>{{card.rarity}}</p></article></div></section>
  <div v-if="confirm && personal && source && target" class="scrim" @click.self="closeConfirm"><section role="dialog" aria-modal="true" aria-labelledby="confirm-title" class="confirm-sheet"><button class="close" @click="closeConfirm" :disabled="store.busy" aria-label="송금 확인 닫기">×</button><h2 id="confirm-title">{{pack.name}}</h2><p>체험으로 보낼 금액</p><h1>{{money(pack.amountKrw)}}</h1><div class="transfer-accounts"><div><small>보낼 계좌</small><strong>{{source.label}}</strong><span>{{source.mask}}</span></div><span>↓</span><div><small>받을 계좌</small><strong>{{target.label}}</strong><span>{{target.mask}}</span></div></div><p class="mock-notice">모의 송금 · 실제 돈이 이동하지 않습니다</p><p v-if="reason" class="alert">{{reason}}</p><p v-if="error" class="alert" role="alert">{{error}}</p><details class="test-controls"><summary>체험 결과 선택</summary><label>어떤 결과를 살펴볼까요?<select v-model="scenario"><option value="SUCCESS">도착 완료</option><option value="FAILED">보내기 실패</option><option value="UNKNOWN">결과 확인 중</option><option value="DEBIT_ONLY">출금만 확인됨</option><option value="GRANT_DELAY">도착 후 카드 준비가 늦어짐</option></select></label><small>체험 결과를 고르는 메뉴예요. 실제 은행과는 연결되지 않아요.</small></details><div class="slider-wrap" :class="{disabled:!eligible||store.busy||store.pending}"><label for="transfer-slider">{{store.busy?'보내는 중이에요…':'밀어서 체험 송금하기 →'}}</label><input id="transfer-slider" type="range" min="0" max="100" step="1" v-model.number="slider" @change="completeSlider" :disabled="!eligible||store.busy||!!store.pending" aria-label="밀어서 체험 송금하기" /></div><small class="small-note">중간에 놓으면 보내지 않아요.</small></section></div>
  </div>
</template>
