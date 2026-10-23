<script setup lang="ts">
import type { Card } from '../../../../packages/contracts/index.js'
defineProps<{ card?: Card; color?: string; pack?: boolean; compact?: boolean }>()
</script>
<template>
  <div class="geo-card" :class="[{ compact, 'pack-art': pack }, card?.shape ?? 'orbit']" :style="{ '--art-color': color ?? card?.color ?? '#c8d6f3' }" role="img" :aria-label="pack ? '직접 만든 기하학적 모의 팩' : `${card?.name ?? '기하학'} 직접 제작 가상 도안`">
    <div class="art-top"><span>ORIPA / ORIGINAL</span><span>{{ pack ? '01' : card?.rarity }}</span></div>
    <div class="art-scene"><i></i><i></i><i></i><b>✦</b></div>
    <div class="art-bottom"><small>{{ pack ? 'A LITTLE TODAY' : 'GEOMETRIC STUDY' }}</small><strong>{{ pack ? 'a brighter\ntomorrow.' : card?.name }}</strong><span>{{ pack ? 'MOCK SAVINGS PACK' : 'ORIGINAL COLLECTION / 001' }}</span></div>
  </div>
</template>
