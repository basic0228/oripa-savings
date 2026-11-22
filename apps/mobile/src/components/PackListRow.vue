<script setup lang="ts">
import type {RouteLocationRaw} from 'vue-router'
import UiIcon from './UiIcon.vue'

defineProps<{to:RouteLocationRaw;name:string;price?:string;priceNote?:string;cardCount:number;headingRank?:'h2'|'h3'}>()
</script>

<template>
 <RouterLink :to="to" class="v16-pack-row pack-item">
  <div class="v16-pack-row-art" aria-hidden="true"><slot name="artwork"/></div>
  <div class="v16-pack-row-copy">
   <component :is="headingRank??'h2'">{{name}}</component>
   <p><strong v-if="price" class="v16-price">{{price}}</strong><span v-if="price&&priceNote">{{priceNote}}</span><span>카드 {{cardCount}}장</span></p>
   <div class="v16-row-actions"><slot name="status"/><span class="v16-row-action">팩 보기 <UiIcon name="chevron" aria-hidden="true"/></span></div>
  </div>
 </RouterLink>
</template>
