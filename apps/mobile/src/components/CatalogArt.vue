<script setup lang="ts">
import {ref,watch} from 'vue'
const props=defineProps<{imageUrl?:string;name:string;pack?:boolean}>()
const failed=ref(false)
watch(()=>props.imageUrl,()=>failed.value=false)
</script>
<template>
 <div class="catalog-art" :class="{product:pack}">
  <img v-if="imageUrl && !failed" :src="imageUrl" :alt="name" loading="lazy" decoding="async" referrerpolicy="no-referrer" @error="failed=true" />
  <div v-else class="catalog-image-fallback" role="img" :aria-label="`${name} · 이미지 준비 중`"><span aria-hidden="true">◇</span><strong>{{name}}</strong><small>이미지 준비 중</small></div>
 </div>
</template>
<style scoped>
.catalog-art{width:100%;aspect-ratio:63/88;display:grid;place-items:center;overflow:hidden;border-radius:12px;background:#edf0e6}.catalog-art.product{aspect-ratio:1;background:#eef2e8}.catalog-art img{width:100%;height:100%;object-fit:contain;display:block}.catalog-image-fallback{padding:16px;display:grid;place-items:center;text-align:center;gap:14px;overflow-wrap:anywhere;color:#556854}.catalog-image-fallback span{font-size:40px;color:#9cad93}.catalog-image-fallback strong{font-size:14px}.catalog-image-fallback small{font-size:11px}
</style>
