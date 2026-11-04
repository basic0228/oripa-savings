# ORIPA 모의 송금 MVP 개발 인계

기준 버전: 2.0 / 2026-10-23. 이 문서는 전달받은 구현 계약이다. 현재 코드가 이 계약을 모두 구현·검증했다는 뜻이 아니다. 별도 최신 정합성 결정은 마지막 절에 보존한다.

## 구현 경계

사용자가 승인한 방향은 문서 최신화와 추천한 모의 송금 MVP다. 이번 구현은 FREE의 `팩 선택 → 가상 계좌 연결 → 모의 송금 확인 → 모의 수취 성공 → 카드 한 장 지급 → 컬렉션·모의 저축 내역`이다. 실제 돈, 은행 계좌번호, 본인 인증정보, 금융 API 키, 결제정보를 입력·저장·전송하지 않는다. 각 금융 화면에 `모의 송금 · 실제 돈이 이동하지 않습니다`를 표시하고 합계를 `모의 저축액`으로 부른다.

- `FINANCE_PROVIDER=MOCK`, `ALLOW_LIVE_TRANSFERS=false`만 지원한다. LIVE/실제 금융 URL 설정은 시작 단계에서 거부한다. `SANDBOX`를 곧바로 LIVE로 승격하는 코드도 만들지 않는다.
- 단계 1은 브라우저 UI 데모일 수 있다. 브라우저 저장은 테스트 기기 안의 시연 데이터이며 서버 인증·DB 트랜잭션·서버 멱등성 검증을 대신하지 않는다. UI 데모와 서버 포함 Mock MVP의 완료 여부를 별도로 보고한다.
- 원래 19개 논리 테이블과 화면 SC-01~SC-12/AD-01 식별자를 보존한다. 이번 물리 설계 후보는 재시작 안전성을 위한 `provider_outbox`, 재지급 시 동일 추첨 보장을 위한 `card_draw_result`를 추가한다.
- 중복 카드는 이번 MVP에서 `×N`으로만 집계한다. 사용자 희망인 `몬스터볼`·`홀로그램` 전환은 후속 단계로 보존한다. 이름을 다른 재화로 임의 교체하지 않는다. 전환 비율·사용처·소모·환입 정책·상표/이미지 권리는 아직 확정하지 않았다.
- PLUS 구독, 유료 결제·테마 판매, 프리미엄 확률·보장 보상, 자동저축, 실제 전체 잔액 조회는 이번 구현에서 제외한다. 9/30 수익화 기획은 폐기하지 않고 후속 설계로 유지한다.

## API 공통 계약

경로는 `/api/v1`, JSON UTF-8, 금액은 양의 정수 KRW, 시각은 UTC RFC3339이다. 월별 합계는 Asia/Seoul 경계를 UTC로 변환해 계산한다. 사용자 ID는 인증 문맥에서만 읽는다. Mock 세션은 임의의 가상 사용자 ID를 서버가 발급하는 개발 전용 세션이며 실사용자 본인 인증이 아니다. ID는 UUID 문자열이다. 비동기 상태변경의 권위는 서버이며 클라이언트가 SUCCESS를 지정할 수 없다.

모든 성공 응답은 `meta: {mode: "MOCK", realMoneyMoved: false, requestId: "UUID"}`를 포함한다. 오류도 같은 meta와 `error: {code, message, retryable, nextAction, openingId?}`를 반환한다. 사용자에게 내부 예외·원문 금융 응답·비밀값을 노출하지 않는다. 다른 사용자 소유 opening/account는 존재 여부를 숨겨 404로 응답한다. 리스트 `limit` 기본 20, 최대 100과 opaque `cursor`를 사용한다.

### 필요한 엔드포인트

| 메서드와 경로 | 요청 | 응답 또는 동작 |
| --- | --- | --- |
| POST /mock/session | 빈 객체 | 가상 사용자 세션을 발급. Mock 빌드 외 미노출 |
| GET /packs | amountMin?, amountMax?, cursor?, limit? | 운영 중 mock 팩, 정확한 amountKrw, 버전, 시험용 확률 |
| GET /packs/{packId} | 없음 | 팩 버전·금액·카드 후보·weights·총합·계산된 probability, 자산 권리 상태 |
| GET /me/accounts | 없음 | 가상 계좌와 역할·accountType·depositCapability·동의상태 |
| POST /me/accounts | fixtureAccountId, role | 사전 등록된 가상 계좌만 연결. 임의 실계좌번호 입력 필드 없음 |
| GET /packs/{packId}/transfer-preview | sourceAccountId, targetAccountId | packVersionId, amountKrw, 가상 계좌 마스킹, eligibility, blockers. 거래 쓰기 없음 |
| POST /openings | 아래 계약 | 최초 생성 202. 같은 키·같은 payload 재호출 200과 기존 상태. 실제 provider 중복 호출 금지 |
| GET /openings/{openingId} | 없음 | openingStatus, transferStatus, amountKrw, receiptConfirmed, grantStatus, failureCode?, nextAction |
| GET /openings/{openingId}/result | 없음 | 지급 완료 200와 고정 결과. 미지급 202와 현재 상태. 환입 결과는 REVOKED 표시 |
| POST /openings/{openingId}/revealed | 빈 객체 | 결과 확인 시각만 기록. 재호출 200, 추첨/송금 없음 |
| GET /me/transfers | month? YYYY-MM, status?, cursor?, limit? | 건별 내역과 mock 합계. 실패·미확정·환입 합계 제외 |
| GET /me/collection | packId?, rarity?, cursor?, limit? | ACTIVE grant를 카드별 집계한 quantity |
| POST /mock/openings/{openingId}/events | fixtureEventCode | 개발 전용 상태 주입. 대상 소유/역할 확인·감사. 운영 빌드 미노출 |

`fixtureEventCode`는 SUCCESS, INSUFFICIENT_FUNDS, RECIPIENT_REJECTED, TIMEOUT_THEN_SUCCESS, DEBIT_ONLY, RETURNED, GRANT_WRITE_FAILURE 중 허용된 값만 사용한다. 테스트 이벤트는 실제 provider 사실을 가장하지 않는다.

### 생성 요청과 응답 예시

```json
{
  "packId": "11111111-1111-4111-8111-111111111111",
  "packVersionId": "22222222-2222-4222-8222-222222222222",
  "sourceAccountId": "33333333-3333-4333-8333-333333333333",
  "targetAccountId": "44444444-4444-4444-8444-444444444444",
  "clientRequestId": "55555555-5555-4555-8555-555555555555"
}
```

```json
{
  "data": {
    "openingId": "66666666-6666-4666-8666-666666666666",
    "openingStatus": "CREATED",
    "transferStatus": "READY",
    "amountKrw": 1000,
    "receiptConfirmed": false,
    "grantStatus": "NONE",
    "nextAction": "POLL_STATUS"
  },
  "meta": {"mode": "MOCK", "realMoneyMoved": false, "requestId": "77777777-7777-4777-8777-777777777777"}
}
```

