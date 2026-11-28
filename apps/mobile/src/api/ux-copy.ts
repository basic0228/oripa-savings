/** Presentation only. Codes, HTTP behavior, ownership and financial state stay unchanged. */
const messages: Record<string,string> = {
  AUTH_REQUIRED: '내 기록을 보려면 로그인해 주세요.',
  INVALID_CREDENTIALS: '이메일이나 비밀번호가 맞지 않아요. 다시 확인해 주세요.',
  EMAIL_ALREADY_REGISTERED: '이미 가입한 이메일이에요. 로그인해 내 기록을 이어가세요.',
  VALIDATION_ERROR: '입력한 내용을 한 번 더 확인해 주세요. 글자 수와 이메일 형식도 확인해 주세요.',
  TOO_MANY_ATTEMPTS: '여러 번 시도했어요. 15분 뒤 다시 해주세요.',
  CSRF_INVALID: '로그인 상태를 다시 확인해 주세요. 새로고침 후에도 같으면 다시 로그인해 주세요.',
  AUTH_CONTEXT_CHANGED: '로그인 정보가 바뀌었어요. 다시 로그인해 내 기록을 확인해 주세요.',
  STALE_RESPONSE: '로그인 정보가 바뀌었어요. 다시 로그인해 내 기록을 확인해 주세요.',
  ACCESS_DENIED: '이 작업을 할 수 없어요. 로그인한 계정을 확인해 주세요.',
  RESOURCE_NOT_FOUND: '이 기록을 찾을 수 없어요. 내 기록에서 다시 확인해 주세요.',
  ACCOUNT_NOT_ELIGIBLE: '이 계좌로는 받을 수 없어요. 다른 체험 계좌를 골라 주세요.',
  CONSENT_EXPIRED: '계좌 사용 확인이 필요해요. 체험 계좌를 다시 확인해 주세요.',
  PACK_UNAVAILABLE: '이 팩은 지금 열 수 없어요. 다른 팩을 골라 주세요.',
  PACK_VERSION_CHANGED: '팩 내용이 달라졌어요. 보낼 금액을 다시 확인해 주세요.',
  OPENING_IN_PROGRESS: '결과를 확인 중인 기록이 있어요. 다시 보내지 말고 이전 결과를 확인해 주세요.',
  DAILY_REWARD_LIMIT_REACHED: '오늘의 카드 보상 10회를 모두 이용했어요. 한국 시간 자정 이후 다시 이용해 주세요.',
  BANK_CONSENT_NOT_CONFIRMED:'선택한 계좌의 출금 동의가 확인되지 않았어요. 금융결제원 화면에서 같은 계좌를 골라 다시 동의해 주세요.',
  BANK_LINK_NO_ACCOUNTS: '조회에 동의한 계좌를 찾지 못했어요. 금융결제원의 테스트 정보와 계좌 선택을 확인한 뒤 다시 연결해 주세요.',
  BANK_LINK_PROVIDER_UNAVAILABLE: '금융결제원 인증 결과를 확인하지 못했어요. 테스트 정보와 등록한 콜백 주소를 확인한 뒤 다시 연결해 주세요.',
  BANK_LINK_SESSION_EXPIRED: '계좌 연결 시간이 지났어요. 계좌 연결하기를 눌러 다시 인증해 주세요.',
  BANK_LINK_NOT_CONFIGURED: '계좌 연결 설정을 확인하고 있어요. 잠시 후 다시 확인해 주세요.',
  BANK_LINK_EXPIRED: '계좌 인증 시간이 지났어요. 계좌 연결하기를 눌러 다시 인증해 주세요.',
  BANK_LINK_UNLINK_PENDING: '계좌 연결 해제를 확인하고 있어요. 해제 다시 시도를 눌러 주세요.',
  BANK_LINK_CONFLICT: '이 인증 결과로 계좌를 연결할 수 없어요. 연결 정보를 확인한 뒤 다시 인증해 주세요.',
  BANK_LINK_IDENTITY_CHANGED: '기존 연결을 해제한 뒤 다시 본인 인증해 주세요.',
  BANK_LINK_QUERY_FAILED: '은행 정보를 확인하지 못했어요. 잠시 후 다시 조회해 주세요.',
  BANK_LINK_REFRESH_FAILED: '등록 정보를 다시 확인하지 못했어요. 잠시 후 등록 정보 새로고침을 눌러 주세요.',
  BANK_LINK_CHANGED: '계좌 연결 정보가 바뀌었어요. 현재 목록을 다시 확인해 주세요.',
  BANK_SANDBOX_NOT_CONFIGURED: '은행 이체 테스트 설정을 준비하고 있어요. 체험 계좌로 모의저축은 계속 이용할 수 있어요.',
  BANK_TRANSFER_CONSENT_REQUIRED: '출금 동의가 필요해요. 계좌를 다시 연결하면서 출금에도 동의해 주세요.',
  BANK_SANDBOX_SAME_ACCOUNT: '보낼 계좌와 받을 계좌를 다르게 골라 주세요.',
  BANK_SANDBOX_NOT_PENDING: '현재 테스트 결과를 다시 확인해 주세요.',
  BANK_SANDBOX_EVENT_NOT_ALLOWED: '은행 이체 테스트 결과는 금융결제원 응답으로 확인해요.',
  BANK_REAUTH_REQUIRED: '인증을 갱신하지 못했어요. 계좌 연결하기에서 다시 본인 인증해 주세요.',
  BANK_REGISTRATION_NOT_FOUND: '금융결제원 등록 정보를 찾지 못했어요. 계좌를 다시 연결해 주세요.',
  BANK_RECIPIENT_QUERY_FAILED: '받을 계좌를 확인하지 못했어요. 잠시 후 다시 확인해 주세요.',
  BANK_RECIPIENT_SERVICE_AUTH_FAILED: '금융결제원 테스트 서비스 인증에 실패했어요. 서비스 설정을 확인해야 해요.',
  BANK_RECIPIENT_CONNECTION_FAILED: '계좌 확인 중 금융결제원 연결이 지연됐어요. 잠시 후 다시 확인해 주세요.',
  BANK_RECIPIENT_ACCOUNT_LOOKUP_FAILED: '연결된 계좌 정보를 확인하지 못했어요. 계좌 등록 정보와 인증 상태를 확인해 주세요.',
  BANK_RECIPIENT_BANK_REJECTED: '은행 테스트 API가 수취 확인을 거절했어요. 테스트 등록 정보와 계좌 상태를 확인해야 해요.',
  BANK_RECIPIENT_API_REJECTED: '금융결제원 테스트 API가 수취 확인 요청을 거절했어요. 서비스 권한과 테스트 설정을 확인해야 해요.',
  BANK_RECIPIENT_RESPONSE_INVALID: '수취 확인 응답이 요청한 계좌·금액 또는 응답 형식과 맞지 않아 확인을 중단했어요.',
  IDEMPOTENCY_CONFLICT: '이전에 확인한 내용과 달라요. 새로 보내지 말고 이전 기록을 확인해 주세요.',
  SERVER_UNAVAILABLE: '지금은 연결이 원활하지 않아요. 보낸 기록이 있다면 다시 보내지 말고 결과를 확인해 주세요.',
  MOCK_TEMPORARILY_UNAVAILABLE: '지금은 결과를 확인하기 어려워요. 다시 보내지 말고 잠시 후 기록을 확인해 주세요.',
  LIVE_DISABLED: '체험용 송금만 이용할 수 있어요. 실제 돈을 보낼 수는 없어요.',
  STORAGE_CORRUPT: '이 기기의 체험 기록을 읽지 못했어요. 다시 보내지 말고 기존 기록을 확인해 주세요.',
  STORAGE_UNAVAILABLE: '이 기기의 체험 기록을 읽지 못했어요. 다시 보내지 말고 기존 기록을 확인해 주세요.',
  LOCK_UNAVAILABLE: '이 브라우저에서는 중복 보내기를 막기 어려워요. 다른 브라우저에서 이용해 주세요.',
}
export function userMessage(error: unknown): string {
  const code = error && typeof error === 'object' && 'code' in error ? String(error.code) : ''
  return messages[code] ?? '지금은 내용을 확인하기 어려워요. 보낸 기록이 있다면 다시 보내지 말고 결과를 확인해 주세요.'
}
const labels: Record<string,string> = {
  CREATED:'보내기 준비 중', READY:'준비 중', REQUESTED:'보내는 중', PROCESSING:'도착 확인 중',
  UNKNOWN:'결과 확인 중', DEBIT_ONLY:'출금만 확인됨', FAILED:'보내지 못함',
  TRANSFER_SUCCEEDED:'카드를 담는 중', SUCCEEDED:'도착 확인됨', GRANTED:'카드 준비 완료',
  REVEALED:'카드 확인 완료', REVERSED:'되돌려짐', ACTIVE:'내 컬렉션에 보관 중', REVOKED:'되돌림으로 제외됨', NONE:'카드 없음',
}
export function statusText(status: string | undefined) { return labels[status ?? ''] ?? '결과 확인 중' }
export function accountMessage(reason: string | undefined) {
  return reason?.includes('동의') ? '이 체험 계좌는 사용 확인이 필요해요. 다른 계좌를 골라 주세요.' : '받을 수 있는지 확인되지 않은 체험 계좌예요. 다른 계좌를 골라 주세요.'
}

export function transferDisplayKey(transferStatus:string, openingStatus?:string){
 return ['DEBIT_ONLY','FAILED','REVERSED'].includes(transferStatus)?transferStatus:openingStatus??transferStatus
}