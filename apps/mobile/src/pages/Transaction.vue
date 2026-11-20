<script setup lang="ts">
import LayoutHeading from '../components/LayoutHeading.vue'
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import type { OpeningView } from '../../../../packages/contracts/index.js'
import { api, useDemo } from '../stores/demo.js'
import PackUnwrap from '../components/PackUnwrap.vue'
import ActionGroup from '../components/ActionGroup.vue'
import UiIcon from '../components/UiIcon.vue'
import {simulationControlsEnabled} from '../api/mode.js'
import { userMessage, statusText } from '../api/ux-copy.js'
import {stopSandboxBank} from '../api/bank-sandbox.js'
const route=useRoute(), store=useDemo(), view=ref<OpeningView>(), loading=ref(false), error=ref(''), showing=ref(false), revealing=ref(false)
let timer: ReturnType<typeof setTimeout> | undefined
let animationTimer: ReturnType<typeof setTimeout> | undefined,finishAnimation:(()=>void)|undefined,revealRun=0,disposed=false
const openingAnimation=ref(false), receiptTitle=ref<InstanceType<typeof LayoutHeading>>()
function cancelReveal(){revealRun++;clearTimeout(animationTimer);finishAnimation?.();finishAnimation=undefined;openingAnimation.value=false;revealing.value=false}
const state=computed(()=>view.value?.opening.status)
const good=computed(()=>['GRANTED','REVEALED'].includes(state.value??'')&&view.value?.transfer.status==='SUCCEEDED'&&view.value.grant?.status==='ACTIVE')
const awaitingReveal=computed(()=>good.value&&!!view.value?.grant&&!showing.value)
const unresolved=computed(()=>state.value==='UNKNOWN')
const bankTest=computed(()=>view.value?.opening.executionMode==='KFTC_SANDBOX'),stopping=ref(false)
const bankLeg=(status:string)=>({NEW:'대기',STARTED:'결과 확인 중',UNKNOWN:'결과 확인 중',SUCCEEDED:'성공',FAILED:'실패'}[status]??'확인 중')
const titles: Record<string,string> = { CREATED:'보낼 준비를 하고 있어요', REQUESTED:'이체 요청을 접수했어요', PROCESSING:'잘 도착했는지 확인하고 있어요', UNKNOWN:'도착했는지 확인하고 있어요', FAILED:'이번에는 보내지 못했어요', TRANSFER_SUCCEEDED:'도착했어요. 카드를 담고 있어요', GRANTED:'이번 기록이 카드로 남았어요', REVEALED:'내 컬렉션에 담긴 한 조각', REVERSED:'이 기록은 되돌려졌어요' }
const transferSteps=computed(()=>{
 const record=view.value
 if(!record)return []
 const status=record.transfer.status,opening=record.opening
 const test=opening.bankTest
 const label=(type:'withdrawal'|'deposit')=>{
  if(test)return bankLeg(type==='withdrawal'?test.withdrawalStatus:test.depositStatus)
  if(status==='REVERSED'||opening.status==='REVERSED')return '반환됨'
  if(status==='SUCCEEDED'||(status==='DEBIT_ONLY'&&type==='withdrawal'))return '확인 완료'
  if(status==='FAILED')return type==='withdrawal'?'확인되지 않음':'미완료'
  if(status==='DEBIT_ONLY'||opening.status==='UNKNOWN')return '확인 중'
  return '처리 대기'
 }
 const card=record.grant?.status==='ACTIVE'?'준비 완료':record.grant?.status==='REVOKED'?'보관 제외':status==='SUCCEEDED'?'준비 중':'입금 확인 대기'
 return [{name:'출금 확인',value:label('withdrawal')},{name:'입금 확인',value:label('deposit')},{name:'카드 준비',value:card}]
})
const confirmedAt=computed(()=>{
 const raw=view.value?.opening.transferSucceededAt
 if(!raw)return null
 const date=new Date(raw)
 return Number.isNaN(date.valueOf())?null:new Intl.DateTimeFormat('ko-KR',{timeZone:'Asia/Seoul',dateStyle:'medium',timeStyle:'short'}).format(date)
})
const title=computed(()=>bankTest.value&&view.value?.opening.bankTest?.stopped?'이체 테스트를 중단했어요':bankTest.value&&state.value==='REQUESTED'?'은행 이체 테스트를 접수했어요':view.value?.transfer.status==='DEBIT_ONLY'?'보낸 쪽만 확인됐어요':titles[state.value??''] ?? '이어서 결과를 확인해요')
async function stopTest(){if(!simulationControlsEnabled||stopping.value||!bankTest.value||!unresolved.value||!view.value?.opening.bankTest?.canStop)return;stopping.value=true;try{const id=String(route.params.id),result=await stopSandboxBank(id);if(String(route.params.id)===id)view.value=result;await store.refresh()}catch(e){error.value=userMessage(e)}finally{stopping.value=false}}
async function check() {
  if(loading.value)return;loading.value=true;error.value=''
  try { const id=String(route.params.id),run=revealRun; const result=await api.getOpening(id); if(String(route.params.id)!==id||run!==revealRun)return;view.value=result.data;if(!revealing.value)showing.value ||= result.data.opening.status==='REVEALED';await store.refresh();if(['CREATED','REQUESTED','PROCESSING','TRANSFER_SUCCEEDED'].includes(result.data.opening.status)||(result.data.opening.executionMode==='KFTC_SANDBOX'&&result.data.opening.status==='UNKNOWN'))timer=setTimeout(check,2000) }
  catch(e){error.value=userMessage(e)}finally{loading.value=false}
}
async function reveal() {
 if(!good.value||revealing.value||showing.value)return
 const run=++revealRun,id=String(route.params.id),trigger=document.activeElement;revealing.value=true;error.value=''
 const current=()=>!disposed&&run===revealRun&&id===String(route.params.id)
 try{
  const result=(await api.reveal(id)).data;if(!current())return
  view.value=result;openingAnimation.value=true
  const duration=window.matchMedia('(prefers-reduced-motion: reduce)').matches?0:700
  if(duration)await new Promise<void>(resolve=>{finishAnimation=resolve;animationTimer=setTimeout(resolve,duration)})
  if(!current())return
  finishAnimation=undefined;openingAnimation.value=false;showing.value=true
  await nextTick();if(current()&&(document.activeElement===trigger||document.activeElement===document.body))receiptTitle.value?.focus()
  await store.refresh()
 }catch(e){if(current()){error.value=userMessage(e);openingAnimation.value=false}}finally{if(current())revealing.value=false}
}
async function inject(code:'SUCCESS'|'FAILED'|'RETURNED') {if(!simulationControlsEnabled)return;try {await api.injectEvent(String(route.params.id),code);await check()}catch(e){error.value=userMessage(e)} }
watch(()=>route.params.id,async()=>{
  clearTimeout(timer);cancelReveal();view.value=undefined;showing.value=false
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
onBeforeUnmount(()=>{disposed=true;clearTimeout(timer);cancelReveal()})
</script>
<template>
  <LayoutHeading ref="receiptTitle" :title="good ? (showing ? '카드 획득' : openingAnimation ? '팩을 열고 있어요' : '팩 개봉') : title" back="/history" back-label="저축 기록으로 돌아가기"/>
  <section class="transaction-page" :class="{'transaction-page--unopened':awaitingReveal}" :data-transaction-stage="good ? (showing ? 'receipt' : openingAnimation ? 'reveal' : 'sealed') : 'status'" aria-live="polite">
  <article class="v16-transaction-paper binder-page">
  <span class="v16-transaction-rings" aria-hidden="true"><i></i><i></i></span>
  <header class="v16-transaction-header"><div class="state-symbol" :class="{success:good,warning:unresolved,failed:state==='FAILED'}">{{good?'✦':unresolved?'…':state==='FAILED'?'×':state==='REVERSED'?'↩':'◌'}}</div>
  <p v-if="good && !showing" class="v16-transfer-confirmed"><UiIcon name="check"/>이체 완료</p></header><p v-if="store.recovered" class="recovery-note">전에 보낸 기록을 이어서 보고 있어요. 다시 보낸 건 아니에요.</p><p v-if="error" class="alert" role="alert">{{error}}</p>
  <template v-if="view"><p v-if="bankTest" class="bank-test-caption">금융결제원 이체 테스트 · 실제 돈은 이동하지 않아요</p><p v-if="bankTest&&view.opening.bankTest?.recipientStatus&&view.opening.bankTest.recipientStatus!=='NOT_REQUIRED'" class="bank-test-recipient">받을 계좌 확인 · {{view.opening.bankTest.recipientStatus==='CONFIRMED'?'확인됨':'확인 대기'}}</p><ol v-if="!good" class="v16-transfer-steps" aria-label="이체 및 카드 준비 진행 상태"><li v-for="step in transferSteps" :key="step.name"><span>{{step.name}}</span><strong>{{step.value}}</strong></li></ol><p v-if="confirmedAt && !good" class="small-note">입금 성공 확인: {{confirmedAt}} (한국 시간)</p><strong v-if="!good" class="transaction-amount">{{view.opening.amountKrw.toLocaleString('ko-KR')}}원 <small>이체 금액</small></strong><p v-if="unresolved" class="state-explanation">다시 보내지 말고 결과만 확인해 주세요. 입금이 확인되면 카드와 저축 기록에 반영돼요.</p><p v-else-if="state==='FAILED'" class="state-explanation">카드는 추가되지 않았고, 저축 기록에도 더하지 않았어요.</p><p v-else-if="state==='TRANSFER_SUCCEEDED'" class="state-explanation">도착은 확인됐어요. 카드 준비가 끝나면 보여드릴게요.<br>다시 보내지 않아도 돼요.</p><p v-else-if="state==='REVERSED'" class="state-explanation">저축 기록 합계에서 빠지고, 받은 카드가 있다면 컬렉션에서도 제외돼요.<br>보낸 기록은 그대로 남아요.</p>
  <div v-if="good && view.grant" class="reveal-stage"><PackUnwrap :opening="view.opening" :card="view.grant.card" :phase="showing?'revealed':openingAnimation?'opening':revealing?'waiting':'closed'" @open="reveal"/><template v-if="showing"><h2>{{view.grant.card.name}}</h2><p v-if="view.grant.collectorPoints" class="badge">+{{view.grant.collectorPoints}} 포인트</p><p v-if="view.grant.card.virtualOnly" class="small-note">가상 수집 카드 · 실물 상품은 지급되지 않아요.</p><span class="badge">{{view.grant.card.rarity}} · 내 컬렉션에 보관 중</span></template></div>
  <ActionGroup class="transaction-links">
    <template v-if="!awaitingReveal" #primary>
      <RouterLink v-if="good && showing" to="/collection" class="primary">내 컬렉션으로 →</RouterLink>

      <RouterLink v-else-if="state==='FAILED'" to="/oripa" class="primary">다른 팩 보기 →</RouterLink>
      <RouterLink v-else-if="state==='REVERSED'" to="/history" class="primary">내 저축 기록 보기 →</RouterLink>
      <button v-else-if="!good" class="primary" :disabled="loading" @click="check">{{loading?'결과 확인 중…':'결과 다시 확인하기'}}</button>
    </template>
    <template #secondary>
      <button v-if="simulationControlsEnabled&&bankTest&&unresolved&&view?.opening.bankTest?.canStop" class="secondary" :disabled="stopping" @click="stopTest">{{stopping?'중단하는 중…':'이체 테스트 중단'}}</button>
      <RouterLink v-if="good" :to="showing?'/oripa':'/collection'" class="secondary">{{showing?'다른 팩 보기':'내 컬렉션 보기'}}</RouterLink>
      <RouterLink v-if="state==='REVERSED'" to="/oripa" class="secondary">다른 팩 보기</RouterLink>
      <RouterLink v-else to="/history" class="secondary">내 저축 기록 보기</RouterLink>
    </template>
  </ActionGroup>
  <component :is="good ? 'details' : 'div'" class="v16-transaction-detail-panel">
  <summary v-if="good">이체 내역</summary>
  <div class="transaction-details"><div><span>보낸 계좌</span><strong>{{view.opening.sourceSnapshot}}</strong></div><div><span>받을 계좌</span><strong>{{view.opening.targetSnapshot}}</strong></div><div><span>보낸 결과</span><code :data-opening-status="state" :data-transfer-status="view.transfer.status">{{statusText(view.transfer.status==='DEBIT_ONLY' ? view.transfer.status : state)}}</code></div><div v-if="view.grant"><span>내 카드</span><code :data-grant-status="view.grant.status">{{statusText(view.grant.status)}}</code></div></div>
  <p v-if="good && confirmedAt" class="small-note">입금 성공 확인: {{confirmedAt}} (한국 시간)</p></component>
  <details v-if="simulationControlsEnabled && !bankTest && (unresolved||good)" class="test-controls"><summary>체험 결과 바꿔보기 · 실제 은행 미연결</summary><div class="event-buttons"><button v-if="unresolved" @click="inject('SUCCESS')">이 기록을 도착 완료로 바꾸기</button><button v-if="state==='UNKNOWN' && view.transfer.status!=='DEBIT_ONLY'" @click="inject('FAILED')">이 기록을 보내기 실패로 바꾸기</button><button v-if="good" @click="inject('RETURNED')">이 기록 되돌리기 · 카드도 제외돼요</button></div></details>
  </template><button v-else-if="error" @click="check" class="primary">결과 다시 확인하기</button></article></section>
</template>



<style scoped>
.bank-test-caption{font-size:13px;line-height:1.8;color:#4b6740;background:#e8efdd;border-radius:12px;padding:12px 16px;margin:16px 0}.bank-test-progress{display:grid;grid-template-columns:1fr 1fr;gap:12px;margin:20px 0}.bank-test-progress>span{display:grid;gap:8px;font-size:13px;color:#5b6b5b;border:1px solid #d2dcc7;background:#f9fbf3;border-radius:12px;padding:16px}.bank-test-progress strong{font-size:16px;color:#314f3d}
</style>

<style scoped>.bank-test-recipient{font-size:13px;color:#48653b;margin:16px 0}</style>
