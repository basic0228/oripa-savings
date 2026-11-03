<script setup lang="ts">
defineProps<{imageUrl?:string|null;name:string;compact?:boolean}>()
</script>
<template><div class="original-pack-cover" :class="{compact}"><img v-if="imageUrl" :src="imageUrl" :alt="`${name} 오리지널 저축팩`" decoding="async"/><span v-else>{{name}}</span></div></template>
<style scoped>.original-pack-cover{width:100%;max-width:260px;aspect-ratio:63/88;min-width:0;margin-inline:auto;border-radius:3%;overflow:hidden;box-shadow:0 10px 25px #47351220;background:#eeeddf}.original-pack-cover.compact{max-width:200px}.original-pack-cover img{display:block;width:100%;height:100%;object-fit:cover}.original-pack-cover span{display:grid;place-items:center;height:100%;padding:20px}</style>
