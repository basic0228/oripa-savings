/** Future Spring Boot wire contract. No HTTP transport or live-provider implementation. */
import type { CreateOpeningRequest, Mode } from './index.js'
export type { CreateOpeningRequest }
export type ApiMeta = Mode & { requestId: string }
export type NextAction = 'POLL_STATUS' | 'VIEW_RESULT' | 'VIEW_EXISTING_OPENING' | 'RETRY_SAME_REQUEST' | 'CORRECT_INPUT' | 'SIGN_IN' | 'BACK_TO_LIST' | 'USE_ORIGINAL_REQUEST' | 'REFRESH_PREVIEW' | 'CHANGE_ACCOUNT' | 'RECONNECT_ACCOUNT' | 'BACK_TO_PACK' | 'NONE'
export type ErrorCode = 'VALIDATION_ERROR' | 'AUTH_REQUIRED' | 'RESOURCE_NOT_FOUND' | 'IDEMPOTENCY_CONFLICT' | 'PACK_VERSION_CHANGED' | 'OPENING_IN_PROGRESS' | 'ACCOUNT_NOT_ELIGIBLE' | 'CONSENT_EXPIRED' | 'PACK_UNAVAILABLE' | 'MOCK_TEMPORARILY_UNAVAILABLE' | 'LIVE_DISABLED'
export interface ErrorResponse { meta: ApiMeta; error: { code: ErrorCode; message: string; retryable: boolean; nextAction: NextAction; openingId?: string } }
export interface OpeningStateDto {
  openingId: string
  openingStatus: 'CREATED' | 'REQUESTED' | 'PROCESSING' | 'UNKNOWN' | 'FAILED' | 'TRANSFER_SUCCEEDED' | 'GRANTED' | 'REVEALED' | 'REVERSED'
  transferStatus: 'READY' | 'REQUESTED' | 'PROCESSING' | 'UNKNOWN' | 'DEBIT_ONLY' | 'FAILED' | 'SUCCEEDED' | 'REVERSED'
  amountKrw: number
  receiptConfirmed: boolean
  grantStatus: 'NONE' | 'PENDING' | 'ACTIVE' | 'REVOKED'
  failureCode?: string
  nextAction: NextAction
}
export interface ResponseDto<T> { data: T; meta: ApiMeta }
export interface PageDto<T> { items: T[]; nextCursor?: string }
export const apiPaths = {
  session: '/api/v1/mock/session', packs: '/api/v1/packs', accounts: '/api/v1/me/accounts',
  openings: '/api/v1/openings', transfers: '/api/v1/me/transfers', collection: '/api/v1/me/collection'
} as const
