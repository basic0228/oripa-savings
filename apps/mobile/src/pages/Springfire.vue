<script setup lang="ts">
import { computed, nextTick, ref } from 'vue'
import SpringfireCard from '../components/SpringfireCard.vue'
import { springfireSeries as series, springfireCards as cards, springfireCategories as categories } from '../data/springfire.js'
const selected = ref<string>(), result = computed(()=>cards.find(card=>card.id===selected.value))
const resultHeading = ref<HTMLElement>()
const openButton=ref<HTMLButtonElement>(),category=ref('')
const visibleCards=computed(()=>category.value?cards.filter(card=>card.category===category.value):cards)
async function openPreview(){
  // Rejection sampling gives every preview card exactly the same chance.
  const value = new Uint32Array(1), limit = Math.floor(0x100000000/cards.length)*cards.length
  do {crypto.getRandomValues(value)} while(value[0]!>=limit)
  selected.value = cards[value[0]!%cards.length]!.id
  await nextTick();resultHeading.value?.focus()
}
async function closePreview(){selected.value=undefined;await nextTick();openButton.value?.focus()}
</script>
<template>
  <div class="springfire-series">
    <RouterLink to="/oripa" class="back-link">← 팩 목록</RouterLink>
    <section class="springfire-intro"><p class="eyebrow">ORIPA ORIGINAL COLLECTION · SERIES 01</p><h1>작은 불이 모여,<br>다시 봄이 됩니다.</h1><p>작은 장수들: {{series.name}}<br>{{series.description}}</p></section>
    <section class="springfire-hero" aria-label="봄불 원정대 신규 팩">
      <div class="springfire-pack-stage"><img class="springfire-pack" :src="series.cover" :alt="`${series.name} — ${series.title} 신규 팩 표지`" fetchpriority="high" /></div>
      <div class="springfire-hero__copy"><span class="springfire-pill">첫 번째 이야기</span><p class="eyebrow">작은 장수들</p><h2>{{series.name}}</h2><h3>{{series.title}}</h3><p>호담의 용기, 여울의 돌봄, 솔깃의 약속.<br>함께 되찾은 봄을 한 장씩 만나 보세요.</p><dl><div><dt>시리즈</dt><dd>SF01</dd></div><div><dt>구성</dt><dd>카드 {{cards.length}}종</dd></div><div><dt>형태</dt><dd>디지털 카드</dd></div></dl><button ref="openButton" class="primary" @click="openPreview">팩 미리 열어보기 <span aria-hidden="true">↗</span></button><small>미리보기는 {{cards.length}}종 중 한 장을 같은 확률({{100/cards.length}}%)로 보여 줘요.<br>저축·결제 없이 체험하며, 컬렉션에 저장되지 않아요.</small></div>
    </section>
    <section v-if="result" class="springfire-result" aria-label="팩 미리보기 결과"><div class="springfire-result__heading"><div><p class="eyebrow">작은 봄을 만났어요</p><h2 ref="resultHeading" tabindex="-1">{{result.name}}</h2></div><button class="secondary" @click="closePreview">미리보기 닫기</button></div><SpringfireCard :card="result"/><p>미리보기 · 컬렉션에 저장되지 않아요.</p><button class="secondary" @click="openPreview">다른 이야기 만나기</button></section>
    <section class="springfire-checklist"><div class="section-head"><div><p class="eyebrow">FIFTY LITTLE STORIES</p><h2>팩 속 쉰 장의 이야기.</h2></div><span>SF01 · 001 — 050</span></div><p class="springfire-caption">N · R · SR · UR은 카드의 디자인 등급이에요. 이 미리보기에서는 모든 카드가 같은 확률로 나와요.</p><div class="chips springfire-filters" aria-label="카드 이야기 분류"><button :class="{active:!category}" :aria-pressed="!category" @click="category=''">전체 {{cards.length}}</button><button v-for="item in categories" :key="item" :class="{active:category===item}" :aria-pressed="category===item" @click="category=item">{{item}} {{cards.filter(card=>card.category===item).length}}</button></div><p class="springfire-caption" role="status">{{visibleCards.length}}종을 보고 있어요.</p><div class="springfire-card-grid"><div v-for="card in visibleCards" :key="card.id" class="springfire-card-entry"><SpringfireCard :card="card"/><p><span>{{card.id}}</span><span>{{card.rarity}}</span></p></div></div></section>
    <p class="springfire-colophon">작은 장수들: 봄불 원정대 · 오리파 오리지널 시리즈<br>실물 카드나 금전적 보상을 지급하지 않는 디지털 미리보기입니다.</p>
  </div>