클라이언트는 amountKrw/userId/추첨 결과를 생성 요청에 지정하지 않는다. 알 수 없는 필드는 400으로 거부한다. 예시 1,000원은 KRW 시험 데이터이며 실제 상품 금액 확정이 아니다.

## 오류와 재시도

| HTTP | code | nextAction | 처리 |
| --- | --- | --- | --- |
| 400 | VALIDATION_ERROR | CORRECT_INPUT | UUID/금액 범위/미정의 항목 등 계약 위반. 거래 미생성 |
| 401 | AUTH_REQUIRED | SIGN_IN | Mock 세션 만료 후 다시 연결하고 기존 거래 확인 |
| 404 | RESOURCE_NOT_FOUND | BACK_TO_LIST | 대상 없음 또는 다른 사용자 소유 |
| 409 | IDEMPOTENCY_CONFLICT | USE_ORIGINAL_REQUEST | 같은 clientRequestId에 다른 payload. 신규 출금 없음 |
| 409 | PACK_VERSION_CHANGED | REFRESH_PREVIEW | 확인 시점과 버전/금액 변경. 새 preview를 사용자가 다시 확인 |
| 409 | OPENING_IN_PROGRESS | VIEW_EXISTING_OPENING | 같은 사용자에게 진행 중 송금 존재. 기존 상태 조회 |
| 422 | ACCOUNT_NOT_ELIGIBLE | CHANGE_ACCOUNT | 본인/역할/상품/수취능력 부적합 또는 UNKNOWN |
| 422 | CONSENT_EXPIRED | RECONNECT_ACCOUNT | 동의 재연결. 자동 재송금 없음 |
| 422 | PACK_UNAVAILABLE | BACK_TO_PACK | 비공개/종료/권리 미승인/후보 없음 |
| 503 | MOCK_TEMPORARILY_UNAVAILABLE | RETRY_SAME_REQUEST | 접수 전 실패는 같은 키로 재확인. 접수 후에는 opening 조회 |
| 503 | LIVE_DISABLED | NONE | Mock 이외 자금 이동 거부 |

사용자 문구는 한국어이며 code/nextAction은 위 영문 대문자로 고정한다. 타임아웃 자체를 FAILED로 취급하지 않는다. 접수 여부가 불명확하면 같은 키로 확인하고 결과가 확정되기 전 다른 출금을 만들지 않는다.

## 멱등성과 복구

1. 프런트는 슬라이더 1회 완료에 clientRequestId 하나를 만들고 완료 여부가 불명확한 동안 보존한다. preview 조회·중간 해제는 키/거래를 생성하지 않아도 된다.
2. 서버는 사용자·키를 유일하게 저장하고 pack/version/source/target을 canonical JSON으로 정규화한 SHA-256을 보존한다. 같은 키의 다른 내용은 409. 키는 거래 이력과 함께 보존하며 임의 TTL 삭제로 재출금을 허용하지 않는다.
3. 짧은 DB 트랜잭션으로 팩·계좌·동의·수취능력을 재검증하고 opening+transfer+SUBMIT outbox를 기록한다. 원장 저장 후 외부 호출이 유실되는 빈틈은 outbox로 복구한다. provider 호출을 DB 트랜잭션 안에서 장시간 대기하지 않는다.
4. 워커는 lease/행 잠금으로 outbox를 단독 처리한다. 외부 키는 재시도 중 절대 바꾸지 않는다. 요청 수락 여부가 불명확하면 SUBMIT을 반복하기 전에 provider.lookup을 한다. UNKNOWN/DEBIT_ONLY에는 STATUS_QUERY만 허용한다. Mock provider는 같은 키를 같은 가상 거래에 수렴시킨다. 실제 사업자가 같은 보장을 제공한다고 가정하지 않는다.
5. provider 이벤트는 제공자 범위 eventId 또는 안정적인 eventDedupKey로 중복 제거한다. 상태 버전/행 잠금과 허용 전이표로 과거 이벤트가 SUCCEEDED/REVERSED를 PROCESSING으로 되돌리지 못하게 한다. 모순되는 확정 이벤트는 자동 덮어쓰기 대신 reconciliation_case로 보낸다.
6. 수취 성공 확인 뒤 `card_draw_result`에 후보와 이름·희귀도·이미지·규칙버전 스냅샷을 한 번 고정한다. 지급 실패 시 이 결과를 재사용해 card_grant를 만들며 재추첨하지 않는다. 카드 추첨 또는 지급 전 환입 상태를 다시 확인한다.
7. 환입 확정은 transfer/opening REVERSED, grant REVOKED를 한 트랜잭션에 반영하고 모의 합계·활성 컬렉션에서 제외한다. 이전 draw/grant/event는 삭제하지 않는다.

## 상태 전이

| 대상 | 허용되는 핵심 전이 | 카드와 합계 |
| --- | --- | --- |
| opening | CREATED → REQUESTED → PROCESSING → TRANSFER_SUCCEEDED → GRANTED → REVEALED | TRANSFER_SUCCEEDED부터 수취성공 원금 집계; GRANTED부터 카드 노출 |
| opening | CREATED/REQUESTED/PROCESSING → UNKNOWN; UNKNOWN → TRANSFER_SUCCEEDED 또는 FAILED | 미확정은 카드/합계 없음 |
| transfer | READY → REQUESTED → PROCESSING → SUCCEEDED | SUCCEEDED는 목적지 수취 확정만 의미 |
| transfer | REQUESTED/PROCESSING → UNKNOWN 또는 DEBIT_ONLY | 출금만 성공은 성공 저축 아님; STATUS_QUERY/대사만 |
| transfer | UNKNOWN/DEBIT_ONLY → SUCCEEDED 또는 FAILED/REVERSED | DEBIT_ONLY의 FAILED는 최종 자금 정리 증거가 있을 때만; 그 전 DEBIT_ONLY 유지 (최신 정정: 직접 FAILED 금지) |
| opening/transfer | 수취 성공 후 최종 환입 → REVERSED | 합계 제외, 카드 REVOKED. REVERSED는 종결 상태 |
| card_grant | ACTIVE → REVOKED | 환입 제외 후 남은 ACTIVE만 ×수량 |

위 전이는 단순 요약이다. 직접 확정 성공 응답처럼 REQUESTED→SUCCEEDED가 필요한 provider 흐름은 수취증거를 조건으로 허용한다. 그 외 빠진 전이를 개발자가 임의 허용하지 말고 테스트와 전이표에 함께 추가한다. timeout/재조회/중복콜백은 새 금융 거래가 아니다. 실패 확정 후 새로 시도하려면 새 clientRequestId와 opening을 만든다.

Mock용 제안 기본값: UI 상태조회 2초, 30초 후 SC-12 미확정 안내; 백그라운드 대사 5/15/30/60초 간격 후 최대 5분 간격으로 상태조회, 15분 미해결 시 OPEN 케이스. 이 숫자는 시험 편의 기본값이고 금융사 SLA나 종결 판정 시간이 아니다. 15분 후에도 FAILED로 자동 확정하거나 재출금하지 않는다. 설정값·시계 주입으로 빠른 자동 테스트가 가능해야 한다.

