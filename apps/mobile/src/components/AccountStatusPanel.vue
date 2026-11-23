<script setup lang="ts">
import UiIcon from './UiIcon.vue'
defineProps<{headingId:string;title:string;description:string;error?:boolean}>()
</script>

<template>
  <section class="bank-state-panel account-status-panel" :aria-labelledby="headingId">
    <span class="account-status-panel__icon" aria-hidden="true"><UiIcon name="accounts"/></span>
    <div class="account-status-panel__copy">
      <h2 :id="headingId">{{title}}</h2>
      <p :role="error?'alert':undefined">{{description}}</p>
      <div v-if="$slots.actions" class="account-status-panel__actions"><slot name="actions"/></div>
    </div>
  </section>
</template>

<style scoped>
.account-status-panel{display:grid;grid-template-columns:auto minmax(0,1fr);box-sizing:border-box;align-items:start;gap:clamp(10px,3vw,16px);width:min(100%,660px);margin:4px auto 12px;padding:clamp(14px,4vw,24px);border:1px solid var(--ui-border);border-radius:18px;background:var(--ui-surface);color:var(--ui-ink);text-align:start}
.account-status-panel__icon{display:grid;place-items:center;width:44px;height:44px;border-radius:12px;color:#375a69;background:#eaf1f4}
.account-status-panel__icon svg{width:22px;height:22px}
.account-status-panel h2,.account-status-panel p{overflow-wrap:anywhere;word-break:keep-all}
.account-status-panel h2{margin:0 0 4px;font-size:clamp(15px,4vw,20px);line-height:1.4}
.account-status-panel p{margin:0;color:var(--ui-ink);font-size:13px;line-height:1.55}
.account-status-panel__actions{margin-top:9px}
.account-status-panel__actions :deep(.secondary){width:auto;max-width:100%;min-height:44px}
</style>
