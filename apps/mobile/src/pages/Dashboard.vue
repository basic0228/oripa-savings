<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import GeoCard from '../components/GeoCard.vue'
import CollectionUpgrade from '../components/CollectionUpgrade.vue'
import PackCover from '../components/PackCover.vue'
import FirstPackPreview from '../components/FirstPackPreview.vue'
import { userMessage, statusText } from '../api/ux-copy.js'
import { serverMode, useDemo } from '../stores/demo.js'
import { kstMonth, summary } from '../api/mock.js'
import { useAuth } from '../stores/auth.js'
import { loginLocation } from '../api/navigation.js'
import {originalSavingAmounts} from '../data/original-series.js'
import OriginalSeriesShelf from '../components/OriginalSeriesShelf.vue'
const store = useDemo(), route = useRoute(), auth = useAuth()
const personal = computed(() => !serverMode || !!auth.member)
const packs = computed(() => store.packs.filter(p=>!p.originalSeriesId||p.amountKrw===originalSavingAmounts[p.originalSeriesId]).sort((a,b)=>a.amountKrw-b.amountKrw||Number(!!b.originalSeriesId)-Number(!!a.originalSeriesId)||a.name.localeCompare(b.name)))
const accountsUnavailable = computed(() => personal.value && (!store.accounts.some(a => a.role === 'SOURCE') || !store.accounts.some(a => a.role === 'TARGET' && a.depositCapability === 'ELIGIBLE')))
const preparationPath = computed(() => !accountsUnavailable.value && packs.value[0] ? `/packs/${packs.value[0].id}` : '/oripa')
const money = (n: number) => `${n.toLocaleString('ko-KR')}원`
const filter = ref(0), rarity = ref('전체'), historyStatus = ref('전체')
const month = ref(kstMonth(new Date().toISOString()))
const visiblePacks = computed(() => packs.value.filter(p => !filter.value || p.amountKrw === filter.value))
const visibleCollection = computed(() => store.collection.filter(c => rarity.value === '전체' || c.card.rarity === rarity.value))
const history = computed(() => store.history.filter(v => kstMonth(v.opening.createdAt) === month.value && (historyStatus.value === '전체' || (v.opening.status === historyStatus.value || v.transfer.status === historyStatus.value))))
const statusLabel: Record<string,string> = Object.fromEntries(['CREATED','REQUESTED','PROCESSING','UNKNOWN','DEBIT_ONLY','FAILED','TRANSFER_SUCCEEDED','GRANTED','REVEALED','REVERSED'].map(key => [key,statusText(key)]))
onMounted(() => store.refresh().catch(e => store.error = userMessage(e)))
</script>
<template>
  <div v-if="store.error" class="alert" role="alert">{{ store.error }}</div>
  <RouterLink v-if="personal && store.pending" :to="`/transaction/${store.pending.opening.id}`" class="pending-strip">전에 보낸 기록의 결과를 확인하고 있어요 <span>결과 이어보기 →</span></RouterLink>
  <template v-if="route.path === '/'">
    <section class="intro"><h1>저축은 차곡차곡,<br>발견은 두근두근.</h1><p>저축을 기록하고, 마음에 드는 조각을 모아보세요.</p></section>
    <section v-if="packs.length" class="home-grid">
      <RouterLink :to="`/packs/${packs[0].id}`" class="hero-panel"><div class="hero-copy"><span class="pill">가볍게 시작하기</span><h2>작은 시작,<br>새로운 발견.</h2><p>{{packs[0]?.catalogPackId?'도감 속 팩을 골라 가상 카드 수집':packs[0]?.originalSeriesId?'오리지널 카드 50종 중 한 장':'직접 만든 카드 중 한 조각'}}</p></div><div class="hero-art"><PackCover :pack="packs[0]" variant="hero" /></div><div class="hero-footer"><strong>1,000원 <span>모의 저축</span></strong><span class="round-arrow">↗</span></div><span class="panel-number">01 — THE BEGINNING</span></RouterLink>
      <aside v-if="personal" class="summary-panel"><span class="eyebrow">내가 쌓은 기록</span><p>이번 달 모의 저축액</p><h2>{{ money(store.monthly) }}</h2><RouterLink to="/history" class="text-link">내 기록 이어보기 ↗</RouterLink><div class="mini-orbit">✦</div></aside><aside v-else class="summary-panel guest-summary"><span class="eyebrow">나만의 작은 기록장</span><h2>작은 순간을<br>내 컬렉션으로.</h2><p class="muted">로그인하면 모은 카드와 내 기록을 볼 수 있어요.</p><RouterLink :to="loginLocation('/my')" class="text-link">로그인하고 내 공간 보기 ↗</RouterLink><div class="mini-orbit">✦</div></aside>
    </section>
    <div v-else class="empty">지금은 팩을 준비하고 있어요. 잠시 후 다시 둘러봐 주세요.</div>
    <section class="section-head"><div><p class="eyebrow">나에게 맞는 작은 시작</p><h2>어떤 시작이 끌리나요?</h2></div><RouterLink to="/oripa">팩 더 둘러보기 ↗</RouterLink></section>
    <div class="amount-links"><RouterLink v-for="p in packs" :key="p.id" :to="`/packs/${p.id}`"><span class="amount-symbol" :style="{background:p.color}">◇</span><div><small>{{ p.name }}</small><strong>{{ money(p.amountKrw) }}</strong></div><span>↗</span></RouterLink></div>
    <section class="section-head"><div><p class="eyebrow">카드가 궁금하다면</p><h2>팩 속 카드, 먼저 둘러봐요.</h2></div><RouterLink to="/catalog">카드 도감 펼치기 ↗</RouterLink></section>
    <FirstPackPreview :signed-in="personal" :preparation-path="preparationPath" :accounts-unavailable="accountsUnavailable" />
  </template>
  <template v-else-if="route.path === '/oripa'">
    <section class="intro"><h1>마음에 드는 팩을 골라요.</h1><p>표시된 금액은 체험용이에요. 실제 돈은 보내지 않아요.</p></section>
    <OriginalSeriesShelf/>
    <div class="chips" aria-label="체험 금액 고르기"><button v-for="amount in [0,1000,5000,10000]" :key="amount" :class="{active:filter===amount}" @click="filter=amount">{{ amount ? money(amount) : '전체' }}</button></div>
    <div class="pack-grid"><RouterLink v-for="p in visiblePacks" :key="p.id" :to="`/packs/${p.id}`" class="pack-item"><div class="pack-stage" :style="!p.catalogPackId&&!p.originalSeriesId?{background:p.color+'55'}:undefined"><PackCover :pack="p" variant="list" compact /></div><p class="eyebrow">{{p.catalogPackId?'도감에서 골라 가상 수집':'오리파가 직접 만든 카드'}}</p><h2>{{ p.name }} <span>↗</span></h2><p>{{p.description}}</p><strong>{{money(p.amountKrw)}} <small>모의 송금</small></strong></RouterLink></div>
  </template>
  <template v-else-if="route.path === '/my'">
    <section class="intro"><h1>내가 모은 순간들.</h1></section>
    <section class="my-summary"><p>지금까지 쌓은 모의 저축액</p><h1>{{money(store.total)}}</h1><span>이번 달 {{money(store.monthly)}}</span><small>실제 은행 잔액과는 달라요.</small></section>
    <RouterLink v-if="serverMode&&(auth.mail.emailVerification||auth.mail.passwordReset)" to="/account/security" class="text-link">내 계정과 이메일 확인 →</RouterLink>
    <div class="my-links"><RouterLink to="/history"><span>↗</span>저축 기록 <b>{{store.history.length}}건 →</b></RouterLink><RouterLink to="/collection"><span>◇</span>카드 컬렉션 <b>{{store.collection.reduce((n,c)=>n+c.count,0)}}장 →</b></RouterLink><RouterLink to="/accounts"><span>▤</span>체험 계좌 <b>내 계좌 확인 →</b></RouterLink></div>

  </template>
  <template v-else-if="route.path === '/collection'">
    <section class="intro"><h1>내가 발견한 조각들.</h1><p>{{store.collection.length}}종 · {{store.collection.reduce((n,c)=>n+c.count,0)}}장 · 내 컬렉션</p><p v-if="store.collection.some(c=>c.card.virtualOnly)" class="small-note">가상으로 모은 카드 기록이에요. 실물 상품은 지급되지 않아요.</p></section>
    <div class="chips"><button v-for="r in ['전체',...new Set(store.collection.map(c=>c.card.rarity))]" :key="r" :class="{active:rarity===r}" @click="rarity=r">{{r}}</button></div>
    <div v-if="!visibleCollection.length" class="empty">여기는 아직 비어 있어요. 다른 등급을 고르거나 팩을 둘러보세요.<br><RouterLink to="/oripa">다음 조각 만나러 가기 →</RouterLink></div>
    <div v-else class="collection-grid"><article v-for="c in visibleCollection" :key="c.card.id"><GeoCard :card="c.card" :effect-level="c.upgrade?.level" /><h3>{{c.card.name}} <small>×{{c.count}}</small></h3><p>{{c.card.rarity}}</p><CollectionUpgrade v-if="serverMode&&c.upgrade?.supported" :entry="c" /><RouterLink to="/history">모은 기록 보기 →</RouterLink></article></div>
  </template>
  <template v-else-if="route.path === '/history'">
    <section class="intro"><h1>내 저축 이야기.</h1><p>도착이 확인된 금액만 더해요. 실패·확인 중·되돌린 금액은 빠져요.</p></section>
    <div class="history-controls"><label>월 <input type="month" v-model="month" /></label><label>상태 <select v-model="historyStatus"><option>전체</option><option v-for="(label,key) in statusLabel" :key="key" :value="key">{{label}}</option></select></label><strong>{{money(summary(store.history,month))}}</strong></div>
    <div v-if="!history.length" class="empty">선택한 달의 기록은 0건이에요. 팩을 둘러보고 다음 기록을 준비해 보세요.</div>
    <RouterLink v-for="v in history" :key="v.opening.id" :to="`/transaction/${v.opening.id}`" class="history-row"><div><span class="badge" :class="v.opening.status.toLowerCase()">{{statusLabel[v.opening.status]}}</span><h3>{{v.opening.packName}}</h3><small>{{new Date(v.opening.createdAt).toLocaleString('ko-KR',{timeZone:'Asia/Seoul'})}}</small><small>{{v.opening.targetSnapshot}}</small></div><strong>{{money(v.opening.amountKrw)}} →</strong></RouterLink>
  </template>
</template>
<style scoped>
.original-series-link{display:grid;gap:5px;position:relative;margin:0 0 28px;padding:24px 28px;border:1px solid #c5b58a;border-radius:12px;background:linear-gradient(120deg,#e5e7d7,#f5ecd8);color:#3e553b}.original-series-link>span{font-size:9px;letter-spacing:.16em;color:#8c7048}.original-series-link>strong{font-size:21px;letter-spacing:-.04em}.original-series-link>small{font-size:12px;color:#6e755e}@media(max-width:540px){.original-series-link{padding:20px}.original-series-link>strong{font-size:18px}}
</style>
