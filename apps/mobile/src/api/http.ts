import type { Envelope } from '../../../../packages/contracts/index.js'
import { ApiError } from './mock.js'
let memberId: string | null = null
export function currentMemberId() { return memberId }
export function setMemberId(id: string | null) { memberId = id }
const privatePath = (path: string) => /^\/(me\/|collectors(?:\/|$)|openings(?:\/|$)|packs\/[^/]+\/transfer-preview|mock\/(?:scenario|openings))/.test(path)
function expired() { if (typeof window !== 'undefined') window.dispatchEvent(new Event('oripa:auth-expired')) }
function csrfCookie() {
  if (typeof document === 'undefined') return ''
  const raw = document.cookie.split('; ').find(value => value.startsWith('ORIPA_XSRF='))?.slice('ORIPA_XSRF='.length)
  return raw ? decodeURIComponent(raw) : ''
}
export async function apiRequest<T>(path: string, body?: object, options?:{timeoutMs:number}): Promise<Envelope<T>> {
  const owner = memberId, scoped = privatePath(path)
  if (scoped && !owner) throw new ApiError('AUTH_REQUIRED', '로그인이 필요합니다.', 401)
  const csrf = body === undefined ? '' : csrfCookie()
  let response: Response
  try {
    response = await fetch(`/api/v1${path}`, {
      method: body === undefined ? 'GET' : 'POST', credentials: 'same-origin', cache: 'no-store',
      headers: { ...(body === undefined ? {} : { 'Content-Type': 'application/json' }), ...(csrf ? { 'X-ORIPA-CSRF': csrf } : {}) },
      ...(body === undefined ? {} : { body: JSON.stringify(body) }), signal: AbortSignal.timeout(options?.timeoutMs??8000),
    })
  } catch { throw new ApiError('SERVER_UNAVAILABLE', '로컬 서버에 연결하지 못했습니다. 접수 결과가 불명확한 요청은 같은 키로 다시 확인합니다.', 503) }
  let value: any
  try { value = await response.json() } catch { throw new ApiError('SERVER_UNAVAILABLE', '로컬 서버 응답을 확인하지 못했습니다.', 503) }
  if (value.meta?.mode !== 'MOCK' || value.meta?.realMoneyMoved !== false) throw new Error('MOCK_ONLY: 서버 응답을 확인해 주세요.')
  if (scoped && owner !== memberId) throw new ApiError('STALE_RESPONSE', '변경 전 회원의 응답은 표시하지 않습니다.', 409)
  if (scoped && response.ok && value.meta.memberId !== owner) { expired(); throw new ApiError('AUTH_CONTEXT_CHANGED', '회원 세션이 변경되었습니다. 다시 로그인해 주세요.', 401) }
  if (!response.ok) {
    if (response.status === 401 && scoped) expired()
    throw new ApiError(value.error?.code ?? 'API_ERROR', value.error?.message ?? '요청을 처리하지 못했습니다.', response.status, value.error?.openingId)
  }
  return value
}
