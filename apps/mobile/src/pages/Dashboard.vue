<script setup lang="ts">
import {simulationControlsEnabled} from '../api/mode.js'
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
const collectionSeriesOptions=computed(()=>[...new Set([...originalSeries.map(s=>s.code),...store.collection.map(c=>seriesKey(c.card))])])
const seriesCollection=computed(()=>store.collection.filter(c=>collectionSeries.value==='전체'||seriesKey(c.card)===collectionSeries.value))
const catalogSeries=computed(()=>originalSeries.find(s=>s.code===collectionSeries.value))
const ownedSeriesIds=computed(()=>new Set(seriesCollection.value.flatMap(c=>c.card.originalArt && c.count>0 ? [c.card.originalArt.id] : [])))
const seriesOwnedCount=computed(()=>catalogSeries.value?.cards.filter(c=>ownedSeriesIds.value.has(c.id)).length??0)
const missingSeriesCards=computed(()=>catalogSeries.value?.cards.filter(c=>!ownedSeriesIds.value.has(c.id) && (rarity.value==='전체'||c.rarity===rarity.value))??[])
const selectedCard=computed(()=>store.collection.find(c=>c.card.id===selectedCardId.value))
const selectedCardHistory=computed(()=>store.history.filter(v=>v.grant?.card.id===selectedCard.value?.card.id))
function openCard(entry:CollectionEntry){selectedCardId.value=entry.card.id;cardDialogOpen.value=true}
watch(collectionSeries,()=>rarity.value='전체')
watch(selectedCard,entry=>{if(!entry)cardDialogOpen.value=false})
const month = ref(kstMonth(new Date().toISOString()))
const currentMonth=kstMonth(new Date().toISOString())
function shiftMonth(offset:number){
 const [year,m]=month.value.split('-').map(Number)
 if(!year||!m)return
 const date=new Date(Date.UTC(year,m-1+offset,1))
 month.value=date.toISOString().slice(0,7)
}
const heroPack=computed(()=>featuredPacks.value.find(p=>p.amountKrw===filter.value)??packs.value[0])
const collectionPage=ref(1), collectionPageSize=24
watch([rarity,collectionSeries],()=>{collectionPage.value=1})
const visiblePacks = computed(() => packs.value.filter(p => !filter.value || p.amountKrw === filter.value))
const visibleCollection = computed(() => seriesCollection.value.filter(c => rarity.value === '전체' || c.card.rarity === rarity.value))
const collectionPageCount=computed(()=>Math.max(1,Math.ceil(visibleCollection.value.length/collectionPageSize)))
const collectionPageItems=computed(()=>visibleCollection.value.slice((collectionPage.value-1)*collectionPageSize,collectionPage.value*collectionPageSize))
watch(collectionPageCount,value=>{collectionPage.value=Math.min(collectionPage.value,value)})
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
      <div class="chips home-amount-tabs" role="group" aria-label="추천 팩 저축 기준 금액"><button v-for="amount in [1000,5000,10000]" :key="amount" type="button" :disabled="!featuredPacks.some(p=>p.amountKrw===amount)" :aria-pressed="heroPack?.amountKrw===amount" @click="filter=amount">{{money(amount)}}</button></div>
      <RouterLink :to="{path:`/packs/${heroPack.id}`,query:filter?{amount:filter,from:'home'}:{from:'home'}}" class="hero-panel home-feature" :aria-label="heroPack.name+' 팩 살펴보기'"><div class="hero-copy"><span class="pill">가볍게 시작하기</span><h2>작은 시작,<br>새로운 발견.</h2><p>{{heroPack?.catalogPackId?'도감 속 팩을 골라 가상 카드 수집':heroPack?.originalSeriesId?'오리지널 카드 50종 중 한 장':'직접 만든 카드 중 한 조각'}}</p><span class="hero-series-name">{{heroPack.name}}</span></div><div class="hero-art"><PackShowcase :pack="heroPack" variant="hero" /></div><div class="hero-footer"><strong>{{money(heroPack.amountKrw)}} <span>저축 기준 금액</span></strong><span class="hero-action">팩 살펴보기 <span aria-hidden="true">↗</span></span></div></RouterLink>
      <aside v-if="personal && simulationControlsEnabled" class="summary-panel"><span class="eyebrow">내가 쌓은 기록</span><p>이번 달 모의 저축액</p><h2>{{ money(store.monthly) }}</h2><RouterLink to="/history" class="text-link">내 기록 이어보기 ↗</RouterLink><div class="mini-orbit">✦</div></aside><aside v-else-if="!personal" class="summary-panel guest-summary"><span class="eyebrow">나만의 작은 기록장</span><h2>작은 순간을<br>내 컬렉션으로.</h2><p class="muted">로그인하면 모은 카드와 내 기록을 볼 수 있어요.</p><RouterLink :to="loginLocation('/my')" class="text-link">로그인하고 내 공간 보기 ↗</RouterLink><div class="mini-orbit">✦</div></aside>
    </section>
    <div v-else class="empty">지금은 팩을 준비하고 있어요. 잠시 후 다시 둘러봐 주세요.</div>
    <section class="section-head"><div><p class="eyebrow">나에게 맞는 작은 시작</p><h2>어떤 시작이 끌리나요?</h2></div><RouterLink to="/oripa">팩 더 둘러보기 ↗</RouterLink></section>
    <div class="amount-links"><RouterLink v-for="p in featuredPacks" :key="p.id" :to="`/packs/${p.id}`"><span class="amount-symbol" :style="{background:p.color}">◇</span><div><small>{{ p.name }}</small><strong>{{ money(p.amountKrw) }}</strong></div><span>↗</span></RouterLink></div>
    <section class="section-head"><div><p class="eyebrow">카드가 궁금하다면</p><h2>팩 속 카드, 먼저 둘러봐요.</h2></div><RouterLink to="/catalog">카드 도감 펼치기 ↗</RouterLink></section>
    <FirstPackPreview :signed-in="personal" :preparation-path="preparationPath" :accounts-unavailable="accountsUnavailable" />
  </template>
  <template v-else-if="route.path === '/oripa'">
    <section class="intro"><h1>마음에 드는 팩을 골라요.</h1><p>표시된 금액은 체험용이에요. 실제 돈은 보내지 않아요.</p></section>
    <OriginalSeriesShelf compact/>
    <div class="chips amount-tabs" aria-label="체험 금액 고르기"><button v-for="amount in [0,1000,5000,10000]" :key="amount" :class="{active:filter===amount}" :aria-pressed="filter===amount" @click="filter=amount">{{ amount ? money(amount) : '전체' }}</button></div>
    <p class="result-count" role="status">{{visiblePacks.length}}개 팩 · 팩별 저축 기준 금액을 확인해 보세요.</p>
    <div class="pack-grid quiet-pack-grid"><RouterLink v-for="p in visiblePacks" :key="p.id" :to="{path:`/packs/${p.id}`,query:filter?{amount:filter}:undefined}" class="pack-item"><div class="pack-stage" :style="!p.catalogPackId&&!p.originalSeriesId?{background:p.color+'55'}:undefined"><PackShowcase :pack="p" variant="list" /></div><p class="eyebrow">{{p.catalogPackId?'도감 수집 카드':'오리파 오리지널'}}</p><h2>{{ p.name }} <span>↗</span></h2><p>카드 {{p.cardCount??p.cards.length}}종 · 한 번에 한 장</p><strong>{{money(p.amountKrw)}} <small>저축 기준 금액</small></strong></RouterLink></div>
  </template>
  <template v-else-if="route.path === '/my'">
    <section class="intro"><h1>내가 모은 순간들.</h1></section>
    <section v-if="simulationControlsEnabled" class="my-summary"><p>지금까지 쌓은 모의 저축액</p><h1>{{money(store.total)}}</h1><span>이번 달 {{money(store.monthly)}}</span><small>실제 은행 잔액과는 달라요.</small></section>
    <RouterLink v-if="serverMode&&(auth.mail.emailVerification||auth.mail.passwordReset)" to="/account/security" class="text-link">내 계정과 이메일 확인 →</RouterLink>
    <section v-if="!simulationControlsEnabled" class="my-summary"><p>나의 저축과 수집</p><h1>내 기록</h1><small>계좌 이체가 가능해지면 완료된 저축 금액을 여기에서 볼 수 있어요.</small></section><div class="my-links"><RouterLink v-if="serverMode" to="/collectors/today">오늘의 콜렉터 <b>오늘 순위·공개 설정 →</b></RouterLink><RouterLink to="/history"><UiIcon name="history"/>저축 기록 <b>{{store.history.length}}건 →</b></RouterLink><RouterLink to="/collection"><UiIcon name="collection"/>카드 컬렉션 <b>{{store.collection.reduce((n,c)=>n+c.count,0)}}장 →</b></RouterLink><RouterLink to="/accounts/linked"><UiIcon name="accounts"/>계좌 연결·관리 <b>연결한 계좌 보기 →</b></RouterLink></div>

  </template>
  <template v-else-if="route.path === '/collection'">
    <section class="intro"><h1>내가 발견한 조각들.</h1><p>{{store.collection.length}}종 · {{store.collection.reduce((n,c)=>n+c.count,0)}}장 · 내 컬렉션</p><p v-if="store.collection.some(c=>c.card.virtualOnly)" class="small-note">가상으로 모은 카드 기록이에요. 실물 상품은 지급되지 않아요.</p></section>
    <div class="collection-filters"><label>시리즈<select v-model="collectionSeries" aria-label="컬렉션 시리즈"><option>전체</option><option v-for="key in collectionSeriesOptions" :key="key" :value="key">{{seriesLabel(key)}}</option></select></label><RouterLink to="/history" class="text-link">전체 저축 기록 보기 →</RouterLink></div>
    <div class="chips" aria-label="카드 등급 선택"><button v-for="r in ['전체',...new Set(catalogSeries?.cards.map(c=>c.rarity)??seriesCollection.map(c=>c.card.rarity))]" :key="r" :class="{active:rarity===r}" :aria-pressed="rarity===r" @click="rarity=r">{{r}}</button></div>
    <div v-if="!visibleCollection.length" class="empty">여기는 아직 비어 있어요. 다른 등급을 고르거나 팩을 둘러보세요.<br><RouterLink to="/oripa">다음 조각 만나러 가기 →</RouterLink></div>
    <div v-else class="collection-grid"><article v-for="c in collectionPageItems" :key="c.card.id"><button class="card-open" @click="openCard(c)" :aria-label="c.card.name+' 카드 상세 보기'"><GeoCard :card="c.card" :effect-level="c.upgrade?.level" /><span class="card-open__hint">카드 자세히 보기 ↗</span></button><h3>{{c.card.name}} <small>×{{c.count}}</small></h3><p>{{seriesLabel(seriesKey(c.card))}} · {{c.card.rarity}}</p><CollectionUpgrade v-if="serverMode&&c.upgrade?.supported" :entry="c" /></article></div>
    <section v-if="catalogSeries" class="v16-series-progress" aria-labelledby="series-progress-title">
      <h2 id="series-progress-title">{{catalogSeries.name}} 수집 현황</h2>
      <p>전체 {{catalogSeries.cards.length}}종 중 {{seriesOwnedCount}}종 수집</p>
      <progress :value="seriesOwnedCount" :max="catalogSeries.cards.length" :aria-label="catalogSeries.name+' 수집 진행률'"/>
      <details v-if="missingSeriesCards.length">
        <summary>아직 모으지 못한 카드 {{missingSeriesCards.length}}종</summary>
        <ul class="v16-binder-pockets"><li v-for="card in missingSeriesCards" :key="card.id">
          <span aria-hidden="true" class="v16-empty-pocket">?</span><strong>{{card.name}}</strong><small>{{card.id}} · {{card.rarity}}</small><small>미획득</small>
        </li></ul>
      </details>
    </section>
    <nav v-if="collectionPageCount>1" class="v16-pagination" aria-label="도감 페이지"><button class="secondary" :disabled="collectionPage<=1" @click="collectionPage--">이전</button><span role="status">{{collectionPage}} / {{collectionPageCount}}</span><button class="secondary" :disabled="collectionPage>=collectionPageCount" @click="collectionPage++">다음</button></nav>
    <ModalDialog v-if="selectedCard" v-model:open="cardDialogOpen" :title="selectedCard.card.name" labelled-by="collection-card-title" class="collection-card-dialog"><div class="collection-card-detail"><GeoCard :card="selectedCard.card" :effect-level="selectedCard.upgrade?.level"/></div><dl class="card-metadata"><div><dt>시리즈</dt><dd>{{seriesLabel(seriesKey(selectedCard.card))}}</dd></div><div v-if="selectedCard.card.originalArt?.id||selectedCard.card.cardNumber"><dt>카드 번호</dt><dd>{{selectedCard.card.originalArt?.id??selectedCard.card.cardNumber}}</dd></div><div><dt>보유</dt><dd>{{selectedCard.count}}장 · {{selectedCard.card.rarity}}</dd></div></dl><p v-if="selectedCard.card.originalArt?.quote" class="card-quote">{{selectedCard.card.originalArt.quote}}</p><p v-if="selectedCard.card.originalArt?.story">{{selectedCard.card.originalArt.story}}</p><section class="card-records"><h3>이 카드의 획득 기록</h3><p v-if="!selectedCardHistory.length" class="muted">개별 기록은 전체 저축 기록에서 확인해 주세요.</p><RouterLink v-for="record in selectedCardHistory" :key="record.opening.id" :to="`/transaction/${record.opening.id}`" @click="cardDialogOpen=false">{{new Date(record.opening.createdAt).toLocaleDateString('ko-KR',{timeZone:'Asia/Seoul'})}} · {{record.opening.packName}} →</RouterLink></section><template #actions><RouterLink to="/history" class="secondary" @click="cardDialogOpen=false">전체 저축 기록 보기 →</RouterLink></template></ModalDialog>
  </template>
  <template v-else-if="route.path === '/history'">
    <section class="intro"><h1>내 저축 이야기.</h1><p>도착이 확인된 금액만 더해요. 실패·확인 중·되돌린 금액은 빠져요.</p></section>
    <section class="history-summary"><p>{{month}} · 도착 완료 모의저축 합계</p><strong>{{money(summary(store.history,month))}}</strong><small>선택한 월 전체의 성공 금액이에요. 아래 상태 필터와는 별도로 계산해요.</small></section>
    <div class="history-controls"><div class="v16-month-controls" role="group" aria-label="기록 월 이동"><button class="secondary" type="button" @click="shiftMonth(-1)">이전 달</button><button class="secondary" type="button" :disabled="month>=currentMonth" @click="shiftMonth(1)">다음 달</button></div><label>월 <input type="month" v-model="month" :max="currentMonth" /></label><label>상태 <select v-model="historyStatus" aria-label="상태"><option>전체</option><option v-for="(label,key) in statusLabel" :key="key" :value="key">{{label}}</option></select></label></div>
    <p class="result-count" role="status">조회 결과 {{history.length}}건</p>
    <div v-if="!history.length" class="empty">선택한 달의 기록은 0건이에요. 팩을 둘러보고 다음 기록을 준비해 보세요.</div>
    <RouterLink v-for="v in history" :key="v.opening.id" :to="`/transaction/${v.opening.id}`" class="history-row"><div><span class="badge" :class="v.opening.status.toLowerCase()">{{statusLabel[v.opening.status]}}</span><h3>{{v.opening.packName}}</h3><small>{{new Date(v.opening.createdAt).toLocaleString('ko-KR',{timeZone:'Asia/Seoul'})}}</small><small>{{v.opening.targetSnapshot}}</small></div><strong>{{money(v.opening.amountKrw)}} →</strong></RouterLink>
  </template>
