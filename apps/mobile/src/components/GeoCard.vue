<script setup lang="ts">
import type { Card } from '../../../../packages/contracts/index.js'
defineProps<{ card?: Card; color?: string; pack?: boolean; compact?: boolean }>()
</script>
<template>
  <div class="geo-card" :class="[{ compact, 'pack-art': pack }, card?.shape ?? 'orbit']" :style="{ '--art-color': color ?? card?.color ?? '#c8d6f3' }" role="img" :aria-label="pack ? '직접 만든 체험용 저축팩' : `${card?.name ?? '기하학'} 오리파가 직접 만든 카드`">
    <div class="art-top"><span>오리파 · 직접 만든 카드</span><span>{{ pack ? '01' : card?.rarity }}</span></div>
    <div class="art-scene"><i></i><i></i><i></i><b>✦</b></div>
    <div class="art-bottom"><small>{{ pack ? '작은 시작' : '발견한 조각' }}</small><strong>{{ pack ? '작은 저축,\n새로운 발견.' : card?.name }}</strong><span>{{ pack ? '체험용 저축팩' : '오리파 카드' }}</span></div>
  </div>
</template>
