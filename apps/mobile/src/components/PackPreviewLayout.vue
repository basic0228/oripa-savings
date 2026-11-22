<script setup lang="ts">
import CatalogArt from './CatalogArt.vue'
import SpringfireCard from './SpringfireCard.vue'
import type {SpringfireCard as OriginalCard} from '../data/springfire.js'
import type {CatalogCard} from '../../../../packages/contracts/catalog.js'
defineProps<{state:'closed'|'opening'|'revealed';label:string;announcement?:string;teasers?:readonly OriginalCard[];original?:OriginalCard;catalog?:CatalogCard}>()
</script>

<template>
 <section class="publishing-preview" :data-state="state" :aria-label="label">
  <p v-if="announcement" class="v16-visually-hidden" role="status" aria-live="polite">{{announcement}}</p>
  <template v-if="state!=='revealed'">
    <div class="preview-fan" aria-hidden="true"><div v-for="item in teasers" :key="item.id"><SpringfireCard :card="item" compact/></div></div>
    <div class="publishing-preview-cta"><slot name="closed"/></div>
  </template>
  <template v-else>
    <div v-if="original" class="preview-card visible" data-preview-source="original"><SpringfireCard :card="original"/></div>
    <div v-else-if="catalog" class="preview-card visible"><CatalogArt :image-url="catalog.imageUrl" :name="catalog.name"/><strong>{{catalog.name}}</strong><small>{{catalog.cardNumber}} · {{catalog.rarity}}</small></div>
    <div class="publishing-preview-cta"><slot name="revealed"/></div>
  </template>
 </section>
</template>
<style scoped>
.publishing-preview{display:grid;grid-template-columns:minmax(0,53%) minmax(0,1fr);align-items:center;gap:8px;min-height:125px;padding:7px 10px;margin:0 0 24px;border:1px solid #d9cdb0;border-radius:18px;background:radial-gradient(ellipse at 31% 80%,#ffeaa965,transparent 54%),var(--paper-grain),var(--ui-surface);box-shadow:var(--paper-shadow);overflow:hidden}
.preview-fan{position:relative;min-height:112px;display:grid;place-items:center}.preview-fan>div{position:absolute;width:min(46%,100px);rotate:-13deg;left:5%;top:12%;filter:drop-shadow(0 2px 3px #8878595e)}.preview-fan>div:nth-child(2){left:29%;top:4%;rotate:0deg;z-index:2}.preview-fan>div:nth-child(3){left:51%;rotate:13deg}
.publishing-preview-cta{display:grid;gap:6px;align-items:center;min-width:0}.publishing-preview-cta :deep(.secondary){width:100%;margin:0;padding:7px 3px;border-color:var(--ui-brand);border-radius:24px;font-family:var(--display-face);font-size:16px;line-height:1.25;min-height:44px}.publishing-preview-cta :deep(:is(p,small)){margin:0;font-size:11px;line-height:1.6;color:var(--ui-muted)}.publishing-preview-cta :deep(.text-link){justify-self:center;font-size:11px}
.preview-card.visible{display:grid;gap:3px;width:min(100%,135px);margin-inline:auto;padding:6px;background:#fffaf0;border:1px solid var(--ui-border);border-radius:12px;line-height:1.4;text-align:center}.preview-card small{font-size:11px}.preview-card :deep(img){object-fit:contain}
[data-state=opening] .preview-fan{animation:v16-fan 700ms ease-out both}@keyframes v16-fan{50%{transform:scale(.84) rotate(7deg);opacity:.7}}@media(prefers-reduced-motion:reduce){[data-state=opening] .preview-fan{animation:none}}
.publishing-preview-cta :deep(.preview-result-title){margin:0;color:var(--ui-ink);font-size:clamp(16px,4.4vw,23px);line-height:1.35;overflow-wrap:anywhere}
.publishing-preview-cta :deep(button.text-link){min-height:44px}
</style>
