<script setup lang="ts">
import LayoutHeading from '../components/LayoutHeading.vue'
import {computed,ref,watch} from 'vue'
import {useRoute,useRouter} from 'vue-router'
import {catalogPage,catalogPack,catalogFilters} from '../api/catalog.js'
import CatalogArt from '../components/CatalogArt.vue'
import SpringfireCard from '../components/SpringfireCard.vue'
import {originalSeries} from '../data/original-series.js'
import PackArtwork from '../components/PackArtwork.vue'
import PackListRow from '../components/PackListRow.vue'
import {originalPackImage} from '../data/original-pack-covers.js'
import {displayImage} from '../data/image-sources.js'
import {api} from '../stores/demo.js'
import {originalSavingAmounts} from '../data/original-series.js'
import type {Pack} from '../../../../packages/contracts/index.js'
import type {CatalogCard,CatalogPack} from '../../../../packages/contracts/catalog.js'
const route=useRoute(),router=useRouter(),kind=computed<'cards'|'packs'>(()=>['cards','search'].includes(String(route.query.tab??''))?'cards':'packs'),q=ref(''),rarity=ref(''),language=ref('')
const rows=ref<(CatalogCard|CatalogPack)[]>([]),total=ref(0),cursor=ref<string>(),loading=ref(false),error=ref(''),pack=ref<CatalogPack>()
const packLoading=ref(false),packError=ref('')
const filters=ref({rarities:[] as string[],languages:[] as string[]})
let filtersCache:Awaited<ReturnType<typeof catalogFilters>>|undefined
let filtersRequest:ReturnType<typeof catalogFilters>|undefined
async function attachFilters(run:number){
 if(!filtersCache){
  filtersRequest??=catalogFilters()
  const request=filtersRequest
  try{filtersCache=await request}catch{return}
  finally{if(filtersRequest===request)filtersRequest=undefined}
 }
 if(run===screenGeneration&&effectiveKind.value==='cards')filters.value=filtersCache
}
const packId=computed(()=>typeof route.params.id==='string'?route.params.id:undefined)
const queryValue=(value:unknown,max=80)=>typeof value==='string'&&!Array.from(value).some(ch=>{const c=ch.charCodeAt(0);return c<32||(c>=127&&c<=159)})?value.trim().slice(0,max):''
const packQuery=computed(()=>queryValue(route.query.q))
const cardRarity=computed(()=>kind.value==='cards'?queryValue(route.query.rarity,40):'')
const cardLanguage=computed(()=>kind.value==='cards'?canonicalLanguage(queryValue(route.query.language,40)):'')
const originalPacks=ref<Pack[]>([])
const originalPackResults=computed(()=>originalPacks.value.filter(p=>!packQuery.value||p.name.normalize('NFKC').toLocaleLowerCase('ko-KR').includes(packQuery.value.normalize('NFKC').toLocaleLowerCase('ko-KR'))).map(pack=>({pack,series:originalSeries.find(series=>series.id===pack.originalSeriesId)})))
const isPackList=computed(()=>!packId.value&&kind.value==='packs')
const displayedRows=computed(()=>isPackList.value?rows.value.filter(r=>!originalPacks.value.some(p=>p.id===product(r).rewardPackId)):rows.value)
const packContext=computed(()=>({...(packQuery.value?{q:packQuery.value}:{})}))
function submitSearch(){
 if(packId.value){void load();return}
 const next=queryValue(q.value),grade=kind.value==='cards'?queryValue(rarity.value,40):'',tongue=kind.value==='cards'?canonicalLanguage(queryValue(language.value,40)):''
 if(next===packQuery.value&&grade===cardRarity.value&&tongue===cardLanguage.value){void load();return}
 void router.replace({path:'/catalog',query:{tab:kind.value,...(next?{q:next}:{}),...(grade?{rarity:grade}:{}),...(tongue?{language:tongue}:{})}})
}
const effectiveKind=computed(()=>packId.value?'cards':kind.value)
function resetSearch(){q.value='';rarity.value='';language.value='';submitSearch()}
const originalCards=originalSeries.flatMap(series=>series.cards.map(card=>({series,card,language:'ko'})))
const rarities=computed(()=>[...new Set([...(!packId.value&&kind.value==='cards'?originalCards.map(c=>c.card.rarity):[]),...filters.value.rarities])])
const canonicalLanguage=(input:string)=>{const key=input.trim().toLowerCase();return ({kor:'ko',한국어:'ko',jpn:'ja',jp:'ja',일본어:'ja',eng:'en',영어:'en'} as Record<string,string>)[key]??key}
const languages=computed(()=>[...new Set([...(!packId.value&&kind.value==='cards'&&originalCards.length?['ko']:[]),...filters.value.languages.map(canonicalLanguage)].filter(Boolean))])
const languageLabel=(code:string)=>({ko:'한국어',ja:'일본어',en:'영어'} as Record<string,string>)[code]??code
const normalize=(value:string)=>value.trim().normalize('NFKC').toLocaleLowerCase('ko-KR')
const applied=ref({q:'',rarity:'',language:''})
const hasSearchFilters=computed(()=>Boolean(applied.value.q||applied.value.rarity||applied.value.language))
const ORIGINAL_PAGE_SIZE=24
const originalLimit=ref(ORIGINAL_PAGE_SIZE)
const originalMatches=computed(()=>{
  if(packId.value||kind.value!=='cards')return []
  const criteria=applied.value,query=normalize(criteria.q)
  return originalCards.filter(({series,card,language:cardLanguage})=>
    (!criteria.language||cardLanguage===criteria.language)&&(!criteria.rarity||card.rarity===criteria.rarity)&&
    (!query||[card.name,card.id,series.name].some(value=>normalize(value).includes(query))))
})
const originalResults=computed(()=>originalMatches.value.slice(0,originalLimit.value))
const moreOriginals=computed(()=>originalResults.value.length<originalMatches.value.length)
function loadMoreOriginals(){if(moreOriginals.value)originalLimit.value+=ORIGINAL_PAGE_SIZE}
let generation=0,screenGeneration=0
async function load(more=false){
 if(more&&loading.value)return
 if(more&&!cursor.value)return
 if(!more){applied.value={q:q.value.trim(),rarity:rarity.value,language:language.value};originalLimit.value=ORIGINAL_PAGE_SIZE}
 const current=++generation;loading.value=true;error.value='';if(!more){rows.value=[];cursor.value=undefined}
 try{const params:Record<string,string>={};const normalQuery=isPackList.value?packQuery.value:applied.value.q;if(normalQuery)params.q=normalQuery;if(applied.value.rarity)params.rarity=applied.value.rarity;if(applied.value.language)params.language=filters.value.languages.find(code=>canonicalLanguage(code)===applied.value.language)??applied.value.language;if(packId.value)params.packId=packId.value;if(more&&cursor.value)params.cursor=cursor.value
 if(isPackList.value&&!more){const {data}=await api.listPacks();if(current!==generation)return;originalPacks.value=data.filter(p=>p.originalSeriesId&&p.amountKrw===originalSavingAmounts[p.originalSeriesId]&&originalSeries.some(series=>series.id===p.originalSeriesId)).sort((a,b)=>a.amountKrw-b.amountKrw)}
 const page=await catalogPage(packId.value?'cards':kind.value,params);if(current!==generation)return;rows.value=more?[...rows.value,...page.items]:page.items;total.value=page.total;cursor.value=page.nextCursor
 }catch{if(current===generation)error.value='카드 도감을 불러오지 못했어요. 잠시 후 다시 확인해 주세요.'}finally{if(current===generation)loading.value=false}
}
async function loadScreen(){
 const run=++screenGeneration;generation++;q.value=packId.value?'':packQuery.value;rarity.value=packId.value?'':cardRarity.value;language.value=packId.value?'':cardLanguage.value;originalPacks.value=[];pack.value=undefined;packError.value='';packLoading.value=!!packId.value;rows.value=[];total.value=0;cursor.value=undefined
 if(packId.value){
  try{const result=await catalogPack(packId.value);if(run!==screenGeneration)return;pack.value=result}
  catch{if(run===screenGeneration)packError.value='팩 정보를 불러오지 못했어요.'}
  finally{if(run===screenGeneration)packLoading.value=false}
 }
 if(run!==screenGeneration)return
 await load()
 if(run===screenGeneration&&effectiveKind.value==='cards')await attachFilters(run)
}
watch([kind,packId,packQuery,cardRarity,cardLanguage],()=>void loadScreen(),{immediate:true})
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
 <form class="catalog-controls" @submit.prevent="submitSearch()"><label>{{effectiveKind==='packs'?'팩 이름':'카드 이름·번호'}}<input v-model="q" maxlength="80" :placeholder="effectiveKind==='packs'?'궁금한 팩 이름을 입력해 주세요':'카드 이름이나 번호를 입력해 주세요'" /></label><label v-if="effectiveKind==='cards'">희귀도<select v-model="rarity" aria-label="희귀도"><option value="">전체</option><option v-for="r in rarities" :key="r" :value="r">{{r}}</option></select></label><label v-if="effectiveKind==='cards'">언어<select v-model="language" aria-label="언어"><option value="">전체</option><option v-for="l in languages" :key="l" :value="l">{{languageLabel(l)}}</option></select></label><button type="submit" :disabled="loading">찾아보기</button></form>
 <p v-if="!error" role="status" aria-live="polite" class="muted catalog-result-count">{{loading?'도감을 펼치고 있어요.':rows.length?`${total.toLocaleString('ko-KR')}개 중 ${rows.length}개`:''}}</p>
 <div v-if="error" role="alert" class="alert">{{error}} <button @click="load()">다시 시도</button></div>
 <div v-else-if="!loading&&!displayedRows.length&&!originalResults.length&&(!isPackList||!originalPackResults.length)" class="empty">
  <p>{{hasSearchFilters?'선택한 조건에 맞는 결과가 없어요.':effectiveKind==='packs'?'아직 공개된 팩이 없어요.':'표시할 카드가 없어요.'}}</p>
  <button v-if="hasSearchFilters" type="button" class="text-link v16-text-button" @click="resetSearch">필터 초기화</button>
 </div>
 <section v-if="originalResults.length" class="original-search" aria-labelledby="original-search-title">
  <h2 id="original-search-title">티끌 모아 도감 오리지널 카드</h2>
  <p class="muted" role="status">오리지널 카드 {{originalMatches.length}}장 중 {{originalResults.length}}장</p>
  <div class="catalog-grid"><div v-for="{series,card} in originalResults" :key="card.id" class="catalog-item">
   <SpringfireCard :card="card"/><p>{{series.name}} · {{card.id}} · {{card.rarity}}</p>
  </div></div>
  <button v-if="moreOriginals" class="catalog-more" type="button" @click="loadMoreOriginals">오리지널 카드 더 보기</button>
 </section>
 <div v-if="isPackList" class="v16-pack-list pack-grid catalog-pack-rows">
  <PackListRow v-for="{pack:item,series} in originalPackResults" :key="item.id" variant="catalog" :story-series="series" :to="{path:'/catalog/series/'+item.originalSeriesId,query:{from:'catalog',...packContext}}" :name="item.name" :price="item.amountKrw.toLocaleString('ko-KR')+'원'" price-note="저축 기준" :card-count="item.cardCount??item.cards.length">
   <template #artwork><span class="catalog-pack-cover pack-artwork"><img :src="displayImage(originalPackImage(item.originalSeriesId,item.imageUrl))" width="36" height="68" alt="" loading="lazy" decoding="async"/></span></template>
  </PackListRow>
  <PackListRow v-for="row in displayedRows" :key="row.id" variant="catalog" :to="{path:`/catalog/packs/${row.id}`,query:packContext}" :name="row.name" :price="product(row).amountKrw?product(row).amountKrw?.toLocaleString('ko-KR')+'원':undefined" price-note="저축 기준" :card-count="product(row).cardCount">
   <template #artwork><PackArtwork :image-url="row.imageUrl" :name="row.name" variant="list"/></template>
  </PackListRow>
 </div>
 <div v-else class="catalog-grid">
  <article v-for="row in displayedRows" :key="row.id" class="catalog-item">
   <CatalogArt :image-url="row.imageUrl" :name="row.name"/><h2>{{row.name}}</h2><p>{{card(row).cardNumber}}</p><small>{{card(row).rarity}} · {{card(row).language||'언어 미분류'}}</small>
  </article>
 </div>
 <button v-if="cursor" class="catalog-more" @click="load(true)" :disabled="loading">{{loading?'불러오는 중…':'더 둘러보기'}}</button>
 <p v-if="displayedRows.length" class="catalog-source">출처: 포켓몬코리아 · 이미지는 원본 사이트에서 불러와요. 이미지는 도감·미리보기·가상 수집 기록에 표시돼요. 실물 카드나 금전적 보상은 지급되지 않아요.</p>
 </section>
