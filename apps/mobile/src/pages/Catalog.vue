<script setup lang="ts">
import LayoutHeading from '../components/LayoutHeading.vue'
import {computed,onMounted,ref,watch} from 'vue'
import {useRoute,useRouter} from 'vue-router'
import {catalogPage,catalogPack,catalogFilters} from '../api/catalog.js'
import CatalogArt from '../components/CatalogArt.vue'
import SpringfireCard from '../components/SpringfireCard.vue'
import {originalSeries} from '../data/original-series.js'
import PackArtwork from '../components/PackArtwork.vue'
import {api} from '../stores/demo.js'
import {originalSavingAmounts} from '../data/original-series.js'
import type {Pack} from '../../../../packages/contracts/index.js'
import type {CatalogCard,CatalogPack} from '../../../../packages/contracts/catalog.js'
const route=useRoute(),router=useRouter(),kind=computed<'cards'|'packs'>(()=>['cards','search'].includes(String(route.query.tab??''))?'cards':'packs'),q=ref(''),rarity=ref(''),language=ref('')
const rows=ref<(CatalogCard|CatalogPack)[]>([]),total=ref(0),cursor=ref<string>(),loading=ref(false),error=ref(''),pack=ref<CatalogPack>()
const packLoading=ref(false),packError=ref('')
const filters=ref({rarities:[] as string[],languages:[] as string[]})
const packId=computed(()=>typeof route.params.id==='string'?route.params.id:undefined)
const originalOnly=computed(()=>['original','books','series'].includes(String(route.query.tab??''))||route.query.scope==='original')
const packQuery=computed(()=>typeof route.query.q==='string'?route.query.q.trim().slice(0,80):'')
const originalPacks=ref<Pack[]>([])
const originalPackResults=computed(()=>originalPacks.value.filter(p=>!packQuery.value||p.name.normalize('NFKC').toLocaleLowerCase('ko-KR').includes(packQuery.value.normalize('NFKC').toLocaleLowerCase('ko-KR'))))
const isPackList=computed(()=>!packId.value&&kind.value==='packs')
const displayedRows=computed(()=>isPackList.value?rows.value.filter(r=>!originalPacks.value.some(p=>p.id===product(r).rewardPackId)):rows.value)
const packContext=computed(()=>({...(originalOnly.value?{scope:'original'}:{}),...(packQuery.value?{q:packQuery.value}:{})}))
function openPackFilter(scope?:'original'){return router.replace({path:'/catalog',query:{tab:'packs',...(scope?{scope}:{}),...(packQuery.value?{q:packQuery.value}:{})}})}
function submitSearch(){if(!isPackList.value){void load();return}const next=q.value.trim().slice(0,80);if(next===packQuery.value){void load();return}void router.replace({path:'/catalog',query:{tab:'packs',...(originalOnly.value?{scope:'original'}:{}),...(next?{q:next}:{})}})}
const effectiveKind=computed(()=>packId.value?'cards':kind.value)
const hasSearchFilters=computed(()=>!!(q.value.trim()||rarity.value||language.value))
function resetSearch(){q.value='';rarity.value='';language.value='';submitSearch()}
const originalResults=computed(()=>{
  if(packId.value||kind.value!=='cards'||language.value) return []
  const query=q.value.trim().normalize('NFKC').toLocaleLowerCase('ko-KR')
  return originalSeries.flatMap(series=>series.cards.map(card=>({series,card}))).filter(({series,card})=>
    (!rarity.value||card.rarity===rarity.value)&&(!query||[card.name,card.id,series.name].some(value=>value.normalize('NFKC').toLocaleLowerCase('ko-KR').includes(query))))
    .slice(0,query?24:6)
})
let generation=0,screenGeneration=0
async function load(more=false){
 const current=++generation;loading.value=true;error.value='';if(!more){rows.value=[];cursor.value=undefined}
 try{const params:Record<string,string>={};if(isPackList.value?packQuery.value:q.value.trim())params.q=isPackList.value?packQuery.value:q.value.trim();if(rarity.value)params.rarity=rarity.value;if(language.value)params.language=language.value;if(packId.value)params.packId=packId.value;if(more&&cursor.value)params.cursor=cursor.value
 if(isPackList.value&&!more){const {data}=await api.listPacks();if(current!==generation)return;originalPacks.value=data.filter(p=>p.originalSeriesId&&p.amountKrw===originalSavingAmounts[p.originalSeriesId]&&originalSeries.some(series=>series.id===p.originalSeriesId)).sort((a,b)=>a.amountKrw-b.amountKrw)}
 if(isPackList.value&&originalOnly.value){total.value=0;return}
 const page=await catalogPage(packId.value?'cards':kind.value,params);if(current!==generation)return;rows.value=more?[...rows.value,...page.items]:page.items;total.value=page.total;cursor.value=page.nextCursor
 }catch{if(current===generation)error.value='카드 도감을 불러오지 못했어요. 잠시 후 다시 확인해 주세요.'}finally{if(current===generation)loading.value=false}
}
async function loadScreen(){
 const run=++screenGeneration;generation++;q.value=isPackList.value?packQuery.value:'';rarity.value='';language.value='';originalPacks.value=[];pack.value=undefined;packError.value='';packLoading.value=!!packId.value;rows.value=[];total.value=0;cursor.value=undefined
 if(packId.value){
  try{const result=await catalogPack(packId.value);if(run!==screenGeneration)return;pack.value=result}
  catch{if(run===screenGeneration)packError.value='팩 정보를 불러오지 못했어요.'}
  finally{if(run===screenGeneration)packLoading.value=false}
 }
 if(run===screenGeneration)await load()
}
watch([kind,packId,originalOnly,packQuery],()=>void loadScreen(),{immediate:true})
onMounted(async()=>{try{filters.value=await catalogFilters()}catch{}})
function card(row:CatalogCard|CatalogPack){return row as CatalogCard}
function product(row:CatalogCard|CatalogPack){return row as CatalogPack}
function setKind(next:'cards'|'packs'){if(kind.value===next)return;return router.replace({path:'/catalog',query:{tab:next}})}
</script>
<template>
 <LayoutHeading v-if="packId" :title="pack?.name??'팩 구성 카드'" :back="{path:'/catalog',query:{tab:'packs',...packContext}}" back-label="공개 팩 목록으로 돌아가기"/>
 <section v-if="packId" class="v16-catalog-pack binder-page" aria-labelledby="layout-page-title">
  <div class="v16-catalog-pack-hero">
   <PackArtwork v-if="pack" :image-url="pack.imageUrl" :name="pack.name" variant="list"/>
   <div><p class="eyebrow">공개 도감 · 팩 구성</p>
    <p v-if="pack?.seriesName">{{pack.seriesName}}</p>
    <p v-if="pack" class="v16-catalog-count">구성 카드 {{pack.cardCount.toLocaleString('ko-KR')}}종</p>
    <RouterLink v-if="pack?.rewardPackId" :to="{path:`/packs/${pack.rewardPackId}/source/${pack.id}`,query:{from:'catalog',origin:pack.id}}" class="primary inline catalog-saving">{{pack.amountKrw ? pack.amountKrw.toLocaleString('ko-KR') + '원 기준 ' : ''}}이 팩으로 저축하기 →</RouterLink>
    <p v-if="packLoading" role="status">팩 정보를 확인하고 있어요.</p>
    <p v-if="packError" role="alert">{{packError}} <button type="button" class="text-link" @click="loadScreen()">다시 확인</button></p>
   </div>
  </div>
 </section>
 <section v-else class="intro v16-catalog-title"><h1>공개 도감</h1></section>
 <div v-if="!packId" class="chips catalog-kind" role="group" aria-label="도감 탐색 종류">
  <button type="button" @click="setKind('packs')" :class="{active:kind==='packs'}" :aria-pressed="kind==='packs'">팩 둘러보기</button>
  <button type="button" @click="setKind('cards')" :class="{active:kind==='cards'}" :aria-pressed="kind==='cards'">카드찾기</button>
 </div>
 <section :class="{'v16-catalog-pack-cards binder-page':packId}">
 <h2 v-if="packId">이 팩의 구성 카드</h2>
 <div v-if="isPackList" class="chips catalog-pack-scope" role="group" aria-label="팩 종류"><button type="button" @click="openPackFilter()" :class="{active:!originalOnly}" :aria-pressed="!originalOnly">전체 팩</button><button type="button" @click="openPackFilter('original')" :class="{active:originalOnly}" :aria-pressed="originalOnly">오리지널 팩</button></div>
 <form class="catalog-controls" @submit.prevent="submitSearch()"><label>{{effectiveKind==='packs'?'팩 이름':'카드 이름·번호'}}<input v-model="q" maxlength="80" :placeholder="effectiveKind==='packs'?'궁금한 팩 이름을 입력해 주세요':'카드 이름이나 번호를 입력해 주세요'" /></label><label v-if="effectiveKind==='cards'">희귀도<select v-model="rarity" aria-label="희귀도"><option value="">전체</option><option v-for="r in filters.rarities" :key="r">{{r}}</option></select></label><label v-if="effectiveKind==='cards'">언어<select v-model="language" aria-label="언어"><option value="">전체</option><option v-for="l in filters.languages" :key="l">{{l}}</option></select></label><button type="submit" :disabled="loading">찾아보기</button></form>
 <p v-if="!error" role="status" aria-live="polite" class="muted catalog-result-count">{{loading?'도감을 펼치고 있어요.':rows.length?`${total.toLocaleString('ko-KR')}개 중 ${rows.length}개`:originalResults.length?`오리지널 카드 ${originalResults.length}장`:''}}</p>
 <div v-if="error" role="alert" class="alert">{{error}} <button @click="load()">다시 시도</button></div>
 <div v-else-if="!loading&&!displayedRows.length&&!originalResults.length&&(!isPackList||!originalPackResults.length)" class="empty">
  <p>{{hasSearchFilters?'선택한 조건에 맞는 결과가 없어요.':effectiveKind==='packs'?'아직 공개된 팩이 없어요.':'표시할 카드가 없어요.'}}</p>
  <button v-if="hasSearchFilters" type="button" class="text-link v16-text-button" @click="resetSearch">필터 초기화</button>
 </div>
 <section v-if="originalResults.length" class="original-search" aria-labelledby="original-search-title">
  <h2 id="original-search-title">티끌 모아 도감 오리지널 카드</h2>
  <div class="catalog-grid"><div v-for="{series,card} in originalResults" :key="card.id" class="catalog-item">
   <SpringfireCard :card="card"/><p>{{series.name}} · {{card.id}} · {{card.rarity}}</p>
  </div></div>
 </section>
 <div class="catalog-grid" :class="{'catalog-grid--packs':effectiveKind==='packs'}">
  <article v-if="isPackList" v-for="item in originalPackResults" :key="item.id" class="catalog-item">
   <RouterLink :to="{path:'/catalog/series/'+item.originalSeriesId,query:{from:'catalog',...packContext}}"><div class="pack-stage" aria-hidden="true"><PackArtwork :image-url="item.imageUrl" :name="item.name" variant="list"/></div><h2>{{item.name}}</h2><p>{{item.amountKrw.toLocaleString('ko-KR')}}원 저축 기준</p><small>오리지널 팩 보기 →</small></RouterLink>
  </article>
  <article v-for="row in displayedRows" :key="row.id" class="catalog-item">
   <RouterLink v-if="kind==='packs'&&!packId" :to="{path:`/catalog/packs/${row.id}`,query:packContext}"><div class="pack-stage" aria-hidden="true"><PackArtwork :image-url="row.imageUrl" :name="row.name" variant="list"/></div><h2>{{row.name}}</h2><p>{{product(row).seriesName}}</p><p v-if="product(row).amountKrw">{{product(row).amountKrw?.toLocaleString('ko-KR')}}원 저축 기준</p><small>구성 카드 {{product(row).cardCount}}장 보기 →</small></RouterLink>
   <template v-else><CatalogArt :image-url="row.imageUrl" :name="row.name"/><h2>{{row.name}}</h2><p>{{card(row).cardNumber}}</p><small>{{card(row).rarity}} · {{card(row).language||'언어 미분류'}}</small></template>
  </article>
 </div>
 <button v-if="cursor" class="catalog-more" @click="load(true)" :disabled="loading">{{loading?'불러오는 중…':'더 둘러보기'}}</button>
 <p v-if="!isPackList||displayedRows.length" class="catalog-source">출처: 포켓몬코리아 · 이미지는 원본 사이트에서 불러와요. 이미지는 도감·미리보기·가상 수집 기록에 표시돼요. 실물 카드나 금전적 보상은 지급되지 않아요.</p>
 </section>
