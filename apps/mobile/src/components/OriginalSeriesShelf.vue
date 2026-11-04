<script setup lang="ts">
import {originalSeries,originalSavingAmounts} from '../data/original-series.js'
import {originalPackImage} from '../data/original-pack-covers.js'
import {displayImage} from '../data/image-sources.js'
defineProps<{compact?:boolean}>()
</script>
<template>
 <component :is="compact?'details':'section'" class="original-series-section" :class="{'original-series-section--compact':compact}" aria-label="오리파 오리지널 팩">
  <summary v-if="compact" class="original-series-summary"><img :src="displayImage(originalPackImage(originalSeries[0]!.id,originalSeries[0]!.cover))" decoding="async" alt=""/><span><strong>오리파 오리지널 시리즈</strong><small>봄불 · 달빛 · 눈꽃</small></span><span class="original-series-summary__action">시리즈 3개 보기</span></summary>
  <div class="original-series-shelf">
  <RouterLink v-for="series in originalSeries" :key="series.id" :to="`/catalog/series/${series.id}`" :class="'original-series-link--'+series.theme" class="original-series-link"><img :src="displayImage(originalPackImage(series.id,series.cover))" decoding="async" :alt="series.name+' 팩 표지'" loading="lazy"/><div><span>ORIGINAL SERIES {{series.number}}</span><strong>{{series.name}}</strong><p>{{series.title}}</p><small>{{originalSavingAmounts[series.id]?.toLocaleString('ko-KR')}}원 모의저축 · 카드 {{series.cards.length}}종 ↗</small></div></RouterLink>
  </div>
 </component>
</template>
<style scoped>
.original-series-shelf{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:14px;margin:0 0 28px}.original-series-link{display:flex;align-items:center;gap:16px;min-width:0;padding:18px;border:1px solid #c5b58a;border-radius:12px;background:linear-gradient(120deg,#e5e7d7,#f5ecd8);color:#3e553b}.original-series-link img{width:64px;aspect-ratio:63/88;object-fit:contain;flex-shrink:0;border-radius:3px;box-shadow:none}.original-series-link div{min-width:0}.original-series-link span{display:block;font-size:8px;letter-spacing:.1em;opacity:.75}.original-series-link strong{display:block;font-size:18px;letter-spacing:-.04em;line-height:1.5;margin:4px 0}.original-series-link p{font-size:11px;line-height:1.6}.original-series-link small{display:block;font-size:10px;line-height:1.6;margin-top:7px}.original-series-link--moon{background:linear-gradient(120deg,#d6e3ea,#edf2f3);border-color:#a8bfcd;color:#2c5267}.original-series-link--snow{background:linear-gradient(120deg,#dce8f2,#fbf4e7);border-color:#b8c9d7;color:#48627c}@media(max-width:900px){.original-series-shelf{grid-template-columns:1fr}.original-series-link{padding:16px 20px}.original-series-link img{width:60px}.original-series-link strong{font-size:20px}.original-series-link span{font-size:9px}.original-series-link p{font-size:12px}.original-series-link small{font-size:11px}}
</style>

<style scoped>
.original-series-section--compact{margin-bottom:24px;border:1px solid #c8c3ad;border-radius:12px;background:#eeeade}.original-series-summary{display:flex;align-items:center;gap:12px;padding:12px 16px;cursor:pointer;list-style:none;color:#314f3d}.original-series-summary::-webkit-details-marker{display:none}.original-series-summary img{width:36px;height:50px;object-fit:contain;flex-shrink:0}.original-series-summary strong{display:block;font-size:14px;line-height:1.5}.original-series-summary small{display:block;font-size:12px;color:#53634d}.original-series-summary__action{margin-left:auto;font-size:12px;max-width:84px;text-align:right;word-break:keep-all}.original-series-section--compact .original-series-shelf{padding:16px;border-top:1px solid #c8c3ad;margin:0}.original-series-section--compact .original-series-link span{font-size:12px}.original-series-section--compact .original-series-link p,.original-series-section--compact .original-series-link small{font-size:13px}
</style>
