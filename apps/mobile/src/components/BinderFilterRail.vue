<script setup lang="ts">
import {nextTick,onBeforeUnmount,onMounted,ref,watch} from 'vue'
import UiIcon from './UiIcon.vue'

const props=defineProps<{ choices: { key: string; label: string }[]; modelValue: string; variant: 'series' | 'rarity'; label: string; itemLabel: string }>()
defineEmits<{ 'update:modelValue': [key: string] }>()

const index = ref<HTMLElement>()
const viewport = ref<HTMLElement>()
const strip = ref<HTMLElement>()
const overflow = ref(false), atStart = ref(true), atEnd = ref(true)
let observer: ResizeObserver | undefined

function measure() {
 const host = index.value, scroller = viewport.value, tabs = strip.value
 if (!host || !scroller || !tabs) return
 overflow.value = tabs.offsetWidth > host.clientWidth + 1
 atStart.value = scroller.scrollLeft <= 1
 atEnd.value = scroller.scrollLeft + scroller.clientWidth >= scroller.scrollWidth - 1
}
function tabs() {
 return [...(strip.value?.querySelectorAll<HTMLButtonElement>('.binder-index-tab')??[])]
}
function scrollToTab(tab:HTMLButtonElement,alignment:'start'|'end',smooth=false) {
 const el=viewport.value
 if(!el)return
 const frame=el.getBoundingClientRect(),target=tab.getBoundingClientRect()
 const delta=alignment==='start'?target.left-frame.left:target.right-frame.right
 const reduced=window.matchMedia('(prefers-reduced-motion: reduce)').matches
 el.scrollTo({left:el.scrollLeft+delta,behavior:smooth&&!reduced?'smooth':'instant'})
}
function showTab(tab?:HTMLButtonElement) {
 const el=viewport.value
 if(!el||!tab)return
 const frame=el.getBoundingClientRect(),target=tab.getBoundingClientRect()
 if(target.left<frame.left-1)scrollToTab(tab,'start')
 else if(target.right>frame.right+1)scrollToTab(tab,'end')
}
function slide(direction: number) {
 const el=viewport.value
 if(!el)return
 const frame=el.getBoundingClientRect(), choices=tabs()
 if(direction>0){
  const next=choices.find(tab=>tab.getBoundingClientRect().right>frame.right+1)
  if(next)scrollToTab(next,'start',true)
 }else{
  const prev=choices.reverse().find(tab=>tab.getBoundingClientRect().left<frame.left-1)
  if(prev)scrollToTab(prev,'end',true)
 }
}
function revealSelection(){
 measure()
 void nextTick(()=>showTab(tabs().find(tab=>tab.getAttribute('aria-pressed')==='true')))
}
watch([()=>props.modelValue,()=>props.choices.map(c=>c.key).join('\0')],revealSelection,{flush:'post'})
onMounted(() => {
 revealSelection()
 if(typeof ResizeObserver==='undefined')return
 observer=new ResizeObserver(revealSelection)
 for(const element of [index.value,viewport.value,strip.value])if(element)observer.observe(element)
})
onBeforeUnmount(()=>observer?.disconnect())
</script>

<template>
 <div ref="index" class="binder-filter-rail" :class="variant==='series'?'v16-binder-index':'v16-shelf-rarities'" role="group" :aria-label="label">
  <button v-if="overflow" type="button" class="binder-index-arrow binder-index-arrow--back" :aria-label="'이전 '+itemLabel+' 더 보기'" :aria-controls="'binder-'+variant+'-rail'" :disabled="atStart" @click="slide(-1)"><UiIcon name="chevron" aria-hidden="true"/></button>
  <div :id="'binder-'+variant+'-rail'" ref="viewport" class="binder-index-viewport" @scroll.passive="measure">
   <div ref="strip" class="binder-index-strip">
    <button v-for="choice in choices" :key="choice.key" type="button" class="binder-index-tab" :data-series="variant==='series'?choice.key:undefined" :data-rarity="variant==='rarity'?choice.key:undefined" :aria-pressed="modelValue===choice.key" aria-controls="owned-card-binder" @focus="showTab($event.currentTarget as HTMLButtonElement)" @click="$emit('update:modelValue',choice.key)">{{choice.label}}</button>
   </div>
  </div>
  <button v-if="overflow" type="button" class="binder-index-arrow" :aria-label="'다음 '+itemLabel+' 더 보기'" :aria-controls="'binder-'+variant+'-rail'" :disabled="atEnd" @click="slide(1)"><UiIcon name="chevron" aria-hidden="true"/></button>
 </div>
</template>

<style scoped>
.binder-filter-rail{display:flex;align-items:stretch;gap:0;min-width:0}
.v16-binder-index{margin-inline:8px;padding-inline:2px}
.binder-index-viewport{flex:1 1 auto;min-width:0;overflow-x:auto;overscroll-behavior-inline:contain;scrollbar-width:none}
.binder-index-viewport::-webkit-scrollbar{display:none}
.binder-index-strip{display:flex;align-items:stretch;gap:2px;width:max-content}
.binder-filter-rail button{box-sizing:border-box;position:relative;min-width:44px;min-height:44px;margin:0;padding:7px clamp(8px,2.2vw,14px);border:0;background:transparent;color:#344f68;font-size:clamp(11px,3.1vw,14px);font-weight:600;line-height:1.25;cursor:pointer}
.binder-index-tab{flex:none;max-width:11rem;overflow-wrap:anywhere}
.binder-index-tab[aria-pressed=true]{color:#283e54;font-weight:750}
.v16-shelf-rarities .binder-index-tab{border-radius:999px}
.v16-shelf-rarities .binder-index-tab[aria-pressed=true]{background:linear-gradient(transparent 6px,#f9df9b 6px,#f9df9b calc(100% - 6px),transparent calc(100% - 6px));border-radius:14px}
.v16-binder-index .binder-index-tab{border-radius:9px 9px 0 0;border-bottom:2px solid transparent;background:#eef3f6}
.v16-binder-index .binder-index-tab[aria-pressed=true]{background:#f9e3a8;border-bottom-color:#b79143}
.binder-filter-rail button:focus-visible{outline:2px solid #3c5e80;outline-offset:-3px}
.binder-filter-rail .binder-index-arrow{display:grid;place-items:center;flex:0 0 44px;padding:0}
.binder-index-arrow::before{content:'';position:absolute;width:26px;height:26px;border-radius:50%;background:#e9eff3}
.binder-index-arrow:disabled{opacity:.4;cursor:default}
.binder-index-arrow:disabled::before{background:transparent}
.binder-index-arrow svg{position:relative;width:14px;height:14px}
.binder-index-arrow--back svg{transform:rotate(180deg)}
</style>
