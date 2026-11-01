import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { createRouter, createWebHashHistory } from 'vue-router'
import App from './App.vue'
import Dashboard from './pages/Dashboard.vue'
import PackFlow from './pages/PackFlow.vue'
import Transaction from './pages/Transaction.vue'
import './style.css'
import Auth from './pages/Auth.vue'
import Catalog from './pages/Catalog.vue'
import { useAuth } from './stores/auth.js'
import { serverMode } from './api/mode.js'
import { authPath, loginLocation, publicBrowsePath, safeReturnTo } from './api/navigation.js'

const pinia = createPinia()
const router = createRouter({ history: createWebHashHistory(), routes: [
  { path: '/login', component: Auth }, { path: '/register', component: Auth },
  { path: '/catalog', component: Catalog }, { path: '/catalog/packs/:id', component: Catalog },
  { path: '/', component: Dashboard }, { path: '/oripa', component: Dashboard },
  { path: '/my', component: Dashboard }, { path: '/collection', component: Dashboard },
  { path: '/history', component: Dashboard }, { path: '/accounts', component: PackFlow },
  { path: '/packs/:id', component: PackFlow }, { path: '/packs/:id/source/:catalogPackId', component: PackFlow }, { path: '/transaction/:id', component: Transaction }
] })
router.beforeEach(async to => {
  if (!serverMode) return true
  const auth = useAuth(pinia)
  try { await auth.ensure() } catch { auth.ready = true; return publicBrowsePath(to.path) || authPath(to.path) ? true : loginLocation(to.path) }
  if (!auth.member && !publicBrowsePath(to.path) && !authPath(to.path)) return loginLocation(to.path)
  if (auth.member && authPath(to.path)) return safeReturnTo(to.query.returnTo)
  return true
})
createApp(App).use(pinia).use(router).mount('#app')
