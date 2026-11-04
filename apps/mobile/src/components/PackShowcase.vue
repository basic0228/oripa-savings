<script setup lang="ts">
import type {Pack} from '../../../../packages/contracts/index.js'
import PackCover from './PackCover.vue'
withDefaults(defineProps<{pack:Pack;variant?:'hero'|'list'|'detail'}>(),{variant:'detail'})
</script>
<template>
 <div class="pack-showcase" :class="['pack-showcase--'+variant,'pack-showcase--'+(pack.originalSeriesId??'sage')]">
  <span class="showcase-orbit" aria-hidden="true"></span>
  <PackCover :pack="pack" :variant="variant"/>
 </div>
</template>
<style scoped>
.pack-showcase{--showcase-height:245px;position:relative;isolation:isolate;display:grid;place-items:center;min-width:0;width:100%;height:296px;perspective:1000px}
.pack-showcase--hero{--showcase-height:253px;height:280px;max-width:228px}.pack-showcase--list{--showcase-height:210px;height:260px}
.showcase-orbit{position:absolute;width:min(330px,85%);aspect-ratio:1;border:1px solid #cfd9c75c;border-radius:50%;transform:rotate(-27deg) scaleY(.74);pointer-events:none;z-index:-1}
.showcase-orbit::after{content:'';position:absolute;inset:24px;border:1px solid #d3dcca80;border-radius:50%}
.pack-showcase--moonharbor .showcase-orbit{border-color:#bbcdd35c}.pack-showcase--snowfort .showcase-orbit{border-color:#c2ced85c}
.pack-showcase :deep(.pack-artwork){--pack-height:var(--showcase-height);height:100%;width:100%;max-width:none;border-radius:0;background:transparent;overflow:visible}
.pack-showcase :deep(.pack-artwork::before),.pack-showcase :deep(.pack-artwork::after){display:none}
.pack-showcase :deep(.reward-pack-cover){height:100%;width:100%;max-width:none}
.pack-showcase :deep(.pack-artwork__media){transform:rotate(-7deg);transition:transform 220ms ease-out}
.pack-showcase :deep(.pack-product-image),.pack-showcase :deep(img){transform:none!important;filter:drop-shadow(0 15px 15px #52634726);transition:none}
.pack-showcase:hover :deep(.pack-artwork__media){transform:rotate(-3deg) translateY(-4px)}
@media(max-width:540px){.pack-showcase{--showcase-height:215px;height:260px}.pack-showcase--hero{--showcase-height:253px;height:280px}.pack-showcase--list{--showcase-height:164px;height:200px}.showcase-orbit{width:min(280px,85%)}.showcase-orbit::after{inset:18px}}
@media(prefers-reduced-motion:reduce){.pack-showcase :deep(.pack-artwork__media){transition:none;transform:none}.pack-showcase:hover :deep(.pack-artwork__media){transform:none}}
</style>
