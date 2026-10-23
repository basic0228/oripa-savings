<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type { Scenario } from '../../../../packages/contracts/index.js'
import { accounts, packs } from '../api/fixtures.js'
import { api, useDemo } from '../stores/demo.js'
import GeoCard from '../components/GeoCard.vue'
const route = useRoute(), router = useRouter(), store = useDemo()
const pack = computed(() => packs.find(p => p.id === route.params.id) ?? packs[0]!)
const sourceId = ref(accounts[0]!.id), targetId = ref(localStorage.getItem('oripa.mock.target') ?? accounts[1]!.id)
const source = computed(() => accounts.find(a=>a.id===sourceId.value)!)
const target = computed(() => accounts.find(a=>a.id===targetId.value)!)
const accountsOnly = computed(() => route.path === '/accounts')
const confirm = ref(false), slider = ref(0), eligible = ref(false), reason = ref(''), error = ref('')
const scenario = ref<Scenario>('SUCCESS')
const money = (n: number) => `${n.toLocaleString('ko-KR')}원`
const payload = () => ({ packId: pack.value.id, packVersionId: pack.value.versionId, sourceAccountId: sourceId.value, targetAccountId: targetId.value })
async function preview() { try { const v = (await api.preview(payload())).data; eligible.value=v.allowed; reason.value=v.reason ?? ''; } catch(e) {eligible.value=false; error.value=(e as Error).message} }
watch(targetId, () => { localStorage.setItem('oripa.mock.target',targetId.value); void preview() })
onMounted(preview)
async function openConfirm() { await preview(); confirm.value=true; slider.value=0 }
function closeConfirm() { if(!store.busy) {confirm.value=false;slider.value=0} }
async function completeSlider() {
  if (slider.value < 100 || store.busy || !eligible.value || store.pending) {slider.value=0;return}
  try { api.setScenario(scenario.value); const v=await store.submit(payload()); if(v) await router.replace(`/transaction/${v.opening.id}`) }
  catch(e) {error.value=(e as Error).message;slider.value=0}
}
</script>
<template>
  <RouterLink :to="accountsOnly ? '/my' : '/oripa'" class="back-link">← {{accountsOnly?'마이':'팩 목록'}}</RouterLink>
  <section v-if="accountsOnly" class="intro"><p class="eyebrow">SAMPLE ACCOUNTS ONLY</p><h1>가상 계좌를 선택해요.</h1><p>실제 계좌번호·개인정보 입력 없이 샘플로 체험합니다.</p></section>
  <div v-else class="detail-grid"><div class="detail-stage" :style="{background:pack.color+'66'}"><GeoCard pack :color="pack.color" /></div><div class="detail-copy"><p class="eyebrow">ORIGINAL GEOMETRY / MOCK PACK</p><h1>{{pack.name}}</h1><p>{{pack.description}}</p><div class="detail-amount"><small>이번 모의 송금액</small><strong>{{money(pack.amountKrw)}}</strong></div><p class="small-note">샘플 적금의 수취 성공이 확인되면,<br>직접 만든 기하학 카드 한 장이 기록돼요.</p><button class="primary" @click="openConfirm" :disabled="!!store.pending">모의 송금 정보 확인 →</button><RouterLink v-if="store.pending" :to="`/transaction/${store.pending.opening.id}`" class="text-link">진행 중인 거래 확인 →</RouterLink></div></div>
  <section class="account-section"><div class="section-head"><h2>모의 송금에 사용할 계좌</h2><span class="pill">가상 데이터</span></div><div class="account-grid"><label class="account-box"><span>출금 계좌</span><select v-model="sourceId" aria-label="출금 가상 계좌"><option v-for="a in accounts.filter(a=>a.role==='SOURCE')" :key="a.id" :value="a.id">{{a.label}} · {{a.mask}}</option></select><small>DEMAND · 샘플 본인 확인·동의 유효</small></label><label class="account-box"><span>받는 적금 계좌</span><select v-model="targetId" aria-label="받는 가상 계좌"><option v-for="a in accounts.filter(a=>a.role==='TARGET')" :key="a.id" :value="a.id">{{a.label}} · {{a.mask}}</option></select><small>FREE_INSTALLMENT_SAVINGS · 수취 {{target.depositCapability==='ELIGIBLE'?'모의 확인':'미확인'}}</small></label></div><p v-if="reason" class="alert" role="alert">{{reason}}</p><p class="small-note">계좌 분류와 수취 가능 여부는 별개입니다. 실제 적금의 납입 가능성은 검증하지 않았습니다.</p><RouterLink v-if="accountsOnly" to="/oripa" class="primary inline">팩 고르러 가기 →</RouterLink></section>
  <section v-if="!accountsOnly" class="candidate-section"><div class="section-head"><h2>이 팩에서 만나는 조각들</h2><span class="muted">시연용 동일 가중치 · 각 1/3</span></div><div class="collection-grid"><article v-for="card in pack.cards" :key="card.id"><GeoCard :card="card" compact/><h3>{{card.name}}</h3><p>{{card.rarity}} · 모의 도안</p></article></div></section>
  <div v-if="confirm" class="scrim" @click.self="closeConfirm"><section role="dialog" aria-modal="true" aria-labelledby="confirm-title" class="confirm-sheet"><button class="close" @click="closeConfirm" :disabled="store.busy" aria-label="송금 확인 닫기">×</button><p class="eyebrow">MOCK TRANSFER REVIEW</p><h2 id="confirm-title">{{pack.name}}</h2><p>이번 모의 송금액</p><h1>{{money(pack.amountKrw)}}</h1><div class="transfer-accounts"><div><small>출금 계좌</small><strong>{{source.label}}</strong><span>{{source.mask}}</span></div><span>↓</span><div><small>받는 적금 계좌</small><strong>{{target.label}}</strong><span>{{target.mask}}</span></div></div><p class="mock-notice">모의 송금 · 실제 돈이 이동하지 않습니다</p><p v-if="reason" class="alert">{{reason}}</p><p v-if="error" class="alert" role="alert">{{error}}</p><details class="test-controls"><summary>모의 테스트 시나리오</summary><label>다음 가상 거래 결과<select v-model="scenario"><option value="SUCCESS">수취 성공</option><option value="FAILED">최종 실패</option><option value="UNKNOWN">결과 미확정</option><option value="DEBIT_ONLY">출금만 모의 확인</option><option value="GRANT_DELAY">수취 성공 후 카드 지급 지연</option></select></label><small>실제 금융사 응답을 의미하지 않습니다.</small></details><div class="slider-wrap" :class="{disabled:!eligible||store.busy||store.pending}"><label for="transfer-slider">{{store.busy?'같은 모의 거래 접수 중…':'끝까지 밀어서 모의 송금하기 →'}}</label><input id="transfer-slider" type="range" min="0" max="100" step="1" v-model.number="slider" @change="completeSlider" :disabled="!eligible||store.busy||!!store.pending" aria-label="끝까지 밀어서 모의 송금하기" /></div><small class="small-note">중간에 놓거나 닫으면 거래가 생성되지 않습니다. 키보드 End로 완료할 수 있습니다.</small></section></div>
</template>
