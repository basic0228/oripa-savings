<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import CatalogArt from './CatalogArt.vue'
import SpringfireCard from './SpringfireCard.vue'
import type {SpringfireCard as OriginalCard} from '../data/springfire.js'
import {originalSeries} from '../data/original-series.js'
import {previewOptions,catalogCard,choosePreviewId} from '../api/catalog.js'
import type {CatalogCard} from '../../../../packages/contracts/catalog.js'
import { loginLocation, safeReturnTo } from '../api/navigation.js'
const props = defineProps<{ signedIn: boolean; preparationPath: string; accountsUnavailable?: boolean }>()
const originalCards=new Map(originalSeries.flatMap(series=>series.cards.map(card=>[card.id,card] as const)))
const teaserCards=originalSeries[0].cards.slice(0,3)
const state = ref<'closed' | 'opening' | 'revealed'>('closed')
let timer: ReturnType<typeof setTimeout> | undefined
const destination = computed(() => safeReturnTo(props.preparationPath))
const action = computed(() => props.signedIn ? destination.value : loginLocation(destination.value, '/register'))
const ids=ref<string[]>([]),selected=ref<CatalogCard>(),selectedOriginal=ref<OriginalCard>(),originalsOnly=ref(false),ready=ref(false),error=ref('')
let generation=0,disposed=false
async function loadPool(){
 ready.value=false;error.value=''
 try{const pool=await previewOptions();if(!disposed){originalsOnly.value=pool.originalsOnly===true;ids.value=originalsOnly.value?[...originalCards.keys()]:pool.ids;if(!ids.value.length)error.value='아직 미리 볼 수 있는 카드가 없어요.'}}
 catch{if(!disposed)error.value='미리보기 카드를 불러오지 못했어요.'}
 finally{if(!disposed)ready.value=true}
}
onMounted(loadPool)
const announcement = computed(() => error.value || (state.value === 'closed' ? '체험용 미리보기입니다. 카드는 저장되거나 지급되지 않습니다.' : state.value === 'opening' ? '체험 팩을 열고 있습니다.' : (selectedOriginal.value?.name ?? selected.value?.name ?? '첫걸음')+' 카드가 나타났습니다. 미리보기이며 저장되지 않습니다.'))
async function open() {
 if(state.value!=='closed'||!ready.value||!ids.value.length)return
 const run=++generation,start=performance.now(),reduced=window.matchMedia('(prefers-reduced-motion: reduce)').matches
 state.value='opening';error.value='';selected.value=undefined;selectedOriginal.value=undefined
 const id=choosePreviewId(ids.value)
 try{if(!id)throw new Error('Preview pool empty');if(originalsOnly.value){
   const original=originalCards.get(id);if(!original)throw new Error('Original card unavailable')
   selectedOriginal.value=original
  }else{
   const result=await catalogCard(id);if(disposed||run!==generation)return;selected.value=result
  }
 const reveal=()=>{if(!disposed&&run===generation){state.value='revealed';timer=undefined}}
 const delay=reduced?0:Math.max(0,700-(performance.now()-start));if(delay===0)reveal();else timer=setTimeout(reveal,delay)
 }catch{if(!disposed&&run===generation){state.value='closed';error.value='카드를 불러오지 못했어요. 다시 체험해 주세요.'}}
}
function replay(){if(state.value!=='revealed')return;generation++;clearTimeout(timer);timer=undefined;selected.value=undefined;selectedOriginal.value=undefined;state.value='closed';error.value=''}
onBeforeUnmount(()=>{disposed=true;generation++;clearTimeout(timer)})
</script>

<template>
 <section class="first-pack-preview publishing-preview" :data-state="state" aria-label="첫 팩 미리보기">
  <p class="v16-visually-hidden" role="status" aria-live="polite">{{announcement}}</p>
  <template v-if="state!=='revealed'">
    <div class="preview-fan" aria-hidden="true"><div v-for="item in teaserCards" :key="item.id"><SpringfireCard :card="item" compact/></div></div>
    <div class="publishing-preview-cta">
     <button v-if="!error" class="preview-pack-button secondary" type="button" :disabled="state==='opening'||!ready||!ids.length" @click="open">{{state==='opening'?'펼치는 중…':!ready?'준비 중…':'팩 미리보기'}}</button>
     <small v-if="error">{{error}}</small>
     <button v-if="error" class="text-link v16-text-button" type="button" @click="loadPool">다시 불러오기</button>
    </div>
  </template>
  <template v-else>
    <div v-if="selectedOriginal" class="preview-card visible" data-preview-source="original"><SpringfireCard :card="selectedOriginal"/></div>
    <div v-else-if="selected" class="preview-card visible"><CatalogArt :image-url="selected.imageUrl" :name="selected.name"/><strong>{{selected.name}}</strong><small>{{selected.cardNumber}} · {{selected.rarity}}</small></div>
    <div class="publishing-preview-cta"><p>미리보기 카드는 컬렉션에 저장되지 않고 포인트도 지급되지 않아요.</p>
     <button type="button" class="secondary" @click="replay">다시 미리보기</button>
     <RouterLink :to="action" class="text-link">{{signedIn?'팩 둘러보기':'가입하고 팩 둘러보기'}} →</RouterLink>
    </div>
  </template>
 </section>
</template>
<style scoped>
.publishing-preview{display:grid;grid-template-columns:minmax(0,53%) minmax(0,1fr);align-items:center;gap:8px;min-height:125px;padding:7px 10px;margin:0 0 24px;border:1px solid #d9cdb0;border-radius:18px;background:radial-gradient(ellipse at 31% 80%,#ffeaa965,transparent 54%),var(--paper-grain),var(--ui-surface);box-shadow:var(--paper-shadow);overflow:hidden}
.preview-fan{position:relative;min-height:112px;display:grid;place-items:center}.preview-fan>div{position:absolute;width:min(46%,100px);rotate:-13deg;left:5%;top:12%;filter:drop-shadow(0 2px 3px #8878595e)}.preview-fan>div:nth-child(2){left:29%;top:4%;rotate:0deg;z-index:2}.preview-fan>div:nth-child(3){left:51%;rotate:13deg}
.publishing-preview-cta{display:grid;gap:6px;align-items:center;min-width:0}.publishing-preview-cta .secondary{width:100%;margin:0;padding:7px 3px;border-color:var(--ui-brand);border-radius:24px;font-family:var(--display-face);font-size:16px;min-height:43px}.publishing-preview-cta :is(p,small){margin:0;font-size:11px;line-height:1.6;color:var(--ui-muted)}.publishing-preview-cta .text-link{justify-self:center;font-size:11px}
.preview-card.visible{display:grid;gap:3px;width:min(100%,135px);margin-inline:auto;padding:6px;background:#fffaf0;border:1px solid var(--ui-border);border-radius:12px;line-height:1.4;text-align:center}.preview-card small{font-size:11px}.preview-card :deep(img){object-fit:contain}
[data-state=opening] .preview-fan{animation:v16-fan 700ms ease-out both}@keyframes v16-fan{50%{transform:scale(.84) rotate(7deg);opacity:.7}}@media(prefers-reduced-motion:reduce){[data-state=opening] .preview-fan{animation:none}}
</style>
