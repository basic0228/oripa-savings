<script setup lang="ts">
import type {ChromeConfig,LayoutTab} from '../layout-chrome.js'
import TermsFooter from './TermsFooter.vue'
import UiIcon from './UiIcon.vue'
defineProps<{chrome:ChromeConfig;loading:boolean}>()
const tabs=[
 {key:'home',to:'/',label:'홈',icon:'home'},
 {key:'oripa',to:'/oripa',label:'오리파',icon:'savings'},
 {key:'collection',to:'/collection',label:'내 도감',icon:'collection'},
 {key:'rank',to:'/collectors/today',label:'오늘의 콜렉터',icon:'chart'}
] as const satisfies readonly {key:LayoutTab;to:string;label:string;icon:string}[]
</script>
<template>
 <div class="app-shell app-v16-publishing site-layout" :data-layout-tabs="chrome.tabs">
  <header class="layout-topbar" :data-header="chrome.heading">
   <RouterLink v-if="chrome.heading==='brand'" to="/" class="wordmark v16-wordmark"><img src="/assets/brand/moa.webp" alt="" width="32" height="32"/>티끌모아도감</RouterLink>
   <div id="app-context-heading" v-show="chrome.heading==='context'" class="layout-context-heading">
    <span v-if="loading" class="layout-header-loading">화면 준비 중</span>
   </div>
   <div class="layout-tools"><slot name="tools"/></div>
   <div class="layout-profile"><slot name="profile"/></div>
  </header>
  <slot name="status"/>
  <main class="layout-main" :aria-labelledby="!loading&&chrome.heading==='context'?'layout-page-title':undefined" :aria-busy="loading||undefined">
   <p v-if="loading" role="status">화면을 준비하고 있어요.</p>
   <slot v-else/>
  </main>
  <div class="layout-footer"><TermsFooter/></div>
  <nav v-if="chrome.tabs" class="bottom-nav layout-tabs" aria-label="주 메뉴">
   <RouterLink v-for="tab in tabs" :key="tab.key" :to="tab.to" :class="{selected:chrome.active===tab.key}"><UiIcon :name="tab.icon"/>{{tab.label}}</RouterLink>
  </nav>
 </div>
</template>
