<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useDemo } from './stores/demo.js'
const route = useRoute(), router = useRouter(), store = useDemo()
const startupError = ref('')
const transaction = computed(() => route.path.startsWith('/transaction'))
onMounted(async () => { try { const restored = await store.recover(); if (restored && !transaction.value) await router.replace(`/transaction/${restored.opening.id}`) } catch (e) { startupError.value = e instanceof Error ? e.message : '모의 기록을 복구할 수 없습니다.' } })
</script>
<template>
  <div class="app-shell">
    <header class="topbar"><RouterLink to="/" class="wordmark">oripa<span>◒</span></RouterLink><span class="edition">SAVINGS & LITTLE WONDERS</span><RouterLink to="/my" class="avatar" aria-label="마이">나</RouterLink></header>
    <div class="mock-banner" role="note"><span class="status-dot"></span>모의 데이터 · 모의 송금 · 실제 돈이 이동하지 않습니다</div>
    <div v-if="startupError" class="alert" role="alert">{{ startupError }} 안전을 위해 새 모의 송금을 진행하지 마세요.</div>
    <main v-else><RouterView /></main>
    <nav v-if="!transaction" class="bottom-nav" aria-label="주 메뉴">
      <RouterLink to="/" :class="{ selected: route.path === '/' }"><span>⌂</span>홈</RouterLink>
      <RouterLink to="/oripa" :class="{ selected: route.path === '/oripa' || route.path.startsWith('/packs') }"><span>◇</span>오리파</RouterLink>
      <RouterLink to="/my" :class="{ selected: ['/my','/history','/collection','/accounts'].includes(route.path) }"><span>◉</span>마이</RouterLink>
    </nav>
    <footer class="site-note">LOCAL MOCK STUDIO · 기기 안에만 저장되는 시연 기록</footer>
  </div>
</template>
