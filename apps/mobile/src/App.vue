<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { serverMode, useDemo } from './stores/demo.js'
import { useAuth } from './stores/auth.js'
import { userMessage } from './api/ux-copy.js'
import { authPath, loginLocation, publicBrowsePath } from './api/navigation.js'
import UiIcon from './components/UiIcon.vue'
import { simulationControlsEnabled } from './api/mode.js'
import TermsFooter from './components/TermsFooter.vue'
const route = useRoute(), router = useRouter(), store = useDemo(), auth = useAuth()
const startupError = ref(''), startupLoading = ref(true), logoutBusy = ref(false)
const transaction = computed(() => route.path.startsWith('/transaction'))
async function restore() {
  if(!serverMode)startupLoading.value = true; startupError.value = ''
  try { const restored = serverMode?await store.prepare():await store.recover(); if (!serverMode && restored && !transaction.value) await router.replace(`/transaction/${restored.opening.id}`) }
  catch (e) { if(!serverMode)startupError.value = userMessage(e) }
  finally { startupLoading.value = false }
}
onMounted(async () => { if (serverMode) { try { await auth.ensure() } catch (e) { auth.ready = true; startupError.value = userMessage(e) } finally { startupLoading.value = false } } else await restore() })
watch([() => auth.ready, () => auth.member?.id] as const, async ([ready,id]) => {
  if (!serverMode || !ready) return
  store.clearPrivate(); startupError.value = ''
  if (id) await restore()
  else { startupLoading.value = false; await router.isReady(); if (!logoutBusy.value && !publicBrowsePath(route.path) && !authPath(route.path)) await router.replace(loginLocation(route.path)) }
}, {immediate: true})
async function logout() {
  if (logoutBusy.value) return
  logoutBusy.value = true; store.clearPrivate()
  try { await auth.logout(); await router.replace('/') } catch (e) { startupError.value = userMessage(e) }
  finally { logoutBusy.value = false }
}
</script>
<template>
  <div class="app-shell app-v16-publishing" :class="{'publishing-home':route.path!=='/oripa','publishing-auth':authPath(route.path)}">
    <header class="topbar">
      <RouterLink to="/" class="wordmark v16-wordmark"><img src="/assets/brand/moa.webp" alt="" width="34" height="34"/>티끌모아도감</RouterLink>
      <div v-if="serverMode&&auth.member" class="member-tools"><RouterLink to="/catalog" class="publishing-catalog-entry">도감찾기</RouterLink><button @click="logout" :disabled="logoutBusy">로그아웃</button></div>
      <RouterLink v-else-if="serverMode&&authPath(route.path)" :to="loginLocation('/my')" class="text-link publishing-login-link">로그인</RouterLink>
      <RouterLink v-else :to="serverMode?loginLocation(publicBrowsePath(route.path)?route.path:'/my'):'/my'" class="publishing-profile" :aria-label="serverMode?'로그인':'내 기록'"><UiIcon name="person"/></RouterLink>
    </header>
    <div v-if="simulationControlsEnabled" class="mock-banner" role="note"><span class="status-dot"></span>체험용 서비스 · 실제 돈이 이동하지 않습니다</div>
    <div v-if="startupError" class="alert" role="alert">{{startupError}}</div>
    <main v-if="startupLoading || (serverMode && !auth.ready)" role="status">화면을 준비하고 있어요.</main>
    <main v-else><RouterView :key="serverMode ? auth.member?.id ?? 'anonymous' : 'browser-demo'" /></main>
    <TermsFooter :with-navigation="!transaction && !authPath(route.path)" />
    <nav v-if="!transaction && !authPath(route.path)" class="bottom-nav" aria-label="주 메뉴">
      <RouterLink to="/" :class="{selected:route.path==='/'}"><UiIcon name="home"/>홈</RouterLink>
      <RouterLink to="/oripa" :class="{selected:route.path==='/oripa'||route.path.startsWith('/packs')||route.path.startsWith('/catalog')}"><UiIcon name="savings"/>오리파</RouterLink>
      <RouterLink to="/my" :class="{selected:['/my','/history','/collection','/accounts','/accounts/linked','/account/security','/collectors/today'].includes(route.path)}"><UiIcon name="chart"/>내 기록</RouterLink>
    </nav>
  </div>
</template>
<style scoped>.member-tools{display:flex;align-items:center;gap:14px;font-size:12px}.member-tools button{border:1px solid #d4ddcf;border-radius:20px;padding:7px 12px;background:#fafbf6;color:#304d3e;cursor:pointer}</style>
