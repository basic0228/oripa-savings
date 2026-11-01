import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { ApiError, MockSavingsApi, browserLock, kstMonth, summary } from '../api/mock.js'
import { ServerSavingsApi } from '../api/server.js'
import { currentMemberId } from '../api/http.js'
import { serverMode } from '../api/mode.js'
import { userMessage } from '../api/ux-copy.js'
import type { Account, Pack, Card, CreateOpeningRequest, OpeningView } from '../../../../packages/contracts/index.js'
export { serverMode }
const provider = import.meta.env.VITE_FINANCE_PROVIDER ?? 'MOCK'
if (provider !== 'MOCK' || import.meta.env.VITE_ALLOW_LIVE_TRANSFERS === 'true') throw new Error('LIVE_DISABLED')
if (!['SERVER', 'BROWSER_MOCK'].includes(import.meta.env.VITE_DATA_MODE ?? 'BROWSER_MOCK')) throw new Error('INVALID_DATA_MODE')
export const api = serverMode ? new ServerSavingsApi() : new MockSavingsApi(localStorage, browserLock())
export const useDemo = defineStore('demo', () => {
  const packs = ref<Pack[]>([]), accounts = ref<Account[]>([]), history = ref<OpeningView[]>([])
  const collection = ref<{ card: Card; count: number }[]>([]), serverTotals = ref({total: 0, monthly: 0})
  const busy = ref(false), error = ref(''), recovered = ref(false)
  let epoch = 0
  const owner = () => serverMode ? currentMemberId() : 'browser-mock'
  const current = (version: number, id: string | null) => version === epoch && id === owner()
  function pendingKey() { if (serverMode && !owner()) throw new ApiError('AUTH_REQUIRED', '로그인이 필요합니다.', 401); return serverMode ? `oripa.server.pending-request.v2.${owner()}` : 'oripa.mock.pending-request.v1' }
  function clearPrivate() { epoch++; accounts.value = []; history.value = []; collection.value = []; serverTotals.value = {total: 0, monthly: 0}; busy.value = false; error.value = ''; recovered.value = false; if (api instanceof ServerSavingsApi) api.resetTotals() }
  const total = computed(() => serverMode ? serverTotals.value.total : summary(history.value))
  const monthly = computed(() => serverMode ? serverTotals.value.monthly : summary(history.value, kstMonth(new Date().toISOString())))
  const pending = computed(() => history.value.find(v => (serverMode ? ['CREATED','REQUESTED','PROCESSING','UNKNOWN'] : ['REQUESTED','PROCESSING','UNKNOWN','DEBIT_ONLY','TRANSFER_SUCCEEDED']).includes(v.opening.status)))
  async function loadCatalog() {
    const version = epoch, id = owner()
    try { const p = (await api.listPacks()).data, a = serverMode && !id ? [] : (await api.listAccounts()).data; if (current(version,id)) { packs.value = p; accounts.value = a } }
    catch (e) { if (current(version,id)) throw e }
  }
  async function refresh() {
    if (serverMode && !owner()) { await loadCatalog(); return }
    const version = epoch, id = owner()
    try {
      const [p,a,h,c] = await Promise.all([api.listPacks(),api.listAccounts(),api.listHistory(),api.listCollection()])
      if (!current(version,id)) return
      packs.value = p.data; accounts.value = a.data; history.value = h.data; collection.value = c.data
      if (api instanceof ServerSavingsApi) serverTotals.value = {...api.totals}
    } catch (e) { if (current(version,id)) throw e }
  }
  async function createOrRestore(request: CreateOpeningRequest, key: string): Promise<OpeningView> {
    try { return (await api.createOpening(request)).data }
    catch (e) {
      if (serverMode && e instanceof ApiError) {
        if (e.status === 400 || e.status === 422 || (e.status === 409 && e.code === 'PACK_VERSION_CHANGED')) localStorage.removeItem(key)
        if (e.status === 409 && e.code === 'OPENING_IN_PROGRESS' && e.openingId) { localStorage.removeItem(key); return (await api.getOpening(e.openingId)).data }
      }
      throw e
    }
  }
  async function submit(payload: Omit<CreateOpeningRequest,'clientRequestId'>) {
    if (busy.value) return
    const version = epoch, id = owner(), key = pendingKey()
    busy.value = true; error.value = ''
    try {
      const stored = localStorage.getItem(key)
      const request: CreateOpeningRequest = stored ? JSON.parse(stored) : {...payload,clientRequestId:crypto.randomUUID()}
      localStorage.setItem(key,JSON.stringify(request))
      const result = await createOrRestore(request,key)
      if (!current(version,id)) return
      localStorage.removeItem(key); await refresh(); return result
    } catch (e) { if (current(version,id)) { error.value = userMessage(e); throw e } }
    finally { if (current(version,id)) busy.value = false }
  }
  async function recover(allowReplay = !serverMode) {
    const version = epoch, id = owner(), key = pendingKey(), stored = localStorage.getItem(key)
    if (stored && allowReplay) { const result = await createOrRestore(JSON.parse(stored),key); if (!current(version,id)) return; localStorage.removeItem(key); recovered.value = true; await refresh(); return result }
    await refresh(); if (!current(version,id)) return
    const existing = pending.value ?? history.value.find(v => ['GRANTED','TRANSFER_SUCCEEDED'].includes(v.opening.status))
    if (existing) recovered.value = true
    return existing
  }
  return {packs,accounts,history,collection,busy,error,recovered,total,monthly,pending,loadCatalog,refresh,submit,recover,clearPrivate}
})
