<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { packs } from '../api/fixtures.js'
import GeoCard from '../components/GeoCard.vue'
import { useDemo } from '../stores/demo.js'
import { kstMonth, summary } from '../api/mock.js'
const store = useDemo(), route = useRoute()
const money = (n: number) => `${n.toLocaleString('ko-KR')}원`
const filter = ref(0), rarity = ref('전체'), historyStatus = ref('전체')
const month = ref(kstMonth(new Date().toISOString()))
const visiblePacks = computed(() => packs.filter(p => !filter.value || p.amountKrw === filter.value))
const visibleCollection = computed(() => store.collection.filter(c => rarity.value === '전체' || c.card.rarity === rarity.value))
const history = computed(() => store.history.filter(v => kstMonth(v.opening.createdAt) === month.value && (historyStatus.value === '전체' || v.opening.status === historyStatus.value)))
const statusLabel: Record<string,string> = { REQUESTED:'접수', PROCESSING:'처리 중', UNKNOWN:'결과 미확정', DEBIT_ONLY:'출금만 확인', FAILED:'최종 실패', TRANSFER_SUCCEEDED:'카드 확인 중', GRANTED:'수취 성공', REVEALED:'수취 성공', REVERSED:'환입' }
onMounted(() => store.refresh().catch(e => store.error = e.message))
</script>
<template>
  <div v-if="store.error" class="alert" role="alert">{{ store.error }}</div>
  <RouterLink v-if="store.pending" :to="`/transaction/${store.pending.opening.id}`" class="pending-strip">확인 중인 모의 송금이 있어요 <span>기존 상태 보기 →</span></RouterLink>
  <template v-if="route.path === '/'">
    <section class="intro"><p class="eyebrow">COLLECT YOUR SAVING MOMENTS</p><h1>작은 저축이,<br>나만의 컬렉션으로.</h1><p>오늘의 한 걸음을 특별한 조각으로 모아보세요.</p></section>
    <section class="home-grid">
      <RouterLink :to="`/packs/${packs[0].id}`" class="hero-panel"><div class="hero-copy"><span class="pill">첫 번째 모의 저축</span><h2>작은 시작,<br>반짝이는 발견.</h2><p>직접 만든 기하학 카드 3종 중 한 장</p><strong>1,000원 <span>모의 저축</span></strong><span class="round-arrow">↗</span></div><div class="hero-art"><GeoCard pack /></div><span class="panel-number">01 — THE BEGINNING</span></RouterLink>
      <aside class="summary-panel"><span class="eyebrow">MY SAVINGS</span><p>이번 달 모의 저축액</p><h2>{{ money(store.monthly) }}</h2><p class="muted">수취 성공이 확인된 모의 기록만 모았어요.</p><RouterLink to="/history" class="text-link">모의 저축 내역 보기 ↗</RouterLink><div class="mini-orbit">✦</div><small>실제 적금 잔액이 아닌 시연 합계입니다.</small></aside>
    </section>
    <section class="section-head"><div><p class="eyebrow">FIND YOUR PACE</p><h2>오늘은 얼마를 모아볼까요?</h2></div><RouterLink to="/oripa">모든 팩 보기 ↗</RouterLink></section>
    <div class="amount-links"><RouterLink v-for="p in packs" :key="p.id" :to="`/packs/${p.id}`"><span class="amount-symbol" :style="{background:p.color}">◇</span><div><small>{{ p.name }}</small><strong>{{ money(p.amountKrw) }}</strong></div><span>↗</span></RouterLink></div>
    <section class="recent"><div class="section-head"><h2>최근 발견한 조각</h2><RouterLink to="/collection">컬렉션 ↗</RouterLink></div><div v-if="!store.collection.length" class="empty">아직 모은 카드가 없어요.<br><small>첫 모의 송금이 성공하면 카드 한 장을 만날 수 있어요.</small></div><div v-else class="collection-grid"><div v-for="c in store.collection.slice(0,3)" :key="c.card.id"><GeoCard :card="c.card" compact /><h3>{{ c.card.name }} <small>×{{c.count}}</small></h3></div></div></section>
  </template>
  <template v-else-if="route.path === '/oripa'">
    <section class="intro"><p class="eyebrow">ORIPA PACKS</p><h1>오늘의 저축을 골라요.</h1><p>모든 금액과 카드는 시연용 모의 데이터입니다.</p></section>
    <div class="chips" aria-label="모의 송금액 필터"><button v-for="amount in [0,1000,5000,10000]" :key="amount" :class="{active:filter===amount}" @click="filter=amount">{{ amount ? money(amount) : '전체' }}</button></div>
    <div class="pack-grid"><RouterLink v-for="p in visiblePacks" :key="p.id" :to="`/packs/${p.id}`" class="pack-item"><div class="pack-stage" :style="{background:p.color+'55'}"><GeoCard pack :color="p.color" compact /></div><p class="eyebrow">ORIGINAL GEOMETRY</p><h2>{{ p.name }} <span>↗</span></h2><p>{{p.description}}</p><strong>{{money(p.amountKrw)}} <small>모의 송금</small></strong></RouterLink></div>
  </template>
  <template v-else-if="route.path === '/my'">
    <section class="intro"><p class="eyebrow">MY LITTLE ARCHIVE</p><h1>차곡차곡 쌓인 순간들.</h1></section>
    <section class="my-summary"><p>이 앱으로 모은 모의 저축액</p><h1>{{money(store.total)}}</h1><span>이번 달 {{money(store.monthly)}} · 한국 시간 기준</span><small>실제 계좌 전체 잔액이 아닙니다.</small></section>
    <div class="my-links"><RouterLink to="/history"><span>↗</span>모의 저축 내역 <b>{{store.history.length}}건 →</b></RouterLink><RouterLink to="/collection"><span>◇</span>카드 컬렉션 <b>{{store.collection.reduce((n,c)=>n+c.count,0)}}장 →</b></RouterLink><RouterLink to="/accounts"><span>▤</span>가상 계좌 선택 <b>샘플만 사용 →</b></RouterLink></div>
    <p class="small-note">모의 기록은 현재 브라우저에 저장됩니다. 기기 간 동기화와 실제 본인 인증은 제공하지 않습니다.</p>
  </template>
  <template v-else-if="route.path === '/collection'">
    <section class="intro"><p class="eyebrow">ORIGINAL COLLECTION</p><h1>나만의 작은 전시실.</h1><p>{{store.collection.length}}종 · {{store.collection.reduce((n,c)=>n+c.count,0)}}장 · 모의 수집 기록</p></section>
    <div class="chips"><button v-for="r in ['전체','N','R','SR']" :key="r" :class="{active:rarity===r}" @click="rarity=r">{{r}}</button></div>
    <div v-if="!visibleCollection.length" class="empty">이 조건에 맞는 카드가 없어요.<br><RouterLink to="/oripa">모의 팩 살펴보기 →</RouterLink></div>
    <div v-else class="collection-grid"><article v-for="c in visibleCollection" :key="c.card.id"><GeoCard :card="c.card" /><h3>{{c.card.name}} <small>×{{c.count}}</small></h3><p>{{c.card.rarity}} · 직접 제작 가상 도안</p><RouterLink to="/history">획득 내역 보기 →</RouterLink></article></div>
  </template>
  <template v-else-if="route.path === '/history'">
    <section class="intro"><p class="eyebrow">MOCK SAVINGS HISTORY</p><h1>한 걸음씩 모은 기록.</h1><p>실패·미확정·환입은 모의 저축액에서 제외해요.</p></section>
    <div class="history-controls"><label>월 <input type="month" v-model="month" /></label><label>상태 <select v-model="historyStatus"><option>전체</option><option v-for="(label,key) in statusLabel" :key="key" :value="key">{{label}} ({{key}})</option></select></label><strong>{{money(summary(store.history,month))}}</strong></div>
    <div v-if="!history.length" class="empty">이달의 모의 기록이 없습니다. 0건</div>
    <RouterLink v-for="v in history" :key="v.opening.id" :to="`/transaction/${v.opening.id}`" class="history-row"><div><span class="badge" :class="v.opening.status.toLowerCase()">{{statusLabel[v.opening.status]}}</span><h3>{{v.opening.packName}}</h3><small>{{new Date(v.opening.createdAt).toLocaleString('ko-KR',{timeZone:'Asia/Seoul'})}} KST</small><small>{{v.opening.targetSnapshot}}</small></div><strong>{{money(v.opening.amountKrw)}} →</strong></RouterLink>
  </template>
</template>
