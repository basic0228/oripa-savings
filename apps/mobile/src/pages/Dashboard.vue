<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type {Card,CollectionEntry} from '../../../../packages/contracts/index.js'
import GeoCard from '../components/GeoCard.vue'
import CollectionUpgrade from '../components/CollectionUpgrade.vue'
import PackShowcase from '../components/PackShowcase.vue'
import FirstPackPreview from '../components/FirstPackPreview.vue'
import { userMessage, statusText } from '../api/ux-copy.js'
import { serverMode, useDemo } from '../stores/demo.js'
import { kstMonth, summary } from '../api/mock.js'
import { useAuth } from '../stores/auth.js'
import { loginLocation } from '../api/navigation.js'
import {originalSavingAmounts} from '../data/original-series.js'
import OriginalSeriesShelf from '../components/OriginalSeriesShelf.vue'
import ModalDialog from '../components/ModalDialog.vue'
import UiIcon from '../components/UiIcon.vue'
import {originalSeries} from '../data/original-series.js'
const store = useDemo(), route = useRoute(), router=useRouter(), auth = useAuth()
const personal = computed(() => !serverMode || !!auth.member)
const packs = computed(() => store.packs.filter(p=>!p.originalSeriesId||p.amountKrw===originalSavingAmounts[p.originalSeriesId]).sort((a,b)=>a.amountKrw-b.amountKrw||Number(!!b.originalSeriesId)-Number(!!a.originalSeriesId)||a.name.localeCompare(b.name)))
const featuredPacks=computed(()=>[1000,5000,10000].map(amount=>packs.value.find(p=>p.originalSeriesId&&p.amountKrw===amount)??packs.value.find(p=>p.amountKrw===amount)).filter((p):p is NonNullable<typeof p>=>!!p))
const accountsUnavailable = computed(() => personal.value && (!store.accounts.some(a => a.role === 'SOURCE') || !store.accounts.some(a => a.role === 'TARGET' && a.depositCapability === 'ELIGIBLE')))
const preparationPath = computed(() => !accountsUnavailable.value && packs.value[0] ? `/packs/${packs.value[0].id}` : '/oripa')
const money = (n: number) => `${n.toLocaleString('ko-KR')}원`
const filter=computed({get:()=>[1000,5000,10000].includes(Number(route.query.amount))?Number(route.query.amount):0,set:amount=>{void router.replace({query:{...route.query,amount:amount?String(amount):undefined}})}})
const rarity = ref('전체'), historyStatus = ref('전체'), collectionSeries=ref('전체'),selectedCardId=ref(''),cardDialogOpen=ref(false)
const seriesKey=(card:Card)=>card.originalArt?.id.split('-')[0]??(card.sourceCardId?'catalog':'demo')
const seriesLabel=(key:string)=>originalSeries.find(s=>s.code===key)?.name??(key==='catalog'?'도감 카드':'직접 만든 카드')
const collectionSeriesOptions=computed(()=>[...new Set(store.collection.map(c=>seriesKey(c.card)))])
const seriesCollection=computed(()=>store.collection.filter(c=>collectionSeries.value==='전체'||seriesKey(c.card)===collectionSeries.value))
const selectedCard=computed(()=>store.collection.find(c=>c.card.id===selectedCardId.value))
const selectedCardHistory=computed(()=>store.history.filter(v=>v.grant?.card.id===selectedCard.value?.card.id))
function openCard(entry:CollectionEntry){selectedCardId.value=entry.card.id;cardDialogOpen.value=true}
watch(collectionSeries,()=>rarity.value='전체')
watch(selectedCard,entry=>{if(!entry)cardDialogOpen.value=false})
const month = ref(kstMonth(new Date().toISOString()))
const visiblePacks = computed(() => packs.value.filter(p => !filter.value || p.amountKrw === filter.value))
const visibleCollection = computed(() => seriesCollection.value.filter(c => rarity.value === '전체' || c.card.rarity === rarity.value))
const history = computed(() => store.history.filter(v => kstMonth(v.opening.createdAt) === month.value && (historyStatus.value === '전체' || (v.opening.status === historyStatus.value || v.transfer.status === historyStatus.value))))
const statusLabel: Record<string,string> = Object.fromEntries(['CREATED','REQUESTED','PROCESSING','UNKNOWN','DEBIT_ONLY','FAILED','TRANSFER_SUCCEEDED','GRANTED','REVEALED','REVERSED'].map(key => [key,statusText(key)]))
onMounted(() => store.refresh().catch(e => store.error = userMessage(e)))
</script>
<template>
  <div v-if="store.error" class="alert" role="alert">{{ store.error }}</div>
  <RouterLink v-if="personal && store.pending" :to="`/transaction/${store.pending.opening.id}`" class="pending-strip">전에 보낸 기록의 결과를 확인하고 있어요 <span>결과 이어보기 →</span></RouterLink>
  <template v-if="route.path === '/'">
    <section class="intro home-intro"><h1>저축은 차곡차곡,<br>발견은 두근두근.</h1><p>저축을 기록하고, 마음에 드는 조각을 모아보세요.</p></section>
    <section v-if="packs.length" class="home-grid">
      <RouterLink :to="`/packs/${packs[0].id}`" class="hero-panel home-feature" :aria-label="packs[0].name+' 팩 살펴보기'"><div class="hero-copy"><span class="pill">작은 저축, 새로운 발견</span><h2>작은 시작,<br>새로운 발견.</h2><p>{{packs[0]?.catalogPackId?'도감 속 팩을 골라 가상 카드 수집':packs[0]?.originalSeriesId?'오리지널 카드 50종 중 한 장':'직접 만든 카드 중 한 조각'}}</p><span class="hero-series-name">{{packs[0].name}}</span></div><div class="hero-art"><PackShowcase :pack="packs[0]" variant="hero" /></div><div class="hero-footer"><strong>{{money(packs[0].amountKrw)}} <span>모의저축</span></strong><span class="hero-action">팩 살펴보기 <span aria-hidden="true">↗</span></span></div></RouterLink>
      <aside v-if="personal" class="summary-panel"><span class="eyebrow">내가 쌓은 기록</span><p>이번 달 모의 저축액</p><h2>{{ money(store.monthly) }}</h2><RouterLink to="/history" class="text-link">내 기록 이어보기 ↗</RouterLink><div class="mini-orbit">✦</div></aside><aside v-else class="summary-panel guest-summary"><span class="eyebrow">나만의 작은 기록장</span><h2>작은 순간을<br>내 컬렉션으로.</h2><p class="muted">로그인하면 모은 카드와 내 기록을 볼 수 있어요.</p><RouterLink :to="loginLocation('/my')" class="text-link">로그인하고 내 공간 보기 ↗</RouterLink><div class="mini-orbit">✦</div></aside>
    </section>
    <div v-else class="empty">지금은 팩을 준비하고 있어요. 잠시 후 다시 둘러봐 주세요.</div>
    <section class="section-head"><div><p class="eyebrow">나에게 맞는 작은 시작</p><h2>어떤 시작이 끌리나요?</h2></div><RouterLink to="/oripa">팩 더 둘러보기 ↗</RouterLink></section>
    <div class="amount-links"><RouterLink v-for="p in featuredPacks" :key="p.id" :to="`/packs/${p.id}`"><span class="amount-symbol" :style="{background:p.color}">◇</span><div><small>{{ p.name }}</small><strong>{{ money(p.amountKrw) }}</strong></div><span>↗</span></RouterLink></div>
    <section class="section-head"><div><p class="eyebrow">카드가 궁금하다면</p><h2>팩 속 카드, 먼저 둘러봐요.</h2></div><RouterLink to="/catalog">카드 도감 펼치기 ↗</RouterLink></section>
    <FirstPackPreview :signed-in="personal" :preparation-path="preparationPath" :accounts-unavailable="accountsUnavailable" />
  </template>
  <template v-else-if="route.path === '/oripa'">
    <section class="intro oripa-intro"><p class="eyebrow">작은 저축, 새로운 발견</p><h1>마음에 드는 팩을 골라요.</h1><p>표시된 금액은 체험용이에요. 실제 돈은 보내지 않아요.</p></section>
    <div class="oripa-series"><OriginalSeriesShelf compact/></div>
    <div class="chips amount-tabs" aria-label="체험 금액 고르기"><button v-for="amount in [0,1000,5000,10000]" :key="amount" :class="{active:filter===amount}" :aria-pressed="filter===amount" @click="filter=amount">{{ amount ? money(amount) : '전체' }}</button></div>
    <p class="result-count" role="status">{{visiblePacks.length}}개 팩 · 팩마다 정해진 금액으로 모의저축해요.</p>
    <div class="pack-grid quiet-pack-grid"><RouterLink v-for="p in visiblePacks" :key="p.id" :to="{path:`/packs/${p.id}`,query:filter?{amount:filter}:undefined}" class="pack-item"><div class="pack-stage" :style="!p.catalogPackId&&!p.originalSeriesId?{background:p.color+'55'}:undefined"><PackShowcase :pack="p" variant="list" /></div><p class="eyebrow">{{p.catalogPackId?'도감 수집 카드':'오리파 오리지널'}}</p><h2>{{ p.name }} <span>↗</span></h2><p>카드 {{p.cardCount??p.cards.length}}종 · 한 번에 한 장</p><strong>{{money(p.amountKrw)}} <small>모의 송금</small></strong></RouterLink></div>
  </template>
  <template v-else-if="route.path === '/my'">
    <section class="intro"><h1>내가 모은 순간들.</h1></section>
    <section class="my-summary"><p>지금까지 쌓은 모의 저축액</p><h1>{{money(store.total)}}</h1><span>이번 달 {{money(store.monthly)}}</span><small>실제 은행 잔액과는 달라요.</small></section>
    <RouterLink v-if="serverMode&&(auth.mail.emailVerification||auth.mail.passwordReset)" to="/account/security" class="text-link">내 계정과 이메일 확인 →</RouterLink>
    <div class="my-links"><RouterLink to="/history"><UiIcon name="history"/>저축 기록 <b>{{store.history.length}}건 →</b></RouterLink><RouterLink to="/collection"><UiIcon name="collection"/>카드 컬렉션 <b>{{store.collection.reduce((n,c)=>n+c.count,0)}}장 →</b></RouterLink><RouterLink to="/accounts/linked"><UiIcon name="accounts"/>계좌 연결·관리 <b>연결한 계좌 보기 →</b></RouterLink><RouterLink to="/accounts"><UiIcon name="accounts"/>체험 계좌 <b>내 계좌 확인 →</b></RouterLink></div>

  </template>
  <template v-else-if="route.path === '/collection'">
    <section class="intro"><h1>내가 발견한 조각들.</h1><p>{{store.collection.length}}종 · {{store.collection.reduce((n,c)=>n+c.count,0)}}장 · 내 컬렉션</p><p v-if="store.collection.some(c=>c.card.virtualOnly)" class="small-note">가상으로 모은 카드 기록이에요. 실물 상품은 지급되지 않아요.</p></section>
    <div class="collection-filters"><label>시리즈<select v-model="collectionSeries" aria-label="컬렉션 시리즈"><option>전체</option><option v-for="key in collectionSeriesOptions" :key="key" :value="key">{{seriesLabel(key)}}</option></select></label><RouterLink to="/history" class="text-link">전체 저축 기록 보기 →</RouterLink></div>
    <div class="chips" aria-label="카드 등급 선택"><button v-for="r in ['전체',...new Set(seriesCollection.map(c=>c.card.rarity))]" :key="r" :class="{active:rarity===r}" :aria-pressed="rarity===r" @click="rarity=r">{{r}}</button></div>
    <div v-if="!visibleCollection.length" class="empty">여기는 아직 비어 있어요. 다른 등급을 고르거나 팩을 둘러보세요.<br><RouterLink to="/oripa">다음 조각 만나러 가기 →</RouterLink></div>
    <div v-else class="collection-grid"><article v-for="c in visibleCollection" :key="c.card.id"><button class="card-open" @click="openCard(c)" :aria-label="c.card.name+' 카드 상세 보기'"><GeoCard :card="c.card" :effect-level="c.upgrade?.level" /><span class="card-open__hint">카드 자세히 보기 ↗</span></button><h3>{{c.card.name}} <small>×{{c.count}}</small></h3><p>{{seriesLabel(seriesKey(c.card))}} · {{c.card.rarity}}</p><CollectionUpgrade v-if="serverMode&&c.upgrade?.supported" :entry="c" /></article></div>
    <ModalDialog v-if="selectedCard" v-model:open="cardDialogOpen" :title="selectedCard.card.name" labelled-by="collection-card-title" class="collection-card-dialog"><div class="collection-card-detail"><GeoCard :card="selectedCard.card" :effect-level="selectedCard.upgrade?.level"/></div><dl class="card-metadata"><div><dt>시리즈</dt><dd>{{seriesLabel(seriesKey(selectedCard.card))}}</dd></div><div v-if="selectedCard.card.originalArt?.id||selectedCard.card.cardNumber"><dt>카드 번호</dt><dd>{{selectedCard.card.originalArt?.id??selectedCard.card.cardNumber}}</dd></div><div><dt>보유</dt><dd>{{selectedCard.count}}장 · {{selectedCard.card.rarity}}</dd></div></dl><p v-if="selectedCard.card.originalArt?.quote" class="card-quote">{{selectedCard.card.originalArt.quote}}</p><p v-if="selectedCard.card.originalArt?.story">{{selectedCard.card.originalArt.story}}</p><section class="card-records"><h3>이 카드의 획득 기록</h3><p v-if="!selectedCardHistory.length" class="muted">개별 기록은 전체 저축 기록에서 확인해 주세요.</p><RouterLink v-for="record in selectedCardHistory" :key="record.opening.id" :to="`/transaction/${record.opening.id}`" @click="cardDialogOpen=false">{{new Date(record.opening.createdAt).toLocaleDateString('ko-KR',{timeZone:'Asia/Seoul'})}} · {{record.opening.packName}} →</RouterLink></section><template #actions><RouterLink to="/history" class="secondary" @click="cardDialogOpen=false">전체 저축 기록 보기 →</RouterLink></template></ModalDialog>
  </template>
  <template v-else-if="route.path === '/history'">
    <section class="intro"><h1>내 저축 이야기.</h1><p>도착이 확인된 금액만 더해요. 실패·확인 중·되돌린 금액은 빠져요.</p></section>
    <section class="history-summary"><p>{{month}} · 도착 완료 모의저축 합계</p><strong>{{money(summary(store.history,month))}}</strong><small>선택한 월 전체의 성공 금액이에요. 아래 상태 필터와는 별도로 계산해요.</small></section>
    <div class="history-controls"><label>월 <input type="month" v-model="month" /></label><label>상태 <select v-model="historyStatus" aria-label="상태"><option>전체</option><option v-for="(label,key) in statusLabel" :key="key" :value="key">{{label}}</option></select></label></div>
    <p class="result-count" role="status">조회 결과 {{history.length}}건</p>
    <div v-if="!history.length" class="empty">선택한 달의 기록은 0건이에요. 팩을 둘러보고 다음 기록을 준비해 보세요.</div>
    <RouterLink v-for="v in history" :key="v.opening.id" :to="`/transaction/${v.opening.id}`" class="history-row"><div><span class="badge" :class="v.opening.status.toLowerCase()">{{statusLabel[v.opening.status]}}</span><h3>{{v.opening.packName}}</h3><small>{{new Date(v.opening.createdAt).toLocaleString('ko-KR',{timeZone:'Asia/Seoul'})}}</small><small>{{v.opening.targetSnapshot}}</small></div><strong>{{money(v.opening.amountKrw)}} →</strong></RouterLink>
  </template>
