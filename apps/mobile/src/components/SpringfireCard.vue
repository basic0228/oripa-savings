<script setup lang="ts">
import type { SpringfireCard } from '../data/springfire.js'
import {computed,useId} from 'vue'
import {displayImage} from '../data/image-sources.js'
import {useImageVisibility} from '../composables/useImageVisibility.js'
const props=defineProps<{card: SpringfireCard;compact?:boolean}>()
const {root:artwork,visible}=useImageVisibility()
const clipId='springfire-'+useId().replaceAll(':','')
const crop=computed(()=>props.card.viewBox?.split(' ').map(Number)??[0,0,1254,1254])
const team=[{box:'0 370 312 280',x:0,y:370,w:312,h:280},{box:'0 0 308 360',x:0,y:0,w:308,h:360},{box:'0 665 318 260',x:0,y:665,w:318,h:260}]
const root = '/assets/originals/springfire/'
// Small, same-composition source files only for the decorative three-card preview fan.
const teaserAssets=new Set(['forest.webp','garden.webp','river.webp','characters.webp'])
const asset=(path?:string)=>props.compact&&path&&teaserAssets.has(path)?root+'teaser/'+path:displayImage(path?.startsWith('/assets/originals/')?path:root+(path??''))
</script>
<template>
  <article ref="artwork" class="springfire-card" :class="['springfire-card--'+card.rarity.toLowerCase(),'springfire-card--'+(card.theme??'spring')]" :style="{'--card-ink':card.color}" :aria-label="`${card.name} · ${card.rarity} · ${card.id}`">
    <header><span>작은 장수들 · {{card.seriesName??'봄불 원정대'}}</span><b>{{card.rarity}}</b></header>
    <div class="springfire-card__scene" :style="{backgroundImage:visible?`url(${asset(card.scene)})`:undefined,backgroundPosition:card.scenePosition,backgroundSize:card.sceneSize}">
      <svg v-if="card.symbol==='seed'" class="springfire-card__character" viewBox="0 0 300 300" aria-hidden="true"><defs><radialGradient :id="clipId+'-glow'"><stop stop-color="#fff2a0"/><stop offset="1" stop-color="#d79530"/></radialGradient></defs><circle cx="150" cy="157" r="95" fill="#f8df8030"/><path d="M150 246C60 222 72 131 150 67c80 65 91 155 0 179Z" :fill="`url(#${clipId}-glow)`" stroke="#9c6e2d" stroke-width="4"/><path d="M150 220v-93m0 55c-45-1-54-32-54-32 35-5 54 21 54 21m0-18c44-2 56-34 56-34-36-3-56 24-56 24" fill="#667c45" stroke="#556b3e" stroke-width="4" stroke-linecap="round"/><path d="M98 224q52 32 104 0M107 237q43 25 86 0" fill="none" stroke="#a16b30" stroke-width="8" stroke-linecap="round"/></svg>
      <div v-else-if="card.team" class="springfire-card__team" aria-hidden="true"><svg v-for="(member,i) in team" :key="i" :viewBox="member.box"><defs><clipPath :id="clipId+'-'+i"><rect :x="member.x" :y="member.y" :width="member.w" :height="member.h"/></clipPath></defs><image v-if="visible" :href="displayImage(card.teamImage??root+'characters.webp')" width="1254" height="1254" :clip-path="`url(#${clipId}-${i})`"/></svg></div>
      <svg v-else-if="card.viewBox" class="springfire-card__character" :viewBox="card.viewBox" aria-hidden="true"><defs><clipPath :id="clipId"><rect :x="crop[0]" :y="crop[1]" :width="crop[2]" :height="crop[3]"/></clipPath></defs><image v-if="visible" :href="asset(card.image)" :width="card.sheetWidth??1254" :height="card.sheetHeight??1254" :clip-path="`url(#${clipId})`" /></svg>
      <img v-else-if="card.image&&visible" class="springfire-card__character" :src="asset(card.image)" alt="" decoding="async" loading="lazy" />
      <span class="springfire-card__seal" aria-hidden="true">✦</span>
    </div>
    <div class="springfire-card__copy"><p>{{card.role}}</p><h2>{{card.name}}</h2><blockquote>“{{card.quote}}”</blockquote><span>{{card.story}}</span></div>
    <footer><span>{{card.id}} / 050</span><span>{{card.seriesTitle??'다시 나누는 봄'}} · {{card.seriesNumber??'01'}}</span></footer>
  </article>
