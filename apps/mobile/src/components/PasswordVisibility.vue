<script setup lang="ts">
defineProps<{visible:boolean;label:string;disabled?:boolean}>()
defineEmits<{toggle:[]}>()
</script>
<template>
 <button class="v16-password-toggle" type="button" :aria-label="label+(visible?' 숨기기':' 보기')" :aria-pressed="visible" :disabled="disabled" @click="$emit('toggle')">
  <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
   <path d="M2.4 12s3.5-5.5 9.6-5.5 9.6 5.5 9.6 5.5-3.5 5.5-9.6 5.5S2.4 12 2.4 12Z"/><circle cx="12" cy="12" r="2.4"/><path v-if="visible" d="m4 4 16 16"/>
  </svg>
 </button>
</template>
