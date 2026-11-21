<script setup lang="ts">
import {useRoute} from 'vue-router'
import LayoutHeading from '../components/LayoutHeading.vue'
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import SpringfireCard from '../components/SpringfireCard.vue'
import OriginalPackCover from '../components/OriginalPackCover.vue'
import {originalSeries,originalSavingAmounts} from '../data/original-series.js'
import {serverMode,useDemo} from '../stores/demo.js'
const store=useDemo(),route=useRoute(),rewardError=ref('')
const catalogContext=computed(()=>({...(route.query.scope==='original'?{scope:'original'}:{}),...(typeof route.query.q==='string'?{q:route.query.q.slice(0,80)}:{})}))
const props=withDefaults(defineProps<{seriesId?:string}>(),{seriesId:'springfire'})
const series=computed(()=>originalSeries.find(item=>item.id===props.seriesId)??originalSeries[0]!)
const sceneSources:Record<string,readonly string[]>={
 springfire:['/assets/originals/springfire/mountain.webp','/assets/originals/springfire/forest.webp','/assets/originals/springfire/river.webp'],
 moonharbor:['/assets/optimized/f3607f335b63082fa735e10286f1318337c1547c4c6ddf91b583b101420b0650.webp'],
 snowfort:['/assets/optimized/a8b4922fbc94f442041b1d3decad0fe1a9fe7f6b484b770b4f064fa1e8614bc3.webp']
}
const scenes=computed(()=>sceneSources[series.value.id]??sceneSources.springfire), activeScene=ref(0)
watch(()=>series.value.id,()=>{activeScene.value=0})
const rewardPlan=computed(()=>store.packs.find(p=>p.originalSeriesId===series.value.id&&p.amountKrw===originalSavingAmounts[series.value.id]))
onMounted(async()=>{if(serverMode)try{await store.loadCatalog()}catch{rewardError.value='저축 연결 정보를 불러오지 못했어요. 팩 목록에서 다시 확인해 주세요.'}})
const cards=computed(()=>series.value.cards),categories=computed(()=>[...new Set(cards.value.map(card=>card.category!))])
const selected = ref<string>(), result = computed(()=>cards.value.find(card=>card.id===selected.value))
const resultHeading = ref<HTMLElement>()
const openButton=ref<HTMLButtonElement>(),category=ref('')
const visibleCards=computed(()=>category.value?cards.value.filter(card=>card.category===category.value):cards.value)
watch(()=>series.value.id,()=>{selected.value=undefined;category.value='';document.title=`${series.value.name} · 오리파`},{immediate:true})
async function openPreview(){
  // Rejection sampling gives every preview card exactly the same chance.
  const value = new Uint32Array(1), limit = Math.floor(0x100000000/cards.value.length)*cards.value.length
  do {crypto.getRandomValues(value)} while(value[0]!>=limit)
  selected.value = cards.value[value[0]!%cards.value.length]!.id
  await nextTick();resultHeading.value?.focus()
}
async function closePreview(){selected.value=undefined;await nextTick();openButton.value?.focus()}
</script>
<template>
  <LayoutHeading :title="series.name" :back="route.query.from==='catalog'?{path:'/catalog',query:{tab:'packs',...catalogContext}}:'/oripa'" back-label="팩 목록으로 돌아가기"/>
  <div class="springfire-series" :class="'springfire-series--'+series.theme">
    <nav class="series-navigation v16-series-navigation" aria-label="오리지널 시리즈 선택"><RouterLink v-for="item in originalSeries" :key="item.id" :to="{path:`/catalog/series/${item.id}`,query:route.query.from==='catalog'?{from:'catalog',...(route.query.scope==='original'?{scope:'original'}:{}),...(typeof route.query.q==='string'?{q:route.query.q.slice(0,80)}:{})}:{}}" :aria-current="item.id===series.id?'page':undefined">{{item.name}}</RouterLink></nav>
    <section class="springfire-intro v16-series-intro binder-page binding-top">
      <img class="v16-series-scene" :src="scenes[activeScene]" :alt="series.name+' 풍경'" width="960" height="640"/>
      <p>{{series.headline.join(' ')}}</p><p>팩 속 카드 {{cards.length}}장</p>
      <div class="v16-series-actions"><button ref="openButton" type="button" class="secondary" @click="openPreview">팩 미리 열어보기</button>
        <RouterLink v-if="rewardPlan" :to="{path:`/packs/${rewardPlan.id}`,query:{from:'series',series:series.id}}" class="primary">{{rewardPlan.amountKrw.toLocaleString('ko-KR')}}원 팩 살펴보기 ›</RouterLink>
      </div>
      <div v-if="scenes.length>1" class="v16-series-thumbs" role="group" aria-label="시리즈 풍경 선택">
        <button v-for="(scene,i) in scenes" :key="scene" type="button" :aria-pressed="activeScene===i" :aria-label="`풍경 ${i+1}`" @click="activeScene=i"><img :src="scene" alt="" width="320" height="180"/></button>
      </div>
    </section>
    <section class="v16-series-story" :aria-label="series.name+' 팩 이야기'">
      <div class="v16-series-cover"><OriginalPackCover :series-id="series.id" :image-url="series.cover" :name="series.name+' 팩 표지'" variant="list"/></div>
      <div><h2>{{series.title}}</h2><p>{{series.intro}}</p><small>미리보기는 카드 {{cards.length}}종 중 한 장을 같은 확률로 보여줘요. 컬렉션에 저장되지 않아요.</small></div>
    </section>
    <p v-if="rewardError" class="alert" role="alert">{{rewardError}}</p>
    <section v-if="result" class="springfire-result" aria-label="팩 미리보기 결과"><div class="springfire-result__heading"><div><p class="eyebrow">작은 봄을 만났어요</p><h2 ref="resultHeading" tabindex="-1">{{result.name}}</h2></div><button class="secondary" @click="closePreview">미리보기 닫기</button></div><SpringfireCard :card="result"/><p>미리보기 · 컬렉션에 저장되지 않아요.</p><button class="secondary" @click="openPreview">다른 이야기 만나기</button></section>
    <section class="springfire-checklist"><div class="section-head"><div><p class="eyebrow">FIFTY LITTLE STORIES</p><h2>팩 속 50장의 이야기.</h2></div><span>{{series.code}} · 001 — 050</span></div><p class="springfire-caption">N · R · SR · UR은 카드의 디자인 등급이에요. 이 미리보기에서는 모든 카드가 같은 확률로 나와요.</p><div class="chips springfire-filters" aria-label="카드 이야기 분류"><button :class="{active:!category}" :aria-pressed="!category" @click="category=''">전체 {{cards.length}}</button><button v-for="item in categories" :key="item" :class="{active:category===item}" :aria-pressed="category===item" @click="category=item">{{item}} {{cards.filter(card=>card.category===item).length}}</button></div><p class="springfire-caption" role="status">{{visibleCards.length}}종을 보고 있어요.</p><div class="springfire-card-grid"><div v-for="card in visibleCards" :key="card.id" class="springfire-card-entry"><SpringfireCard :card="card"/><p><span>{{card.id}}</span><span>{{card.rarity}}</span></p></div></div></section>
    <p class="springfire-colophon">작은 장수들: 봄불 원정대 · {{series.name}} · {{series.code}}<br>실물 카드나 금전적 보상을 지급하지 않는 디지털 미리보기입니다.</p>
  </div>
