<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import type { OpeningView } from '../../../../packages/contracts/index.js'
import { api, useDemo } from '../stores/demo.js'
import GeoCard from '../components/GeoCard.vue'
import PackArtwork from '../components/PackArtwork.vue'
import OriginalPackCover from '../components/OriginalPackCover.vue'
import ActionGroup from '../components/ActionGroup.vue'
import {simulationControlsEnabled} from '../api/mode.js'
import { userMessage, statusText } from '../api/ux-copy.js'
import {stopSandboxBank} from '../api/bank-sandbox.js'
const route=useRoute(), store=useDemo(), view=ref<OpeningView>(), loading=ref(false), error=ref(''), showing=ref(false), revealing=ref(false)
let timer: ReturnType<typeof setTimeout> | undefined
const state=computed(()=>view.value?.opening.status)
const good=computed(()=>['GRANTED','REVEALED'].includes(state.value??''))
const awaitingReveal=computed(()=>good.value&&!!view.value?.grant&&!showing.value)
const unresolved=computed(()=>state.value==='UNKNOWN')
const bankTest=computed(()=>view.value?.opening.executionMode==='KFTC_SANDBOX'),stopping=ref(false)
const bankLeg=(status:string)=>({NEW:'대기',STARTED:'결과 확인 중',UNKNOWN:'결과 확인 중',SUCCEEDED:'성공',FAILED:'실패'}[status]??'확인 중')
const titles: Record<string,string> = { CREATED:'보낼 준비를 하고 있어요', REQUESTED:'체험 송금을 접수했어요', PROCESSING:'잘 도착했는지 확인하고 있어요', UNKNOWN:'도착했는지 확인하고 있어요', FAILED:'이번에는 보내지 못했어요', TRANSFER_SUCCEEDED:'도착했어요. 카드를 담고 있어요', GRANTED:'이번 기록이 카드로 남았어요', REVEALED:'내 컬렉션에 담긴 한 조각', REVERSED:'이 기록은 되돌려졌어요' }
const title=computed(()=>bankTest.value&&view.value?.opening.bankTest?.stopped?'이체 테스트를 중단했어요':bankTest.value&&state.value==='REQUESTED'?'은행 이체 테스트를 접수했어요':view.value?.transfer.status==='DEBIT_ONLY'?'보낸 쪽만 확인됐어요':titles[state.value??''] ?? '이어서 결과를 확인해요')
async function stopTest(){if(stopping.value||!bankTest.value||!unresolved.value)return;stopping.value=true;try{const id=String(route.params.id),result=await stopSandboxBank(id);if(String(route.params.id)===id)view.value=result;await store.refresh()}catch(e){error.value=userMessage(e)}finally{stopping.value=false}}
async function check() {
  if(loading.value)return;loading.value=true;error.value=''
  try { const id=String(route.params.id); const result=await api.getOpening(id); if(String(route.params.id)!==id)return;view.value=result.data;showing.value ||= result.data.opening.status==='REVEALED';await store.refresh();if(['CREATED','REQUESTED','PROCESSING','TRANSFER_SUCCEEDED'].includes(result.data.opening.status)||(result.data.opening.executionMode==='KFTC_SANDBOX'&&result.data.opening.status==='UNKNOWN'))timer=setTimeout(check,2000) }
  catch(e){error.value=userMessage(e)}finally{loading.value=false}
}
async function reveal() { if(!good.value||revealing.value||showing.value)return;revealing.value=true;error.value='';const id=String(route.params.id);try{const result=(await api.reveal(id)).data;if(id!==String(route.params.id))return;view.value=result;showing.value=true;await store.refresh()}catch(e){error.value=userMessage(e)}finally{revealing.value=false} }
async function inject(code:'SUCCESS'|'FAILED'|'RETURNED') {if(!simulationControlsEnabled)return;try {await api.injectEvent(String(route.params.id),code);await check()}catch(e){error.value=userMessage(e)} }
watch(()=>route.params.id,async()=>{
  clearTimeout(timer);view.value=undefined;showing.value=false
  try {
    const id=String(route.params.id)
    const saved=(await api.listHistory()).data.find(v=>v.opening.id===id)
    if(String(route.params.id)!==id)return
    view.value=saved
    if(saved?.opening.status==='REVEALED')showing.value=true
    if(saved?.opening.status==='PROCESSING')timer=setTimeout(check,2000)
    else void check()
  } catch(e){error.value=userMessage(e)}
},{immediate:true})
onBeforeUnmount(()=>clearTimeout(timer))
</script>
<template>
  <section class="transaction-page" :class="{'transaction-page--unopened':awaitingReveal}" aria-live="polite"><div class="state-symbol" :class="{success:good,warning:unresolved,failed:state==='FAILED'}">{{good?'✦':unresolved?'…':state==='FAILED'?'×':state==='REVERSED'?'↩':'◌'}}</div><h1>{{title}}</h1><p v-if="store.recovered" class="recovery-note">전에 보낸 기록을 이어서 보고 있어요. 다시 보낸 건 아니에요.</p><p v-if="error" class="alert" role="alert">{{error}}</p>
  <template v-if="view"><p v-if="bankTest" class="bank-test-caption">금융결제원 이체 테스트 · 실제 돈은 이동하지 않아요</p><p v-if="bankTest&&view.opening.bankTest?.recipientStatus&&view.opening.bankTest.recipientStatus!=='NOT_REQUIRED'" class="bank-test-recipient">받을 계좌 확인 · {{view.opening.bankTest.recipientStatus==='CONFIRMED'?'확인됨':'확인 대기'}}</p><div v-if="bankTest&&view.opening.bankTest" class="bank-test-progress" aria-label="은행 이체 테스트 진행"><span>출금 테스트 <strong>{{bankLeg(view.opening.bankTest.withdrawalStatus)}}</strong></span><span>입금 테스트 <strong>{{bankLeg(view.opening.bankTest.depositStatus)}}</strong></span></div><strong class="transaction-amount">{{view.opening.amountKrw.toLocaleString('ko-KR')}}원 <small>체험 금액</small></strong><p v-if="unresolved" class="state-explanation">처리 결과를 확인하고 있어요. 다시 보내지 않아도 돼요.<br>도착이 확인되기 전에는 카드와 모의 저축액에 반영하지 않아요. 결과만 다시 확인해 주세요.</p><p v-else-if="state==='FAILED'" class="state-explanation">카드는 추가되지 않았고, 모의 저축액에도 더하지 않았어요.</p><p v-else-if="state==='TRANSFER_SUCCEEDED'" class="state-explanation">도착은 확인됐어요. 카드 준비가 끝나면 보여드릴게요.<br>다시 보내지 않아도 돼요.</p><p v-else-if="state==='REVERSED'" class="state-explanation">모의 저축액에서 빠지고, 받은 카드가 있다면 컬렉션에서도 제외돼요.<br>보낸 기록은 그대로 남아요.</p>
  <div v-if="good && view.grant" class="reveal-stage"><template v-if="!showing"><button class="sealed-pack" @click="reveal" :disabled="revealing" aria-label="내 카드 열어보기"><OriginalPackCover v-if="view.opening.originalSeriesId" :series-id="view.opening.originalSeriesId" :image-url="view.opening.originalPackImageUrl" :name="view.opening.packName" variant="sealed"/><PackArtwork v-else-if="view.opening.catalogPackId" :image-url="view.opening.catalogPackImageUrl" :name="view.opening.packName" variant="sealed"/><GeoCard v-else pack /><span>내 조각 만나보기 ✦</span></button></template><template v-else><GeoCard :card="view.grant.card"/><h2>{{view.grant.card.name}}</h2><p v-if="view.grant.card.virtualOnly" class="small-note">가상 수집 카드 · 실물 상품은 지급되지 않아요.</p><span class="badge">{{view.grant.card.rarity}} · 내 컬렉션에 보관 중</span></template></div>
  <div class="transaction-details"><div><span>보낸 계좌</span><strong>{{view.opening.sourceSnapshot}}</strong></div><div><span>받을 계좌</span><strong>{{view.opening.targetSnapshot}}</strong></div><div><span>보낸 결과</span><code :data-opening-status="state" :data-transfer-status="view.transfer.status">{{statusText(view.transfer.status==='DEBIT_ONLY' ? view.transfer.status : state)}}</code></div><div v-if="view.grant"><span>내 카드</span><code :data-grant-status="view.grant.status">{{statusText(view.grant.status)}}</code></div></div>
  <ActionGroup class="transaction-links">
    <template #primary>
      <RouterLink v-if="good && showing" to="/collection" class="primary">내 컬렉션으로 →</RouterLink>
      <button v-else-if="good && view.grant" class="primary" :disabled="revealing" @click="reveal">{{revealing?'카드를 열고 있어요…':'내 카드 열어보기'}}</button>
      <RouterLink v-else-if="state==='FAILED'" to="/oripa" class="primary">다른 팩 보기 →</RouterLink>
      <RouterLink v-else-if="state==='REVERSED'" to="/history" class="primary">내 저축 기록 보기 →</RouterLink>
      <button v-else class="primary" :disabled="loading" @click="check">{{loading?'결과 확인 중…':'결과 다시 확인하기'}}</button>
    </template>
    <template #secondary>
      <button v-if="bankTest&&unresolved" class="secondary" :disabled="stopping" @click="stopTest">{{stopping?'중단하는 중…':'이체 테스트 중단'}}</button>
      <RouterLink v-if="good" :to="showing?'/oripa':'/collection'" class="secondary">{{showing?'다른 팩 보기':'내 컬렉션 보기'}}</RouterLink>
      <RouterLink v-if="state==='REVERSED'" to="/oripa" class="secondary">다른 팩 보기</RouterLink>
      <RouterLink v-else to="/history" class="secondary">내 저축 기록 보기</RouterLink>
    </template>
  </ActionGroup>
  <details v-if="simulationControlsEnabled && !bankTest && (unresolved||good)" class="test-controls"><summary>체험 결과 바꿔보기 · 실제 은행 미연결</summary><div class="event-buttons"><button v-if="unresolved" @click="inject('SUCCESS')">이 기록을 도착 완료로 바꾸기</button><button v-if="state==='UNKNOWN' && view.transfer.status!=='DEBIT_ONLY'" @click="inject('FAILED')">이 기록을 보내기 실패로 바꾸기</button><button v-if="good" @click="inject('RETURNED')">이 기록 되돌리기 · 카드도 제외돼요</button></div></details>
  </template><button v-else-if="error" @click="check" class="primary">결과 다시 확인하기</button></section>
