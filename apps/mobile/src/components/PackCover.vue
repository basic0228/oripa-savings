<script setup lang="ts">
import type {Pack} from '../../../../packages/contracts/index.js'
import GeoCard from './GeoCard.vue'
import CatalogArt from './CatalogArt.vue'
defineProps<{pack:Pack;compact?:boolean}>()
</script>
<template><div v-if="pack.catalogPackId" class="reward-pack-cover"><CatalogArt :image-url="pack.imageUrl??undefined" :name="pack.catalogPackName??pack.name" pack/></div><GeoCard v-else pack :color="pack.color" :compact="compact"/></template>
<style scoped>.reward-pack-cover{width:100%;max-width:280px;min-width:0;margin-inline:auto}</style>
