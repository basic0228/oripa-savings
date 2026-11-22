<script setup lang="ts">
import { computed, onMounted, provide, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { serverMode, useDemo } from './stores/demo.js'
import { useAuth } from './stores/auth.js'
import { userMessage } from './api/ux-copy.js'
import { authPath, loginLocation, publicBrowsePath } from './api/navigation.js'
import UiIcon from './components/UiIcon.vue'
import { simulationControlsEnabled } from './api/mode.js'
import AppLayout from './components/AppLayout.vue'
import { defaultChrome } from './layout-chrome.js'
import { layoutSessionKey } from './layout-session.js'
const route = useRoute(), router = useRouter(), store = useDemo(), auth = useAuth()
const startupError = ref(''), startupLoading = ref(true), logoutBusy = ref(false)
const transaction = computed(() => route.path.startsWith('/transaction/'))
const chrome = computed(()=>route.meta.chrome??defaultChrome)
const showHeaderProfile = computed(()=>chrome.value.profile==='any'||(chrome.value.profile==='member'&&!!auth.member))
const initializing = computed(() => startupLoading.value || (serverMode && !auth.ready))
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
  else { startupLoading.value = false; await router.isReady(); if (!logoutBusy.value && !publicBrowsePath(route.path) && !authPath(route.path)) await router.replace(loginLocation(route.fullPath)) }
}, {immediate: true})
async function logout() {
  if (logoutBusy.value) return
  logoutBusy.value = true; store.clearPrivate()
  try { await auth.logout(); await router.replace('/') } catch (e) { startupError.value = userMessage(e) }
  finally { logoutBusy.value = false }
}
provide(layoutSessionKey,{logout,logoutBusy})
</script>
<template>
 <AppLayout :chrome="chrome" :loading="initializing">
  <template #tools>
   <RouterLink v-if="chrome.heading==='brand'&&chrome.profile!=='none'&&serverMode" to="/catalog" class="publishing-catalog-entry" aria-label="도감찾기"><UiIcon name="collection" aria-hidden="true"/><span>도감찾기</span></RouterLink>
  </template>
  <template #profile>
   <template v-if="showHeaderProfile">
    <RouterLink v-if="serverMode&&!auth.member" :to="loginLocation(publicBrowsePath(route.path)?route.fullPath:'/my')" class="layout-login"><span>로그인</span></RouterLink>
    <RouterLink v-else to="/my" class="publishing-profile" :class="{'member-avatar':!!auth.member}" aria-label="내 기록"><UiIcon name="person" aria-hidden="true"/></RouterLink>
   </template>
  </template>
  <template #status>
   <div v-if="simulationControlsEnabled" class="mock-banner" role="note"><span class="status-dot"></span>체험용 서비스 · 실제 돈이 이동하지 않습니다</div>
   <div v-if="startupError" class="alert" role="alert">{{startupError}}</div>
  </template>
  <RouterView :key="serverMode ? auth.member?.id ?? 'anonymous' : 'browser-demo'" />
 </AppLayout>
</template>
