<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref } from 'vue'
import PackPreviewLayout from './PackPreviewLayout.vue'
import type {SpringfireCard as OriginalCard} from '../data/springfire.js'
import {originalSeries} from '../data/original-series.js'
import {previewOptions,catalogCard,choosePreviewId} from '../api/catalog.js'
import type {CatalogCard} from '../../../../packages/contracts/catalog.js'
import { loginLocation, safeReturnTo } from '../api/navigation.js'
const props = defineProps<{ signedIn: boolean; preparationPath: string; accountsUnavailable?: boolean }>()
const originalCards=new Map(originalSeries.flatMap(series=>series.cards.map(card=>[card.id,card] as const)))
const teaserCards=originalSeries[0].cards.slice(0,3)
const state = ref<'closed' | 'opening' | 'revealed'>('closed')
const openButton=ref<HTMLButtonElement>(),replayButton=ref<HTMLButtonElement>(),retryButton=ref<HTMLButtonElement>()
function restoreActionFocus(run:number,from:HTMLElement,to:()=>HTMLElement|undefined){
 void nextTick(()=>{if(!disposed&&generation===run&&(document.activeElement===document.body||document.activeElement===from))to()?.focus()})
}
let timer: ReturnType<typeof setTimeout> | undefined
const destination = computed(() => safeReturnTo(props.preparationPath))
const action = computed(() => props.signedIn ? destination.value : loginLocation(destination.value, '/register'))
const ids=ref<string[]>([]),selected=ref<CatalogCard>(),selectedOriginal=ref<OriginalCard>(),originalsOnly=ref(false),error=ref('')
let generation=0,disposed=false
async function loadPool(run:number){
 if(ids.value.length)return
 const pool=await previewOptions()
 if(disposed||run!==generation)return
 originalsOnly.value=pool.originalsOnly===true
 ids.value=originalsOnly.value?[...originalCards.keys()]:pool.ids
}
const announcement = computed(() => error.value || (state.value === 'closed' ? '체험용 미리보기입니다. 카드는 저장되거나 지급되지 않습니다.' : state.value === 'opening' ? '체험 팩을 열고 있습니다.' : (selectedOriginal.value?.name ?? selected.value?.name ?? '첫걸음')+' 카드가 나타났습니다. 미리보기이며 저장되지 않습니다.'))
async function open(event:MouseEvent) {
 if(state.value!=='closed')return
 const trigger=event.currentTarget as HTMLButtonElement,hadFocus=document.activeElement===trigger
 const run=++generation,start=performance.now(),reduced=window.matchMedia('(prefers-reduced-motion: reduce)').matches
 state.value='opening';error.value='';selected.value=undefined;selectedOriginal.value=undefined
 try{
  await loadPool(run)
  if(disposed||run!==generation)return
  const id=choosePreviewId(ids.value)
  if(!id){
   state.value='closed';error.value='아직 미리 볼 수 있는 카드가 없어요.'
   if(hadFocus)restoreActionFocus(run,trigger,()=>retryButton.value)
   return
  }
  if(originalsOnly.value){
   const original=originalCards.get(id);if(!original)throw new Error('Original card unavailable')
   selectedOriginal.value=original
  }else{
   const result=await catalogCard(id);if(disposed||run!==generation)return;selected.value=result
  }
 const reveal=()=>{if(!disposed&&run===generation){state.value='revealed';timer=undefined;if(hadFocus)restoreActionFocus(run,trigger,()=>replayButton.value)}}
 const delay=reduced?0:Math.max(0,700-(performance.now()-start));if(delay===0)reveal();else timer=setTimeout(reveal,delay)
 }catch{if(!disposed&&run===generation){state.value='closed';error.value='미리보기 카드를 불러오지 못했어요.';if(hadFocus)restoreActionFocus(run,trigger,()=>retryButton.value)}}
}
function replay(event:MouseEvent){if(state.value!=='revealed')return;const trigger=event.currentTarget as HTMLButtonElement,hadFocus=document.activeElement===trigger;const run=++generation;clearTimeout(timer);timer=undefined;selected.value=undefined;selectedOriginal.value=undefined;state.value='closed';error.value='';if(hadFocus)restoreActionFocus(run,trigger,()=>openButton.value)}
onBeforeUnmount(()=>{disposed=true;generation++;clearTimeout(timer)})
</script>

<template>
 <PackPreviewLayout class="first-pack-preview" :state="state" label="첫 팩 미리보기" :announcement="announcement" :teasers="teaserCards" :original="selectedOriginal" :catalog="selected">
  <template #closed><button v-if="!error" ref="openButton" class="preview-pack-button secondary" type="button" :disabled="state==='opening'" @click="open">{{state==='opening'?'펼치는 중…':'팩 미리보기'}}</button>
     <small v-if="error">{{error}}</small>
     <button v-if="error" ref="retryButton" class="text-link v16-text-button" type="button" @click="open">다시 불러오기</button></template>
  <template #revealed><p>미리보기 카드는 컬렉션에 저장되지 않고 포인트도 지급되지 않아요.</p>
     <button type="button" ref="replayButton" class="secondary" @click="replay">다시 미리보기</button>
     <RouterLink :to="action" class="text-link">{{signedIn?'팩 둘러보기':'가입하고 팩 둘러보기'}} →</RouterLink></template>
 </PackPreviewLayout>
</template>
