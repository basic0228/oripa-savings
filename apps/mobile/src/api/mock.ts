import type { Account, CreateOpeningRequest, Envelope, Grant, Opening as PublicOpening, OpeningView as PublicOpeningView, Pack, Preview, SavingsApi, Scenario, Transfer as PublicTransfer, TransferStatus as PublicTransferStatus } from '../../../../packages/contracts/index.js'
import { accounts, packs } from './fixtures.js'

// Browser-only ledger retains its internal fixed keys; server DTOs omit them.
type Opening = PublicOpening & { payloadHash: string; providerKey: string }
type TransferStatus = Exclude<PublicTransferStatus, 'READY'>
type Transfer = PublicTransfer & { providerKey: string; status: TransferStatus }
type OpeningView = PublicOpeningView & { opening: Opening; transfer: Transfer }

export interface StoragePort { getItem(key: string): string | null; setItem(key: string, value: string): void }
export interface LockPort { run<T>(work: () => Promise<T>): Promise<T> }
export const STORAGE_KEY = 'oripa.mock.ledger.v1'
const USER = '00000000-0000-4000-8000-000000000001'
const blocking = new Set(['REQUESTED', 'PROCESSING', 'UNKNOWN'])
const wrap = <T>(data: T): Envelope<T> => ({ data: structuredClone(data), meta: { mode: 'MOCK', realMoneyMoved: false, requestId: crypto.randomUUID() } })
export class ApiError extends Error {
  meta = { mode: 'MOCK' as const, realMoneyMoved: false as const, requestId: crypto.randomUUID() }
  constructor(public code: string, message: string, public status = 409, public openingId?: string) { super(message) }
}
interface Outbox { openingId: string; providerKey: string; status: 'PENDING' | 'SENT' }
interface ProviderRecord { key: string; status: TransferStatus; scenario: Scenario; submissions: number }
interface Draw { openingId: string; card: Grant['card'] }
export interface Ledger { version: 1; openings: Opening[]; transfers: Transfer[]; outbox: Outbox[]; provider: ProviderRecord[]; draws: Draw[]; grants: Grant[]; events: { openingId: string; code: string; at: string }[] }
const empty = (): Ledger => ({ version: 1, openings: [], transfers: [], outbox: [], provider: [], draws: [], grants: [], events: [] })

// Provider-neutral boundary. This implementation has no HTTP transport, URL, token or bank SDK.
export interface FinanceProvider {
  verifyAccount(account: Account): { ownerVerified: boolean; accountType: Account['accountType']; depositCapability: Account['depositCapability'] }
  submitTransfer(ledger: Ledger, opening: Opening): ProviderRecord
  lookupTransfer(ledger: Ledger, providerKey: string): ProviderRecord | undefined
  normalizeEvent(code: Scenario): TransferStatus
}
export class MockFinanceProvider implements FinanceProvider {
  verifyAccount(account: Account) { return { ownerVerified: account.sample === true, accountType: account.accountType, depositCapability: account.depositCapability } }
  submitTransfer(db: Ledger, opening: Opening) {
    const prior = this.lookupTransfer(db, opening.providerKey)
    if (prior) return prior
    const record: ProviderRecord = { key: opening.providerKey, status: 'PROCESSING', scenario: opening.scenario, submissions: 1 }
    db.provider.push(record)
    return record
  }
  lookupTransfer(db: Ledger, key: string) { return db.provider.find(row => row.key === key) }
  normalizeEvent(code: Scenario): TransferStatus { return code === 'FAILED' ? 'FAILED' : code === 'UNKNOWN' ? 'UNKNOWN' : code === 'DEBIT_ONLY' ? 'DEBIT_ONLY' : 'SUCCEEDED' }
}

