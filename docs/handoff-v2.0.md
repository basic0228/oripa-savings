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

사용자가 승인한 1차 범위는 계좌 연결 흐름·목록·선택·해제의 설계와 구현이다. 금융결제원 기준으로 준비하되 현재 개발자 계정과 API 발급 정보는 없다. 실제 은행 HTTP 어댑터는 아직 구현하지 않았으며 `UnconfiguredBankLinkGateway`가 기본이다. 이 상태에서는 실계좌가 연결된 것처럼 표시하지 않고 ‘준비 중’ 화면을 제공한다. 금융결제원 상세 관리 API 문서는 개발자 로그인이 필요하므로 확인되지 않은 계좌 등록 해지·토큰 명세를 추정해 구현하지 않는다.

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

다음 준비: 금융결제원 개발자 가입과 이용 가능한 테스트 API 확인, 로그인 후 공식 상세 명세 확인, 읽기 전용 인증 범위와 계좌별 해제 규격의 어댑터 구현, 테스트용 앱·콜백 등록. 콜백 후보는 `https://oripa-app-production.up.railway.app/api/v1/bank-links/callback`이며 앱 등록 시 제공자의 허용 조건을 확인한다. 현재 단계에서 API 키나 비밀번호를 채팅에 전달하지 않는다.

사용자 사전 준비: 개발자사이트 회원가입·본인 인증, 사업자 등록 여부(없음/개인사업자/법인), 시험할 은행1~2곳과 계좌 종류. 계좌번호·인증서·비밀번호는 전달하지 않는다. API 발급 화면에서는 필요한 항목의 이름만 공유하고 실제 키는 후속 보안 설정으로 등록한다. 서비스 소개와 콜백 주소는 개발 쪽에서 준비한다. 도메인 구매는 공개 전에 진행하되 임시 주소의 테스트 등록 가능 여부를 먼저 확인한다. 개발 테스트와 실제 서비스 이용신청·계약은 별도 단계이며 서비스별 자격·요구서류는 공식 안내로 확인한다.

공식 근거: [이용절차](https://openapi.kftc.or.kr/intro/useProcedure), [OAuth 인증](https://developers.kftc.or.kr/dev/openapi/open-banking/oauth), [관리 API 안내](https://developers.kftc.or.kr/dev/openapi/open-banking/mgrapi).

기존 AT-01~AT-12를 Mock fixture로 반복한다. 추가: AT-13 같은 키+같은payload 동시10회→opening/transfer 각1; AT-14 같은 키+다른payload→409; AT-15 서버의 opening 저장후 worker시작전 재기동→outbox복구1회; AT-16 provider수락후 응답유실→lookup으로 기존건복구; AT-17 중복/역순이벤트→상태후퇴없음; AT-18 DEBIT_ONLY→합계0·카드0·재출금0; AT-19 draw저장후 grant실패→동일draw로1회지급; AT-20 환입과지급경합→활성grant0; AT-21 계좌조회PASS지만depositCapabilityUNKNOWN→차단; AT-22 다른사용자opening/account→404; AT-23 LIVE설정/실계좌입력/API키→거부; AT-24 KST월경계·환입·중복카드집계; AT-25 모든금융화면Mock표시·결제/전환버튼비노출; AT-26 구버전팩·동의만료→서버재검증차단.

UI 데모의 localStorage 테스트가 AT-13~AT-23의 서버/DB 보장을 증명하지는 않는다. 각 테스트 결과는 구현단계·환경·실행명령·실제 결과와 함께 기록한다.

## 후속 전달된 정합성 결정 (우선 적용)

- `transfer.DE BIT_ONLY`는 설명상의 공백을 제거한 `DEBIT_ONLY`이다. `transfer=DEBIT_ONLY`는 `opening=UNKNOWN`에 대응한다.
- `DEBIT_ONLY→FAILED`는 허용하지 않는다. 조회 또는 확정 증거가 있는 환입으로 처리한다.
- 사용자당 금융 처리 중 거래만 1건으로 제한한다. 금융 성공 후 카드 지급 대기 중인 건 때문에 다음 저축을 막지 않는다.
- DDL은 PostgreSQL 17 대상 후보이며 실행 검증되지 않았다. 기존 DB에 실행하지 않는다.
