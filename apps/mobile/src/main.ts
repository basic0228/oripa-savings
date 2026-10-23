import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { createRouter, createWebHashHistory } from 'vue-router'
import App from './App.vue'
import Dashboard from './pages/Dashboard.vue'
import PackFlow from './pages/PackFlow.vue'
import Transaction from './pages/Transaction.vue'
import './style.css'

const router = createRouter({ history: createWebHashHistory(), routes: [
  { path: '/', component: Dashboard }, { path: '/oripa', component: Dashboard },
  { path: '/my', component: Dashboard }, { path: '/collection', component: Dashboard },
  { path: '/history', component: Dashboard }, { path: '/accounts', component: PackFlow },
  { path: '/packs/:id', component: PackFlow }, { path: '/transaction/:id', component: Transaction }
] })
createApp(App).use(createPinia()).use(router).mount('#app')
