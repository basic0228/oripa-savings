<script setup lang="ts">
import CatalogArt from './CatalogArt.vue'
withDefaults(defineProps<{imageUrl?:string|null;name:string;variant?:'hero'|'list'|'detail'|'sealed'}>(),{variant:'detail'})
</script>
<template>
 <div class="pack-artwork" :class="'pack-artwork--'+variant" data-pack-stage="B">
  <CatalogArt class="pack-artwork__media" :image-url="imageUrl??undefined" :name="name" pack />
 </div>
</template>
<style scoped>
.pack-artwork{--pack-disc:250px;--pack-disc-color:#dce6cf;--pack-height:245px;--pack-angle:-6deg;position:relative;isolation:isolate;display:grid;place-items:center;width:100%;height:296px;min-width:0;margin-inline:auto}
.pack-artwork::before{content:'';position:absolute;z-index:-1;left:50%;top:50%;width:min(var(--pack-disc),100%);aspect-ratio:1;border-radius:50%;background:var(--pack-disc-color);transform:translate(-50%,-50%);pointer-events:none}
.pack-artwork--hero{--pack-disc:212px;--pack-disc-color:#d5dfca;--pack-height:253px;--pack-angle:7deg;width:228px;height:280px;max-width:100%}
.pack-artwork--list{--pack-disc:180px;--pack-height:210px;--pack-angle:7deg;width:228px;max-width:100%;height:260px}
.pack-artwork--sealed{max-width:588px;background:#f8f8f3;border-radius:20px}
.pack-artwork :deep(.catalog-art.product){width:100%;min-width:0;max-width:100%;height:100%;aspect-ratio:auto;background:transparent;border:0;border-radius:0;box-shadow:none;filter:none;overflow:visible}
.pack-artwork__media :deep(img){width:auto;height:var(--pack-height);max-width:calc(100% - 40px);max-height:calc(100% - 20px);object-fit:contain;border:0;border-radius:0;box-shadow:none;filter:none;transform:rotate(var(--pack-angle));transform-origin:center}
.pack-artwork--hero .pack-artwork__media :deep(img){transform:translateY(-5px) rotate(var(--pack-angle))}
.pack-artwork__media :deep(.catalog-loading){bottom:9px;font-size:10px;color:#66755d}
.pack-artwork__media :deep(.catalog-image-fallback){max-width:calc(100% - 36px);padding:10px;gap:10px}
.pack-artwork__media :deep(.catalog-image-fallback strong){font-size:12px;line-height:1.5;overflow-wrap:anywhere}
.pack-artwork--list :deep(.catalog-image-fallback span){font-size:28px}
@media(min-width:420px) and (max-width:599px){.pack-artwork--hero{--pack-disc:160px;--pack-height:195px;width:190px;height:230px}}
@media(max-width:419px){.pack-artwork--hero{--pack-disc:190px;--pack-height:215px;width:100%;height:260px}}
@media(max-width:540px){.pack-artwork--detail,.pack-artwork--sealed{--pack-disc:220px;--pack-height:215px;height:260px}.pack-artwork--list{--pack-disc:100px;--pack-height:150px;height:190px}.pack-artwork--list :deep(.catalog-image-fallback){padding:4px;gap:5px}.pack-artwork--list :deep(.catalog-image-fallback strong){font-size:10px}.pack-artwork--list :deep(.catalog-image-fallback small){font-size:9px}}
@media(prefers-reduced-motion:reduce){.pack-artwork__media :deep(img){animation:none;transition:none}}
</style>
