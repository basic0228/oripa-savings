import type { Account, CollectionEntry, CreateOpeningRequest, Envelope, Grant, OpeningView, Pack, Preview, Scenario, SavingsApi } from '../../../../packages/contracts/index.js'
import { ApiError } from './mock.js'
import { apiRequest, currentMemberId } from './http.js'
import {simulationControlsEnabled} from './mode.js'

/** Explicit local server mode. Network failure never falls back to the browser ledger. */
export class ServerSavingsApi implements SavingsApi {
  totals = { total: 0, monthly: 0 }
  resetTotals() { this.totals = {total:0,monthly:0} }
  private request<T>(path: string, body?: object): Promise<Envelope<T>> { return apiRequest<T>(path,body) }
  private async all<T>(path: string): Promise<Envelope<T[]>> {
    const owner = currentMemberId()
    const items: T[] = []
    let cursor: string | undefined
    let page: Envelope<{items: T[]; nextCursor?: string; mockTotalKrw?: number; mockMonthTotalKrw?: number}>
    do {
      page = await this.request(`${path}${path.includes('?') ? '&' : '?'}limit=100${cursor ? `&cursor=${encodeURIComponent(cursor)}` : ''}`)
      if (owner !== currentMemberId()) throw new ApiError('STALE_RESPONSE','변경 전 회원의 목록은 표시하지 않습니다.',409)
      items.push(...page.data.items)
      if (page.data.mockTotalKrw !== undefined) this.totals = { total: Number(page.data.mockTotalKrw), monthly: Number(page.data.mockMonthTotalKrw) }
      cursor = page.data.nextCursor
    } while (cursor)
    return { data: items, meta: page.meta }
  }
  listPacks() { return this.all<Pack>('/packs') }
  listHomePacks() { return this.all<Pack>('/packs?summary=true') }
  getPack(id:string,catalogPackId?:string) {return this.request<Pack>(`/packs/${id}${catalogPackId?'?catalogPackId='+encodeURIComponent(catalogPackId):''}`)}
  listAccounts() { return this.request<Account[]>('/me/accounts') }
  preparation() {return this.request<{accounts:Account[];pending?:OpeningView}>('/me/savings-preparation')}
  preview(input: Omit<CreateOpeningRequest, 'clientRequestId'>) {
    return this.request<Preview>(`/packs/${input.packId}/transfer-preview?sourceAccountId=${input.sourceAccountId}&targetAccountId=${input.targetAccountId}${input.catalogPackId?'&catalogPackId='+encodeURIComponent(input.catalogPackId):''}`)
  }
  qaAccounts() {return this.request<{available:boolean;accountIds:string[]}>('/me/qa-transfer')}
  createQaOpening(input: CreateOpeningRequest){return this.request<OpeningView>('/me/qa-transfer/opening',input)}
  createOpening(input: CreateOpeningRequest) { return this.request<OpeningView>('/openings', input) }
  getOpening(id: string) { return this.request<OpeningView>(`/openings/${id}`) }
  async getResult(id: string): Promise<Envelope<Grant | null>> {
    const result = await this.request<Grant | { openingStatus: string }>(`/openings/${id}/result`)
    return { ...result, data: 'openingStatus' in result.data ? null : result.data }
  }
  confirmedSavingsSummary(month:string,historyPresence=false) {
    return this.request<{state:'UNAVAILABLE';month:string;hasConfirmedHistory?:boolean}|{state:'READY';month:string;totalKrw:number;monthlyKrw:number}>('/me/savings-summary?month='+encodeURIComponent(month)+(historyPresence?'&historyPresence=true':''))
  }
  listHistory() { return this.all<OpeningView>('/me/transfers') }
  listCollection() { return this.all<CollectionEntry>('/me/collection') }
  reveal(id: string) { return this.request<OpeningView>(`/openings/${id}/revealed`, {}) }
  injectEvent(id: string, code: 'SUCCESS' | 'FAILED' | 'RETURNED') {
    if(!simulationControlsEnabled)throw new ApiError('MOCK_ONLY','체험 환경에서만 결과를 바꿀 수 있어요.',403)
    return this.request<OpeningView>(`/mock/openings/${id}/events`, { fixtureEventCode: code === 'FAILED' ? 'INSUFFICIENT_FUNDS' : code })
  }
  async setScenario(code: Scenario) {
    if(!simulationControlsEnabled)throw new ApiError('MOCK_ONLY','체험 환경에서만 결과를 고를 수 있어요.',403)
    const fixtureEventCode = { SUCCESS: 'SUCCESS', FAILED: 'INSUFFICIENT_FUNDS', UNKNOWN: 'UNKNOWN', DEBIT_ONLY: 'DEBIT_ONLY', GRANT_DELAY: 'GRANT_WRITE_FAILURE' }[code]
    await this.request('/mock/scenario', { fixtureEventCode })
  }
}