## 계좌와 금융 어댑터

`accountType`(예적금 등 분류)와 `depositCapability: ELIGIBLE | INELIGIBLE | UNKNOWN`(외부 추가 납입 가능성)은 별개다. 계좌가 조회되거나 예적금으로 분류된다고 송금 가능하다고 판정하지 않는다. Mock fixture만 의도적으로 ELIGIBLE을 줄 수 있다. 실제 적금은 검증 전 UNKNOWN이며 차단한다.

`FinanceProvider`는 verifyAccount, submitTransfer, lookupTransfer, normalizeEvent를 갖는다. 검증 결과에 ownerVerified, accountType, depositCapability, validUntil, reasonCode를 분리한다. 이체 입력은 내부 transferId·고정 providerIdempotencyKey·두 providerAccountRef·amountKrw이며 결과는 providerTransferRef·normalizedStatus·receiptConfirmedAt?·eventDedupKey·failureCode?다. 실제 토큰/계좌 원문은 인터페이스 사용자 응답에 노출하지 않는다.

현재 구현은 Mock만 제공한다. 다음 샌드박스 검토 1순위는 금융결제원 KFTC이다. 공개 개발문서와 개발 가입 경로가 있지만 운영 이체는 별도 이용기관 승인·계약·자금 경로 확인이 필요하다. 가입, 키 발급, 은행 API 호출, 실계좌 소액 수취 검증은 이번 작업에서 하지 않았다. 테스트 무상 조건과 운영 단가도 확인 전이다.

## 수용 검증

### 2026-11-03 추가: 계좌 연결·관리 1차

사용자가 승인한 1차 범위는 계좌 연결 흐름·목록·선택·해제의 설계와 구현이다. 2026-11-03 사용자가 금융결제원 개발자사이트의 오픈뱅킹 신청, 키 발급과 콜백 등록 완료를 알렸다. 키의 실제 값은 전달받거나 읽지 않았다. 사용자 계좌 연결 흐름에는 아직 금융결제원 Gateway를 연결하지 않았으며 `UnconfiguredBankLinkGateway`가 기본이다. 이 상태에서는 실계좌가 연결된 것처럼 표시하지 않고 ‘준비 중’ 화면을 제공한다. 2026-11-04에 추가한 독립 API 패키지의 구현 범위와 미확인 규격은 아래에 구분한다.

- `/accounts/linked`: 내 기록의 ‘계좌 연결·관리’. 기존 `/accounts` 체험 계좌와 별도이며 선택한 실계좌를 모의 송금에 사용하지 않는다. 기본 선택은 조회용 계좌1개다.
- `GET /api/v1/me/bank-links`: 제공 가능 여부·마스킹된 계좌·선택 상태. 미설정이면 실제 계좌 저장소를 조회하지 않고 `available=false`를 반환한다.
- `POST /api/v1/me/bank-links/start`: 로그인·CSRF 검증 후10분짜리 인증 요청 생성. 회원·로그인 세션·인증 버전과 연결한다.
- `GET /api/v1/bank-links/callback`: 일회용 state를 검증하고 인증 코드를 암호화한 뒤5분 이내의 완료 ticket만 앱에 전달한다. 로그인 쿠키의 SameSite=Strict를 완화하지 않는다.
- `POST /api/v1/me/bank-links/complete`: 원래 회원·세션·인증 버전으로 ticket을1회 소비한 후 연동 업체 결과를 저장한다. 동시 요청·만료·비밀번호 변경·해제와 경합하면 재사용하지 않는다.
- `POST /api/v1/me/bank-links/selection`: 자신의 ACTIVE 계좌 선택 또는 `accountId=null`로 선택 해제.
- `POST /api/v1/me/bank-links/{id}/unlink`: 선택 상태를 먼저 해제하고 REVOKING으로 잠근 후 연동 업체의 해제를 요청한다. 실패 시 재시도 가능하며 같은 계좌ID를 해제 작업 키로 사용한다. 마지막 계좌가 해제되면 인증정보 암호문도 제거한다.

인증 코드·연동 자격정보·업체 계좌 참조는 `ORIPA_BANK_LINK_KEY`의32바이트 키로 AES-256-GCM 암호화한다. 회원ID·레코드ID·용도를 추가 인증 데이터로 묶는다. 브라우저 응답이나 localStorage에는 토큰·업체 계좌 참조·계좌 원문을 저장하지 않는다. 만료된 인증 코드와 완료 ticket은 주기적으로 비운다. 신규 테이블은 `bank_link_profile/connection/account/intent`이며 기존 모의 계좌·원장과 별개다.

마이그레이션은 로컬 V14와 공개 V17을 준비했다. 공개 환경의 Flyway target은16을 유지하므로 이 기반 코드를 배포하더라도 운영 DB에 V17을 적용하거나 실계좌 기능을 활성화하지 않는다. 연동부 구현·검증 시 별도로 승격한다. 테스트 전용 Gateway는 정확한 로컬 `oripa_mock_test` DB에서만 허용한다.

검증: 독립 PostgreSQL17 테스트 클러스터에서 계좌·암호화·기존 기동 경계23개 검사 통과. UI는 연결 후 복귀·ticket 제거·목록·선택·확인 후 해제·오류/재시도·320/390/1280px 배치를 합성 API로 검증했다. 실제 은행 인증·API 호출·계좌 연결·실제 송금은 실행하지 않았다.

다음 준비: 로그인 후 공식 상세 명세(사용자인증·토큰 발급/갱신·사용자정보 및 등록계좌 조회·계좌등록해지) 확보, 서버 비밀변수 등록, 테스트용 읽기 전용 인증 범위와 계좌별 해제 규격의 어댑터 구현·검증. 사용자가 등록 완료했다고 알린 콜백 주소는 `https://oripa-app-production.up.railway.app/api/v1/bank-links/callback`이다. 현재 단계에서 API 키나 비밀번호를 채팅에 전달하지 않는다.

2026-11-04 공개 안내 확인: 사용자도 ‘문서’ 메뉴에 접근하지 못해 공개 `/dev/openapi/open-banking/oauth` 안내를 기준으로 조사했다. OAuth 안내는 Authorization Code 방식, 계좌등록 페이지 이용, 핀테크이용번호의 역할을 설명한다. `/dev/openapi/open-banking/mgrapi`는 사용자정보조회·계좌해지를 소개하고 상세 규격은 ‘자료실의 API 명세서’에서 확인하도록 안내한다. 공개 HTML에 토큰 발급/갱신·사용자정보조회·계좌해지의 전체 요청/응답 규격은 없으므로 이 안내만으로 HTTP 어댑터 구현·검증이 완료됐다고 보지 않는다. 문서 메뉴와 별도로 공식 `지원 → 자료실`의 명세서 접근 가능 여부를 확인할 수 있다. 현재 연결·목록·선택·해제에는 OAuth 인증과 관리API가 우선이며, 잔액·거래내역 조회와 실제 입금·출금 이체는 후속 범위다.