</template>
<style scoped>
.original-series-link{display:grid;gap:5px;position:relative;margin:0 0 28px;padding:24px 28px;border:1px solid #c5b58a;border-radius:12px;background:linear-gradient(120deg,#e5e7d7,#f5ecd8);color:#3e553b}.original-series-link>span{font-size:9px;letter-spacing:.16em;color:#8c7048}.original-series-link>strong{font-size:21px;letter-spacing:-.04em}.original-series-link>small{font-size:12px;color:#6e755e}@media(max-width:540px){.original-series-link{padding:20px}.original-series-link>strong{font-size:18px}}
</style>
<style scoped>
.home-intro h1,.oripa-intro h1{font-size:clamp(30px,3.6vw,44px);line-height:1.4;letter-spacing:-1.6px}.home-intro,.oripa-intro{padding:34px 0}.home-intro>p,.oripa-intro>p:last-child{font-size:14px;line-height:1.9;color:#788573}.oripa-intro .eyebrow{font-size:11px;letter-spacing:1.4px;margin-bottom:12px}
.home-grid{grid-template-columns:minmax(0,1fr);gap:20px}
.home-grid>.home-feature{position:relative;display:grid;grid-template-columns:minmax(0,1fr) minmax(0,1fr);grid-template-rows:1fr auto;align-items:center;gap:12px 30px;min-height:450px;padding:40px 52px;border:1px solid #dce3d6;border-radius:22px;background:linear-gradient(118deg,#f0f2e9 0%,#f8f5ed 61%,#e9edef 100%);box-shadow:none;color:#293431;overflow:hidden;isolation:isolate}
.home-feature .hero-copy{width:auto;max-width:none;min-width:0;z-index:2}.home-feature .pill{display:block;background:none;border:0;padding:0;border-radius:0;font-size:10px;color:#71836e;letter-spacing:1.6px}.home-feature .hero-copy h2{font-size:clamp(29px,3vw,36px);line-height:1.4;letter-spacing:-1.6px;margin:18px 0;color:#293431}.home-feature .hero-copy>p{max-width:310px;font-size:14px;color:#788573;line-height:1.9;word-break:keep-all}.hero-series-name{display:block;margin-top:20px;font-size:13px;line-height:1.8;color:#52694e}.home-feature .hero-art{position:relative;inset:auto;transform:none;grid-column:2;grid-row:1/3;width:100%;height:auto;display:grid;place-items:center;min-width:0}.home-feature .hero-art::before,.home-feature .hero-art::after{display:none}
.home-feature .hero-footer{position:static;grid-column:1;display:flex;flex-wrap:wrap;justify-content:flex-start;align-items:center;gap:20px;width:auto;margin:12px 0 24px;padding:0;border:0;z-index:2}.home-feature .hero-footer>strong{font-size:23px;font-weight:550;color:#425c47;white-space:nowrap}.home-feature .hero-footer strong>span{font-size:12px;font-weight:400;color:#788573;margin-left:4px}.hero-action{display:inline-flex;gap:16px;align-items:center;min-height:44px;font-size:13px;color:#425c47}.hero-action>span{font-size:18px;transition:transform 180ms ease-out}.home-feature:hover .hero-action>span{transform:translate(2px,-2px)}
.home-grid>.summary-panel{display:grid;grid-template-columns:1fr auto;gap:6px 28px;align-items:center;min-height:0;padding:24px 4px;border:0;border-bottom:1px solid #dce3d6;border-radius:0;background:transparent}.home-grid>.summary-panel .eyebrow{grid-column:1;font-size:11px;color:#788573;letter-spacing:1px}.home-grid>.summary-panel>p{grid-column:1;margin:0;font-size:13px;color:#788573;line-height:1.8;max-width:none}.home-grid>.summary-panel>h2{grid-column:1;font-size:25px;line-height:1.5;margin:0;color:#425c47}.home-grid>.summary-panel>a{grid-column:2;grid-row:1/4;position:static;min-height:44px;font-size:13px;color:#52694e}.home-grid>.summary-panel .mini-orbit{display:none}.guest-summary h2 br{display:none}
.amount-links>a{background:transparent;border:0;border-bottom:1px solid #dce3d6;border-radius:0;padding:20px 8px;gap:14px}.amount-symbol{width:36px;height:36px;background:#edf1e6!important;font-size:18px;color:#71836e}.amount-links small{font-size:12px;line-height:1.7;color:#788573}.amount-links strong{font-size:20px;color:#425c47;font-weight:550}
.oripa-series :deep(.original-series-section--compact){background:transparent;border-color:#dce3d6;border-radius:14px}.oripa-series :deep(.original-series-summary){padding:16px 20px}.oripa-series :deep(.original-series-summary img){display:none}.oripa-series :deep(.original-series-summary strong){font-weight:550}.oripa-series :deep(.original-series-summary small){color:#788573}
.quiet-pack-grid{gap:28px 22px}.quiet-pack-grid>.pack-item{display:flex;flex-direction:column;min-width:0;gap:0;padding:0 24px 24px;border:1px solid #dce3d6;border-radius:20px;background:linear-gradient(135deg,#f0f2e9,#f8f5ed 67%,#edf0ef);overflow:hidden;transition:border-color 180ms ease-out,box-shadow 180ms ease-out}.quiet-pack-grid>.pack-item:hover{border-color:#b9c9b2;box-shadow:0 12px 30px #52634709}.quiet-pack-grid .pack-stage{height:auto;min-height:0;width:calc(100% + 48px);margin:0 -24px 8px;border-radius:0;background:transparent!important;display:grid;place-items:center}.quiet-pack-grid .pack-item>.eyebrow{margin:0 0 10px;font-size:10px;letter-spacing:.9px;color:#788573;line-height:1.8}.quiet-pack-grid .pack-item h2{display:flex;justify-content:space-between;align-items:flex-start;gap:12px;font-size:22px;line-height:1.5;letter-spacing:-.8px;margin:0 0 8px;font-weight:600;color:#293431;word-break:keep-all}.quiet-pack-grid .pack-item h2>span{font-size:17px;font-weight:400;color:#71836e;flex-shrink:0}.quiet-pack-grid .pack-item>p:not(.eyebrow){font-size:12px;color:#788573;line-height:1.8;min-height:0;margin:0 0 20px}.quiet-pack-grid .pack-item>strong{display:block;align-self:stretch;text-align:left;font-size:20px;font-weight:550;color:#425c47;line-height:1.7;margin-top:auto}.quiet-pack-grid .pack-item>strong small{font-size:11px;color:#788573;font-weight:400;margin-left:3px}
@media(max-width:800px){.home-grid>.home-feature{padding:30px;gap:12px 16px}.home-feature .hero-copy>p{font-size:13px}.home-feature .hero-footer{gap:8px 16px}.quiet-pack-grid{grid-template-columns:repeat(2,minmax(0,1fr))}.home-grid>.summary-panel{padding:20px 0}}
@media(max-width:600px){.home-grid>.home-feature{grid-template-columns:minmax(0,1fr);grid-template-rows:auto;gap:0;padding:30px 26px 24px;min-height:0}.home-feature .hero-copy h2{font-size:30px}.home-feature .hero-art{grid-column:1;grid-row:2}.home-feature .hero-footer{grid-row:3;justify-content:space-between;margin:0}.home-feature .hero-footer>strong{font-size:21px}.home-feature .hero-footer strong>span{font-size:11px}.home-grid>.summary-panel{grid-template-columns:1fr;gap:8px}.home-grid>.summary-panel>a{grid-column:1;grid-row:auto;justify-self:start}.home-grid>.summary-panel>h2{font-size:22px}.quiet-pack-grid{gap:14px 12px}.quiet-pack-grid>.pack-item{padding:0 16px 18px;border-radius:16px}.quiet-pack-grid .pack-stage{width:calc(100% + 32px);margin:0 -16px 4px}.quiet-pack-grid .pack-item h2{font-size:18px;letter-spacing:-.6px;gap:4px}.quiet-pack-grid .pack-item h2>span{font-size:14px}.quiet-pack-grid .pack-item>.eyebrow{font-size:9px;letter-spacing:.3px;margin-bottom:6px}.quiet-pack-grid .pack-item>p:not(.eyebrow){font-size:11px;margin-bottom:12px}.quiet-pack-grid .pack-item>strong{font-size:18px}.quiet-pack-grid .pack-item>strong small{display:block;font-size:10px;margin:0}.oripa-series :deep(.original-series-summary){padding:14px 16px}.oripa-series :deep(.original-series-summary strong){font-size:13px}.oripa-series :deep(.original-series-summary small){font-size:11px}.amount-links strong{font-size:17px}.amount-links small{font-size:11px}.home-intro,.oripa-intro{padding:28px 0}.home-intro h1,.oripa-intro h1{font-size:30px}.home-intro>p,.oripa-intro>p:last-child{font-size:13px}}
@media(max-width:359px){.quiet-pack-grid{grid-template-columns:1fr}.quiet-pack-grid>.pack-item{display:grid;grid-template-columns:110px minmax(0,1fr);gap:0 12px;padding:16px}.quiet-pack-grid .pack-stage{grid-column:1;grid-row:1/5;width:110px;margin:0;align-self:center}.quiet-pack-grid .pack-stage :deep(.pack-showcase--list){--showcase-height:145px;height:180px}.quiet-pack-grid .pack-item>strong small{display:inline}.quiet-pack-grid .pack-item h2{font-size:19px}.home-feature .hero-footer{gap:4px}.hero-action{font-size:12px;gap:8px}}
@media(prefers-reduced-motion:reduce){.quiet-pack-grid>.pack-item,.hero-action>span{transition:none}.home-feature:hover .hero-action>span{transform:none}}
</style>
