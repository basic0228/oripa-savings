<script setup lang="ts">
import PackArtwork from './PackArtwork.vue'
import {originalPackImage} from '../data/original-pack-covers.js'
withDefaults(defineProps<{seriesId?:string;imageUrl?:string|null;name:string;compact?:boolean;variant?:'hero'|'list'|'detail'|'sealed'}>(),{variant:'detail'})
</script>
<template><PackArtwork class="original-pack-cover" :image-url="originalPackImage(seriesId,imageUrl)" :name="name" :variant="variant" :tone="seriesId==='moonharbor'?'moon':seriesId==='snowfort'?'snow':'sage'"/></template>
