<script setup lang="ts">
import LayoutHeading from '../components/LayoutHeading.vue'
import {simulationControlsEnabled} from '../api/mode.js'
import { computed, inject, nextTick, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type {Card,CollectionEntry,OpeningView,Pack} from '../../../../packages/contracts/index.js'
import GeoCard from '../components/GeoCard.vue'
import CollectionUpgrade from '../components/CollectionUpgrade.vue'
import { binderPage,binderPageSize,createBinderPockets } from '../data/collection-binder.js'
import PackShowcase from '../components/PackShowcase.vue'
import PackListRow from '../components/PackListRow.vue'
import FirstPackPreview from '../components/FirstPackPreview.vue'
import { statusText, transferDisplayKey } from '../api/ux-copy.js'
import { api, serverMode, useDemo } from '../stores/demo.js'
import { ServerSavingsApi } from '../api/server.js'
import { kstMonth, summary } from '../api/mock.js'
import { useAuth } from '../stores/auth.js'
import { loginLocation, safeHistoryQuery } from '../api/navigation.js'
import {originalSavingAmounts} from '../data/original-series.js'
import OriginalSeriesShelf from '../components/OriginalSeriesShelf.vue'
import ModalDialog from '../components/ModalDialog.vue'
import UiIcon from '../components/UiIcon.vue'
import BinderFilterRail from '../components/BinderFilterRail.vue'
import {originalSeries} from '../data/original-series.js'
import {layoutSessionKey} from '../layout-session.js'
const sessionActions=inject(layoutSessionKey)
const logoutDialogOpen=ref(false)
async function confirmLogout(){
 if(!sessionActions||sessionActions.logoutBusy.value)return
 await sessionActions.logout()
 logoutDialogOpen.value=false
}
const store = useDemo(), route = useRoute(), router=useRouter(), auth = useAuth()
const personal = computed(() => !serverMode || !!auth.member)
const homePacks=ref<Pack[]>([])
const packs = computed(() => (serverMode&&route.path==='/'?homePacks.value:store.packs).filter(p=>!p.originalSeriesId||p.amountKrw===originalSavingAmounts[p.originalSeriesId]).sort((a,b)=>a.amountKrw-b.amountKrw||Number(!!b.originalSeriesId)-Number(!!a.originalSeriesId)||a.name.localeCompare(b.name)))
const featuredPacks=computed(()=>[1000,5000,10000].map(amount=>packs.value.find(p=>p.originalSeriesId&&p.amountKrw===amount)??packs.value.find(p=>p.amountKrw===amount)).filter((p):p is NonNullable<typeof p>=>!!p))
const accountsUnavailable = computed(() => personal.value && (!store.accounts.some(a => a.role === 'SOURCE') || !store.accounts.some(a => a.role === 'TARGET' && a.depositCapability === 'ELIGIBLE')))
const preparationPath = computed(() => !accountsUnavailable.value && packs.value[0] ? `/packs/${packs.value[0].id}` : '/oripa')
const money = (n: number) => `${n.toLocaleString('ko-KR')}원`
const filter=computed({get:()=>[1000,5000,10000].includes(Number(route.query.amount))?Number(route.query.amount):0,set:amount=>{void router.replace({query:{...route.query,amount:amount?String(amount):undefined}})}})
const rarityOpen=ref(false),rarityButton=ref<HTMLButtonElement>()
function closeRarity(restoreFocus=false){
 if(!rarityOpen.value)return
 rarityOpen.value=false
 if(restoreFocus)rarityButton.value?.focus()
}
function selectRarity(key:string){rarity.value=key;closeRarity(true)}
const rarity = ref('전체'), historyStatus = ref('전체'), collectionSeries=ref('전체'),selectedCardId=ref(''),cardDialogOpen=ref(false)
const seriesKey=(card:Card)=>card.originalArt?.id.split('-')[0]??(card.sourceCardId?'catalog':'demo')
const seriesLabel=(key:string)=>originalSeries.find(s=>s.code===key)?.name??(key==='catalog'?'도감 카드':'직접 만든 카드')
const collectionSeriesOptions=computed(()=>[...new Set([...originalSeries.map(s=>s.code),...store.collection.map(c=>seriesKey(c.card))])])
const binderIndexChoices=computed(()=>[{key:'전체',label:'전체'},...collectionSeriesOptions.value.map(key=>({key,label:seriesLabel(key)}))])
const seriesCollection=computed(()=>store.collection.filter(c=>collectionSeries.value==='전체'||seriesKey(c.card)===collectionSeries.value))
const catalogSeries=computed(()=>originalSeries.find(s=>s.code===collectionSeries.value))
const ownedSeriesIds=computed(()=>new Set(seriesCollection.value.flatMap(c=>c.card.originalArt && c.count>0 ? [c.card.originalArt.id] : [])))
const seriesOwnedCount=computed(()=>catalogSeries.value?.cards.filter(c=>ownedSeriesIds.value.has(c.id)).length??0)
const selectedCard=computed(()=>store.collection.find(c=>c.card.id===selectedCardId.value))
const upgradeControl=ref<InstanceType<typeof CollectionUpgrade>>()
async function openUpgrade(undo:boolean){cardDialogOpen.value=false;await nextTick();await upgradeControl.value?.open(undo)}
const selectedCardHistory=computed(()=>store.history.filter(v=>v.grant?.card.id===selectedCard.value?.card.id))
function openCard(entry:CollectionEntry){selectedCardId.value=entry.card.id;cardDialogOpen.value=true}
watch(collectionSeries,()=>{rarity.value='전체';closeRarity()})
watch(()=>route.path,()=>closeRarity())
watch(selectedCard,entry=>{if(!entry)cardDialogOpen.value=false})
const month = ref(kstMonth(new Date().toISOString()))
const currentMonth=kstMonth(new Date().toISOString())
watch([()=>route.path,()=>route.query.month,()=>route.query.status],([path,m,s])=>{if(path!=='/history')return;const safe=safeHistoryQuery(m,s);if(safe.month&&safe.month<=currentMonth)month.value=safe.month;else if(m!==undefined) month.value=currentMonth; if(safe.status)historyStatus.value=safe.status;else if(s!==undefined)historyStatus.value='전체'},{immediate:true})
function openMonthPicker(event:MouseEvent){
 const input=event.currentTarget as HTMLInputElement
 // An optional enhancement for browsers that expose native showPicker.
 try { input.showPicker?.() } catch { /* Native input remains usable. */ }
}
function shiftMonth(offset:number){
 const [year,m]=month.value.split('-').map(Number)
 if(!year||!m)return
 const date=new Date(Date.UTC(year,m-1+offset,1))
 month.value=date.toISOString().slice(0,7)
}
const heroPack=computed(()=>featuredPacks.value.find(p=>p.amountKrw===filter.value)??packs.value[0])
const collectionPage=ref(1)
watch([rarity,collectionSeries],()=>{collectionPage.value=1})
const visiblePacks = computed(() => packs.value.filter(p => !filter.value || p.amountKrw === filter.value))
const visibleCollection = computed(() => seriesCollection.value.filter(c => rarity.value === '전체' || c.card.rarity === rarity.value))
const knownCards=originalSeries.flatMap(s=>s.cards)
const catalogueFilter=computed(()=>collectionSeries.value==='전체'?knownCards:catalogSeries.value?.cards??[])
const rarityChoices=computed(()=>['전체',...new Set([...catalogueFilter.value.map(c=>c.rarity),...seriesCollection.value.map(c=>c.card.rarity)])].map(key=>({key,label:key})))
const binderItems=computed(()=>createBinderPockets(seriesCollection.value,knownCards,catalogueFilter.value,rarity.value))
const collectionPageCount=computed(()=>Math.max(1,Math.ceil(binderItems.value.length/binderPageSize)))
const collectionPageItems=computed(()=>binderPage(binderItems.value,Math.min(collectionPage.value,collectionPageCount.value)))
watch(collectionPageCount,value=>{collectionPage.value=Math.min(collectionPage.value,value)})
const historyFilters=[{id:'전체',name:'전체'},{id:'COMPLETE',name:'완료'},{id:'PENDING',name:'확인 중'},{id:'FAILED',name:'실패'}]
const historyTimestamp=(v:OpeningView)=>v.transfer.status==='SUCCEEDED'&&v.opening.transferSucceededAt?v.opening.transferSucceededAt:v.opening.createdAt
const history = computed(() => store.history.filter(v => {
 if(kstMonth(historyTimestamp(v))!==month.value)return false
 if(historyStatus.value==='COMPLETE')return v.transfer.status==='SUCCEEDED'
 if(historyStatus.value==='PENDING')return ['CREATED','REQUESTED','PROCESSING','UNKNOWN','DEBIT_ONLY'].includes(v.transfer.status)||['CREATED','REQUESTED','PROCESSING','UNKNOWN'].includes(v.opening.status)
 if(historyStatus.value==='FAILED')return ['FAILED','REVERSED'].includes(v.transfer.status)||['FAILED','REVERSED'].includes(v.opening.status)
 return true
}).sort((a,b)=>Date.parse(historyTimestamp(b))-Date.parse(historyTimestamp(a))))
const allOriginalIds=computed(()=>new Set(originalSeries.flatMap(s=>s.cards.map(c=>c.id))))
const allOriginalOwned=computed(()=>new Set(store.collection.filter(c=>c.count>0&&c.card.originalArt&&allOriginalIds.value.has(c.card.originalArt.id)).map(c=>c.card.originalArt!.id)).size)
const visibleMonth=computed(()=>{const [y,m]=month.value.split('-');return y&&m?`${y}년 ${Number(m)}월`:'월 선택'})

const rowState=(v:OpeningView)=>transferDisplayKey(v.transfer.status,v.opening.status)
const catalogPending=ref(true),extraRows=ref(0)
const featuredIds=computed(()=>new Set(featuredPacks.value.map(p=>p.id)))
const pickerPacks=computed(()=>{
 const preferred=visiblePacks.value.filter(p=>featuredIds.value.has(p.id))
 const remaining=visiblePacks.value.filter(p=>!featuredIds.value.has(p.id))
 return [...preferred,...remaining.slice(0,extraRows.value||(!preferred.length?12:0))]
})
watch(filter,()=>{extraRows.value=0})
const dashboardState=ref<'loading'|'ready'|'error'>('loading')
let dashboardRun=0
async function refreshDashboard(){
 const run=++dashboardRun;dashboardState.value='loading';catalogPending.value=true
 try{
   if(route.path==='/'&&api instanceof ServerSavingsApi){
      const {data}=await api.listHomePacks()
      if(run===dashboardRun)homePacks.value=data
   }else await store.refresh()
   if(run===dashboardRun)dashboardState.value='ready'
 }
 catch{if(run===dashboardRun)dashboardState.value='error'}
 finally{if(run===dashboardRun)catalogPending.value=false}
}
watch([()=>auth.member?.id,()=>route.path],()=>void refreshDashboard(),{immediate:true})
const savingsRequest=ref<'loading'|'ready'|'unavailable'|'error'>('loading')
const homeHasConfirmedHistory=ref<boolean>()
const savingsTotals=ref<{month:string;totalKrw:number;monthlyKrw:number}>()
let savingsRun=0
async function loadSavingsSummary(){
 const run=++savingsRun,id=auth.member?.id,path=route.path
 savingsTotals.value=undefined;homeHasConfirmedHistory.value=undefined
 if(!id||!(api instanceof ServerSavingsApi)||!['/','/my','/history'].includes(path))return
 const requested=path==='/history'?month.value:currentMonth
 if(!/^\d{4}-(0[1-9]|1[0-2])$/.test(requested)){savingsRequest.value='unavailable';return}
 savingsRequest.value='loading'
 try{
  const {data}=await api.confirmedSavingsSummary(requested,path==='/')
  if(run!==savingsRun||id!==auth.member?.id)return
  if(data.month!==requested){savingsRequest.value='error';return}
  if(data.state==='UNAVAILABLE'){homeHasConfirmedHistory.value=data.hasConfirmedHistory;savingsRequest.value='unavailable';return}
  if(data.state!=='READY'||!Number.isSafeInteger(data.totalKrw)||!Number.isSafeInteger(data.monthlyKrw)||data.monthlyKrw<0||data.monthlyKrw>data.totalKrw){savingsRequest.value='error';return}
  savingsTotals.value=data;savingsRequest.value='ready'
 }catch{if(run===savingsRun&&id===auth.member?.id)savingsRequest.value='error'}
}
watch([()=>auth.member?.id,()=>route.path,month],()=>void loadSavingsSummary(),{immediate:true})
const retryDashboard=()=>{void refreshDashboard();void loadSavingsSummary()}
const displayedMonthly=computed(()=>serverMode?savingsTotals.value?.monthlyKrw??0:store.monthly)
function savingsStatus(period?:string){
 if(!personal.value)return {kind:'guest',text:'로그인 후 확인'}
 if(serverMode&&savingsRequest.value==='loading')return {kind:'loading',text:'저축 기록 확인 중'}
 if(serverMode&&savingsRequest.value==='error')return {kind:'error',text:'저축 기록을 불러오지 못했어요'}
 if(serverMode&&savingsTotals.value&&(!period||period===savingsTotals.value.month))return {kind:'amount',text:money(period?savingsTotals.value.monthlyKrw:savingsTotals.value.totalKrw)}
 if(serverMode&&route.path==='/'&&savingsRequest.value==='unavailable')
  return homeHasConfirmedHistory.value===false?{kind:'empty',text:'입금이 확인된 기록 없음'}:{kind:'unavailable',text:'저축액 집계 준비 중'}
 if(dashboardState.value==='loading')return {kind:'loading',text:'저축 기록 확인 중'}
 if(dashboardState.value==='error')return {kind:'error',text:'저축 기록을 불러오지 못했어요'}
 if(!serverMode&&simulationControlsEnabled)return {kind:'amount',text:money(period?summary(store.history,period):store.total)}
 const complete=store.history.some(v=>v.transfer.status==='SUCCEEDED'&&(!period||!!v.opening.transferSucceededAt&&kstMonth(v.opening.transferSucceededAt)===period))
 return complete?{kind:'unavailable',text:'저축액 집계 준비 중'}:{kind:'empty',text:'입금이 확인된 기록 없음'}
}
const homeSavings=computed(()=>savingsStatus(currentMonth))
const overallSavings=computed(()=>savingsStatus())
const periodSavings=computed(()=>savingsStatus(month.value))
const collectionEmpty=computed(()=>store.collection.length>0?'선택한 조건에 맞는 카드가 없어요.':'아직 모은 카드가 없어요.')
function clearCollectionFilters(){rarity.value='전체';collectionSeries.value='전체'}

</script>
<template>
  <LayoutHeading v-if="route.path==='/collection' || route.path==='/history'" :title="route.path==='/collection'?'내 도감':'저축 기록'" back="/my" back-label="내 기록으로 돌아가기"/>
  <div v-if="store.error" class="alert" role="alert">{{ store.error }}</div>
  <RouterLink v-if="personal && store.pending" :to="`/transaction/${store.pending.opening.id}`" class="pending-strip">전에 보낸 기록의 결과를 확인하고 있어요 <span>결과 이어보기 →</span></RouterLink>
  <template v-if="route.path === '/'">
    <section class="v16-month binder-page" aria-labelledby="monthly-title">
      <span class="binder-tab" aria-hidden="true"><UiIcon name="savings"/></span>
      <div><h1 id="monthly-title">이번 달 저축액</h1>
        <p class="v16-savings-value" :data-kind="homeSavings.kind" role="status">{{homeSavings.text}}</p>
        <button v-if="homeSavings.kind==='error'" type="button" class="text-link v16-text-button" @click="retryDashboard">다시 시도</button>
        <RouterLink v-else :to="personal?'/history':loginLocation('/history')" class="text-link">저축 기록 보기 <UiIcon name="chevron"/></RouterLink>
      </div>
      <img src="/assets/brand/moa.webp" width="132" height="132" alt=""/>
    </section>
    <section class="v16-home-packs" aria-labelledby="recommend-title">
      <div class="v16-section-head"><h2 id="recommend-title">어떤 시작이 끌리나요?</h2></div>
      <div class="chips v16-home-amounts" role="group" aria-label="추천 팩 저축 기준 금액"><button v-for="amount in [1000,5000,10000]" :key="amount" type="button" :disabled="!featuredPacks.some(p=>p.amountKrw===amount)" :class="{active:heroPack?.amountKrw===amount}" :aria-pressed="heroPack?.amountKrw===amount" @click="filter=amount">{{money(amount)}}</button></div>
      <RouterLink v-if="heroPack" :to="{path:`/packs/${heroPack.id}`,query:filter?{amount:filter,from:'home'}:{from:'home'}}" class="v16-feature" :aria-label="(heroPack.catalogPackName??heroPack.name)+' 팩 살펴보기'">
        <span class="feature-bookmark" aria-hidden="true"><UiIcon name="pack"/></span>
        <div class="v16-feature-art"><PackShowcase :pack="heroPack" variant="hero"/></div>
        <div class="v16-feature-copy"><h3>{{heroPack.catalogPackName??heroPack.name}}</h3>
          <p><strong class="v16-price">{{money(heroPack.amountKrw)}}</strong><span><UiIcon name="collection"/> 카드 {{heroPack.cardCount??heroPack.cards.length}}장</span></p>
          <span class="v16-feature-action">팩 살펴보기 <UiIcon name="chevron"/></span>
        </div>
      </RouterLink>
      <p v-else class="empty" role="status">{{catalogPending?'팩 목록을 불러오는 중이에요.':dashboardState==='error'?'팩 목록을 불러오지 못했어요.':'아직 살펴볼 팩이 없어요.'}}</p>
    </section>
    <div class="v16-section-head v16-preview-heading"><h2>첫 팩 미리보기</h2><RouterLink to="/catalog" class="text-link">카드 도감 보기</RouterLink></div>
    <FirstPackPreview :signed-in="personal" :preparation-path="preparationPath" :accounts-unavailable="accountsUnavailable" />
  </template>
  <template v-else-if="route.path === '/oripa'">
    <section class="v16-oripa-title binder-page binding-top">
      <h1>오리파</h1><img src="/assets/brand/moa.webp" width="50" height="50" alt=""/>
    </section>
    <div class="chips amount-tabs" role="group" aria-label="저축 기준 금액"><button v-for="amount in [0,1000,5000,10000]" :key="amount" :class="{active:filter===amount}" :aria-pressed="filter===amount" @click="filter=amount">{{amount?money(amount):'전체'}}</button></div>
    <p class="v16-oripa-note"><strong>작은 저축으로 도감을 채워요</strong><img src="/assets/brand/moa.webp" width="53" height="53" alt=""/></p>
    <p class="v16-visually-hidden result-count" role="status">{{catalogPending?'팩을 불러오는 중이에요.':visiblePacks.length+'개 팩'}}</p>
    <div class="v16-pack-list pack-grid">
      <PackListRow variant="oripa" v-for="p in pickerPacks" :key="p.id" :to="{path:`/packs/${p.id}`,query:filter?{amount:filter}:undefined}" :name="p.catalogPackName??p.name" :price="money(p.amountKrw)" :card-count="p.cardCount??p.cards.length">
        <template #artwork><PackShowcase :pack="p" variant="list"/></template>
        <template #status><span class="v16-row-available"><UiIcon name="check" aria-hidden="true"/> 둘러보기</span></template>
      </PackListRow>
    </div>
    <OriginalSeriesShelf compact/>
    <p v-if="!catalogPending&&!visiblePacks.length" class="empty">이 금액으로 둘러볼 팩이 아직 없어요.</p>
    <button v-if="visiblePacks.length>pickerPacks.length" class="secondary" type="button" @click="extraRows=(extraRows||(!pickerPacks.some(p=>featuredIds.has(p.id))?12:0))+12">다른 팩 더 보기</button>
  </template>
  <template v-else-if="route.path === '/my'">
    <section class="v16-notebook-title"><h1>내 기록</h1></section>
    <section class="my-summary v16-month binder-page">
      <span class="binder-tab" aria-hidden="true"><UiIcon name="savings"/></span>
      <div><h2>지금까지 쌓은 저축액</h2><p class="v16-savings-value" :data-kind="overallSavings.kind" role="status">{{overallSavings.text}}</p>
        <p v-if="overallSavings.kind==='amount'">이번 달 {{money(displayedMonthly)}}</p>
        <button v-if="overallSavings.kind==='error'" type="button" class="text-link v16-text-button" @click="refreshDashboard">다시 시도</button>
      </div><img src="/assets/brand/moa.webp" width="132" height="132" alt=""/>
    </section>
    <div class="my-links v16-my-links">
      <RouterLink to="/history"><UiIcon name="history"/>저축 기록 <b>{{dashboardState==='ready'?store.history.length+'건':'보기'}} →</b></RouterLink>
      <RouterLink to="/accounts/linked"><UiIcon name="accounts"/>계좌 연결·관리 <b>연결한 계좌 보기 →</b></RouterLink>
      <RouterLink v-if="serverMode" to="/account/security"><UiIcon name="shield"/><span>내 계정과 이메일 관리</span><UiIcon class="my-row-chevron" name="chevron"/></RouterLink>
      <button v-if="serverMode&&auth.member&&sessionActions" class="v16-my-signout" type="button" :disabled="sessionActions.logoutBusy.value" @click="logoutDialogOpen=true"><UiIcon name="logout"/><span>{{sessionActions.logoutBusy.value?'로그아웃 중…':'로그아웃'}}</span><UiIcon class="my-row-chevron" name="chevron"/></button>
    </div>
    <ModalDialog v-if="serverMode&&auth.member&&sessionActions" v-model:open="logoutDialogOpen" title="로그아웃할까요?" labelled-by="logout-dialog-title" initial-focus="cancel" :locked="sessionActions.logoutBusy.value">
      <template #actions>
        <button type="button" class="secondary" data-dialog-cancel :disabled="sessionActions.logoutBusy.value" @click="logoutDialogOpen=false">취소</button>
        <button type="button" class="primary" :disabled="sessionActions.logoutBusy.value" @click="confirmLogout">{{sessionActions.logoutBusy.value?'로그아웃 중…':'로그아웃'}}</button>
      </template>
    </ModalDialog>
  </template>
  <template v-else-if="route.path === '/collection'">
    <section class="v16-menu-intro binder-page binding-top"><h1>내 도감</h1><p v-if="dashboardState==='ready'">{{store.collection.length}}종 · {{store.collection.reduce((n,c)=>n+c.count,0)}}장</p></section>
    <BinderFilterRail v-model="collectionSeries" :choices="binderIndexChoices" variant="series" label="도감 시리즈" item-label="시리즈"/>
    <section id="owned-card-binder" class="collection-book binder-page" aria-label="카드 보관 바인더">
      <div v-if="dashboardState==='ready'" class="binder-progress-tools" @keydown.esc.stop="closeRarity(true)">
        <div class="binder-progress-row">
          <div class="v16-book-progress"><span>{{catalogSeries?.name??'오리지널 카드'}} 수집률</span><progress :value="catalogSeries?seriesOwnedCount:allOriginalOwned" :max="catalogSeries?.cards.length??allOriginalIds.size" aria-label="수집률"/><strong>{{catalogSeries?seriesOwnedCount:allOriginalOwned}} / {{catalogSeries?.cards.length??allOriginalIds.size}}종</strong></div>
          <button ref="rarityButton" type="button" class="binder-rarity-trigger" :aria-expanded="rarityOpen" aria-controls="binder-rarity-options" :aria-label="rarity==='전체'?'레어도':'레어도, '+rarity+' 적용 중'" :class="{'has-rarity':rarity!=='전체'}" @click="rarityOpen=!rarityOpen">
            <svg viewBox="0 0 16 16" width="15" height="15" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" aria-hidden="true" focusable="false"><path d="M2.5 4.5h11m-9 3.5h7m-5 3.5h3"/></svg>
            <span>레어도</span><i v-if="rarity!=='전체'" aria-hidden="true"/>
          </button>
        </div>
        <div v-show="rarityOpen" id="binder-rarity-options" class="binder-rarity-options" role="group" aria-label="카드 등급 선택">
          <button v-for="choice in rarityChoices" :key="choice.key" type="button" :aria-pressed="rarity===choice.key" @click="selectRarity(choice.key)">{{choice.label}}</button>
        </div>
      </div>
    <p v-if="dashboardState==='loading'" class="empty" role="status">내 도감을 펼치고 있어요.</p>
    <div v-else-if="dashboardState==='error'" class="empty"><p>내 도감을 불러오지 못했어요.</p><button class="text-link v16-text-button" type="button" @click="refreshDashboard">다시 시도</button></div>
    <div v-else-if="!visibleCollection.length" class="empty"><p>{{collectionEmpty}}</p><button v-if="store.collection.length" class="text-link v16-text-button" type="button" @click="clearCollectionFilters">필터 초기화</button><RouterLink v-else to="/oripa" class="text-link">팩 둘러보기 →</RouterLink></div>
    <div v-if="dashboardState==='ready'" class="collection-grid v16-pocket-grid" aria-label="카드 포켓">
      <article v-for="pocket in collectionPageItems" :key="pocket.key" class="v16-pocket" :data-pocket="pocket.kind" :data-pocket-key="pocket.key">
        <button v-if="pocket.kind==='owned'" type="button" class="card-open v16-pocket-button" @click="openCard(pocket.entry)" :aria-label="pocket.entry.card.name+' 카드 상세 보기'">
          <span class="v16-pocket-face"><GeoCard :card="pocket.entry.card" :effect-level="pocket.entry.upgrade?.level" /></span>
        </button>
        <div v-else class="v16-pocket-blank" :aria-hidden="pocket.kind==='empty'?'true':undefined">
          <span class="v16-pocket-face"><UiIcon name="savings" aria-hidden="true"/></span>
          <span v-if="pocket.kind==='missing'" class="v16-visually-hidden">미획득: {{pocket.card.name}}</span>
        </div>
      </article>
    </div>
    </section>

    <nav v-if="dashboardState==='ready'&&collectionPageCount>1" class="v16-pagination" aria-label="도감 페이지"><button class="secondary" :disabled="collectionPage<=1" @click="collectionPage--">이전</button><span role="status">{{collectionPage}} / {{collectionPageCount}}</span><button class="secondary" :disabled="collectionPage>=collectionPageCount" @click="collectionPage++">다음</button></nav>
    <ModalDialog v-if="selectedCard" v-model:open="cardDialogOpen" :title="selectedCard.card.name" labelled-by="collection-card-title" class="collection-card-dialog"><div class="collection-card-detail"><GeoCard :card="selectedCard.card" :effect-level="selectedCard.upgrade?.level"/></div><dl class="card-metadata"><div><dt>시리즈</dt><dd>{{seriesLabel(seriesKey(selectedCard.card))}}</dd></div><div v-if="selectedCard.card.originalArt?.id||selectedCard.card.cardNumber"><dt>카드 번호</dt><dd>{{selectedCard.card.originalArt?.id??selectedCard.card.cardNumber}}</dd></div><div><dt>보유</dt><dd>{{selectedCard.count}}장 · {{selectedCard.card.rarity}}</dd></div></dl><section v-if="serverMode&&selectedCard.upgrade?.supported" class="v16-card-management">
      <p>총 획득 {{selectedCard.upgrade.totalAcquired}}장 · 사용 중 {{selectedCard.upgrade.usedQuantity}}장</p>
      <p v-if="selectedCard.upgrade.suspended" class="alert">재료의 환입으로 강화 효과가 중지됐어요. 마지막 강화부터 되돌려 주세요.</p>
      <div class="upgrade-actions">
        <button v-if="(selectedCard.upgrade.recordedLevel<2&&!selectedCard.upgrade.suspended)||upgradeControl?.hasPending" class="secondary" type="button" @click="openUpgrade(false)">중복 강화 확인</button>
        <button v-if="selectedCard.upgrade.latestActionId" class="text-link v16-text-button" type="button" @click="openUpgrade(true)">마지막 강화 되돌리기</button>
      </div>
    </section><p v-if="selectedCard.card.originalArt?.quote" class="card-quote">{{selectedCard.card.originalArt.quote}}</p><p v-if="selectedCard.card.originalArt?.story">{{selectedCard.card.originalArt.story}}</p><section class="card-records"><h3>이 카드의 획득 기록</h3><p v-if="!selectedCardHistory.length" class="muted">개별 기록은 전체 저축 기록에서 확인해 주세요.</p><RouterLink v-for="record in selectedCardHistory" :key="record.opening.id" :to="`/transaction/${record.opening.id}`" @click="cardDialogOpen=false">{{new Date(record.opening.createdAt).toLocaleDateString('ko-KR',{timeZone:'Asia/Seoul'})}} · {{record.opening.packName}} →</RouterLink></section><template #actions><RouterLink to="/history" class="secondary" @click="cardDialogOpen=false">전체 저축 기록 보기 →</RouterLink></template></ModalDialog>
    <CollectionUpgrade v-if="serverMode&&selectedCard?.upgrade?.supported" :key="selectedCard.card.id" ref="upgradeControl" :entry="selectedCard"/>
  </template>
  <template v-else-if="route.path === '/history'">
    <div class="record-detail-shell">
      <section class="history-summary binder-page record-overview" aria-labelledby="record-month-summary">
        <div>
          <p class="eyebrow">월별 저축</p>
          <h2 id="record-month-summary">선택한 월 합계</h2>
          <p class="v16-savings-value" :data-kind="periodSavings.kind" role="status">{{periodSavings.text}}</p>
          <small v-if="periodSavings.kind==='amount'">입금 완료 기준</small>
          <p class="record-summary-note">저축 계좌에 입금이 확인된 금액만 합산해요. 되돌려진 이체는 합계에서 빠져요.</p>
        </div>
        <span class="record-detail-icon" aria-hidden="true"><UiIcon name="savings"/></span>
        <div class="history-controls v16-history-controls">
          <div class="v16-month-controls" role="group" aria-label="기록 월 이동"><button class="secondary" type="button" aria-label="이전 달" @click="shiftMonth(-1)">‹</button><label class="v16-month-picker"><strong aria-hidden="true">{{visibleMonth}}</strong><input type="month" v-model="month" :max="currentMonth" aria-label="기록 월 선택" @click="openMonthPicker"/></label><button class="secondary" type="button" aria-label="다음 달" :disabled="month>=currentMonth" @click="shiftMonth(1)">›</button></div>
        </div>
      </section>
      <section class="record-activity" aria-labelledby="record-activity-title" :aria-busy="dashboardState==='loading'">
        <div class="record-activity-heading"><h2 id="record-activity-title">거래 내역</h2><p v-if="dashboardState==='ready'" class="result-count" role="status">조회 결과 {{history.length}}건</p></div>
        <div class="chips v16-history-filters" role="group" aria-label="거래 결과 필터"><button v-for="f in historyFilters" :key="f.id" type="button" :class="{active:historyStatus===f.id}" :aria-pressed="historyStatus===f.id" @click="historyStatus=f.id">{{f.name}}</button></div>
        <p v-if="dashboardState==='loading'" class="record-list-state" role="status">저축 기록을 불러오는 중이에요.</p>
        <div v-else-if="dashboardState==='error'" class="record-list-state"><p>저축 기록을 불러오지 못했어요.</p><button class="secondary" type="button" @click="refreshDashboard">다시 시도</button></div>
        <div v-else-if="!history.length" class="record-list-state">
          <UiIcon name="history" aria-hidden="true"/>
          <p>{{historyStatus==='전체'?'선택한 달의 저축 기록이 없어요.':'선택한 조건에 맞는 저축 기록이 없어요.'}}</p>
          <button v-if="historyStatus!=='전체'" class="secondary" type="button" @click="historyStatus='전체'">전체 내역 보기</button>
        </div>
        <ul v-else class="record-timeline">
          <li v-for="v in history" :key="v.opening.id">
            <RouterLink :to="{path:`/transaction/${v.opening.id}`,query:safeHistoryQuery(month,historyStatus)}" class="history-row">
              <div class="record-entry-name"><span class="badge" :class="rowState(v).toLowerCase()">{{statusText(rowState(v))}}</span><h3>{{v.opening.packName}}</h3><small>{{new Date(historyTimestamp(v)).toLocaleString('ko-KR',{timeZone:'Asia/Seoul'})}}</small><small>{{v.opening.targetSnapshot}}</small></div>
              <span class="record-entry-total"><strong>{{money(v.opening.amountKrw)}}</strong><UiIcon name="chevron" aria-hidden="true"/></span>
            </RouterLink>
          </li>
        </ul>
      </section>
    </div>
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
<style scoped>
.record-detail-shell{width:min(100%,760px);min-width:0;margin-inline:auto;display:grid;grid-template-columns:minmax(0,1fr);gap:clamp(14px,3vw,25px);color:var(--ui-ink)}
.record-detail-shell .record-overview.history-summary.binder-page{box-sizing:border-box;min-inline-size:0;margin:0;padding:clamp(15px,3.2vw,28px);display:grid;grid-template-columns:minmax(0,1fr) auto;align-items:start;gap:12px;border-color:var(--ui-border);background:var(--paper-grain),var(--ui-surface);text-align:start}
.record-overview h2,.record-activity-heading h2{margin:0;font-size:clamp(16px,3.8vw,21px);line-height:1.35}
.record-summary-note{margin:6px 0 0;font-size:12px;line-height:1.6;color:var(--ui-muted);word-break:keep-all}
.record-detail-icon{display:grid;place-items:center;width:clamp(36px,9vw,55px);aspect-ratio:1;border-radius:14px;background:#f2e7c8;color:#746030}
.record-overview.history-summary .v16-history-controls{grid-column:1/-1;min-inline-size:0;margin:0;padding-top:12px;border-top:1px solid var(--ui-border)}
.record-overview.history-summary .v16-month-controls{box-sizing:border-box;display:grid;grid-template-columns:44px minmax(0,1fr) 44px;flex-wrap:initial;min-inline-size:0;max-inline-size:100%;column-gap:4px}
.record-overview.history-summary.binder-page .v16-month-controls strong{min-inline-size:0;font-family:inherit;font-size:clamp(14px,4.3vw,21px);font-weight:650;text-align:center;white-space:normal;overflow-wrap:anywhere}
.record-overview.history-summary .v16-month-controls button{box-sizing:border-box;min-inline-size:44px;min-block-size:44px;margin:0}
.record-overview .v16-month-picker{box-sizing:border-box;isolation:isolate;min-inline-size:0;overflow:hidden;padding-inline:2px}
.record-overview .v16-month-picker input[type=month]{box-sizing:border-box;inline-size:100%;min-inline-size:0;max-inline-size:100%;border:0;padding:0;margin:0}
@media(max-width:430px){.record-overview.history-summary .v16-history-controls{display:grid;grid-template-columns:minmax(0,1fr);justify-items:stretch;gap:6px}}
.record-activity{min-width:0}.record-activity-heading{display:flex;align-items:baseline;justify-content:space-between;gap:8px;margin:0 0 10px}.record-activity-heading .result-count{margin:0}
.record-activity .v16-history-filters{margin:0 0 12px}.record-timeline{display:grid;gap:8px;list-style:none;margin:0;padding:0}
.record-timeline .history-row{margin:0;display:grid;grid-template-columns:minmax(0,1fr) minmax(0,max-content);align-items:center;gap:8px}.record-entry-name{min-width:0;overflow-wrap:anywhere}.record-entry-total{display:flex;align-items:center;min-inline-size:0;justify-content:flex-end;gap:5px;text-align:end}.record-entry-total strong{min-inline-size:0;font-size:clamp(12px,3.5vw,16px);font-variant-numeric:tabular-nums;overflow-wrap:anywhere}.record-entry-total .ui-icon{flex:none}
@media(max-width:430px){.record-timeline .history-row{grid-template-columns:minmax(0,1fr) minmax(0,40%)}}
.record-list-state{display:grid;justify-items:center;gap:8px;padding:clamp(14px,4vw,26px);background:var(--ui-surface);border:1px dashed var(--ui-border);border-radius:14px;text-align:center;color:var(--ui-muted)}.record-list-state>p{margin:0}.record-list-state>.secondary{width:auto;min-height:44px;margin:0}
</style>
<style scoped>
.binder-progress-tools{min-width:0;margin-bottom:7px}
.binder-progress-row{display:grid;grid-template-columns:minmax(0,1fr) auto;gap:6px;align-items:center}
.collection-book .binder-progress-row .v16-book-progress{margin:0;min-width:0;grid-template-columns:minmax(0,auto) minmax(24px,1fr) auto}
.binder-rarity-trigger{display:inline-flex;align-items:center;justify-content:center;gap:3px;position:relative;isolation:isolate;min-height:44px;min-width:54px;border:0;padding:0 7px;margin:0;background:transparent;color:var(--ui-ink);font:inherit;font-size:11px;font-weight:700;white-space:nowrap;cursor:pointer}
.binder-rarity-trigger::before{content:'';position:absolute;inset:8px 0;border:1px solid #e0d7bb;border-radius:999px;background:#f5f0e2;z-index:-1}
.binder-rarity-trigger:is([aria-expanded=true],.has-rarity)::before{background:#f9e5ac;border-color:#d7b76c}
.binder-rarity-trigger svg{flex:none;color:#36536f}.binder-rarity-trigger i{inline-size:4px;block-size:4px;background:#746030;border-radius:50%}
.binder-rarity-options{display:flex;flex-wrap:wrap;align-items:center;justify-content:flex-end;gap:4px;padding:4px 6px;margin:4px 0 0;border:1px solid var(--ui-border);border-radius:10px;background:var(--ui-surface)}
.binder-rarity-options button{min-height:44px;min-width:44px;max-width:100%;margin:0;padding:3px 8px;border:0;border-radius:8px;background:transparent;color:var(--ui-ink);font-size:12px;overflow-wrap:anywhere;cursor:pointer}
.binder-rarity-options button[aria-pressed=true]{background:#f9e5ac;font-weight:700}
.binder-rarity-trigger:focus-visible,.binder-rarity-options button:focus-visible{outline:2px solid var(--ui-brand);outline-offset:-2px}
</style>