</template>
<style scoped>
.springfire-series{color:#344632}.springfire-intro{padding:28px 0 38px}.springfire-intro .eyebrow{font-size:10px;letter-spacing:.16em;color:#926b3d;margin-bottom:18px}.springfire-intro h1{font-family:Georgia,'Malgun Gothic',serif;font-size:clamp(32px,5vw,54px);line-height:1.3;letter-spacing:-.055em}.springfire-intro>p:last-child{font-size:14px;line-height:1.9;color:#69715c;margin-top:20px}
.springfire-hero{display:grid;grid-template-columns:1fr 1fr;align-items:center;gap:60px;border-block:1px solid #dcd7c5;padding:48px 24px;background:#eeeddf}.springfire-pack-stage{display:grid;place-items:center;position:relative;padding:20px 30px;background:radial-gradient(ellipse,#d6d9bf 0,transparent 68%)}.springfire-pack{display:block;width:100%;max-width:300px;aspect-ratio:63/88;object-fit:cover;border-radius:3%;box-shadow:12px 22px 34px #3b3f322e;transform:rotate(-4deg)}
.springfire-hero__copy{padding:12px 0;min-width:0}.springfire-pill{display:inline-block;font-size:11px;border:1px solid #b39d6c;color:#896533;padding:5px 12px;border-radius:20px;margin-bottom:27px}.springfire-hero__copy .eyebrow{color:#8c744b;font-size:12px;margin-bottom:4px}.springfire-hero__copy h2{font-size:38px;letter-spacing:-.07em}.springfire-hero__copy h3{font-size:19px;font-weight:400;margin-top:5px}.springfire-hero__copy>p:not(.eyebrow){font-size:13px;line-height:1.9;color:#6a705e;margin:20px 0}.springfire-hero__copy dl{display:flex;gap:28px;padding:20px 0;border-block:1px solid #d6d2bf;margin:0 0 24px}.springfire-hero__copy dl div{display:grid;gap:5px}.springfire-hero__copy dt{font-size:10px;color:#7f826e}.springfire-hero__copy dd{font-size:13px;margin:0}.springfire-hero__copy .primary{display:flex;gap:50px;align-items:center;justify-content:space-between;background:#36543c}.springfire-hero__copy>small{display:block;font-size:11px;line-height:1.8;color:#777c68;margin-top:14px}
.springfire-checklist{padding-top:44px}.springfire-checklist .section-head{margin-bottom:12px}.springfire-checklist .section-head>span{font-size:11px;color:#898570}.springfire-caption{font-size:12px;line-height:1.8;color:#77806c;margin-bottom:28px}.springfire-card-grid{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:36px 28px}.springfire-card-entry{min-width:0}.springfire-card-entry>p{display:flex;justify-content:space-between;color:#8b826e;font-size:10px;letter-spacing:.08em;margin-top:10px}
.springfire-result{margin-top:32px;padding:28px;background:#e5e9da;border:1px solid #cbd0b9;border-radius:16px;text-align:center}.springfire-result__heading{display:flex;align-items:center;justify-content:space-between;gap:14px;text-align:left;margin-bottom:24px}.springfire-result__heading h2{font-size:24px}.springfire-result>.springfire-card{max-width:300px;margin:0 auto 20px}.springfire-result>p{font-size:12px;margin-bottom:16px;color:#66735d}.springfire-colophon{text-align:center;font-size:11px;line-height:1.9;color:#8b8878;border-top:1px solid #dedbcd;margin-top:48px;padding:28px 0}
@media(max-width:700px){.springfire-hero{gap:30px;padding:28px 18px}.springfire-pack-stage{padding:20px 6px}.springfire-hero__copy h2{font-size:30px}.springfire-hero__copy dl{gap:18px}.springfire-card-grid{gap:26px 16px;grid-template-columns:repeat(2,minmax(0,1fr))}.springfire-checklist .section-head{align-items:flex-start;gap:10px}.springfire-checklist .section-head h2{font-size:23px}.springfire-checklist .section-head>span{white-space:nowrap;font-size:9px}}
@media(max-width:540px){.springfire-intro{padding:20px 0 28px}.springfire-hero{grid-template-columns:1fr;gap:20px}.springfire-pack-stage{padding:18px 24px}.springfire-pack{max-width:230px}.springfire-hero__copy{padding:0 6px 10px}.springfire-hero__copy .springfire-pill{margin-bottom:18px}.springfire-hero__copy .primary{width:100%}.springfire-card-grid{gap:22px 12px}.springfire-result{padding:20px 16px}.springfire-result__heading .secondary{padding:10px;font-size:11px}.springfire-result__heading h2{font-size:21px}}
@media(prefers-reduced-motion:reduce){.springfire-pack{transform:none}}
.springfire-pack{max-width:260px}.springfire-card-entry{width:100%;max-width:260px;justify-self:center}.springfire-result>.springfire-card{max-width:260px}.springfire-filters{display:flex;flex-wrap:wrap;gap:8px}.springfire-filters button{white-space:normal}
@media(max-width:700px){.springfire-hero{grid-template-columns:1fr;gap:20px}.springfire-hero__copy{max-width:420px;width:100%;margin-inline:auto}.springfire-pack-stage{padding:18px 0}}
@media(max-width:540px){.springfire-card-grid{grid-template-columns:1fr}.springfire-card-entry{max-width:260px}.springfire-pack{max-width:260px}.springfire-checklist .section-head{display:block}.springfire-checklist .section-head>span{display:block;margin-top:8px}}
</style>
