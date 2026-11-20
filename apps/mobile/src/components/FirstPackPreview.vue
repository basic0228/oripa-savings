<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import CatalogArt from './CatalogArt.vue'
import {previewPool,catalogCard,choosePreviewId} from '../api/catalog.js'
import type {CatalogCard} from '../../../../packages/contracts/catalog.js'
import { loginLocation, safeReturnTo } from '../api/navigation.js'
const props = defineProps<{ signedIn: boolean; preparationPath: string; accountsUnavailable?: boolean }>()
const state = ref<'closed' | 'opening' | 'revealed'>('closed')
let timer: ReturnType<typeof setTimeout> | undefined
const destination = computed(() => safeReturnTo(props.preparationPath))
const action = computed(() => props.signedIn ? destination.value : loginLocation(destination.value, '/register'))
const ids=ref<string[]>([]),selected=ref<CatalogCard>(),ready=ref(false),error=ref('')
let generation=0,disposed=false
async function loadPool(){
 ready.value=false;error.value=''
 try{const pool=await previewPool();if(!disposed){ids.value=pool;if(!pool.length)error.value='아직 미리 볼 수 있는 카드가 없어요.'}}
 catch{if(!disposed)error.value='미리보기 카드를 불러오지 못했어요.'}
 finally{if(!disposed)ready.value=true}
}
onMounted(loadPool)
const announcement = computed(() => error.value || (state.value === 'closed' ? '체험용 미리보기입니다. 카드는 저장되거나 지급되지 않습니다.' : state.value === 'opening' ? '체험 팩을 열고 있습니다.' : (selected.value?.name ?? '첫걸음')+' 카드가 나타났습니다. 미리보기이며 저장되지 않습니다.'))
async function open() {
 if(state.value!=='closed'||!ready.value||!ids.value.length)return
 const run=++generation,start=performance.now(),reduced=window.matchMedia('(prefers-reduced-motion: reduce)').matches
 state.value='opening';error.value='';selected.value=undefined
 const id=choosePreviewId(ids.value)
 try{if(!id)throw new Error('Preview pool empty');const result=await catalogCard(id);if(disposed||run!==generation)return;selected.value=result
 const reveal=()=>{if(!disposed&&run===generation){state.value='revealed';timer=undefined}}
 const delay=reduced?0:Math.max(0,700-(performance.now()-start));if(delay===0)reveal();else timer=setTimeout(reveal,delay)
 }catch{if(!disposed&&run===generation){state.value='closed';error.value='카드를 불러오지 못했어요. 다시 체험해 주세요.'}}
}
function replay(){if(state.value!=='revealed')return;generation++;clearTimeout(timer);timer=undefined;selected.value=undefined;state.value='closed';error.value=''}
onBeforeUnmount(()=>{disposed=true;generation++;clearTimeout(timer)})
</script>

