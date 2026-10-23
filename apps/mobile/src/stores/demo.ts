import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { MockSavingsApi, browserLock, kstMonth, summary } from '../api/mock.js'
import type { Card, CreateOpeningRequest, OpeningView } from '../../../../packages/contracts/index.js'

const provider = import.meta.env.VITE_FINANCE_PROVIDER ?? 'MOCK'
if (provider !== 'MOCK' || import.meta.env.VITE_ALLOW_LIVE_TRANSFERS === 'true') throw new Error('LIVE_DISABLED')
export const api = new MockSavingsApi(localStorage, browserLock())
const PENDING = 'oripa.mock.pending-request.v1'
export const useDemo = defineStore('demo', () => {
  const history = ref<OpeningView[]>([])
  const collection = ref<{ card: Card; count: number }[]>([])
  const busy = ref(false)
  const error = ref('')
  const recovered = ref(false)
  const total = computed(() => summary(history.value))
  const monthly = computed(() => summary(history.value, kstMonth(new Date().toISOString())))
  const pending = computed(() => history.value.find(v => ['REQUESTED', 'PROCESSING', 'UNKNOWN', 'DEBIT_ONLY', 'TRANSFER_SUCCEEDED'].includes(v.opening.status)))
  async function refresh() { history.value = (await api.listHistory()).data; collection.value = (await api.listCollection()).data }
  async function submit(payload: Omit<CreateOpeningRequest, 'clientRequestId'>) {
    if (busy.value) return
    busy.value = true; error.value = ''
    try {
      const stored = localStorage.getItem(PENDING)
      const request: CreateOpeningRequest = stored ? JSON.parse(stored) : { ...payload, clientRequestId: crypto.randomUUID() }
      localStorage.setItem(PENDING, JSON.stringify(request))
      const result = (await api.createOpening(request)).data
      localStorage.removeItem(PENDING)
      await refresh()
      return result
    } catch (e) { error.value = e instanceof Error ? e.message : '모의 기록을 확인하지 못했습니다.'; throw e }
    finally { busy.value = false }
  }
  async function recover() {
    const stored = localStorage.getItem(PENDING)
    if (stored) {
      const result = (await api.createOpening(JSON.parse(stored))).data
      localStorage.removeItem(PENDING); recovered.value = true; await refresh(); return result
    }
    await refresh()
    const existing = pending.value ?? history.value.find(v => v.opening.status === 'GRANTED')
    if (existing) recovered.value = true
    return existing
  }
  return { history, collection, busy, error, recovered, total, monthly, pending, refresh, submit, recover }
})