사용자가 같은 공개 메뉴의 입금이체 요청 명세표를 보여 주어 `/dev/openapi/open-banking/deposit`의 HTTP URL, 필수 항목, 요청·응답 예제를 직접 확인했다. 공개 페이지에 있는 명세표는 공식 구현 근거로 활용할 수 있으며 페이지별 공개 범위가 다르다. 입금이체 표를 인증·토큰·등록계좌 조회·등록해지 규격으로 대체하지 않는다. 공개 표는 개발 쪽에서 직접 읽고, 사용자에게 전체 페이지 캡처나 접근할 수 없는 문서 PDF를 반복 요청하지 않는다.

키 변수명은 `ORIPA_KFTC_CLIENT_ID`, `ORIPA_KFTC_CLIENT_SECRET`이다. Railway `oripa-savings / production / oripa-app / Variables`에 사용자가 직접 등록하며 Client Secret은 Seal로 보호한다. 신규 패키지는 설정값을 읽지만 키 등록만으로 은행 연결이나 외부 요청이 활성화되지 않는다. 확인 시 변수 이름만 조회한다. `ORIPA_BANK_LINK_KEY`는 API 키와 별개의 저장 암호화 키이므로 계좌 Gateway·마이그레이션 활성화 단계에서 별도로 준비한다. 기존 이체 차단 설정이나 DB target은 키 등록 때문에 변경하지 않는다.

사용자 사전 준비: 개발자사이트 회원가입·본인 인증, 사업자 등록 여부(없음/개인사업자/법인), 시험할 은행1~2곳과 계좌 종류. 계좌번호·인증서·비밀번호는 전달하지 않는다. API 발급 화면에서는 필요한 항목의 이름만 공유하고 실제 키는 후속 보안 설정으로 등록한다. 서비스 소개와 콜백 주소는 개발 쪽에서 준비한다. 도메인 구매는 공개 전에 진행하되 임시 주소의 테스트 등록 가능 여부를 먼저 확인한다. 개발 테스트와 실제 서비스 이용신청·계약은 별도 단계이며 서비스별 자격·요구서류는 공식 안내로 확인한다.