export class MockSavingsApi implements SavingsApi {
  private scenario: Scenario = 'SUCCESS'
  private provider: FinanceProvider = new MockFinanceProvider()
  constructor(private storage: StoragePort, private lock: LockPort, private now = () => new Date().toISOString(), config = { provider: 'MOCK', allowLiveTransfers: false }) {
    if (config.provider !== 'MOCK' || config.allowLiveTransfers !== false) throw new Error('LIVE_DISABLED')
  }
  private load(): Ledger {
    const value = this.storage.getItem(STORAGE_KEY)
    if (!value) return empty()
    try {
      const db = JSON.parse(value) as Ledger
      if (db.version !== 1 || !Array.isArray(db.openings) || !Array.isArray(db.transfers) || !Array.isArray(db.outbox) || !Array.isArray(db.provider) || !Array.isArray(db.draws) || !Array.isArray(db.grants) || !Array.isArray(db.events)) throw new Error()
      return db
    } catch { throw new ApiError('MOCK_STORAGE_INVALID', '모의 기록을 읽을 수 없어 새 송금을 차단했습니다. 브라우저 데이터를 확인해 주세요.', 503) }
  }
  private save(db: Ledger) { this.storage.setItem(STORAGE_KEY, JSON.stringify(db)) }
  private view(db: Ledger, id: string): OpeningView {
    const opening = db.openings.find(o => o.id === id && o.userId === USER)
    const transfer = db.transfers.find(t => t.openingId === id)
    if (!opening || !transfer) throw new ApiError('RESOURCE_NOT_FOUND', '기록을 찾을 수 없습니다.', 404)
    return { opening, transfer, grant: db.grants.find(g => g.openingId === id) }
  }
  private validate(input: Omit<CreateOpeningRequest, 'clientRequestId'>): Preview {
    const pack = packs.find(p => p.id === input.packId)
    if (!pack) throw new ApiError('PACK_UNAVAILABLE', '현재 이용할 수 없는 팩입니다.', 422)
    if (pack.versionId !== input.packVersionId) throw new ApiError('PACK_VERSION_CHANGED', '팩 정보가 변경되었습니다. 다시 확인해 주세요.')
    const source = accounts.find(a => a.id === input.sourceAccountId && a.role === 'SOURCE')
    const target = accounts.find(a => a.id === input.targetAccountId && a.role === 'TARGET')
    if (!source || !target) throw new ApiError('RESOURCE_NOT_FOUND', '가상 계좌를 찾을 수 없습니다.', 404)
    const allowed = this.provider.verifyAccount(source).ownerVerified && this.provider.verifyAccount(target).depositCapability === 'ELIGIBLE'
    return { pack, source, target, allowed, reason: allowed ? undefined : '수취 가능 여부가 미확인되어 모의 송금을 진행할 수 없습니다.' }
  }
  setScenario(scenario: Scenario) {
    if (!['SUCCESS', 'FAILED', 'UNKNOWN', 'DEBIT_ONLY', 'GRANT_DELAY'].includes(scenario)) throw new ApiError('VALIDATION_ERROR', '허용되지 않은 시험 시나리오입니다.', 400)
    this.scenario = scenario
  }
  async listPacks() { return wrap(packs) }
  async getPack(id:string) { const p=packs.find(p=>p.id===id);if(!p)throw new ApiError("RESOURCE_NOT_FOUND","팩을 찾지 못했어요.",404);return wrap(p) }
  async listAccounts() { return wrap(accounts) }
  async preview(input: Omit<CreateOpeningRequest, 'clientRequestId'>) { return wrap(this.validate(input)) }
  async createOpening(input: CreateOpeningRequest) {
    return this.lock.run(async () => {
      const keys = ['packId', 'packVersionId', 'sourceAccountId', 'targetAccountId', 'clientRequestId']
      if (Object.keys(input).length !== keys.length || keys.some(k => typeof input[k as keyof CreateOpeningRequest] !== 'string' || !input[k as keyof CreateOpeningRequest])) throw new ApiError('VALIDATION_ERROR', '송금 확인 항목을 다시 확인해 주세요.', 400)
      if (keys.some(k => !/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(input[k as keyof CreateOpeningRequest]!))) throw new ApiError('VALIDATION_ERROR', '유효한 가상 데이터 식별자가 필요합니다.', 400)
      const canonical = JSON.stringify({ packId: input.packId, packVersionId: input.packVersionId, sourceAccountId: input.sourceAccountId, targetAccountId: input.targetAccountId })
      const hash = Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(canonical)))).map(b => b.toString(16).padStart(2, '0')).join('')
      const db = this.load()
      const prior = db.openings.find(o => o.userId === USER && o.request.clientRequestId === input.clientRequestId)
      if (prior) {
        if (prior.payloadHash !== hash) throw new ApiError('IDEMPOTENCY_CONFLICT', '같은 요청 키의 내용이 다릅니다. 기존 내역을 확인해 주세요.', 409, prior.id)
        return wrap(this.view(db, prior.id))
      }
      const pending = db.openings.find(o => o.userId === USER && blocking.has(o.status))
      if (pending) throw new ApiError('OPENING_IN_PROGRESS', '확인 중인 모의 송금이 있습니다. 기존 상태를 확인해 주세요.', 409, pending.id)
      const preview = this.validate(input)
      if (!preview.allowed) throw new ApiError('ACCOUNT_NOT_ELIGIBLE', preview.reason!, 422)
      const id = crypto.randomUUID()
      const opening: Opening = { id, userId: USER, request: { ...input }, payloadHash: hash, providerKey: `mock:${id}`, packName: preview.pack.name, amountKrw: preview.pack.amountKrw, sourceSnapshot: `${preview.source.label} ${preview.source.mask}`, targetSnapshot: `${preview.target.label} ${preview.target.mask}`, status: 'REQUESTED', createdAt: this.now(), scenario: this.scenario }
      db.openings.push(opening)
      db.transfers.push({ id: crypto.randomUUID(), openingId: id, providerKey: opening.providerKey, status: 'REQUESTED' })
      db.outbox.push({ openingId: id, providerKey: opening.providerKey, status: 'PENDING' })
      this.save(db) // Persist intent BEFORE any provider submission; next lookup resumes pending outbox.
      this.dispatch(db, opening)
      this.save(db)
      return wrap(this.view(db, id))
    })
  }
  private dispatch(db: Ledger, opening: Opening) {
    const outbox = db.outbox.find(row => row.openingId === opening.id)!
    if (outbox.status === 'SENT') return
    // Always look up acceptance before submitting the same fixed key.
    this.provider.lookupTransfer(db, opening.providerKey) ?? this.provider.submitTransfer(db, opening)
    outbox.status = 'SENT'
    opening.status = 'PROCESSING'
    db.transfers.find(t => t.openingId === opening.id)!.status = 'PROCESSING'
  }
  async getOpening(id: string) {
    return this.lock.run(async () => {
      const db = this.load()
      const view = this.view(db, id)
      if (view.opening.status === 'REQUESTED') this.dispatch(db, view.opening)
      if (['PROCESSING', 'UNKNOWN', 'DEBIT_ONLY'].includes(view.opening.status)) {
        const record = this.provider.lookupTransfer(db, view.opening.providerKey)
        if (!record) throw new ApiError('MOCK_TEMPORARILY_UNAVAILABLE', '기존 거래를 확인 중입니다. 새 송금 없이 다시 조회해 주세요.', 503, id)
        const status = record.status === 'PROCESSING' ? this.provider.normalizeEvent(record.scenario) : record.status
        record.status = status
        view.transfer.status = status
        view.opening.status = status === 'SUCCEEDED' ? 'TRANSFER_SUCCEEDED' : status === 'DEBIT_ONLY' ? 'UNKNOWN' : status
        if (status === 'SUCCEEDED') view.opening.transferSucceededAt ??= this.now()
        if (status === 'FAILED') view.opening.failureCode = 'MOCK_INSUFFICIENT_FUNDS'
      }
      if (view.opening.status === 'TRANSFER_SUCCEEDED') {
        let draw = db.draws.find(d => d.openingId === id)
        if (!draw) {
          const pool = packs.find(p => p.versionId === view.opening.request.packVersionId)!.cards
          draw = { openingId: id, card: structuredClone(pool[crypto.getRandomValues(new Uint32Array(1))[0] % pool.length]!) }
          db.draws.push(draw)
          this.save(db) // Draw survives simulated grant write failure; never redraw on retry.
        }
        if (view.opening.scenario === 'GRANT_DELAY') {
          view.opening.scenario = 'SUCCESS'
          this.save(db)
          return wrap(this.view(db, id))
        }
        if (!db.grants.some(g => g.openingId === id)) db.grants.push({ id: crypto.randomUUID(), openingId: id, card: draw.card, status: 'ACTIVE', grantedAt: this.now() })
        view.opening.status = 'GRANTED'
      }
      this.save(db)
      return wrap(this.view(db, id))
    })
  }
  async getResult(id: string) { const db = this.load(); this.view(db, id); return wrap(db.grants.find(g => g.openingId === id) ?? null) }
  async listHistory() { const db = this.load(); return wrap(db.openings.filter(o => o.userId === USER).map(o => this.view(db, o.id)).reverse()) }
  async listCollection() {
    const db = this.load()
    const grouped = new Map<string, { card: Grant['card']; count: number }>()
    for (const g of db.grants.filter(g => g.status === 'ACTIVE' && db.openings.some(o => o.id === g.openingId && o.userId === USER))) {
      const row = grouped.get(g.card.id) ?? { card: g.card, count: 0 }; row.count++; grouped.set(g.card.id, row)
    }
    return wrap([...grouped.values()])
  }
  async reveal(id: string) { return this.lock.run(async () => { const db = this.load(); const v = this.view(db, id); if (v.grant?.status === 'ACTIVE' && ['GRANTED', 'REVEALED'].includes(v.opening.status)) { v.opening.status = 'REVEALED'; v.opening.revealedAt ??= this.now(); this.save(db) }; return wrap(this.view(db, id)) }) }
  // Explicit DEMO controls, never part of createOpening or a real provider response.
  async injectEvent(id: string, code: 'SUCCESS' | 'FAILED' | 'RETURNED') {
    return this.lock.run(async () => {
      const db = this.load(); const v = this.view(db, id)
      if (v.opening.status === 'REVERSED' || v.opening.status === 'FAILED') return wrap(v)
      if (code === 'RETURNED' && v.transfer.status === 'SUCCEEDED') {
        v.opening.status = 'REVERSED'; v.transfer.status = 'REVERSED'; if (v.grant) v.grant.status = 'REVOKED'
      } else if (['UNKNOWN', 'DEBIT_ONLY', 'PROCESSING'].includes(v.opening.status)) {
        if (v.transfer.status === 'DEBIT_ONLY' && code === 'FAILED') throw new ApiError('FINALIZATION_EVIDENCE_REQUIRED', '출금만 확인된 건은 최종 자금 정리 전 실패 처리할 수 없습니다.')
        const p = this.provider.lookupTransfer(db, v.opening.providerKey)!
        p.status = code === 'SUCCESS' ? 'SUCCEEDED' : code === 'FAILED' ? 'FAILED' : p.status
      }
      db.events.push({ openingId: id, code, at: this.now() }); this.save(db); return wrap(this.view(db, id))
    })
  }
}

export function summary(rows: PublicOpeningView[], month?: string) {
  return rows.filter(r => r.transfer.status === 'SUCCEEDED' && r.opening.transferSucceededAt && (!month || kstMonth(r.opening.transferSucceededAt) === month)).reduce((sum, r) => sum + r.opening.amountKrw, 0)
}
export function kstMonth(utc: string) { return new Date(Date.parse(utc) + 9 * 60 * 60 * 1000).toISOString().slice(0, 7) }
export function browserLock(): LockPort {
  return { run: async work => {
    if (!navigator.locks) return Promise.reject(new ApiError('MOCK_LOCK_UNAVAILABLE', '안전한 모의 거래 잠금을 사용할 수 없습니다. localhost의 최신 브라우저로 열어 주세요.', 503))
    return await navigator.locks.request('oripa.mock.ledger.v1', { mode: 'exclusive' }, work)
  } }
}
