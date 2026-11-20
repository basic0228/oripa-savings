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
  <div v-if="phase==='closed'" class="unwrap-magic" aria-hidden="true"><span class="magic-aura"></span><span class="magic-ring"></span><span class="magic-floor"></span><span class="magic-sparks"><i v-for="n in 8" :key="n" :style="{'--i':n}">✦</i></span></div>
  <span class="unwrap-orbit" aria-hidden="true"></span>
  <div v-if="phase!=='closed'" class="unwrap-card" :aria-hidden="phase!=='revealed'"><GeoCard :card="card"/></div>
  <p v-if="phase==='closed'" class="v16-unwrap-amount"><span>이체 금액</span> {{opening.amountKrw.toLocaleString('ko-KR')}}원</p>
  <button v-if="phase!=='revealed'" type="button" class="sealed-pack" :disabled="phase!=='closed'" aria-label="내 카드 열어보기" @click="$emit('open')">
   <span class="unwrap-packet" aria-hidden="true">
    <span v-for="part in ['top','body']" :key="part" class="unwrap-part" :class="'unwrap-part--'+part">
     <OriginalPackCover v-if="opening.originalSeriesId" :series-id="opening.originalSeriesId" :image-url="opening.originalPackImageUrl" :name="opening.packName" variant="sealed"/>
     <PackArtwork v-else-if="opening.catalogPackId" :image-url="opening.catalogPackImageUrl" :name="opening.packName" variant="sealed"/>
     <GeoCard v-else pack/>
    </span>
   </span>
   <span class="unwrap-invitation" aria-hidden="true">{{phase==='closed'?'내 카드 열어보기':'열리는 중…'}} <span>↗</span></span>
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
[data-phase=revealed]{min-height:0}
[data-phase=revealed] .unwrap-card{position:relative;inset:auto;width:100%;opacity:1;transform:none;pointer-events:auto}
@keyframes packet-release{0%{transform:rotate(-7deg) scale(1)}18%{transform:rotate(-7deg) scale(.95)}44%{transform:rotate(-4deg) scale(1.03)}100%{transform:rotate(-2deg) translateY(35px) scale(.96)}}
@keyframes seal-open{0%,20%{transform:translateY(0) rotate(0);opacity:1}65%{transform:translateY(-45px) rotate(16deg);opacity:.6}100%{transform:translateY(-65px) rotate(22deg);opacity:0}}
@keyframes wrapper-away{0%,40%{opacity:1}100%{transform:translateY(40px);opacity:0}}
@keyframes first-rise{0%,35%{opacity:0;transform:translateY(65px) scale(.86)}62%{opacity:.9}100%{opacity:1;transform:translateY(0) scale(1)}}
@media(max-width:540px){.pack-unwrap{min-height:335px}.unwrap-packet{width:230px;height:280px}.unwrap-part :deep(.pack-artwork){--pack-height:246px;height:280px}.unwrap-card :deep(.geo-card){max-width:220px}.unwrap-invitation{font-size:12px}}
@media(prefers-reduced-motion:reduce){.unwrap-packet{transition:none;transform:none}.sealed-pack:hover:not(:disabled) .unwrap-packet{transform:none}[data-phase=opening] .unwrap-packet,[data-phase=opening] .unwrap-part,[data-phase=opening] .unwrap-card{animation:none}.unwrap-card{transform:none}}
</style>
<style scoped>
.unwrap-magic{position:absolute;inset:0;z-index:-1;pointer-events:none;contain:layout style}
.magic-aura{position:absolute;left:50%;top:43%;width:min(360px,94%);aspect-ratio:1;border-radius:50%;background:radial-gradient(ellipse at 35% 40%,#ffe6a66b,transparent 60%),radial-gradient(ellipse at 70% 55%,#a8d9bc70,transparent 62%),radial-gradient(ellipse,#f2efb745,transparent 72%);transform:translate(-50%,-50%);animation:magic-breathe 3.4s ease-in-out infinite;filter:blur(12px)}
.magic-ring{position:absolute;left:50%;top:43%;width:min(290px,78%);aspect-ratio:1;border-radius:50%;border:1px solid #d2c98a6b;background:conic-gradient(from 0deg,transparent 0deg,#edcf7d30 80deg,transparent 140deg,#a6c8a72e 230deg,transparent 300deg);box-shadow:0 0 30px #dfcd8d24,inset 0 0 35px #e7d99420;transform:translate(-50%,-50%) rotate(-25deg) scaleY(.8);animation:magic-orbit 18s linear infinite}
.magic-ring::after{content:'';position:absolute;inset:16px;border:1px solid #e1d9ac66;border-radius:50%}.magic-floor{position:absolute;left:50%;bottom:50px;width:180px;height:30px;border-radius:50%;background:radial-gradient(ellipse,#b1be8b40,transparent 70%);transform:translateX(-50%);animation:magic-floor 3.4s ease-in-out infinite}
.magic-sparks{position:absolute;inset:0}.magic-sparks i{position:absolute;font-style:normal;font-weight:400;font-size:20px;color:#c5ad5c;text-shadow:0 0 12px #ead685b3;opacity:0;animation:magic-spark 3.6s ease-in-out infinite;animation-delay:calc(var(--i)*-.43s)}
.magic-sparks i:nth-child(1){left:27%;top:13%;font-size:23px}.magic-sparks i:nth-child(2){left:73%;top:25%;font-size:16px}.magic-sparks i:nth-child(3){left:18%;top:51%;font-size:14px}.magic-sparks i:nth-child(4){left:70%;top:72%;font-size:23px}.magic-sparks i:nth-child(5){left:34%;top:78%;font-size:12px}.magic-sparks i:nth-child(6){left:80%;top:48%;font-size:12px}.magic-sparks i:nth-child(7){left:56%;top:7%;font-size:12px}.magic-sparks i:nth-child(8){left:23%;top:69%;font-size:17px}
[data-phase=closed] .unwrap-packet{animation:treasure-float 3.4s ease-in-out infinite;filter:drop-shadow(0 15px 16px #516d3c38) drop-shadow(0 0 13px #e5ce7d42)}
[data-phase=closed] .unwrap-part::after{content:'';position:absolute;left:28%;top:10%;width:44%;height:78%;background:linear-gradient(110deg,transparent 20%,#fff9d61a 36%,#fffdebac 48%,#fffce847 54%,transparent 70%);background-size:300% 100%;background-position:100% 0;mix-blend-mode:screen;pointer-events:none;opacity:0;animation:foil-sweep 4.8s ease-in-out infinite}
[data-phase=closed] .unwrap-invitation{display:inline-flex;align-items:center;gap:12px;padding:9px 18px;border:1px solid #d4dcbf;border-radius:30px;background:linear-gradient(120deg,#f5f3e1b3,#e9efdfb3);color:#4b663a;box-shadow:0 4px 18px #91a36d12;transition:box-shadow 180ms,border-color 180ms}
[data-phase=closed] .unwrap-invitation>span{margin-left:0;color:#998541}
.sealed-pack:hover:not(:disabled) .unwrap-packet,.sealed-pack:focus-visible:not(:disabled) .unwrap-packet{animation:none;transform:rotate(-3deg) translateY(-10px) scale(1.045);filter:drop-shadow(0 20px 18px #516d3c45) drop-shadow(0 0 22px #e5ce7d70)}
.sealed-pack:hover:not(:disabled) .unwrap-invitation,.sealed-pack:focus-visible:not(:disabled) .unwrap-invitation{border-color:#bdc699;box-shadow:0 0 24px #d7ce8b47}
.pack-unwrap:has(.sealed-pack:hover:not(:disabled)) .magic-aura,.pack-unwrap:has(.sealed-pack:focus-visible) .magic-aura{filter:blur(8px);background-color:#eadb9d20}
@keyframes treasure-float{0%,100%{transform:rotate(-7deg) translateY(0)}50%{transform:rotate(-5deg) translateY(-9px)}}
@keyframes magic-breathe{0%,100%{opacity:.55;transform:translate(-50%,-50%) scale(.94)}50%{opacity:1;transform:translate(-50%,-50%) scale(1.06)}}
@keyframes magic-orbit{from{transform:translate(-50%,-50%) rotate(-25deg) scaleY(.8)}to{transform:translate(-50%,-50%) rotate(335deg) scaleY(.8)}}
@keyframes magic-floor{0%,100%{opacity:.8;transform:translateX(-50%) scale(1)}50%{opacity:.45;transform:translateX(-50%) scale(.8)}}
@keyframes magic-spark{0%,100%{opacity:0;transform:translateY(6px) scale(.6) rotate(-12deg)}35%,65%{opacity:.8;transform:translateY(-5px) scale(1) rotate(8deg)}}
@keyframes foil-sweep{0%,12%{opacity:0;background-position:100% 0}25%{opacity:.8;background-position:50% 0}42%,100%{opacity:0;background-position:0 0}}
@media(max-width:540px){.magic-ring{width:240px}.magic-floor{bottom:45px;width:155px}.magic-sparks i:nth-child(1){left:16%}.magic-sparks i:nth-child(2){left:79%}.magic-sparks i:nth-child(3){left:9%}.magic-sparks i:nth-child(6){left:87%}}
@media(prefers-reduced-motion:reduce){.unwrap-magic *{animation:none!important}.magic-aura{opacity:.6}.magic-sparks i{opacity:.55;transform:none}[data-phase=closed] .unwrap-packet{animation:none;transform:none}[data-phase=closed] .unwrap-part::after{animation:none;opacity:0}.sealed-pack:hover:not(:disabled) .unwrap-packet,.sealed-pack:focus-visible:not(:disabled) .unwrap-packet{transform:none}.unwrap-invitation{transition:none!important}}
</style>
