<script setup lang="ts">
import type {Pack} from '../../../../packages/contracts/index.js'
import GeoCard from './GeoCard.vue'
import PackArtwork from './PackArtwork.vue'
import OriginalPackCover from './OriginalPackCover.vue'
withDefaults(defineProps<{pack:Pack;compact?:boolean;variant?:'hero'|'list'|'detail'}>(),{variant:'detail'})
</script>
<template><OriginalPackCover v-if="pack.originalSeriesId" :series-id="pack.originalSeriesId" :image-url="pack.imageUrl" :name="pack.name" :compact="compact" :variant="variant"/><div v-else-if="pack.catalogPackId" class="reward-pack-cover"><PackArtwork :image-url="pack.imageUrl" :name="pack.catalogPackName??pack.name" :variant="variant" /></div><GeoCard v-else pack :color="pack.color" :compact="compact"/></template>
<style scoped>.reward-pack-cover{width:100%;min-width:0;margin-inline:auto}</style>
