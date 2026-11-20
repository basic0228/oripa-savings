import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { ApiError, MockSavingsApi, browserLock, kstMonth, summary } from '../api/mock.js'
import { ServerSavingsApi } from '../api/server.js'
import { currentMemberId } from '../api/http.js'
import { serverMode } from '../api/mode.js'
import { userMessage } from '../api/ux-copy.js'
import type { Account, Pack, CollectionEntry, CreateOpeningRequest, OpeningView } from '../../../../packages/contracts/index.js'
export { serverMode }
const provider = import.meta.env.VITE_FINANCE_PROVIDER ?? 'MOCK'
if (provider !== 'MOCK' || import.meta.env.VITE_ALLOW_LIVE_TRANSFERS === 'true') throw new Error('LIVE_DISABLED')
if (!['SERVER', 'BROWSER_MOCK'].includes(import.meta.env.VITE_DATA_MODE ?? 'BROWSER_MOCK')) throw new Error('INVALID_DATA_MODE')
export const api = serverMode ? new ServerSavingsApi() : new MockSavingsApi(localStorage, browserLock())
export const useDemo = defineStore('demo', () => {
  const packs = ref<Pack[]>([]), accounts = ref<Account[]>([]), history = ref<OpeningView[]>([])
  const collection = ref<CollectionEntry[]>([]), serverTotals = ref({total: 0, monthly: 0})
  const busy = ref(false), error = ref(''), recovered = ref(false)
  const preparationReady=ref(!serverMode),preparationLoading=ref(false),preparationError=ref(''),activeOpening=ref<OpeningView>()
  let preparationFlight:Promise<void>|undefined
  let preparationVersion=0
  let epoch = 0
  const owner = () => serverMode ? currentMemberId() : 'browser-mock'
  const current = (version: number, id: string | null) => version === epoch && id === owner()
  function pendingKey() { if (serverMode && !owner()) throw new ApiError('AUTH_REQUIRED', '로그인이 필요합니다.', 401); return serverMode ? `oripa.server.pending-request.v2.${owner()}` : 'oripa.mock.pending-request.v1' }
  function clearPrivate() { epoch++; preparationFlight=undefined;preparationReady.value=!serverMode;preparationLoading.value=false;preparationError.value='';activeOpening.value=undefined;accounts.value = []; history.value = []; collection.value = []; serverTotals.value = {total: 0, monthly: 0}; busy.value = false; error.value = ''; recovered.value = false; if (api instanceof ServerSavingsApi) api.resetTotals() }
  const total = computed(() => serverMode ? serverTotals.value.total : summary(history.value))
  const monthly = computed(() => serverMode ? serverTotals.value.monthly : summary(history.value, kstMonth(new Date().toISOString())))
  const pending = computed(() => serverMode?activeOpening.value:history.value.find(v => ['REQUESTED','PROCESSING','UNKNOWN','DEBIT_ONLY','TRANSFER_SUCCEEDED'].includes(v.opening.status)))
  async function prepare(force=false):Promise<void>{
    if(force){preparationVersion++;preparationFlight=undefined}
    if(preparationFlight)return preparationFlight
    const version=epoch,id=owner(),generation=preparationVersion;if(serverMode&&!id)return
    const owned=()=>current(version,id)&&generation===preparationVersion
    preparationLoading.value=true;preparationReady.value=false;preparationError.value=''
    const flight=(async()=>{
      try{if(api instanceof ServerSavingsApi){const result=(await api.preparation()).data;if(!owned())return;accounts.value=result.accounts;activeOpening.value=result.pending;recovered.value ||= !!result.pending}else await loadCatalog();if(owned())preparationReady.value=true}
      catch(e){if(owned()){preparationError.value=userMessage(e);throw e}}
      finally{if(owned()){preparationLoading.value=false;preparationFlight=undefined}}
    })();preparationFlight=flight;return flight
  }
  async function loadCatalog() {
    const version = epoch, id = owner()
    try { const [p,a]=await Promise.all([api.listPacks(),serverMode&&!id?Promise.resolve({data:[] as Account[]}):api.listAccounts()]); if (current(version,id)) { packs.value = p.data; accounts.value = a.data } }
    catch (e) { if (current(version,id)) throw e }
  }
  async function refresh() {
    if (serverMode && !owner()) { await loadCatalog(); return }
    const version = epoch, id = owner()
    try {
      const [p,,h,c] = await Promise.all([api.listPacks(),prepare(),api.listHistory(),api.listCollection()])
      if (!current(version,id)) return
      packs.value = p.data; history.value = h.data; collection.value = c.data
      if (api instanceof ServerSavingsApi) serverTotals.value = {...api.totals}
    } catch (e) { if (current(version,id)) throw e }
  }
  async function createOrRestore(request: CreateOpeningRequest, key: string, qa=false): Promise<OpeningView> {
    try { return (await (qa&&api instanceof ServerSavingsApi?api.createQaOpening(request):api.createOpening(request))).data }
    catch (e) {
      if (serverMode && e instanceof ApiError) {
        if (e.status === 400 || e.status === 422 || (e.status === 409 && e.code === 'PACK_VERSION_CHANGED')) localStorage.removeItem(key)
        if (e.status === 409 && e.code === 'OPENING_IN_PROGRESS' && e.openingId) { localStorage.removeItem(key); return (await api.getOpening(e.openingId)).data }
      }
      throw e
    }
  }
  async function submit(payload: Omit<CreateOpeningRequest,'clientRequestId'>,qa=false) {
    if (busy.value) return
    const version = epoch, id = owner(), key = pendingKey() + (qa?'.qa':'')
    busy.value = true; error.value = ''
    try {
      const stored = localStorage.getItem(key)
      const request: CreateOpeningRequest = stored ? JSON.parse(stored) : {...payload,clientRequestId:crypto.randomUUID()}
      localStorage.setItem(key,JSON.stringify(request))
      const result = await createOrRestore(request,key,qa)
      if (!current(version,id)) return
      localStorage.removeItem(key); const preparation=prepare(true);await Promise.all([preparation,refresh()]);return result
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
  return {packs,accounts,history,collection,busy,error,recovered,total,monthly,pending,preparationReady,preparationLoading,preparationError,prepare,loadCatalog,refresh,submit,recover,clearPrivate}
})