</template>
<style scoped>.catalog-saving{margin:16px 0}
.springfire-catalog-link{display:block;padding:17px 20px;margin-bottom:20px;border:1px solid #c5b58a;border-radius:9px;background:#eeeddf;color:#435b3d;font-size:13px;line-height:1.8}
.catalog-controls{display:flex;gap:12px;align-items:end;flex-wrap:wrap;margin:22px 0}.catalog-controls label{display:grid;gap:7px;font-size:14px;min-width:0}.catalog-controls input,.catalog-controls select{padding:12px;border:1px solid #d4ddcf;border-radius:7px;max-width:100%;background:#fff}.catalog-controls button,.catalog-more{background:#345140;color:#fff;border-radius:8px;padding:13px 18px;cursor:pointer}.catalog-grid{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:28px 20px;margin:24px 0}.catalog-item{min-width:0}.catalog-item h2{font-size:16px;margin:12px 0 6px;overflow-wrap:anywhere}.catalog-item p,.catalog-item small{font-size:13px;color:#6a7868;overflow-wrap:anywhere}.catalog-source{font-size:13px;line-height:1.8;color:#74806d;margin:32px 0 60px}.catalog-more{display:block;margin:28px auto}@media(max-width:700px){.catalog-grid{grid-template-columns:repeat(2,minmax(0,1fr));gap:24px 14px}.catalog-controls{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:16px}.catalog-controls label:first-child,.catalog-controls button{grid-column:1/-1}.catalog-controls label{width:auto;min-width:0}.catalog-controls input,.catalog-controls select{width:100%;min-width:0;box-sizing:border-box;min-height:48px;font-size:16px}.catalog-controls button{font-size:14px;min-height:48px}.catalog-item h2{font-size:16px}}
.catalog-pack-rows.v16-pack-list.pack-grid{grid-template-columns:minmax(0,1fr);gap:12px}
.catalog-pack-rows .catalog-pack-cover.pack-artwork{display:grid;place-items:center;width:48px;height:72px}
.catalog-pack-cover img{display:block;width:36px;height:68px;object-fit:contain}
.catalog-pack-rows :deep(.v16-pack-row-art>.pack-artwork--list){height:72px;--pack-height:68px}
.catalog-pack-rows :deep(.v16-pack-row-art>.pack-artwork--list .catalog-art.product){padding:0}
.catalog-pack-rows :deep(.v16-pack-row-art>.pack-artwork::before),.catalog-pack-rows :deep(.v16-pack-row-art>.pack-artwork::after){display:none}
/* The query fills the remaining desktop row. Keep the mobile filter order below. */
@media(min-width:701px){
 .catalog-controls label:first-child{flex:1 1 16rem}
 .catalog-controls label:not(:first-child){flex:0 1 clamp(112px,16vw,128px)}
 .catalog-controls input,.catalog-controls select{display:block;box-sizing:border-box;width:100%;min-width:0;min-height:48px;font-size:16px}
 .catalog-controls>button{flex:0 0 auto;min-height:48px;line-height:1.25}
}
</style>