<template>
  <section class="first-pack-preview" :data-state="state" aria-labelledby="first-pack-title">
    <div class="preview-copy">
      <p class="eyebrow">작은 시작, 새로운 발견</p>
      <h2 id="first-pack-title">팩 속 카드,<br>먼저 만나볼까요?</h2>
      <p class="preview-description">차곡차곡 쌓는 기록에,<br class="desktop-break"> 발견하는 즐거움을 더해보세요.</p>
      <p class="preview-disclaimer"><span aria-hidden="true">◇</span> 체험용 미리보기 · 저장·지급되지 않음</p>
      <div v-if="state === 'revealed'" class="preview-actions">

        <RouterLink :to="action" class="preview-primary">{{signedIn ? '내 저축 시작하기' : '가입하고 첫 기록 시작하기'}} <span aria-hidden="true">↗</span></RouterLink>
        <button type="button" class="preview-again" @click="replay">다시 체험하기 <span aria-hidden="true">↻</span></button>
        <p v-if="signedIn && accountsUnavailable" class="preview-account-note">사용할 체험 계좌를 아직 찾지 못했어요. 먼저 팩을 둘러봐 주세요. 실제 계좌번호는 입력하지 않아요.</p>
      </div>
      <p class="preview-status" role="status" aria-live="polite" aria-atomic="true">{{announcement}}</p>
    </div>
    <div class="preview-stage" :class="{'catalog-ready':ids.length}" :aria-busy="state === 'opening'">
      <div class="preview-orbit" aria-hidden="true"></div>
      <div v-if="state === 'opening'" class="preview-glow" aria-hidden="true"></div>
      <div class="preview-card" :class="{visible:state==='revealed','catalog-preview':!!selected}" :aria-hidden="state!=='revealed'" role="group" :aria-label="(selected?.name??'첫걸음')+' · 미리보기 · 저장되지 않음'">
        <template v-if="selected"><CatalogArt :image-url="selected.imageUrl" :name="selected.name"/><div class="catalog-preview-caption"><strong>{{selected.name}}</strong><small>{{selected.cardNumber}} · {{selected.rarity}} · {{selected.language}}</small></div></template>

      </div>
      <button v-if="state !== 'revealed'" type="button" class="preview-pack-button" @click="open" :disabled="state === 'opening' || !ready || !ids.length" :aria-label="state === 'opening' ? '체험 팩 열리는 중' : '체험 팩 열기'">
        <span class="preview-packet" aria-hidden="true"><span class="packet-lid"></span><span class="packet-body"><span class="packet-label">오리파 · 작은 시작</span><span class="packet-symbol">✦</span><span class="packet-title">작은 저축,<br>새로운 발견.</span><span class="packet-foot">카드 도감 · 저장되지 않는 체험</span></span></span>
        <span class="preview-open-label">{{!ready?'카드 준비 중…':state === 'opening' ? '열리는 중…' : '체험 팩 열기'}} <span aria-hidden="true">{{state === 'opening' ? '·' : '↗'}}</span></span>
      </button>

      <div v-if="error" class="preview-probability-note"><p>{{error}}</p><button class="secondary" type="button" @click="loadPool">다시 불러오기</button></div>
      <p v-else-if="ids.length" class="preview-probability-note">도감 카드 중 균등하게 보여드려요. 실제 팩의 구성 확률과는 달라요.</p>
    </div>
  </section>
</template>

