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
import Auth from './pages/Auth.vue'
import EmailActions from './pages/EmailActions.vue'
import AccountSecurity from './pages/AccountSecurity.vue'
import BankAccounts from './pages/BankAccounts.vue'
import Collectors from './pages/Collectors.vue'
import Catalog from './pages/Catalog.vue'
import Springfire from './pages/Springfire.vue'
import { useAuth } from './stores/auth.js'
import { serverMode, simulationControlsEnabled } from './api/mode.js'
import { authPath, accountActionPath, loginLocation, publicBrowsePath, safeReturnTo } from './api/navigation.js'

const pinia = createPinia()
const router = createRouter({ history: createWebHashHistory(), scrollBehavior(to,from,saved){return saved??(to.path===from.path?false:{top:0})}, routes: [
  {path:'/forgot-password',component:EmailActions},{path:'/reset-password',component:EmailActions},{path:'/verify-email',component:EmailActions},{path:'/account/security',component:AccountSecurity},
  {path:'/accounts/linked',component:BankAccounts},
  {path:'/collectors/today',component:Collectors},
  { path: '/login', component: Auth }, { path: '/register', component: Auth },
  { path: '/catalog', component: Catalog }, { path: '/catalog/packs/:id', component: Catalog },
  { path: '/catalog/series/springfire', component: Springfire },
  { path: '/catalog/series/moonharbor', component: Springfire,props:{seriesId:'moonharbor'} },
  { path: '/catalog/series/snowfort', component: Springfire,props:{seriesId:'snowfort'} },
  { path: '/', component: Dashboard }, { path: '/oripa', component: Dashboard },
  { path: '/my', component: Dashboard }, { path: '/collection', component: Dashboard },
  { path: '/history', component: Dashboard }, { path: '/accounts', component: PackFlow },
  { path: '/packs/:id', component: PackFlow }, { path: '/packs/:id/source/:catalogPackId', component: PackFlow }, { path: '/transaction/:id', component: Transaction }
] })
router.beforeEach(async to => {
  if (to.path === '/accounts' && !simulationControlsEnabled) return {path:'/accounts/linked',query:to.query}
  if (!serverMode) return true
  const auth = useAuth(pinia)
  try { await auth.ensure() } catch { auth.ready = true; return publicBrowsePath(to.path) || authPath(to.path) ? true : loginLocation(to.path) }
  if (!auth.member && !publicBrowsePath(to.path) && !authPath(to.path)) return loginLocation(to.path)
  if (auth.member && authPath(to.path) && !accountActionPath(to.path)) return safeReturnTo(to.query.returnTo)
  return true
})
createApp(App).use(pinia).use(router).mount('#app')
