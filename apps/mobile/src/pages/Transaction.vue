<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import type { OpeningView } from '../../../../packages/contracts/index.js'
import { api, useDemo } from '../stores/demo.js'
import GeoCard from '../components/GeoCard.vue'
const route=useRoute(), store=useDemo(), view=ref<OpeningView>(), loading=ref(false), error=ref(''), showing=ref(false)
let timer: ReturnType<typeof setTimeout> | undefined
const state=computed(()=>view.value?.opening.status)
const good=computed(()=>['GRANTED','REVEALED'].includes(state.value??''))
const unresolved=computed(()=>state.value==='UNKNOWN')
const titles: Record<string,string> = { REQUESTED:'모의 송금을 접수했어요', PROCESSING:'샘플 적금의 수취를 확인해요', UNKNOWN:'모의 송금 결과를 확인 중이에요', FAILED:'모의 송금이 최종 실패했어요', TRANSFER_SUCCEEDED:'수취 성공, 카드를 기록 중이에요', GRANTED:'저축의 순간이 조각으로 남았어요', REVEALED:'다시 만나는 저축의 조각', REVERSED:'모의 환입이 기록됐어요' }
const title=computed(()=>view.value?.transfer.status==='DEBIT_ONLY'?'출금만 모의 확인된 상태예요':titles[state.value??''] ?? '기존 모의 거래를 확인해요')
async function check() {
  if(loading.value)return;loading.value=true;error.value=''
  try { const id=String(route.params.id); const result=await api.getOpening(id); if(String(route.params.id)!==id)return;view.value=result.data;showing.value ||= result.data.opening.status==='REVEALED';await store.refresh();if(['REQUESTED','PROCESSING','TRANSFER_SUCCEEDED'].includes(result.data.opening.status))timer=setTimeout(check,2000) }
  catch(e){error.value=(e as Error).message}finally{loading.value=false}
}
async function reveal() { if(!good.value)return;view.value=(await api.reveal(String(route.params.id))).data;showing.value=true;await store.refresh() }
async function inject(code:'SUCCESS'|'FAILED'|'RETURNED') {try {await api.injectEvent(String(route.params.id),code);await check()}catch(e){error.value=(e as Error).message} }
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
  } catch(e){error.value=(e as Error).message}
},{immediate:true})
onBeforeUnmount(()=>clearTimeout(timer))
</script>
<template>
  <section class="transaction-page" aria-live="polite"><p class="eyebrow">{{good?'A MOMENT TO KEEP':'MOCK TRANSFER STATUS'}}</p><div class="state-symbol" :class="{success:good,warning:unresolved,failed:state==='FAILED'}">{{good?'✦':unresolved?'…':state==='FAILED'?'×':state==='REVERSED'?'↩':'◌'}}</div><h1>{{title}}</h1><p class="mock-notice">모의 송금 · 실제 돈이 이동하지 않습니다</p><p v-if="store.recovered" class="recovery-note">기존 거래를 복원했습니다. 새 송금을 만들지 않았습니다.</p><p v-if="error" class="alert" role="alert">{{error}}</p>
  <template v-if="view"><strong class="transaction-amount">{{view.opening.amountKrw.toLocaleString('ko-KR')}}원 <small>모의 금액</small></strong><p v-if="unresolved" class="state-explanation">최종 수취가 확인되기 전에는 카드와 모의 저축액에 반영하지 않아요.<br>새 송금은 차단되어 있습니다. 기존 거래 상태만 조회해 주세요.</p><p v-else-if="state==='FAILED'" class="state-explanation">샘플 잔액 부족으로 최종 실패했습니다.<br>카드가 지급되지 않았으며 모의 저축액에 포함되지 않습니다.</p><p v-else-if="state==='TRANSFER_SUCCEEDED'" class="state-explanation">모의 수취는 성공했습니다. 저장된 추첨 결과로 지급을 복구해요.<br>새 송금과 재추첨은 하지 않습니다.</p><p v-else-if="state==='REVERSED'" class="state-explanation">기록은 보존되고 카드 효력은 철회되었습니다.<br>활성 컬렉션과 모의 저축액에서 제외됩니다.</p>
  <div v-if="good && view.grant" class="reveal-stage"><template v-if="!showing"><button class="sealed-pack" @click="reveal" aria-label="저장된 카드 개봉하기"><GeoCard pack /><span>탭해서 모의 팩 열기 ✦</span></button><button class="text-link" @click="reveal">연출 건너뛰고 저장된 결과 보기 →</button><p class="small-note">카드 한 장이 이미 저장됐어요. 개봉은 재추첨하지 않아요.</p></template><template v-else><GeoCard :card="view.grant.card"/><h2>{{view.grant.card.name}}</h2><span class="badge">{{view.grant.card.rarity}} · 모의 카드 · ACTIVE</span><p class="small-note">직접 제작한 기하학 도안 · 획득 1회</p></template></div>
  <div class="transaction-details"><div><span>출금</span><strong>{{view.opening.sourceSnapshot}}</strong></div><div><span>받는 적금</span><strong>{{view.opening.targetSnapshot}}</strong></div><div><span>거래 번호</span><code>{{view.opening.id}}</code></div><div><span>처리 상태</span><code>{{state}} / {{view.transfer.status}}</code></div><div v-if="view.grant"><span>카드 지급</span><code>{{view.grant.status}} · {{view.grant.id.slice(0,8)}}</code></div></div>
  <button v-if="!good" class="primary" :disabled="loading" @click="check">{{loading?'기존 기록 조회 중…':'기존 거래 상태 다시 확인'}}</button>
  <div class="transaction-links"><RouterLink v-if="good" to="/collection" class="primary inline">컬렉션 보기 →</RouterLink><RouterLink v-if="['FAILED','REVERSED'].includes(state??'') || good" to="/oripa" class="secondary inline">다른 팩 보기</RouterLink><RouterLink to="/history" class="text-link">모의 저축 내역 보기</RouterLink></div>
  <details v-if="unresolved||good" class="test-controls"><summary>시연용 상태 이벤트 (실제 금융 응답 아님)</summary><div class="event-buttons"><button v-if="unresolved" @click="inject('SUCCESS')">기존 건 수취 성공 확정</button><button v-if="state==='UNKNOWN' && view.transfer.status!=='DEBIT_ONLY'" @click="inject('FAILED')">기존 건 최종 실패 확정</button><button v-if="good" @click="inject('RETURNED')">기존 건 최종 환입</button></div></details>
  </template><button v-else-if="error" @click="check" class="primary">기존 기록 다시 확인</button></section>
</template>
