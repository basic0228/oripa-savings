> 기록 보존: 이 문서는 회원 인증 도입 전 상태입니다. 현재 SERVER 모드의 로그인·데이터 소유권·실행 방법은 [회원 기능 v1.0](auth-local-v1_2026-10-27.md), [회원 검증 기록](auth-verification_2026-10-27.md)을 기준으로 합니다. 아래 고정 데모 사용자/헤더 설명은 현재 로그인 방법이 아닙니다.

# 로컬 Mock API 구현 계약 v0.2

2026-10-27. 승인 후 실제 PostgreSQL12개·실제 UI8개·재시작4개 검증을 완료했다. 최신 실행/결과는 local-backend-v2_2026-10-27.md 및 postgres-validation_2026-10-27.md를 따른다. 기존 r2.0과 다른 개발 전용 경계는 아래에 명시했다.

공통 경로 `/api/v1`, JSON UTF-8. 성공/오류 응답에 `meta:{mode:'MOCK',realMoneyMoved:false,requestId:UUID}`를 넣는다. 오류는 `error:{code,message,retryable,nextAction,openingId?}`다. 원문 SQL·예외·암호는 노출하지 않는다. 미정의 body 필드는 400이다. 금액·사용자·추첨 결과는 생성 요청으로 받지 않는다.

| 경로 | 구현 동작 |
|---|---|
| GET /mock/health | 실제 current_database/current_user 조회 후 UP·database·databaseRole. loopback 검사 적용 |
| POST /mock/session | `{}`. 고정 합성 사용자 안내. 실제 로그인 아님 |
| GET /packs | amountMin/amountMax/limit/cursor. data.items/nextCursor |
| GET /packs/{id} | 팩·버전·금액·후보·weights/weightTotal/probability·자체 도안 권리 상태 |
| GET /me/accounts | DB의 사전 등록 가상 계좌만 조회 |
| POST /me/accounts | `{fixtureAccountId,role}`. 합성 계좌 역할 확인 및 30일 Mock 동의 재연결 |
| GET /packs/{id}/transfer-preview | sourceAccountId/targetAccountId. 거래 생성 없는 확인 |
| POST /openings | 다섯 UUID 필드. 신규202, 동일 요청200, 다른 payload409 |
| GET /openings/{id} | 읽기 전용 현재 opening/transfer/grant와 r2 상태 필드 |
| GET /openings/{id}/result | 미지급202 상태, 지급200 고정 grant, 환입은 REVOKED |
| POST /openings/{id}/revealed | `{}`. 확인 시각만 기록. 반복으로 재추첨/송금하지 않음 |
| GET /me/transfers | month/status/cursor/limit. items/nextCursor 및 서버 mockTotalKrw/mockMonthTotalKrw |
| GET /me/collection | packId/rarity/cursor/limit. ACTIVE 카드별 count/quantity 집계 |
| POST /mock/scenario | `{fixtureEventCode}`. 다음 생성 거래의 서버 시험 시나리오 |
| POST /mock/openings/{id}/events | SUCCESS/INSUFFICIENT_FUNDS/RECIPIENT_REJECTED/DEBIT_ONLY/RETURNED |
| GET /mock/openings/{id}/diagnostics | 본인 합성 거래의 row 수·Mock submit 수. 검수 전용 |

리스트 limit 기본20, 최대100이며 cursor는 opaque Base64url이다. 계좌 목록은 fixture 전체를 반환한다. 생성 요청은 아래 다섯 UUID만 받는다:

```json
{"packId":"UUID","packVersionId":"UUID","sourceAccountId":"UUID","targetAccountId":"UUID","clientRequestId":"UUID"}
```

서버가 사용자와 금액을 정한다. 동일 사용자·키·동일 canonical payload는 기존 opening을 반환한다. 같은 키의 다른 payload는 IDEMPOTENCY_CONFLICT다. 재요청 시 provider 키가 바뀌지 않는다. 미확정 금융 거래는 OPENING_IN_PROGRESS로 막고 기존 openingId를 반환한다. UNKNOWN/DEBIT_ONLY에서 새 출금하지 않으며 DEBIT_ONLY를 FAILED로 확정하지 않는다.

생성/상태 응답 data는 r2 `openingId/openingStatus/transferStatus/amountKrw/receiptConfirmed/grantStatus/nextAction/failureCode?`에 기존 Vue용 `opening/transfer/grant?`를 함께 제공한다. 내부 provider 키·canonical hash는 서버 응답에서 제외한다. CREATED/READY는 서버 원장 저장 직후 상태다.

health 외 모든 엔드포인트에 `X-Oripa-Demo: local-only`가 필요하다. loopback 원격 주소·Host·Origin을 검사한다. 고정 합성 사용자 외 행은 404다. 이 헤더는 비밀 인증 토큰이 아니며 이 경계는 실제 사용자 인증을 대신하지 않는다. 모든 금융 화면에 Mock 고지를 유지한다.

시험 시나리오: SUCCESS, INSUFFICIENT_FUNDS, RECIPIENT_REJECTED, TIMEOUT_THEN_SUCCESS, DEBIT_ONLY, GRANT_WRITE_FAILURE, UNKNOWN. UNKNOWN은 자동 종결하지 않는 추가 fixture다. TIMEOUT_THEN_SUCCESS는 같은 키의 재조회로 해결한다. GRANT_WRITE_FAILURE는 draw 저장 후 한 번 지급을 지연시킨다. 이 둘은 생성 전 `/mock/scenario`로 지정하며 이미 생성된 거래의 `/events`에서 바꾸는 기능은 없다. r2의 모든 이벤트 주입 완료로 표시하면 안 된다.

오류는 r2의 VALIDATION_ERROR/AUTH_REQUIRED/RESOURCE_NOT_FOUND/IDEMPOTENCY_CONFLICT/PACK_VERSION_CHANGED/OPENING_IN_PROGRESS/ACCOUNT_NOT_ELIGIBLE/CONSENT_EXPIRED/PACK_UNAVAILABLE/MOCK_TEMPORARILY_UNAVAILABLE와 개발 경계용 LOCAL_ONLY/INVALID_FIXTURE_EVENT/INTERNAL_ERROR를 사용한다. LIVE는 요청 처리보다 앞선 기동 검사에서 거부한다.

내역 월 필터는 생성 시각, 성공 원금의 월 합계는 확정 수취 시각을 사용한다. 월 경계는 Asia/Seoul에서 UTC로 변환한다. 환입·실패·미확정 원금은 합계에서 제외한다. 대표 전체/현재 월 합계는 API 계산값이며 과거 월 화면은 서버 이력을 받아 표시용 합계를 계산한다.

워커 기본값: 주기400ms, 첫 조회1500ms, 지급 시험 재시도3000ms, lease30초. 실제 금융사 SLA가 아니다. 미확정 거래는 최대5분 간격으로 계속 조회하고 DEBIT_ONLY 케이스를 남긴다. r2의 15분 UNKNOWN 자동 케이스·운영 알림 책임 체계는 추가 보완 대상이다.

추가 보완: 초기 API 로딩·빈 목록을 방어하고, 명확한 사전 거부 요청은 서버용 캐시만 정리한다.503 등 접수 불명확 응답은 같은 키를 유지하며, OPENING_IN_PROGRESS는 기존 거래를 조회한다. 검증 범위는 backend-validation_2026-10-27.md를 따른다.