공식 근거: [이용절차](https://openapi.kftc.or.kr/intro/useProcedure), [OAuth 인증](https://developers.kftc.or.kr/dev/openapi/open-banking/oauth), [관리 API 안내](https://developers.kftc.or.kr/dev/openapi/open-banking/mgrapi).

### 2026-11-04 추가: 금융결제원 API별 Java 패키지

사용자의 ‘각각 금융결제원 API 관련 패키지를 만들어 구현’ 요청에 따라 현재 계좌 연동·저축 흐름에 필요한 API를 `backend/src/main/java/local/oripa/kftc/` 아래에 분리했다. 카드·보험·대출 등 별도 상품 API 전체를 구현한 것은 아니다. 신규 HTTP 컨트롤러, 계좌 서비스의 Gateway 선택, DB 승격, 운영 환경변수 변경, 외부 은행 호출은 추가하지 않았다.

| 패키지 | 구현 및 현재 실행 범위 |
|---|---|
| `auth` | RFC6749 기준 읽기 권한 인가 URL 준비·콜백/state 검증. 금융결제원 전용 필수 필드 확인 전 실제 인가 실행은 `SPECIFICATION_REQUIRED`로 차단한다. |
| `token` | 인증 코드 교환·갱신 요청 준비, Bearer 응답·만료 시간·토큰 마스킹 처리. 표준 코덱이며 업체 전용 규격이 확인되기 전 전송하지 않는다. |
| `account` | 정규화한 계좌 모델과 목록 API 경계. 공개 관리 안내에 없는 경로·필드를 추정하지 않고 목록 호출을 차단한다. |
| `unlink` | 계좌별 해제 API 경계. 규격 미확인 시 해제 성공을 반환하지 않는다. |
| `balance` | 공개된 핀테크이용번호 잔액조회 요청·응답. 거래번호·계좌 참조가 요청과 일치하는지 확인하고 금액을 정수로 처리한다. |
| `transaction` | 공개 거래내역 조회, 날짜/시간 구분·방향·정렬·추적정보, 최대25건과 다음 페이지 처리. 자동 전체 페이지 조회나 재시도는 하지 않는다. |
| `deposit` | 공개 핀테크이용번호 입금이체의 필수 필드, SHA512 암호문구 형식, 요청1건, 응답과 요청의 거래번호·계좌·금액 일치 검사. 실행은 항상 `TRANSFER_DISABLED`. |
| `withdraw` | 공개 핀테크이용번호 출금이체의 필수 필드와 응답 일치 검사. 실행은 항상 `TRANSFER_DISABLED`. |
| `common/config/http/transfer` | 비밀값 마스킹, 입력 검증, 설정/Bean 구성, 공통 자료형, 제한된 HTTP 통신. |

기본 설정은 `ORIPA_KFTC_ENVIRONMENT=DISABLED`, `ORIPA_KFTC_SANDBOX_QUERIES_ENABLED=false`다. 내부 조회 클라이언트를 명시적으로 시험할 때만 `SANDBOX`와 조회 활성화, 두 키를 함께 지정한다. HTTP 호스트는 `https://testapi.openbanking.or.kr`로 고정되어 있고 운영 금융 호스트는 선택할 수 없다. 미확인 계약과 이체는 설정으로 우회 활성화할 수 없다. 이 스위치는 기존 모의 송금 제공자나 계좌 화면을 활성화하지 않는다.

HTTP는 연결5초·전체 응답10초 제한, 최대256KiB 응답, JSON만 허용, 리다이렉트·자동 재시도 없음, 허용된 조회 필드만 전송한다. 요청 본문·토큰·계좌·업체 메시지를 예외나 로그로 내보내지 않는다. 요청 데이터는 중첩 목록까지 불변이며 이체 거래번호는 호출자가 제공한 값을 유지한다. DTO의 이체 응답 검사는 원장 확정이나 카드 보상 지급이 아니다. 나중에 앱에서 조회 API를 사용할 때에도 회원 소유권 확인과 암호화된 자격정보 조회를 기존 계좌 서비스에서 수행해야 한다.

공개 근거: [잔액조회](https://developers.kftc.or.kr/dev/openapi/open-banking/balance), [거래내역조회](https://developers.kftc.or.kr/dev/openapi/open-banking/transaction), [입금이체](https://developers.kftc.or.kr/dev/openapi/open-banking/deposit), [출금이체](https://developers.kftc.or.kr/dev/openapi/open-banking/withdraw), [OAuth2 표준](https://www.rfc-editor.org/rfc/rfc6749.html). 공개 표와 예제의 `print_content/printed_content`, 건수 필드 뒤 공백 등 차이는 표의 정식 필드명을 기준으로 구현했다. 테스트는 합성 응답과 테스트 전용 DB만 사용하며 실제 키·은행 계좌로 연결 성공을 확인했다는 뜻이 아니다.

검증 결과: 신규 패키지29개와 기존 계좌·암호화·기동 경계23개, 총52개 통과(실패·오류·건너뜀0). 전용 PostgreSQL17 테스트 클러스터를 사용한 Spring 전체 기동과 회원별 연결/해제 회귀 검사를 포함한다. 검사 후 작업 소유 테스트 DB 프로세스를 종료했다. 단위 검사 명령은 `mvn -f backend/pom.xml '-Dtest=Kftc*Test' test`다. 후속 운영 배포 요청으로 커밋 `c2886f2`를 배포했고 Railway 배포 `4efc6415-8cc0-471d-8035-87baeb650a38`의 SUCCESS, 기존 화면·공개 상태·접근 제한을 확인했다. 실계좌 연결과 이체는 비활성 상태를 유지했다.

### 2026-11-04 추가: 기획 화면·계좌 서비스·API 패키지 연결

사용자의 ‘배포 후 기획 내용과 API 기능을 연결’ 요청으로 계좌 기능의 호출 경로를 연결했다. 실제 사용 가능한 금융결제원 계약이 확보됐다는 뜻은 아니다. 새 코드의 기본값은 연결·조회 비활성이고 운영 DB target16과 모의 송금 제공자는 그대로다.

| 기획 기능 | 연결한 코드와 동작 |
|---|---|
| 계좌 연결 | 기존 완료 ticket·회원/세션 확인 → `KftcBankLinkGateway` → 인증·토큰·정규화 계좌 Profile 모듈. 네 관리 계약이 코드상 확인되지 않으면 설정만으로 활성화할 수 없다. |
| 계좌 목록·기본 선택 | 기존 회원별 저장·선택을 유지하고 `queriesAvailable`을 별도 제공한다. 연결됐다는 이유로 이체나 입금 적격으로 바꾸지 않는다. |
| 잔액 확인 | 선택한 계좌에서 명시적으로 누를 때만 `POST /api/v1/me/bank-links/{id}/balance` → 소유권/ACTIVE/회원 인증 버전 확인 → 저장된 자격정보 복호화 → 잔액 API. |
| 거래내역 | 기간·입출금 구분과 `POST /api/v1/me/bank-links/{id}/transactions`. 최대93일은 앱의 정책이며, 25건씩 다음 페이지를 명시적으로 요청한다. |
| 연결 해제 | 기존 REVOKING·실패 재시도 흐름 → KFTC 해제 모듈. 조회 중 연결/인증정보가 바뀌면 받은 결과를 폐기한다. |
| 저축·카드 보상 | 조회 금액은 원장·모의 저축 합계·보상에 반영하지 않는다. 연결 계좌 UUID를 모의 송금 계좌로 제출해도 차단한다. 실제 지급 연동은 입금 적격과 이체 확정·미확정 복구 규격 확인이 남았다. |

`BankLinkInquiryService`는 요청에서 받은 앱 계좌 UUID만 사용하고, 업체 계좌 참조·Access Token을 브라우저에서 받지 않는다. 업체 호출 전과 후에 회원·계좌·연결 상태·인증 버전·세대·암호문을 확인한다. 회원당 동시 조회는 한 건으로 제한하며 오류 후에도 해제된다. 다음 페이지 cursor는 회원·계좌를 AAD로 하고 기간·구분·세대·5분 만료를 묶어 암호화한다. 조건 변경·타 계좌 재사용·세대 변경은 업체 호출 전에 거부한다.

화면은 계좌를 선택한 뒤 잔액 확인과 거래내역 조회를 제공한다. 연결/선택만으로 은행 조회를 하지 않는다. 계좌·필터 변경, 해제와 로그아웃 시 조회 결과를 지우고 늦게 도착한 이전 응답을 표시하지 않는다. 데이터는 화면 메모리에만 두며 localStorage나 DB에 저장하지 않는다. 은행 테스트 환경 안내와 모의저축·보상 합계와 구분하는 안내를 표시한다. 조회 HTTP 요청은 서버의10초 제한을 고려해15초를 기다리고 기존 요청의8초 기본값은 유지한다.

추가 설정 `ORIPA_KFTC_BANK_LINK_ENABLED`의 기본값은false다. 실제 업체 규격과 등록정보 확인 후 사용할 `ORIPA_KFTC_BANK_TRAN_PREFIX`는 은행거래번호의 앞11자리이며, 조회 요청마다 나머지9자리를 생성한다. 접두부를 임의의 예제값으로 운영에 설정하지 않는다. 토큰 만료나 조회 동의 누락은 재연결 안내로 처리하며, 미확인 갱신 규격을 자동 호출하지 않는다. 현재 인증·목록·해제 계약은 미확인이라 실제 연결/조회 게이트는 열리지 않는다.

검증: 서버63개(기존52개+연계11개), 프런트 단위42개 통과. 연결 계좌의 소유권, cursor의 계좌/조건/세대 제한, 조회 중 해제·동시 요청, CSRF, 업체 오류 메시지 차단, 연결 계좌를 이용한 모의 카드 지급 차단을 포함한다. 합성 API 화면 검사는 잔액·페이지 추가·오류 재시도·이전 결과 초기화·로그아웃 경합과1280/390/320px 배치를 확인했다. 실제 은행 API 호출이나 자금 이동은 수행하지 않았다.

기존 AT-01~AT-12를 Mock fixture로 반복한다. 추가: AT-13 같은 키+같은payload 동시10회→opening/transfer 각1; AT-14 같은 키+다른payload→409; AT-15 서버의 opening 저장후 worker시작전 재기동→outbox복구1회; AT-16 provider수락후 응답유실→lookup으로 기존건복구; AT-17 중복/역순이벤트→상태후퇴없음; AT-18 DEBIT_ONLY→합계0·카드0·재출금0; AT-19 draw저장후 grant실패→동일draw로1회지급; AT-20 환입과지급경합→활성grant0; AT-21 계좌조회PASS지만depositCapabilityUNKNOWN→차단; AT-22 다른사용자opening/account→404; AT-23 LIVE설정/실계좌입력/API키→거부; AT-24 KST월경계·환입·중복카드집계; AT-25 모든금융화면Mock표시·결제/전환버튼비노출; AT-26 구버전팩·동의만료→서버재검증차단.

UI 데모의 localStorage 테스트가 AT-13~AT-23의 서버/DB 보장을 증명하지는 않는다. 각 테스트 결과는 구현단계·환경·실행명령·실제 결과와 함께 기록한다.

## 후속 전달된 정합성 결정 (우선 적용)

- `transfer.DE BIT_ONLY`는 설명상의 공백을 제거한 `DEBIT_ONLY`이다. `transfer=DEBIT_ONLY`는 `opening=UNKNOWN`에 대응한다.
- `DEBIT_ONLY→FAILED`는 허용하지 않는다. 조회 또는 확정 증거가 있는 환입으로 처리한다.
- 사용자당 금융 처리 중 거래만 1건으로 제한한다. 금융 성공 후 카드 지급 대기 중인 건 때문에 다음 저축을 막지 않는다.
- DDL은 PostgreSQL 17 대상 후보이며 실행 검증되지 않았다. 기존 DB에 실행하지 않는다.

## 2026-11-04 사용자 결정: 사업자·테스트 계좌·하루 3회

사용자는 간이사업자 보유, 다수 계좌 보유, 회원당 보상 하루 3회를 답했다. 사업자 여부는 실제 서비스의 신청·계약 주체 확인용이며 간이과세만으로 이용기관 승인을 단정하지 않는다. 은행 선택은 KB국민은행 일반 입출금계좌 우선, 보유한 카카오뱅크 또는 다른 참가기관 일반 입출금계좌 추가를 제안한다. 특정 은행이 API 제한이 가장 적다고 확인한 것은 아니다. 초기 개발은 금융결제원 테스트 정보로 진행한다.

`DailyRewardQuota`와 원장 접수·미리보기를 연결했다. KST 저축 시작일 기준 회원 전체 3회이며 모든 팩·계좌 합산이다. 처리 중·지급 재시도는 예약, 지급 전 최종 실패/환입은 해제, 지급 후 환입은 횟수를 돌려주지 않는다. 요청 재전송은 기존 결과를 반환한다. 회원 잠금 안에서 한도를 확인하고 같은 기준 시각을 새 opening에 저장하여 자정 경계와 동시 요청을 보호한다. 초과 시 송금 원장/작업 생성 전에 거부한다. 기존 원장·적용 migration 변경은 없다.

서버 107개, 프런트 42개, 화면 4개 검증 통과. 기존 보상/강화 테스트의 대량 보상 이력은 테스트 전용 시계로 여러 날에 나누어 작성하며 실제 한도 검사는 비활성화하지 않는다. 운영 배포와 실제 은행 호출은 이번 작업에서 수행하지 않았다. 상세 기준·공식 출처: `docs/bank-test-and-daily-reward_2026-11-04.md`. 검증 결과: `test-results/daily-reward-quota/verification.json`.

### 후속 운영 배포 요청

사용자가 2026-11-04 “운영배포”를 요청했다. 검증한 일일 제한과 화면 안내를 배포 범위로 한다. 공개 Flyway target16이며 이번 릴리스에는 스키마 변경이 없다. 기존 실제 은행 게이트는 비활성 상태다. 배포 ID·실제 커밋·운영 응답·운영 빌드 화면 검사 결과는 `test-results/daily-reward-quota-release/release.json`을 따른다. 운영 검수는 공개 GET 응답과 합성 API를 사용하는 실제 배포 UI 검사로 수행한다.

## 후속: 계좌 등록 테스트 화면과 KFTC SANDBOX 활성화

사용자가 실제 계좌 등록 구현과 테스트할 화면을 요청했다. 금융결제원 공개 자료실의 이용기관 API명세서 v3.3.6 첨부파일을 찾아 인증·토큰·사용자정보조회·계좌해지 계약을 확인했다. 이전의 미확인 계약 차단은 해당 공식 계약을 구현한 코드로 대체했다. 사용자가 이용기관코드 `M202602949`를 제공했다.

테스트 계좌 등록은 `/#/accounts/linked` → 계좌 연결하기 → 금융결제원 테스트 인증·계좌 등록 → 앱의 계좌 목록 순서다. 계좌번호/은행 비밀번호는 앱이 입력받지 않는다. SANDBOX 안내, 32바이트 state와 auth_type=0, 서버 전용 사용자일련번호와 토큰 처리, 공식 계좌 목록·해제와 마스킹을 구현했다. 서버75개·프런트42개·화면18개 그룹 검증 통과. 실제 금융결제원 인증과 동의는 사용자가 직접 수행하며, 검사에서 실제 은행을 호출하지 않았다.

공개 target17의 준비된 계좌 연결 테이블과 SANDBOX 설정을 활성화한다. 실제 송금 모드와 보상 원장은 MOCK으로 유지한다. 상세: `docs/kftc-account-registration_2026-11-04.md`. 실제 배포 상태는 `test-results/bank-registration-release/release.json`을 따른다. 기존 Client ID/Secret과 이미 설정된 암호화 키가 있으면 재생성·덮어쓰지 않는다.

첫 등록 릴리스 `48f8dea`는 미적용 V17의 search_path가 public으로 잘못 지정돼 시작하지 못했다. 실제 업무 스키마는 oripa_mock이며 Flyway 이력 스키마만 public이다. 실패한 신규 DDL은 트랜잭션으로 롤백됐고 기존 서비스 버전은 유지됐다. 아직 적용되지 않은 V17의 경로를 수정하고, 공개 DDL을 격리 스키마에서 직접 실행해 위치·외래키·회원 보존을 확인하는 PostgreSQL 테스트를 추가했다. 최종 서버 검증은76개다. 이미 적용된 migration의 checksum이나 운영 데이터를 수동 수정하지 않았다.

## 후속: 계좌 마스킹 위치 수정과 등록 정보 새로고침

사용자가 계좌 표시 `****1295`가 실제 뒷자리와 다르다고 제보했다. 기존 마스킹 함수가 응답의 가려지지 않은 숫자를 모아 뒤에 붙이는 오류를 확인했다. 이제 숫자를 이동시키지 않고 위치에서 추가 마스킹한다. 원래 위치를 알 수 없는 과거 저장값은 숨기고, 회원이 명시적으로 **등록 정보 새로고침**을 눌러 금융결제원 사용자정보를 다시 가져오도록 했다. 해당 사용자의 실제 API 응답이나 전체 계좌번호를 조회한 것은 아니다. SANDBOX 응답과 실계좌 번호 일치도 단정하지 않는다.

V18/로컬 V15는 nullable 표시 열만 추가한다. 이미 적용된 V17은 그대로 유지한다. 새로고침은 회원·인증 버전·연결·세대를 재검증한다. 이후 다중 계좌 수정에서 신규 동의 계좌 가져오기를 허용하되 해제 계좌는 계속 제외한다. 실제 송금과 카드 보상 경로는 변경하지 않는다. 서버83개·프런트42개·화면24개 그룹 검증 통과. 상세 `docs/bank-mask-position-fix_2026-11-04.md`, 배포 결과 `test-results/bank-mask-release/release.json`.

## 후속: 추가 등록한 은행 계좌 동기화

사용자가 기업은행을 추가 등록했으나 보이지 않는다고 제보했다. 새로고침에서 기존 ACTIVE/EXPIRED 참조만 허용하던 필터가 신규 계좌를 제외할 수 있었다. 이제 같은 금융결제원 사용자와 조회 동의가 확인된 응답의 새 계좌를 가져온다. REVOKED/REVOKING 참조는 제외하고 회원·인증 버전·연결·자격정보·세대 재검증을 유지한다. 기존 계좌 ID와 기본 선택을 보존하며 반복 새로고침으로 중복 생성하지 않는다. 목록에 계좌 수, 새로고침 후 추가 개수를 표시한다.

스키마와 은행 환경 설정 변경은 없다. 서버 집중 검증19개·프런트42개·화면17개 그룹 통과. 검사에는 합성 은행 응답을 사용했으며 사용자 개인별 금융결제원 응답과 실제 기업은행 포함 여부는 조회하지 않았다. 상세 `docs/multiple-bank-sync_2026-11-04.md`, 운영 결과 `test-results/multiple-bank-release/release.json`.

## 후속: 계좌 연결·관리 UI 검토와 개선

연결된 계좌가 있으면 목록을 먼저 보여주고 긴 등록 절차는 하단의 접힌 안내로 옮겼다. 은행별 색상·이니셜, 기본 계좌 체크 배지와 테두리, 추가·새로고침·조회·선택 해제·연결 해제의 역할을 구분했다. 기본 계좌 ‘조회하기’는 조회 영역으로 포커스만 이동하며 잔액·거래내역을 자동 조회하지 않는다. 초기 연결 CTA, 로딩·만료·해제 재시도와 번호 재확인 상태, 조회 폼·잔액·거래내역과 해제 확인창도 다듬었다. 서버·스키마·은행 환경 변경은 없다.

상세 `docs/bank-account-ui_2026-11-04.md`, 전후 비교와 화면 `deliverables/bank-account-ui-2026-11-04/index.html`, 검증 및 실제 배포 결과 `test-results/bank-account-design-release/release.json`을 따른다.

## 후속: 오리파 화면에서 금융결제원 이체 테스트

팩 상세에 은행 이체 테스트 방식을 추가했다. 기존 체험 계좌는 유지하고, 연결한 두 테스트 계좌 선택→금액 확인→출금·입금 테스트→확정된 테스트 결과에 따른 카드 지급을 이어 붙였다. 조회 동의만 있는 기존 연결은 다시 인증하여 출금에 동의해야 한다. 사용자별 하루 보상3회는 두 방식 합산이다. 원장·저축 합계는 MOCK, 은행 HTTP는 고정 SANDBOX이며 실제 돈이 이동하지 않는다.

공개 V19/로컬 V16은 출금 동의와 고정 원거래별 테스트 단계 상태를 저장한다. 테스트 응답의 검증 전 지급, 재시도 시 중복 이체, 개발용 결과 주입과 연결 변경 뒤 실행을 차단한다. 미확정은 결과조회로 확인하고 사용자가 중단할 수 있다. 먼저 새 코드를 배포하여 이전 워커가 제거된 후 테스트 플래그를 활성화한다. 상세 `docs/kftc-sandbox-oripa_2026-11-04.md`, 실제 검증·배포 기록 `test-results/bank-sandbox-release/release.json`.

## 후속: 이체 외 금융결제원 테스트 API 추가

등록계좌조회와 명시적 인증 갱신을 계좌 연결·관리 화면에, 수취조회를 팩 상세의 은행 이체 테스트에 연결했다. 수취조회는 독립 조회만으로 이체·보상을 생성하지 않으며, 새 테스트 접수의 출금 전 재확인과 입금 요청의 조회 번호 연결에도 사용한다. 예금주·계좌번호는 마스킹하고 인증 갱신은 계좌 ID·선택을 보존하면서 이전 인증 작업을 무효화한다. scope 축소 시 출금 동의를 제거한다.

공개 V20·로컬 V17은 수취 확인 상태만 추가하고 기존 접수에는 false 기본값을 둔다. 새 코드 배포·구버전 워커 제거 후 `ORIPA_KFTC_SANDBOX_RECIPIENT_CHECKS_ENABLED`만 켠다. 기존 키·이체 설정과 MOCK 원장은 유지한다. 서버 115개와 프런트 42개 검증을 통과했고 화면·배포 최종 결과는 `test-results/bank-additional-release/release.json`을 따른다. 실제 고객 응답·은행 호출은 검수 범위에 포함하지 않는다. 전체 API 검토·제외 이유·계약·배포 방식은 `docs/kftc-additional-test-apis_2026-11-04.md`에 기록했다.

추가 API는 커밋 `be99f3776b95070ed143421ee3b88c3512babf6c`로 운영 반영했다. 코드 배포 `08ed8bb7-4b5e-4852-8151-073e3453b8e0`의 V20 적용과 기존 워커 제거를 확인한 후 수취 확인을 켰다. 활성화 배포 `27c2e59d-ee39-411d-a46a-5c5befe654d9`가 정상이며 공개 검사 6개·운영 번들의 합성 화면 9개를 통과했다. 자동 승인 검토가 소스 재연결 및 false 설정을 거절하여 해당 작업은 적용하지 않았다. 사용자의 별도 배포·활성화 승인 후, 소스 재연결 없이 공식 CLI의 단일 환경 `up`으로 검증 커밋을 배포하고 true 설정만 적용했다.

## 후속: 이미지 로딩 속도 개선

오리지널 팩·카드 PNG의 표시용 WebP를 별도로 생성하고 SHA-256 URL로 연결했다. 현재 팩 표지 3개는 합계 10,631,545B → 733,168B로 약 93.1% 줄었다. 기존 원본·고정 보상 데이터는 보존한다. SVG·CSS 배경도 공유 observer로 화면 진입 근처에 로드하고 상세 팩에는 우선 로딩을 적용한다. 팩 표시본 실패 시 원본 복구를 지원한다. 공개 최적화 파일에만 1년 캐시를 적용하고 API·원본·404의 비공개 정책을 유지한다.

자세한 변경·근거·검증 범위는 `docs/image-loading_2026-11-04.md`, 최종 배포 증거는 `test-results/image-loading/release.json`을 따른다. 검수는 합성 API와 공개 이미지로 하며 실제 고객 계좌를 조회하지 않는다.

## 후속: 계좌 선택 화면 준비 속도

팩 상세의 계좌 준비가 전체 팩·내역·도감을 기다리고 중복으로 미리보기를 요청하던 것을 줄였다. 로그인 초기화는 화면을 막지 않는 준비 조회로 바꾸고, `GET /api/v1/me/savings-preparation`에서 회원의 체험 계좌와 진행 중 거래만 가져온다. 팩 상세와 병렬로 요청하고 준비 요청은 진행 중 Promise를 공유한다. 계좌 준비 전·오류·기존 진행 건이 있을 때는 접수를 막는다. 최종 접수의 기존 서버 검증은 유지한다.

직접 팩 상세 진입은 세션 포함 API 13회에서 4회로 줄었다. 요청당 200ms 지연을 적용한 개선 전후 측정과 오류·선택 변경·로그아웃 검증은 `test-results/preparation/before.json`, `after.json`을 따른다. 서버 36개(신규 3개와 관련 회귀 33개), 프런트 43개 및 관련 화면 회귀를 확인했다. 은행 미리보기의 중복 호출도 없앴다. DB migration·키·은행 설정 변경은 없다. 전체 변경과 검증 범위: `docs/account-preparation-speed_2026-11-04.md`. 운영 결과: `test-results/preparation/release.json`.

## 후속: 사용자 PPT의 6개 UI 수정사항

작업 폴더 `프레젠테이션1.pptx`의 슬라이드 본문과 삽입 이미지 6개를 기준으로 홈 대표 팩·썸네일·로그인·가입·팩 상세 디자인을 정리하고 후보 카드를 기본 펼침·높은 등급순·더 보기로 바꿨다. 기본 12장, 24장씩 추가한다. 순서는 화면에서 복사한 배열만 정렬하며 원본 가중치·확률·버전은 유지한다. 앱 그룹 TOP/SPECIAL/RARE/BASIC을 우선하고 동일 등급은 기존 순서를 유지한다. 미리보기의 원형 배경과 초기 시안의 푸른 톤을 연결했다.

모바일 320/390px와 데스크톱 1280px, 로그인 실패·가입·팩 복귀·중복 입력 차단, 동작 줄이기, 기존 계좌 준비·은행 테스트·이미지 지연 로딩과 UI 가이드를 검증했다. 비교 화면은 `deliverables/ppt-ui-refinement-2026-11-04/index.html`, 상세는 `docs/ppt-ui-refinements_2026-11-04.md`, 최종 배포 기록은 `test-results/ppt-refinements/release.json`을 따른다. PPT 원본은 수정·커밋·앱 배포하지 않는다. DB·은행 설정 변경과 고객 계좌 조회는 없다.
## 2026-11-04 개봉·계좌 설정과 하루 100회

사용자 요청으로 하루 보상 한도를 100회로 변경했다. 기존 한국 시간·회원 합산·예약·멱등·반납 정책을 유지한다. 팩 소개 내부의 개봉 버튼에서 확인 모달을 열고, 계좌 설정 변경으로 방식·계좌를 수정한다. 상세 하단의 선택 패널은 설정 경로에서만 표시한다. 회원별 설정을 브라우저에 보관하며, 서버의 소유권·동의 검증을 계속 적용한다. 계좌 관리의 출금 동의하기는 실제 금융결제원 재인증으로 연결하며 동의 상태를 임의 변경하지 않는다. 상세 docs/opening-account-settings_2026-11-04.md. 프런트 단위46·새 화면5그룹·격리 DB 및 KFTC 회귀97개 통과. 실제 금융결제원 호출과 고객 계좌 조회 없이 검증했다.


## 2026-11-04 체험용 톤·개봉 동작 통일

홈 대표 팩·오리파 목록·팩 상세를 크림/세이지 그라데이션과 얇은 궤도로 통일했다. PackShowcase의 호버와 PackUnwrap의 700ms 윗부분 뜯기·포장 내려가기·카드 등장 전환을 적용했다. 서버 개봉 확인 전 숨김·중복 클릭 차단·실패 시 재시도·화면 이동 취소·이미 연 카드 재요청 방지·동작 줄이기를 검증했다. 프런트 단위46, 신규 화면7, 계좌 설정5, 이미지 로딩5그룹 통과. 상세 docs/quiet-pack-design_2026-11-04.md. 서버/DB/금융 설정은 변경하지 않았다.

## 2026-11-04 계좌 연결·관리 작업 영역 정리

계좌 목록과 선택 계좌 조회를 PC 두 영역·모바일 세로로 분리했다. 잔액/거래내역/등록·동의 탭은 표시만 전환하며 조회 버튼이 API를 실행한다. 계좌별 관리에 동의·선택 해제·연결 해제, 전체 연결 관리에 등록 새로고침·인증 갱신을 모았다. 하나의 관리 메뉴만 열리고 해제 확인창·마스킹·소유자/지연 응답 보호는 유지한다. 새 화면7·기존 계좌 디자인8·조회6·추가 API9그룹 통과. 상세 docs/bank-workspace_2026-11-04.md. 서버·DB·금융 설정은 변경하지 않았다.

## 2026-11-04 디자인 범위 정정

사용자는 스타일 참고가 배치·크기 변경을 뜻하지 않는다고 명시했다. 메인의 작은 순간을 내 컬렉션으로 패널은 원래 팩 옆으로 복원하고, 메인·오리파 목록·상세의 구조와 크기를 4a9e17b 기준으로 되돌렸다. 색감·질감·호버·개봉 효과는 유지한다. 앞으로 별도 요청 없이 배치·순서·크기를 바꾸지 않는다. 계좌 관리 화면의 배치 개선은 명시 요청이므로 유지한다. 복원3·팩 효과8·계좌 작업 영역7그룹 통과.

## 2026-11-04 운영 배포 제한 — 최신 사용자 지시

앞으로는 사용자가 명시적으로 배포하라고 할 때만 운영에 반영한다. 기존의 포괄적 배포 승인을 재사용하지 않는다. 로컬 수정·검증·미리보기까지만 진행하며, GitHub main push도 자동 배포를 실행하므로 사용자 배포 지시 전에는 금지한다. 디자인 참고는 배치·크기 변경을 뜻하지 않는다. 메인 좌우 패널의 모서리 반경은 12px로 통일하는 로컬 수정만 수행했다.

## 2026-11-04 로컬 변경: 계좌 설정 메뉴 일원화 — 미배포

사용자 의도는 개봉 모달에서 내 기록>계좌 연결·관리로 이동해 송금·저축 계좌와 테스트 모드를 지정하는 것이었다. SavingsAccountSettings에 중앙 설정을 추가하고 팩 상세의 선택 UI를 제거했다. 저장 후 원래 팩으로 복귀하고 모달은 저장값을 사용한다. 조회용 기본 계좌와 송금 설정은 독립적이다. 새 저장값은 현재 브라우저에서 회원별 단일 JSON이며 기존 저장값을 읽는다. 다른 기기 동기화는 미구현이며 UI에 브라우저별 저장임을 표시한다. 동의 취소·없는 계좌는 임의 대체하지 않고 차단한다. 이전 테스트 요청 복구·소유권·버전·슬라이더 보호는 유지한다. 인증 복귀 경로도 내부 경로 검증 후 보존한다. 프런트 단위49, 중앙설정8+계좌작업7+기존디자인8+추가API9 그룹 통과. 현재 main HEAD는 dec1c10이며 모서리12px·수취 오류 진단 보완·중앙 설정 모두 로컬 미커밋/미배포다. 명시적 배포 지시 전 push 금지.

## 2026-11-04 로컬 변경: 미리보기 중복 문구 생략 — 미배포

표시한 별도 예시 카드 안내와 선택 카드 하단의 저장·지급되지 않음 배지를 제거했다. 결과 카드 높이는 내용에 맞춰 빈 여백을 줄였고, 기존 좌측 체험용 안내와 전체 배치·이미지 크기는 유지한다. PC/390px 로컬 화면에서 두 문구 없음·가로 넘침 없음 확인. 배포/push 하지 않았다.

## 2026-11-04 이번 수정 묶음 배포 승인

사용자가 배포해줘라고 명시했으며, 신규 회원은 체험 계좌를 기본으로 하라고 추가 지시했다. 모드가 없는 신규 회원은 MOCK, 기존 저장 회원은 선택 유지로 검증했다. 단위50·중앙설정9·기존 계좌 관련24그룹·수취 진단 단위33 및 곡률/미리보기 로컬 검수 완료. 이번 배포는 모서리12px·수취 오류 단계 구분·중앙 계좌/모드 설정·중복 미리보기 문구 제거를 포함한다. 최종 배포 증거는 test-results/approved-release-2026-11-04/release.json. 이번 승인 이후 새 수정에 자동 배포 권한을 재사용하지 않는다.
