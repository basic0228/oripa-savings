<script setup lang="ts">
import PackArtwork from './PackArtwork.vue'
withDefaults(defineProps<{imageUrl?:string|null;name:string;compact?:boolean;variant?:'hero'|'list'|'detail'|'sealed'}>(),{variant:'detail'})
</script>
<template><PackArtwork class="original-pack-cover" :image-url="imageUrl" :name="name" :variant="variant"/></template>