</template>
<style scoped>.catalog-pack-scope{margin-top:12px}.catalog-pack-scope button{min-height:44px}.catalog-saving{margin:16px 0}
.springfire-catalog-link{display:block;padding:17px 20px;margin-bottom:20px;border:1px solid #c5b58a;border-radius:9px;background:#eeeddf;color:#435b3d;font-size:13px;line-height:1.8}
.catalog-controls{display:flex;gap:12px;align-items:end;flex-wrap:wrap;margin:22px 0}.catalog-controls label{display:grid;gap:7px;font-size:14px;min-width:0}.catalog-controls input,.catalog-controls select{padding:12px;border:1px solid #d4ddcf;border-radius:7px;max-width:100%;background:#fff}.catalog-controls button,.catalog-more{background:#345140;color:#fff;border-radius:8px;padding:13px 18px;cursor:pointer}.catalog-grid{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:28px 20px;margin:24px 0}.catalog-item{min-width:0}.catalog-item h2{font-size:16px;margin:12px 0 6px;overflow-wrap:anywhere}.catalog-item p,.catalog-item small{font-size:13px;color:#6a7868;overflow-wrap:anywhere}.catalog-source{font-size:13px;line-height:1.8;color:#74806d;margin:32px 0 60px}.catalog-more{display:block;margin:28px auto}@media(max-width:700px){.catalog-grid{grid-template-columns:repeat(2,minmax(0,1fr));gap:24px 14px}.catalog-controls{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:16px}.catalog-controls label:first-child,.catalog-controls button{grid-column:1/-1}.catalog-controls label{width:auto;min-width:0}.catalog-controls input,.catalog-controls select{width:100%;min-width:0;box-sizing:border-box;min-height:48px;font-size:16px}.catalog-controls button{font-size:14px;min-height:48px}.catalog-item h2{font-size:16px}}
.catalog-grid--packs{grid-template-columns:repeat(3,minmax(0,1fr));column-gap:24px}.catalog-grid--packs .catalog-item h2{font-size:22px}
@media(max-width:700px){.catalog-grid--packs{grid-template-columns:repeat(2,minmax(0,1fr));column-gap:14px}.catalog-grid--packs .catalog-item h2{font-size:16px}}
</style>