</template>
<style scoped>
.springfire-card{--card-ink:#435f48;aspect-ratio:63/88;width:100%;position:relative;display:flex;flex-direction:column;container-type:inline-size;padding:3.2%;border:1px solid #9d8050;border-radius:4.5%;background:linear-gradient(135deg,#f5e9ca,#fff7e6 48%,#e9d5a7);color:#343629;overflow:hidden;box-shadow:0 10px 25px #47351214;isolation:isolate}
.springfire-card--sr{background:linear-gradient(125deg,#e4d8a9,#fffae9 30%,#e0e9d8 55%,#e9d7b7 78%,#faf2cf)}
.springfire-card--ur{background:linear-gradient(135deg,#d4c28a,#faf3cf 25%,#cbdaca 47%,#ecd1ae 72%,#f6e7bd);border-color:#aa8a38}.springfire-card--ur .springfire-card__scene{border-color:#b19042}
.springfire-card__team{display:flex;align-items:end;justify-content:center;position:relative;z-index:1;width:100%;height:100%;padding:4% 0;filter:drop-shadow(0 6px 4px #30271845)}.springfire-card__team svg{width:40%;height:85%;flex-shrink:0;margin-inline:-4%;overflow:hidden}.springfire-card__team svg:nth-child(2){height:98%;z-index:1}
.springfire-card header{display:flex;align-items:center;justify-content:space-between;gap:8px;font-size:3.1cqw;line-height:1.5;color:var(--card-ink);padding:1% 2% 3%;font-weight:600;white-space:nowrap}.springfire-card header b{font-size:3.6cqw;border:1px solid currentColor;border-radius:50%;min-width:7cqw;height:7cqw;display:grid;place-items:center}
.springfire-card__scene{position:relative;flex:0 0 52%;min-height:0;background-size:cover;background-position:center;border:1px solid #a99b70;border-radius:2%;overflow:hidden;display:grid;place-items:center}
.springfire-card__scene::after{content:'';position:absolute;inset:0;background:linear-gradient(0deg,#a478332b,transparent 30%);pointer-events:none}
.springfire-card__character{width:89%;height:96%;object-fit:contain;filter:drop-shadow(0 8px 5px #30271845);position:relative;z-index:1;overflow:hidden}
.springfire-card__seal{position:absolute;right:4%;top:3%;color:#fff3c9;font-size:8cqw;text-shadow:0 1px 5px #392f24}
.springfire-card__copy{flex:1;min-height:0;padding:4% 2% 1%;display:flex;flex-direction:column}.springfire-card__copy p{font-size:3.1cqw;color:var(--card-ink);letter-spacing:.06em}.springfire-card__copy h2{font-family:Georgia,'Malgun Gothic',serif;font-size:7.4cqw;line-height:1.35;letter-spacing:-.045em;margin:1% 0 0}.springfire-card__copy blockquote{font-size:3.5cqw;line-height:1.5;margin:3% 0;color:var(--card-ink);font-weight:600}.springfire-card__copy>span{font-size:3.05cqw;line-height:1.65;color:#68604e;word-break:keep-all}
.springfire-card footer{display:flex;justify-content:space-between;border-top:1px solid #b6a27c;padding:2% 1% 0;font-size:2.55cqw;line-height:1.5;color:#72654e;margin-top:2%}
.springfire-card--moon{background:linear-gradient(135deg,#dce8ed,#f1f6f7 48%,#c5d9e0);border-color:#8fa9b7;color:#264552}.springfire-card--moon .springfire-card__scene{border-color:#799ca9}.springfire-card--moon .springfire-card__scene::after{background:linear-gradient(0deg,#102d5138,transparent 45%)}.springfire-card--moon .springfire-card__copy>span{color:#526976}.springfire-card--moon footer{border-color:#a4bac5;color:#607b8b}.springfire-card--moon.springfire-card--sr{background:linear-gradient(135deg,#c5d9e8,#edf4ed 40%,#d3d3e8)}.springfire-card--moon.springfire-card--ur{background:linear-gradient(130deg,#b1c7db,#f0f4ef 25%,#c0ddd9 50%,#d2cee8 80%,#f5f3df);border-color:#6c8ca7}
.springfire-card--snow{background:linear-gradient(135deg,#e1ebf3,#fffdf5 50%,#d5e5ef);border-color:#9db0c2;color:#2c4560}.springfire-card--snow .springfire-card__scene{border-color:#a3b6ca}.springfire-card--snow .springfire-card__copy>span{color:#5e7181}.springfire-card--snow footer{border-color:#afbfcd;color:#687f92}.springfire-card--snow.springfire-card--sr{background:linear-gradient(135deg,#caddeb,#fff6e7 40%,#e6d5ce)}.springfire-card--snow.springfire-card--ur{background:linear-gradient(130deg,#bed5e5,#fff9e7 30%,#e6d2bf 57%,#d9e9f4 80%,#fdf9ef);border-color:#b2976e}
</style>
