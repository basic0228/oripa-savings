import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { createRouter, createWebHashHistory } from 'vue-router'
import App from './App.vue'
import Dashboard from './pages/Dashboard.vue'
import PackFlow from './pages/PackFlow.vue'
import Transaction from './pages/Transaction.vue'
import './style.css'
import './design-system.css'
import './tikkeul-v16.css'
import './publishing-v16.css'
import './app-layout.css'
import { chrome } from './layout-chrome.js'
import Auth from './pages/Auth.vue'
import EmailActions from './pages/EmailActions.vue'
import AccountSecurity from './pages/AccountSecurity.vue'
import BankAccounts from './pages/BankAccounts.vue'
import Collectors from './pages/Collectors.vue'
import Catalog from './pages/Catalog.vue'
import Springfire from './pages/Springfire.vue'
import { useAuth } from './stores/auth.js'
import { serverMode, simulationControlsEnabled } from './api/mode.js'
import { authPath, accountActionPath, loginLocation, publicBrowsePath, safeContextReturnTo } from './api/navigation.js'

const pinia = createPinia()
const router = createRouter({ history: createWebHashHistory(), scrollBehavior(to,from,saved){return saved??(to.path===from.path?false:{top:0})}, routes: [
  {path:'/forgot-password', meta:{chrome:chrome.auth},component:EmailActions},{path:'/reset-password', meta:{chrome:chrome.auth},component:EmailActions},{path:'/verify-email', meta:{chrome:chrome.auth},component:EmailActions},{path:'/account/security',component:AccountSecurity},
  {path:'/accounts/linked',component:BankAccounts},
  {path:'/collectors/today', meta:{chrome:chrome.rank},component:Collectors},
  { path: '/login', meta:{chrome:chrome.login}, component: Auth }, { path: '/register', meta:{chrome:chrome.auth}, component: Auth },
  { path: '/catalog', meta:{chrome:chrome.oripa}, component: Catalog }, { path: '/catalog/packs/:id', meta:{chrome:chrome.browseDetail}, component: Catalog },
  { path: '/catalog/series/springfire', meta:{chrome:chrome.browseDetail}, component: Springfire },
  { path: '/catalog/series/moonharbor', meta:{chrome:chrome.browseDetail}, component: Springfire,props:{seriesId:'moonharbor'} },
  { path: '/catalog/series/snowfort', meta:{chrome:chrome.browseDetail}, component: Springfire,props:{seriesId:'snowfort'} },
  { path: '/', meta:{chrome:chrome.home}, component: Dashboard }, { path: '/oripa', meta:{chrome:chrome.oripa}, component: Dashboard },
  { path: '/my', meta:{chrome:chrome.my}, component: Dashboard }, { path: '/collection', meta:{chrome:chrome.collection}, component: Dashboard },
  { path: '/history', component: Dashboard }, { path: '/accounts', component: simulationControlsEnabled ? PackFlow : BankAccounts },
  { path: '/packs/:id', meta:{chrome:chrome.browseDetail}, component: PackFlow }, { path: '/packs/:id/source/:catalogPackId', meta:{chrome:chrome.browseDetail}, component: PackFlow }, { path: '/transaction/:id', meta:{chrome:chrome.transaction}, component: Transaction }
] })
router.beforeEach(async to => {
  if (!serverMode) return true
  const auth = useAuth(pinia)
  try { await auth.ensure() } catch { auth.ready = true; return publicBrowsePath(to.path) || authPath(to.path) ? true : loginLocation(to.fullPath) }
  if (!auth.member && !publicBrowsePath(to.path) && !authPath(to.path)) return loginLocation(to.fullPath)
  if (auth.member && authPath(to.path) && !accountActionPath(to.path)) return safeContextReturnTo(to.query.returnTo)
  return true
})
createApp(App).use(pinia).use(router).mount('#app')
