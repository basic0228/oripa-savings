<script setup lang="ts">
import {ref} from 'vue'
import type {RouteLocationRaw} from 'vue-router'
import UiIcon from './UiIcon.vue'
defineProps<{title:string;back?:RouteLocationRaw;backLabel?:string;replace?:boolean}>()
const heading=ref<HTMLElement>()
defineExpose({focus:()=>heading.value?.focus()})
</script>
<template>
 <Teleport to="#app-context-heading">
  <RouterLink v-if="back" :to="back" :replace="replace" class="layout-back" :aria-label="backLabel??'이전 화면으로 돌아가기'"><UiIcon name="chevron" aria-hidden="true"/></RouterLink>
  <h1 ref="heading" id="layout-page-title" tabindex="-1" class="layout-context-title">{{title}}</h1>
 </Teleport>
</template>
