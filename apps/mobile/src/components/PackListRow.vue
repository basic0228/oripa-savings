<script setup lang="ts">
import type {RouteLocationRaw} from 'vue-router'
import UiIcon from './UiIcon.vue'
type PackListVariant='oripa'|'catalog'
type StorySeries={number:string;title:string;theme:'spring'|'moon'|'snow'}

defineProps<{variant:PackListVariant;storySeries?:StorySeries;to:RouteLocationRaw;name:string;price?:string;priceNote?:string;cardCount:number;headingRank?:'h2'|'h3'}>()
</script>

<template>
 <RouterLink :to="to" class="v16-pack-row pack-item" :class="['pack-list-row--'+variant,storySeries&&'pack-list-row--'+storySeries.theme]" :data-pack-list-variant="variant">
  <div class="v16-pack-row-art" aria-hidden="true"><slot name="artwork"/></div>
  <div class="v16-pack-row-copy">
   <span v-if="variant==='catalog'&&storySeries" class="pack-list-series">ORIGINAL SERIES {{storySeries.number}}</span>
   <component :is="headingRank??'h2'">{{name}}</component>
   <template v-if="variant==='catalog'">
    <p v-if="storySeries" class="pack-list-tagline">{{storySeries.title}}</p>
    <small class="pack-list-meta"><span v-if="price">{{price}}{{priceNote?' '+priceNote:''}} · </span>카드 {{cardCount}}종 <span aria-hidden="true">↗</span></small>
   </template>
   <template v-else>
   <p><strong v-if="price" class="v16-price">{{price}}</strong><span v-if="price&&priceNote">{{priceNote}}</span><span>카드 {{cardCount}}장</span></p>
   <div class="v16-row-actions"><slot name="status"/><span class="v16-row-action">팩 보기 <UiIcon name="chevron" aria-hidden="true"/></span></div>
   </template>
  </div>
 </RouterLink>
</template>
<style scoped>
/* The public browse variant is a quiet editorial row; the Oripa variant keeps its CTA. */
.v16-pack-row.pack-item.pack-list-row--catalog{
 --catalog-row-paper:#f2ebd8;--catalog-row-border:#cdbb8d;--catalog-row-ink:#334f42;
 display:grid;grid-template-columns:48px minmax(0,1fr);align-items:center;gap:12px;
 box-sizing:border-box;min-width:0;min-height:109px;padding:12px 12px;
 border:1px solid var(--catalog-row-border);border-radius:13px;background:var(--catalog-row-paper);
 color:var(--catalog-row-ink);box-shadow:none;text-align:start;
}
.v16-pack-row.pack-list-row--catalog.pack-list-row--moon{--catalog-row-paper:#e8eff1;--catalog-row-border:#acc9d9;--catalog-row-ink:#26495f}
.v16-pack-row.pack-list-row--catalog.pack-list-row--snow{--catalog-row-paper:#f3f1ea;--catalog-row-border:#bfd0de;--catalog-row-ink:#364f69}
.pack-list-row--catalog .v16-pack-row-art{height:72px;place-items:center}
.pack-list-row--catalog .v16-pack-row-copy{display:grid;gap:4px;min-width:0}
.v16-pack-row.pack-list-row--catalog .v16-pack-row-copy :is(h2,h3){margin:0;color:var(--catalog-row-ink);font-size:clamp(17px,5.2vw,22px);line-height:1.25;font-weight:700}
.pack-list-series{color:var(--ui-muted);font-size:9px;line-height:1.35;letter-spacing:.085em}
.v16-pack-row.pack-list-row--catalog .pack-list-tagline{display:block;margin:0;color:var(--catalog-row-ink);font-size:12px;line-height:1.35}
.pack-list-meta{display:block;color:var(--catalog-row-ink);font-size:11px;line-height:1.4;overflow-wrap:anywhere}
</style>
