<template>
  <div class="action-group">
    <div v-if="$slots.primary" class="action-group__primary"><slot name="primary" /></div>
    <div v-if="$slots.secondary" class="action-group__secondary"><slot name="secondary" /></div>
  </div>
</template>