</template>

<style scoped>
.transaction-page--unopened .reveal-stage{position:relative;isolation:isolate}
.transaction-page--unopened .reveal-stage::before{content:'';position:absolute;left:50%;top:145px;width:min(310px,100%);height:280px;border-radius:50%;background:radial-gradient(ellipse,#e5edb9c2 0,#dce8c36b 48%,transparent 72%);filter:blur(10px);transform:translate(-50%,-50%);animation:pack-glow 3.2s ease-in-out infinite;pointer-events:none;z-index:-1}
.transaction-page--unopened .sealed-pack:not(:disabled) :deep(.pack-artwork),.transaction-page--unopened .sealed-pack:not(:disabled) :deep(.geo-card){animation:pack-bob 2.8s ease-in-out infinite}
@keyframes pack-bob{0%,100%{transform:translateY(0)}50%{transform:translateY(-6px)}}
@keyframes pack-glow{0%,100%{opacity:.45}50%{opacity:1}}
@media(max-width:540px){.transaction-page--unopened .reveal-stage::before{top:128px;height:250px}}
@media(prefers-reduced-motion:reduce){.transaction-page--unopened .reveal-stage::before,.transaction-page--unopened .sealed-pack:not(:disabled) :deep(.pack-artwork),.transaction-page--unopened .sealed-pack:not(:disabled) :deep(.geo-card){animation:none}}
</style>

<style scoped>
.bank-test-caption{font-size:13px;line-height:1.8;color:#4b6740;background:#e8efdd;border-radius:12px;padding:12px 16px;margin:16px 0}.bank-test-progress{display:grid;grid-template-columns:1fr 1fr;gap:12px;margin:20px 0}.bank-test-progress>span{display:grid;gap:8px;font-size:13px;color:#5b6b5b;border:1px solid #d2dcc7;background:#f9fbf3;border-radius:12px;padding:16px}.bank-test-progress strong{font-size:16px;color:#314f3d}
</style>

<style scoped>.bank-test-recipient{font-size:13px;color:#48653b;margin:16px 0}</style>
