<script setup lang="ts">
import {computed,ref,useId,watch} from 'vue'
import {packImageLayout} from '../data/pack-image-layouts.js'
import {displayImage} from '../data/image-sources.js'
import {useImageVisibility} from '../composables/useImageVisibility.js'
const props=defineProps<{imageUrl?:string;name:string;pack?:boolean;priority?:boolean}>()
const failed=ref(false),loading=ref(!!props.imageUrl)
const {root,visible}=useImageVisibility(()=>!!props.priority),clipId='pack-clip-'+useId().replaceAll(':',''),originalFallback=ref(false)
const source=computed(()=>originalFallback.value?props.imageUrl:displayImage(props.imageUrl))
function imageError(){if(source.value!==props.imageUrl&&!originalFallback.value){originalFallback.value=true;return}failed.value=true;loading.value=false}
const layout=computed(()=>props.pack?packImageLayout(props.imageUrl,props.name):undefined)
watch(()=>props.imageUrl,()=>{failed.value=false;loading.value=!!props.imageUrl;originalFallback.value=false})
</script>
<template>
 <div ref="root" class="catalog-art" :class="{product:pack}" :aria-busy="!!imageUrl&&!failed&&loading">
  <svg v-if="imageUrl&&!failed&&layout" class="pack-product-image" :viewBox="layout.viewBox" role="img" :aria-label="name" :data-pack-image="name"><defs><clipPath :id="clipId"><rect v-for="(r,i) in layout.regions" :key="i" :x="r[0]" :y="r[1]" :width="r[2]-r[0]" :height="r[3]-r[1]"/></clipPath></defs><image v-if="visible" :key="source" :href="source" x="0" y="0" :width="layout.width" :height="layout.height" :clip-path="`url(#${clipId})`" :fetchpriority="priority?'high':'auto'" decoding="async" @load="loading=false" @error="imageError" /></svg>
  <img v-else-if="imageUrl&&!failed&&visible" :key="source" :src="source" :alt="name" :loading="priority?'eager':'lazy'" :fetchpriority="priority?'high':'auto'" decoding="async" referrerpolicy="no-referrer" @load="loading=false" @error="imageError" />
  <span v-if="imageUrl&&!failed&&loading&&visible" class="catalog-loading" role="status">이미지 불러오는 중</span>
  <div v-if="!imageUrl||failed" class="catalog-image-fallback" role="img" :aria-label="`${name} · 이미지 준비 중`"><span aria-hidden="true">◇</span><strong>{{name}}</strong><small>이미지 준비 중</small></div>
 </div>
</template>
<style scoped>
.pack-product-image{display:block;width:100%;height:100%;min-width:0}.catalog-art.product{padding:18px}.catalog-art.product .pack-product-image{max-height:100%}
.catalog-loading{position:absolute;font-size:10px;color:#738069;pointer-events:none}.catalog-art{position:relative;width:100%;aspect-ratio:63/88;display:grid;place-items:center;overflow:hidden;border-radius:12px;background:#edf0e6}.catalog-art.product{aspect-ratio:1;background:transparent}.catalog-art img{width:100%;height:100%;object-fit:contain;display:block}.catalog-image-fallback{padding:16px;display:grid;place-items:center;text-align:center;gap:14px;overflow-wrap:anywhere;color:#556854}.catalog-image-fallback span{font-size:40px;color:#9cad93}.catalog-image-fallback strong{font-size:14px}.catalog-image-fallback small{font-size:11px}
</style>
