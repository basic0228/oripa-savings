<script setup lang="ts">
import CatalogArt from './CatalogArt.vue'
import SpringfireCard from './SpringfireCard.vue'
import type { Card } from '../../../../packages/contracts/index.js'
defineProps<{ card?: Card; color?: string; pack?: boolean; compact?: boolean; effectLevel?:number }>()
</script>
<template>
  <div v-if="card?.originalArt && card.rendererVersion===1" class="original-reward" :class="{compact,'effect-monster':effectLevel===1,'effect-master':effectLevel===2}" :data-original-card-code="card.originalArt.id"><SpringfireCard :card="card.originalArt" /><span v-if="effectLevel" class="effect-badge">{{effectLevel===1?'몬스터볼 효과':'마스터볼 효과'}}</span></div>
  <div v-else-if="card?.sourceCardId" class="catalog-reward" :class="{compact,'effect-monster':effectLevel===1,'effect-master':effectLevel===2}" :data-source-card-id="card.sourceCardId"><CatalogArt :image-url="card.imageUrl??undefined" :name="card.name" /><span v-if="effectLevel" class="effect-badge">{{effectLevel===1?'몬스터볼 효과':'마스터볼 효과'}}</span></div>
  <div v-else class="geo-card" :class="[{ compact, 'pack-art': pack }, card?.shape ?? 'orbit']" :style="{ '--art-color': color ?? card?.color ?? '#c8d6f3' }" role="img" :aria-label="pack ? '직접 만든 체험용 저축팩' : `${card?.name ?? '기하학'} 오리파가 직접 만든 카드`">
    <div class="art-top"><span>오리파 · 직접 만든 카드</span><span>{{ pack ? '01' : card?.rarity }}</span></div>
    <div class="art-scene"><i></i><i></i><i></i><b>✦</b></div>
    <div class="art-bottom"><small>{{ pack ? '작은 시작' : '발견한 조각' }}</small><strong>{{ pack ? '작은 저축,\n새로운 발견.' : card?.name }}</strong><span>{{ pack ? '체험용 저축팩' : '오리파 카드' }}</span></div>
  </div>
</template>

<style scoped>
.original-reward{width:100%;max-width:260px;min-width:0;margin-inline:auto}.original-reward.compact{max-width:200px}
.catalog-reward{width:100%;max-width:260px;min-width:0;margin-inline:auto}.catalog-reward.compact{max-width:200px}.catalog-reward :deep(.catalog-art){aspect-ratio:63/88;background:#edf0e6}
.effect-monster,.effect-master{padding:5px;border:3px solid #d86950;border-radius:12px}.effect-master{border-color:#8766b4;background:linear-gradient(135deg,#e7dcfa,#fff8d8)}.effect-badge{display:block;text-align:center;font-size:11px;line-height:1.8;margin-top:5px;color:#514368}
</style>