</template>
<style scoped>
.original-reward-plans{margin-top:28px;padding:24px;border:1px solid #c5cfba;border-radius:12px;background:#f6f6ed}.original-reward-plans h2{font-size:22px}.original-reward-plans p{font-size:13px;line-height:1.9;margin:12px 0}.original-reward-plans>div{display:flex;flex-wrap:wrap;gap:10px}.original-reward-plans>small{display:block;font-size:11px;line-height:1.8;margin-top:14px;color:#6b755e}
.springfire-series{color:#344632}.springfire-intro{padding:28px 0 38px}.springfire-intro .eyebrow{font-size:10px;letter-spacing:.16em;color:#926b3d;margin-bottom:18px}.springfire-intro h1{font-family:Georgia,'Malgun Gothic',serif;font-size:clamp(32px,5vw,54px);line-height:1.3;letter-spacing:-.055em}.springfire-intro>p:last-child{font-size:14px;line-height:1.9;color:#69715c;margin-top:20px}
.springfire-hero{display:grid;grid-template-columns:1fr 1fr;align-items:center;gap:60px;border-block:1px solid #dcd7c5;padding:48px 24px;background:#eeeddf}.springfire-pack-stage{display:grid;place-items:center;position:relative;padding:20px 30px;background:radial-gradient(ellipse,#d6d9bf 0,transparent 68%)}.springfire-pack{display:block;width:100%;max-width:300px;aspect-ratio:63/88;object-fit:cover;border-radius:3%;box-shadow:12px 22px 34px #3b3f322e;transform:rotate(-4deg)}
.springfire-hero__copy{padding:12px 0;min-width:0}.springfire-pill{display:inline-block;font-size:11px;border:1px solid #b39d6c;color:#896533;padding:5px 12px;border-radius:20px;margin-bottom:27px}.springfire-hero__copy .eyebrow{color:#8c744b;font-size:12px;margin-bottom:4px}.springfire-hero__copy h2{font-size:38px;letter-spacing:-.07em}.springfire-hero__copy h3{font-size:19px;font-weight:400;margin-top:5px}.springfire-hero__copy>p:not(.eyebrow){font-size:13px;line-height:1.9;color:#6a705e;margin:20px 0}.springfire-hero__copy dl{display:flex;gap:28px;padding:20px 0;border-block:1px solid #d6d2bf;margin:0 0 24px}.springfire-hero__copy dl div{display:grid;gap:5px}.springfire-hero__copy dt{font-size:10px;color:#7f826e}.springfire-hero__copy dd{font-size:13px;margin:0}.springfire-hero__copy .primary{display:flex;gap:50px;align-items:center;justify-content:space-between;background:#36543c}.springfire-hero__copy>small{display:block;font-size:11px;line-height:1.8;color:#777c68;margin-top:14px}
.springfire-checklist{padding-top:44px}.springfire-checklist .section-head{margin-bottom:12px}.springfire-checklist .section-head>span{font-size:11px;color:#898570}.springfire-caption{font-size:12px;line-height:1.8;color:#77806c;margin-bottom:28px}.springfire-card-grid{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:36px 28px}.springfire-card-entry{min-width:0}.springfire-card-entry>p{display:flex;justify-content:space-between;color:#8b826e;font-size:10px;letter-spacing:.08em;margin-top:10px}
.springfire-result{margin-top:32px;padding:28px;background:#e5e9da;border:1px solid #cbd0b9;border-radius:16px;text-align:center}.springfire-result__heading{display:flex;align-items:center;justify-content:space-between;gap:14px;text-align:left;margin-bottom:24px}.springfire-result__heading h2{font-size:24px}.springfire-result>.springfire-card{max-width:300px;margin:0 auto 20px}.springfire-result>p{font-size:12px;margin-bottom:16px;color:#66735d}.springfire-colophon{text-align:center;font-size:11px;line-height:1.9;color:#8b8878;border-top:1px solid #dedbcd;margin-top:48px;padding:28px 0}
@media(max-width:700px){.springfire-hero{gap:30px;padding:28px 18px}.springfire-pack-stage{padding:20px 6px}.springfire-hero__copy h2{font-size:30px}.springfire-hero__copy dl{gap:18px}.springfire-card-grid{gap:26px 16px;grid-template-columns:repeat(2,minmax(0,1fr))}.springfire-checklist .section-head{align-items:flex-start;gap:10px}.springfire-checklist .section-head h2{font-size:23px}.springfire-checklist .section-head>span{white-space:nowrap;font-size:9px}}
@media(max-width:540px){.springfire-intro{padding:20px 0 28px}.springfire-hero{grid-template-columns:1fr;gap:20px}.springfire-pack-stage{padding:18px 24px}.springfire-pack{max-width:230px}.springfire-hero__copy{padding:0 6px 10px}.springfire-hero__copy .springfire-pill{margin-bottom:18px}.springfire-hero__copy .primary{width:100%}.springfire-card-grid{gap:22px 12px}.springfire-result{padding:20px 16px}.springfire-result__heading .secondary{padding:10px;font-size:11px}.springfire-result__heading h2{font-size:21px}}
@media(prefers-reduced-motion:reduce){.springfire-pack{transform:none}}
.springfire-pack{max-width:260px}.springfire-card-entry{width:100%;max-width:260px;justify-self:center}.springfire-result>.springfire-card{max-width:260px}.springfire-filters{display:flex;flex-wrap:wrap;gap:8px}.springfire-filters button{white-space:normal}
.series-intro-copy{white-space:pre-line}.series-navigation{display:flex;flex-wrap:wrap;gap:8px;margin:16px 0}.series-navigation a{display:flex;gap:7px;align-items:center;padding:8px 12px;border:1px solid #d1d6ca;border-radius:8px;font-size:12px}.series-navigation a[aria-current=page]{background:#3f5946;color:#fff;border-color:#3f5946}.series-navigation small{font-size:9px;opacity:.7}
.springfire-series--moon{color:#284e62}.springfire-series--moon .springfire-hero{background:#e1e9eb;border-color:#bfd0d8}.springfire-series--moon .springfire-pack-stage{background:radial-gradient(ellipse,#bdcfda,transparent 68%)}.springfire-series--moon .primary{background:#2d5268}.springfire-series--moon .springfire-result{background:#dde9ed;border-color:#b9cdd5}.springfire-series--moon .series-navigation a[aria-current=page]{background:#2d5268;border-color:#2d5268}
.springfire-series--snow{color:#375773}.springfire-series--snow .springfire-hero{background:#e8edf1;border-color:#c6d4df}.springfire-series--snow .springfire-pack-stage{background:radial-gradient(ellipse,#cbdbe7,transparent 68%)}.springfire-series--snow .primary{background:#5d6477}.springfire-series--snow .springfire-result{background:#e4ebf1;border-color:#c5d2dd}.springfire-series--snow .series-navigation a[aria-current=page]{background:#5d6477;border-color:#5d6477}
@media(max-width:700px){.springfire-hero{grid-template-columns:1fr;gap:20px}.springfire-hero__copy{max-width:420px;width:100%;margin-inline:auto}.springfire-pack-stage{padding:18px 0}}
@media(max-width:540px){.springfire-card-grid{grid-template-columns:1fr}.springfire-card-entry{max-width:260px}.springfire-pack{max-width:260px}.springfire-checklist .section-head{display:block}.springfire-checklist .section-head>span{display:block;margin-top:8px}}
</style>