</template>
<style scoped>
.original-series-link{display:grid;gap:5px;position:relative;margin:0 0 28px;padding:24px 28px;border:1px solid #c5b58a;border-radius:12px;background:linear-gradient(120deg,#e5e7d7,#f5ecd8);color:#3e553b}.original-series-link>span{font-size:9px;letter-spacing:.16em;color:#8c7048}.original-series-link>strong{font-size:21px;letter-spacing:-.04em}.original-series-link>small{font-size:12px;color:#6e755e}@media(max-width:540px){.original-series-link{padding:20px}.original-series-link>strong{font-size:18px}}
</style>
<style scoped>
.home-grid>.home-feature{display:grid;grid-template-columns:minmax(0,1fr) 228px;align-items:center;gap:12px 10px;min-height:390px;padding:32px 34px 26px;border:1px solid #d9dfeb;border-radius:12px;background:radial-gradient(circle at 80% 28%,#f5f7fd80,transparent 45%),linear-gradient(120deg,#e6ecf6,#e2e9f4 65%,#e9edf5);color:#293b53;box-shadow:0 12px 38px #35496a05}.home-feature .hero-copy{width:auto;max-width:none;position:relative;z-index:2;min-width:0}.home-feature .pill{display:inline-flex;align-items:center;min-height:30px;padding:5px 12px;background:#f8fafde6;border:1px solid #ffffff94;color:#526482;font-size:12px;line-height:1.5;border-radius:20px}.home-feature .hero-copy h2{font-size:36px;line-height:1.35;letter-spacing:-1.6px;margin:18px 0 14px;color:#293b53}.home-feature .hero-copy>p{font-size:14px;line-height:1.85;max-width:none;word-break:keep-all;text-wrap:pretty;color:#61718a}.hero-series-name{display:inline-flex;align-items:center;gap:7px;margin-top:18px;font-size:13px;color:#425774}.hero-series-name::before{content:'';width:5px;height:5px;border-radius:50%;background:#879cb9}.home-feature .hero-art{position:relative;top:auto;right:auto;width:228px;height:280px;transform:none;display:grid;place-items:center;isolation:isolate}.home-feature .hero-art::before{content:'';position:absolute;width:216px;height:216px;border-radius:50%;background:radial-gradient(circle at 40% 35%,#f7f9fd,#d4deee);box-shadow:0 0 0 16px #f7f9fc36;z-index:-1}.home-feature .hero-art::after{content:'';position:absolute;inset:22px 3px;border:1px solid #a7b8d34d;border-radius:50%;transform:rotate(-25deg) scaleY(.8);z-index:-1}.home-feature .hero-footer{position:relative;left:auto;right:auto;bottom:auto;grid-column:1/-1;width:auto;margin:8px 0 0;padding-top:20px;border-top:1px solid #c5cfdf9e;gap:12px;z-index:2}.home-feature .hero-footer>strong{font-size:23px;color:#293b53;white-space:nowrap}.home-feature .hero-footer strong>span{font-size:12px;color:#61718a;font-weight:400}.hero-action{display:inline-flex;align-items:center;gap:12px;font-size:13px;white-space:nowrap;color:#344c70}.hero-action>span{display:grid;place-items:center;width:38px;height:38px;border-radius:50%;background:#344b72;color:#fff;font-size:20px;transition:transform .2s}.home-feature:hover .hero-action>span{transform:translate(2px,-2px)}@media(min-width:801px) and (max-width:1100px){.home-grid>.home-feature{grid-template-columns:minmax(0,1fr) 190px;padding:28px;gap:12px 0}.home-feature .hero-art{width:190px}.home-feature .hero-art::before{width:190px;height:190px}.home-feature .hero-copy h2{font-size:31px}}@media(max-width:540px){.home-grid>.home-feature{grid-template-columns:minmax(0,1fr);min-height:0;gap:0;padding:26px 26px 24px}.home-feature .hero-copy h2{font-size:31px;margin:16px 0 10px}.home-feature .hero-copy>p{max-width:none;font-size:13px}.hero-series-name{margin-top:12px;font-size:12px}.home-feature .hero-art{width:100%;height:260px;margin:4px auto 14px}.home-feature .hero-art::before{width:210px;height:210px}.home-feature .hero-art::after{inset:18px 10%;}.home-feature .hero-footer{margin:0;padding-top:16px}.home-feature .hero-footer>strong{font-size:22px}.home-feature .hero-footer strong>span{font-size:11px}.hero-action{gap:8px;font-size:12px}.hero-action>span{width:34px;height:34px}}@media(max-width:350px){.home-grid>.home-feature{padding:24px 22px 22px}.hero-action{font-size:11px;gap:6px}.home-feature .hero-footer>strong{font-size:20px}.home-feature .hero-footer strong>span{font-size:10px}}@media(prefers-reduced-motion:reduce){.hero-action>span{transition:none}.home-feature:hover .hero-action>span{transform:none}}
</style>

<style scoped>
.home-grid>.home-feature{background:linear-gradient(118deg,#f0f2e9 0%,#f8f5ed 61%,#e9edef 100%);border-color:#dce3d6;box-shadow:none;color:#293431}.home-feature .hero-copy h2{color:#293431}.home-feature .hero-copy>p,.hero-series-name{color:#71806b}.home-feature .pill{background:#f8faf0b3;border-color:#dce3d6;color:#64795a}.home-feature .hero-art::before,.home-feature .hero-art::after{display:none}.home-feature .hero-footer{border-color:#dce3d6}.home-feature .hero-footer>strong,.hero-action{color:#425c47}.home-feature .hero-footer strong>span{color:#71806b}.hero-action>span{background:#425c47}.home-grid>.summary-panel{background:linear-gradient(135deg,#edf1e5,#f7f6ed);border-color:#dce3d6}.home-grid>.summary-panel .mini-orbit{color:#d6dfc6}.pack-stage{background:linear-gradient(135deg,#f0f2e9,#f8f5ed 67%,#edf0ef)!important}.original-series-section--compact{background:#f0f2e9;border-color:#dce3d6}
</style>
