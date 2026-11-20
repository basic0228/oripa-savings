<script setup lang="ts">
import { ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import ModalDialog from './ModalDialog.vue'
import TermsContent from './TermsContent.vue'
defineProps<{ withNavigation?: boolean }>()
const route = useRoute(), open = ref(false)
watch(() => route.fullPath, () => { open.value = false })
</script>

<template>
  <footer class="terms-footer" :class="{'terms-footer--with-navigation':withNavigation}">
    <div><strong>티끌 모아 도감</strong><p>모의 저축과 디지털 카드 수집</p></div>
    <button type="button" class="terms-footer__link" aria-haspopup="dialog" aria-controls="oripa-terms-dialog" :aria-expanded="open" @click="open = true">이용약관</button>
  </footer>
  <ModalDialog id="oripa-terms-dialog" v-model:open="open" title="이용약관 · 세부 기준" labelled-by="oripa-terms-title" class="terms-dialog">
    <TermsContent />
    <template #actions><button type="button" class="primary" @click="open = false">닫기</button></template>
  </ModalDialog>
</template>

<style scoped>
.terms-footer{display:flex;align-items:center;justify-content:space-between;gap:16px;flex-wrap:wrap;margin-top:32px;border-top:1px solid var(--ui-border,#dadcd5);padding:24px 0 max(24px,env(safe-area-inset-bottom,0px));color:var(--ui-muted,#5d6f66);font-size:12px}
.terms-footer--with-navigation{padding-bottom:calc(116px + env(safe-area-inset-bottom,0px))}
.terms-footer strong{font-size:12px;letter-spacing:1.5px;color:var(--ui-brand,#304d3e)}
.terms-footer p{margin:3px 0 0}
.terms-footer__link{min-height:44px;padding:8px 0;background:transparent;color:var(--ui-brand,#304d3e);font:inherit;font-weight:700;text-decoration:underline;text-underline-offset:4px}
.terms-footer__link:focus-visible{outline:3px solid #476de2;outline-offset:4px;border-radius:4px}
.terms-dialog{width:min(760px,calc(100% - 32px))}
@media(max-width:640px){.terms-dialog :deep(.ui-dialog__header),.terms-dialog :deep(.ui-dialog__body),.terms-dialog :deep(.ui-dialog__actions){padding:16px}.terms-dialog :deep(.ui-dialog__header h2){font-size:20px}}
@media(max-height:480px){.terms-dialog :deep(.ui-dialog__header),.terms-dialog :deep(.ui-dialog__actions){padding-block:8px}}
</style>