<style scoped>
.catalog-ready{min-height:450px}.preview-card.catalog-preview{height:auto;width:226px;padding:8px;background:#f7f8ef;top:0}.catalog-preview :deep(.catalog-art){height:300px;width:100%;aspect-ratio:auto}.catalog-preview-caption{padding:12px 5px;text-align:center;display:grid;gap:5px}.catalog-preview-caption strong{font-size:15px;overflow-wrap:anywhere}.catalog-preview-caption small{font-size:9px;overflow-wrap:anywhere}.catalog-preview:after{pointer-events:none}

.first-pack-preview{display:grid;grid-template-columns:1fr 1fr;align-items:center;gap:30px;position:relative;overflow:hidden;isolation:isolate;border:1px solid #dce3d6;border-radius:22px;background:linear-gradient(118deg,#f0f2e9 0%,#f8f5ed 61%,#e9edef 100%);margin-top:48px;padding:40px 52px;min-height:450px}
.preview-copy{z-index:2;min-width:0}.preview-copy .eyebrow{color:#71836e;font-size:9px;letter-spacing:2px}.preview-copy h2{font-size:clamp(26px,3vw,36px);line-height:1.36;letter-spacing:-1.6px;margin:16px 0}.preview-description{font-size:14px;color:#788573;line-height:1.9}.preview-disclaimer{font-size:11px;color:#506b56;line-height:1.9;margin-top:22px}.preview-disclaimer>span{font-size:16px;margin-right:4px}.preview-disclaimer small{font-size:10px;color:#798774}.preview-invitation{font-size:13px;line-height:1.8;color:#52694e;margin:20px 0 12px}.preview-actions{max-width:335px}.preview-primary{display:flex;align-items:center;justify-content:space-between;gap:12px;background:#314f3d;color:#fff;border-radius:9px;padding:15px 19px;font-size:12px;line-height:1.6;text-align:left;min-height:48px}.preview-again{background:transparent;color:#5b7257;border-bottom:1px solid #a9b6a0;padding:8px 0 4px;margin-top:9px;font-size:11px}.preview-again span{margin-left:9px}.preview-account-note{font-size:10px;line-height:1.8;color:#68775e;margin-top:12px;overflow-wrap:anywhere}.preview-status{position:absolute;width:1px;height:1px;padding:0;margin:-1px;overflow:hidden;clip-path:inset(50%);white-space:nowrap}.preview-stage{position:relative;min-width:0;min-height:390px;display:grid;place-items:center;perspective:1000px}.preview-orbit{position:absolute;width:335px;max-width:100%;aspect-ratio:1;border:1px solid #cfd9c75c;border-radius:50%;transform:rotate(-27deg) scaleY(.74)}.preview-orbit:after{content:'';position:absolute;inset:25px;border:1px solid #d3dcca80;border-radius:50%}.preview-glow{position:absolute;inset:5%;border-radius:50%;background:radial-gradient(ellipse,#fffdf0aa,transparent 65%);animation:one-light 700ms ease-out both;pointer-events:none}.preview-pack-button{position:relative;z-index:2;display:flex;flex-direction:column;align-items:center;gap:15px;background:transparent;color:#425c47;border:0;cursor:pointer;padding:8px;border-radius:14px}.preview-pack-button:focus-visible,.preview-primary:focus-visible,.preview-again:focus-visible{outline:3px solid #647c9e;outline-offset:7px}.preview-pack-button:disabled{cursor:default;opacity:1}.preview-packet{position:relative;display:block;width:220px;height:294px;filter:drop-shadow(0 15px 15px #52634719);transform:rotate(-7deg);transition:transform 180ms ease-out}.preview-pack-button:hover:not(:disabled) .preview-packet{transform:rotate(-3deg) translateY(-4px)}.packet-body{position:absolute;inset:22px 0 0;display:flex;flex-direction:column;align-items:center;border:1px solid #b4c9b8;border-radius:4px 4px 12px 12px;background:linear-gradient(140deg,#e1ecdb,#c9ddcc 60%,#bfd3cc);box-shadow:inset 0 0 0 7px #eaf2e040;overflow:hidden}.packet-body:after{content:'';position:absolute;inset:8px;border:1px solid #f9fff2ab;border-radius:4px 4px 8px 8px;pointer-events:none}.packet-lid{position:absolute;inset:0 0 auto;height:39px;background:repeating-linear-gradient(90deg,#d2e2ce,#d2e2ce 3px,#c3d6c0 3px,#c3d6c0 5px);border:1px solid #b4c9b8;border-radius:6px 6px 0 0;z-index:2;transform-origin:100% 100%;clip-path:polygon(0 0,100% 0,100% 94%,96% 100%,92% 94%,88% 100%,84% 94%,80% 100%,76% 94%,72% 100%,68% 94%,64% 100%,60% 94%,56% 100%,52% 94%,48% 100%,44% 94%,40% 100%,36% 94%,32% 100%,28% 94%,24% 100%,20% 94%,16% 100%,12% 94%,8% 100%,4% 94%,0 100%)}.packet-label{font-size:6px;letter-spacing:1.8px;margin-top:32px;color:#647e67}.packet-symbol{font-size:68px;font-weight:400;color:#f7f7dc;text-shadow:0 1px 12px #fcffe560;margin:9px 0 0}.packet-title{font-size:24px;letter-spacing:-.6px;font-weight:650;text-align:center;line-height:1.28;color:#41644b}.packet-foot{font-size:5px;letter-spacing:1.5px;margin-top:23px;color:#6d896f}.preview-open-label{font-size:12px;letter-spacing:.2px;line-height:1.8}.preview-open-label>span{margin-left:12px}.preview-stage-note{position:absolute;bottom:0;left:0;right:0;text-align:center;font-size:9px;line-height:1.8;color:#89947e}.preview-card{position:absolute;width:218px;height:306px;padding:17px;border:1px solid #ecf3df;border-radius:13px;background:linear-gradient(150deg,#f7e9c7 0%,#e6d7ae 58%,#d7d1a6 100%);box-shadow:0 14px 28px #5f6b4521;color:#586b46;opacity:0;transform:translateY(55px) scale(.86);pointer-events:none;top:24px}.preview-card:after{content:'';position:absolute;inset:7px;border:1px solid #fff9e0b3;border-radius:8px}.preview-card.visible{opacity:1;transform:translateY(0) scale(1)}.card-meta{display:flex;justify-content:space-between;font-size:5px;letter-spacing:1.5px}.first-step-art{position:relative;height:125px;display:grid;place-items:center;margin-top:9px}.first-step-art i{position:absolute;width:91px;height:91px;border:1px solid #fff9e5;border-radius:50%;transform:rotate(-25deg) scaleY(.58);background:#fffbe21a}.first-step-art i:nth-child(2){transform:rotate(35deg) scaleY(.58)}.first-step-art i:nth-child(3){transform:rotate(95deg) scaleY(.58)}.first-step-art b{font-weight:400;color:#fffbed;font-size:48px}.first-step-copy{text-align:center;position:absolute;bottom:24px;left:12px;right:12px}.first-step-copy>span{font-size:5px;letter-spacing:1.5px}.first-step-copy strong{display:block;font-size:26px;letter-spacing:-.6px;margin:9px 0 6px}.first-step-copy p{font-size:10px;line-height:1.6}.preview-result-badge{display:inline-block;font-size:8px;background:#fff8e3b3;border:1px solid #fff9e5cc;border-radius:4px;padding:4px 7px;margin-top:13px;color:#66734f}
[data-state=opening] .preview-packet{animation:packet-release 700ms ease-out both;transition:none}[data-state=opening] .packet-lid{animation:seal-open 700ms ease-out both}[data-state=opening] .packet-body{animation:wrapper-away 700ms ease-out both}[data-state=opening] .preview-card{animation:first-rise 700ms ease-out both}[data-state=opening] .preview-open-label{opacity:.6}
@keyframes packet-release{0%{transform:rotate(-7deg) scale(1)}18%{transform:rotate(-7deg) scale(.95)}44%{transform:rotate(-4deg) scale(1.03)}100%{transform:rotate(-2deg) translateY(35px) scale(.96)}}@keyframes seal-open{0%,20%{transform:translateY(0) rotate(0);opacity:1}65%{transform:translateY(-45px) rotate(16deg);opacity:.6}100%{transform:translateY(-65px) rotate(22deg);opacity:0}}@keyframes wrapper-away{0%,40%{opacity:1}100%{opacity:0}}@keyframes first-rise{0%,35%{opacity:0;transform:translateY(65px) scale(.86)}62%{opacity:.9}100%{opacity:1;transform:translateY(0) scale(1)}}@keyframes one-light{0%,25%{opacity:0;transform:scale(.8)}55%{opacity:.75}100%{opacity:0;transform:scale(1.08)}}
@media(max-width:800px){.first-pack-preview{padding:30px;gap:16px}.preview-copy h2{font-size:28px}.preview-description{font-size:12px}.preview-disclaimer small{font-size:9px}.preview-stage{min-height:365px}.preview-packet{width:195px;height:270px}.packet-title{font-size:22px}.packet-foot{font-size:4px;margin-top:17px}.preview-card{width:200px;height:290px}.first-step-art{height:115px}.first-step-copy strong{font-size:24px}}
@media(max-width:600px){.first-pack-preview{grid-template-columns:1fr;margin-top:35px;padding:26px 22px 24px;gap:8px}.preview-copy h2{font-size:28px;letter-spacing:-1px}.preview-description{font-size:12px}.desktop-break{display:none}.preview-disclaimer{margin-top:16px}.preview-actions{max-width:none}.preview-stage{min-height:365px;margin-top:7px}.preview-card{top:19px}.preview-stage-note{font-size:9px}.preview-primary{font-size:12px;padding:14px 15px}.preview-copy .eyebrow{font-size:8px}.preview-invitation{font-size:12px}}
@media(max-width:360px){.first-pack-preview{padding:24px 17px 24px}.preview-copy h2{font-size:25px}.preview-disclaimer{font-size:10px}.preview-disclaimer small{font-size:9px}.preview-primary{font-size:11px;gap:6px}.preview-packet{width:180px;height:255px}.preview-card{width:185px;height:275px}.preview-stage{min-height:345px}.packet-symbol{font-size:60px}.packet-title{font-size:21px}.packet-label{font-size:5px}.first-step-art{height:108px}.first-step-copy strong{font-size:22px}.preview-result-badge{font-size:7px}}
@media(prefers-reduced-motion:reduce){.preview-packet{transition:none}.preview-glow{display:none}.preview-pack-button:hover:not(:disabled) .preview-packet{transform:rotate(-7deg)}}
/* Catalog reduced motion */
@media(prefers-reduced-motion:reduce){[data-state=opening] .preview-packet,[data-state=opening] .packet-lid,[data-state=opening] .packet-body,[data-state=opening] .preview-card{animation:none!important}.preview-glow{display:none!important}}
.preview-stage.catalog-ready{row-gap:16px;align-content:center}
[data-state=revealed] .catalog-ready .preview-card{position:relative;top:auto;grid-row:1}
.preview-probability-note{grid-row:2;max-width:340px;margin:0;font-size:10px;line-height:1.8;color:#68775e;text-align:center;overflow-wrap:anywhere}
</style>
