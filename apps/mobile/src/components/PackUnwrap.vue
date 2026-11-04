<script setup lang="ts">
import type {Card,OpeningView} from '../../../../packages/contracts/index.js'
import GeoCard from './GeoCard.vue'
import PackArtwork from './PackArtwork.vue'
import OriginalPackCover from './OriginalPackCover.vue'
defineProps<{opening:OpeningView['opening'];card:Card;phase:'closed'|'waiting'|'opening'|'revealed'}>()
defineEmits<{open:[]}>()
</script>
<template>
 <div class="pack-unwrap" :data-phase="phase" :aria-busy="phase==='waiting'||phase==='opening'">
  <span class="unwrap-orbit" aria-hidden="true"></span>
  <div v-if="phase!=='closed'" class="unwrap-card" :aria-hidden="phase!=='revealed'"><GeoCard :card="card"/></div>
  <button v-if="phase!=='revealed'" class="sealed-pack" :disabled="phase!=='closed'" aria-label="내 카드 열어보기" @click="$emit('open')">
   <span class="unwrap-packet" aria-hidden="true">
    <span v-for="part in ['top','body']" :key="part" class="unwrap-part" :class="'unwrap-part--'+part">
     <OriginalPackCover v-if="opening.originalSeriesId" :series-id="opening.originalSeriesId" :image-url="opening.originalPackImageUrl" :name="opening.packName" variant="sealed"/>
     <PackArtwork v-else-if="opening.catalogPackId" :image-url="opening.catalogPackImageUrl" :name="opening.packName" variant="sealed"/>
     <GeoCard v-else pack/>
    </span>
   </span>
   <span class="unwrap-invitation">{{phase==='closed'?'내 조각 만나보기':'열리는 중…'}} <span aria-hidden="true">↗</span></span>
  </button>
 </div>
</template>
<style scoped>
.pack-unwrap{position:relative;isolation:isolate;display:grid;place-items:center;min-height:370px;width:100%;perspective:1000px}
.unwrap-orbit{position:absolute;width:min(335px,88%);aspect-ratio:1;border:1px solid #cfd9c75c;border-radius:50%;transform:rotate(-27deg) scaleY(.74);pointer-events:none;z-index:-1}.unwrap-orbit::after{content:'';position:absolute;inset:25px;border:1px solid #d3dcca80;border-radius:50%}
.sealed-pack{display:flex;flex-direction:column;align-items:center;gap:14px;border:0;background:transparent;color:#425c47;padding:8px;max-width:100%;border-radius:14px;cursor:pointer}.sealed-pack:disabled{opacity:1;cursor:default}.sealed-pack:focus-visible{outline:3px solid #647c9e;outline-offset:5px}
.unwrap-packet{position:relative;display:block;width:260px;height:310px;max-width:100%;transform:rotate(-7deg);transition:transform 180ms ease-out;filter:drop-shadow(0 15px 15px #52634726)}.sealed-pack:hover:not(:disabled) .unwrap-packet{transform:rotate(-3deg) translateY(-4px)}
.unwrap-part{position:absolute;inset:0;display:grid;place-items:center}.unwrap-part--top{clip-path:inset(0 0 83% 0);z-index:2;transform-origin:100% 100%}.unwrap-part--body{clip-path:inset(16.8% 0 0 0)}
.unwrap-part :deep(.pack-artwork){--pack-height:276px;height:310px;background:transparent}.unwrap-part :deep(.catalog-art.product){padding:17px}.unwrap-part :deep(.pack-product-image),.unwrap-part :deep(img){filter:none;transform:none!important}.unwrap-part :deep(.geo-card){margin:0 auto!important}
.unwrap-invitation{font-size:13px;line-height:1.8;letter-spacing:.2px}.unwrap-invitation>span{margin-left:12px}
.unwrap-card{position:absolute;inset:0;display:grid;place-items:center;opacity:0;transform:translateY(55px) scale(.86);pointer-events:none}.unwrap-card :deep(.geo-card){margin:0 auto;max-width:240px;width:min(240px,85%)}
[data-phase=waiting] .unwrap-packet{filter:drop-shadow(0 10px 20px #52634730)}
[data-phase=opening] .unwrap-packet{animation:packet-release 700ms ease-out both;transition:none}[data-phase=opening] .unwrap-part--top{animation:seal-open 700ms ease-out both}[data-phase=opening] .unwrap-part--body{animation:wrapper-away 700ms ease-out both}[data-phase=opening] .unwrap-card{animation:first-rise 700ms ease-out both}[data-phase=opening] .unwrap-invitation{opacity:0}
[data-phase=revealed] .unwrap-card{opacity:1;transform:none;pointer-events:auto}
@keyframes packet-release{0%{transform:rotate(-7deg) scale(1)}18%{transform:rotate(-7deg) scale(.95)}44%{transform:rotate(-4deg) scale(1.03)}100%{transform:rotate(-2deg) translateY(35px) scale(.96)}}
@keyframes seal-open{0%,20%{transform:translateY(0) rotate(0);opacity:1}65%{transform:translateY(-45px) rotate(16deg);opacity:.6}100%{transform:translateY(-65px) rotate(22deg);opacity:0}}
@keyframes wrapper-away{0%,40%{opacity:1}100%{transform:translateY(40px);opacity:0}}
@keyframes first-rise{0%,35%{opacity:0;transform:translateY(65px) scale(.86)}62%{opacity:.9}100%{opacity:1;transform:translateY(0) scale(1)}}
@media(max-width:540px){.pack-unwrap{min-height:335px}.unwrap-packet{width:230px;height:280px}.unwrap-part :deep(.pack-artwork){--pack-height:246px;height:280px}.unwrap-card :deep(.geo-card){max-width:220px}.unwrap-invitation{font-size:12px}}
@media(prefers-reduced-motion:reduce){.unwrap-packet{transition:none;transform:none}.sealed-pack:hover:not(:disabled) .unwrap-packet{transform:none}[data-phase=opening] .unwrap-packet,[data-phase=opening] .unwrap-part,[data-phase=opening] .unwrap-card{animation:none}.unwrap-card{transform:none}}
</style>
