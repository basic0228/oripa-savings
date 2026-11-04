<script setup lang="ts">
import CatalogArt from './CatalogArt.vue'
withDefaults(defineProps<{imageUrl?:string|null;name:string;variant?:'hero'|'list'|'detail'|'sealed';tone?:'sage'|'moon'|'snow'}>(),{variant:'detail',tone:'sage'})
</script>
<template><div class="pack-artwork" :class="['pack-artwork--'+variant,'pack-artwork--'+tone]" data-pack-stage="clean"><CatalogArt class="pack-artwork__media" :image-url="imageUrl??undefined" :name="name" :priority="variant!=='list'" pack /></div></template>
<style scoped>
.pack-artwork{--pack-height:245px;display:grid;place-items:center;width:100%;height:296px;min-width:0;margin-inline:auto;background:transparent}
.pack-artwork--hero{--pack-height:253px;width:228px;height:280px;max-width:100%}
.pack-artwork--list{--pack-height:210px;height:260px;position:relative;isolation:isolate}
.pack-artwork--list::before{content:'';position:absolute;left:50%;top:50%;width:min(210px,calc(100% - 16px));aspect-ratio:1;border-radius:50%;background:#dce6cf;transform:translate(-50%,-50%);pointer-events:none;z-index:0}
.pack-artwork--list>.pack-artwork__media{position:relative;z-index:1}
.pack-artwork--sealed{max-width:588px;border-radius:20px}
.pack-artwork :deep(.catalog-art.product){display:grid;place-items:center;width:100%;height:100%;min-width:0;aspect-ratio:auto;padding:20px;border:0;border-radius:0;box-shadow:none;background:transparent}
.pack-artwork__media :deep(.pack-product-image),.pack-artwork__media :deep(img){width:100%;height:var(--pack-height);max-width:100%;max-height:100%;object-fit:contain;transform:none;filter:none;border:0;box-shadow:none}
.pack-artwork__media :deep(.catalog-loading){bottom:8px;font-size:10px;color:#66755d}
.pack-artwork__media :deep(.catalog-image-fallback){padding:10px;gap:10px}.pack-artwork__media :deep(.catalog-image-fallback strong){font-size:12px;line-height:1.5;overflow-wrap:anywhere}
@media(max-width:540px){.pack-artwork--detail,.pack-artwork--sealed{--pack-height:215px;height:260px}.pack-artwork--list{--pack-height:164px;height:200px}.pack-artwork--list :deep(.catalog-art.product){padding:16px 10px}.pack-artwork--list :deep(.catalog-image-fallback){padding:4px;gap:5px}.pack-artwork--list :deep(.catalog-image-fallback strong){font-size:10px}}
</style>
<style scoped>
.pack-artwork--list{--orbit:#dce6cf;border-radius:20px;background:transparent;overflow:hidden}.pack-artwork--list::before{background-color:var(--orbit);background-image:radial-gradient(circle at 32% 28%,#f4f7e6a6,transparent 65%);border:1px solid #cbd9bc70;box-shadow:0 0 0 12px #e7eddd42}.pack-artwork--list::after{content:'';position:absolute;left:50%;bottom:21px;width:112px;height:15px;border-radius:50%;background:radial-gradient(ellipse,#40583d24,transparent 70%);transform:translateX(-50%);z-index:0;pointer-events:none}.pack-artwork--moon{--orbit:#d4e2eb}.pack-artwork--snow{--orbit:#dce8ed}.pack-artwork--list.pack-artwork--moon{background:transparent}.pack-artwork--list.pack-artwork--snow{background:transparent}.pack-artwork__media :deep(.pack-product-image),.pack-artwork__media :deep(img){filter:drop-shadow(0 9px 7px #2c463329);transition:transform .25s,filter .25s}.pack-artwork--list:hover .pack-artwork__media :deep(.pack-product-image),.pack-artwork--list:hover .pack-artwork__media :deep(img){transform:translateY(-4px);filter:drop-shadow(0 13px 10px #2c46332c)}@media(max-width:540px){.pack-artwork--list{border-radius:16px}.pack-artwork--list::before{box-shadow:0 0 0 8px #e7eddd38}.pack-artwork--list::after{bottom:15px;width:90px}}@media(prefers-reduced-motion:reduce){.pack-artwork__media :deep(.pack-product-image),.pack-artwork__media :deep(img){transition:none}.pack-artwork--list:hover .pack-artwork__media :deep(.pack-product-image),.pack-artwork--list:hover .pack-artwork__media :deep(img){transform:none}}
</style>
