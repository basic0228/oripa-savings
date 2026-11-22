<script setup lang="ts">
import {onBeforeUnmount,onMounted,ref} from 'vue'
import UiIcon from './UiIcon.vue'

defineProps<{ choices: { key: string; label: string }[]; modelValue: string; variant: 'series' | 'rarity'; label: string; itemLabel: string }>()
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
function slide(direction: number) {
 const el = viewport.value
 if (!el) return
 const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches
 el.scrollBy({left: direction * Math.max(48, el.clientWidth * .8), behavior: reducedMotion ? 'instant' : 'smooth'})
}
onMounted(() => {
 measure()
 observer = new ResizeObserver(measure)
 for (const element of [index.value, viewport.value, strip.value]) if (element) observer.observe(element)
})
onBeforeUnmount(() => observer?.disconnect())
</script>

<template>
 <div ref="index" class="binder-filter-rail" :class="variant==='series'?'v16-binder-index':'v16-shelf-rarities'" role="group" :aria-label="label">
  <button v-if="overflow" type="button" class="binder-index-arrow binder-index-arrow--back" :aria-label="'이전 '+itemLabel+' 더 보기'" :aria-controls="'binder-'+variant+'-rail'" :disabled="atStart" @click="slide(-1)"><UiIcon name="chevron" aria-hidden="true"/></button>
  <div :id="'binder-'+variant+'-rail'" ref="viewport" class="binder-index-viewport" @scroll.passive="measure">
   <div ref="strip" class="binder-index-strip">
    <button v-for="choice in choices" :key="choice.key" type="button" class="binder-index-tab" :data-series="variant==='series'?choice.key:undefined" :data-rarity="variant==='rarity'?choice.key:undefined" :aria-pressed="modelValue===choice.key" aria-controls="owned-card-binder" @click="$emit('update:modelValue',choice.key)">{{choice.label}}</button>
   </div>
  </div>
  <button v-if="overflow" type="button" class="binder-index-arrow" :aria-label="'다음 '+itemLabel+' 더 보기'" :aria-controls="'binder-'+variant+'-rail'" :disabled="atEnd" @click="slide(1)"><UiIcon name="chevron" aria-hidden="true"/></button>
 </div>
</template>

<style scoped>
.binder-filter-rail{display:flex;align-items:stretch;gap:3px;min-width:0}
.v16-binder-index{margin-inline-start:7px;padding-inline-start:9px}
.binder-index-viewport{flex:1 1 auto;min-width:0;overflow-x:auto;overscroll-behavior-inline:contain;scrollbar-width:none}
.binder-index-viewport::-webkit-scrollbar{display:none}
.binder-index-strip{display:flex;align-items:stretch;gap:4px;width:max-content;padding-block-start:3px}
.binder-filter-rail button{min-width:44px;min-height:44px;padding:6px clamp(6px,2vw,14px);border:1px solid #aec6d8;border-bottom:0;border-radius:9px 9px 0 0;background:#edf3f7;color:#344f68;font-size:clamp(11px,3.1vw,14px);font-weight:600;line-height:1.2;cursor:pointer}
.binder-index-tab{max-width:11rem;overflow-wrap:anywhere}
.binder-index-tab[aria-pressed=true]{border-color:#c4a04e;background:#f9e3a8;color:#283e54;font-weight:750}
.binder-filter-rail button:focus-visible{outline:2px solid #3c5e80;outline-offset:-3px}
.binder-filter-rail .binder-index-arrow{display:grid;place-items:center;flex:0 0 44px;padding:0;background:#f5f8fa}
.binder-index-arrow:disabled{opacity:.45;cursor:default}
.binder-index-arrow svg{width:17px;height:17px}
.binder-index-arrow--back svg{transform:rotate(180deg)}
.v16-shelf-rarities button{min-height:44px;border:1px solid #d1dbe2;border-radius:9px;background:#fffdf7;padding-inline:10px}
.v16-shelf-rarities .binder-index-strip{padding-block-start:0}
.v16-shelf-rarities button[data-rarity][aria-pressed=true]{border-color:#d6b95f;background:#f9df9b;color:#283e54}
</style>
