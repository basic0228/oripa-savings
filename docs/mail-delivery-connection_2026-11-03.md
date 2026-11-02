# 인증 메일 실제 발송 연결 — 2026-11-03

사용자가 메일 기능 연결을 요청했다. 기본 운영자 이메일은 `basic0228@gmail.com`이다. 메일 수신 주소는 발신 도메인 소유권을 뜻하지 않는다. 소유 발신 도메인은 질문에 답변을 기다리고 있으며, 현재 운영의 발송 모드는 DISABLED다. 공급자 계정/발송 키·DNS·운영 메일 활성화를 완료했다고 표시하지 않는다.

## 구현한 경로

Resend HTTPS `/emails` 발송기, 별도 암호화 outbox, 재시도 worker를 추가했다. 이메일 인증·비밀번호 재설정 요청 트랜잭션은 토큰 해시와 암호화된 발송 의도를 함께 commit한다. 네트워크 호출은 commit 후 worker가 수행한다. 사용자에게는 요청 접수만 안내하며 계정 존재/실제 발송 성공을 드러내지 않는다.

- bearer는 기존 token 테이블에 SHA-256만 보관한다. worker에 필요한 주소·링크·발신 주소는 별도의 무작위 nonce AES-256-GCM payload로 보관한다. AAD는 outbox ID와 목적에 묶고 개인 정보가 담긴 객체의 문자열 출력도 가린다. API 키, payload 키, 수신 주소, bearer, 공급자 오류 본문은 로그에 출력하지 않는다.
- 성공·영구 실패·취소 시 payload를 지운다. 만료 작업은 활성 worker가 정리하며, 공개 런타임은 발송 기능을 꺼도 60초 주기로 만료 payload를 정리한다. LOCAL_STUB은 전용 testDB 제약을 유지한다.
- worker는 회원 잠금→outbox 잠금 순서로 유효 토큰·회원 상태·이메일 hash·credential version을 확인하고 짧은 lease를 얻는다. HTTP 대기 중 DB 트랜잭션/회원 잠금을 유지하지 않는다. 전송 중 사용자 동작으로 링크가 무효화되는 경합은 가능하며, 이때도 실제 인증·재설정 단계는 유효성을 다시 검사한다.
- 같은 outbox ID를 고정 Idempotency-Key로 사용한다. 발신 주소/본문을 저장 시점에 고정하고 JSON 필드 순서를 고정해 재시작·재시도 때 같은 요청을 만든다. Resend의 24시간 보장보다 짧은 23시간/토큰 만료/최대10회 범위에서만 재시도한다.
- 429의 Retry-After(초/HTTP 날짜), 일시적5xx·통신 불확실성은 지연 재시도한다. 영구4xx는 실패로 끝낸다. 완료 응답을 DB에 쓰기 직전 프로세스가 종료돼도 같은 key로 재개한다. lease가 바뀐 작업의 오래된 완료/재시도 응답은 적용하지 않는다.
- RESEND 요청 제한은 DB의 hash-keyed 15분 카운터를 사용해 재시작/다중 replica에서 공유한다. 이메일 worker와 기존 모의 금융 worker가 네트워크 대기로 서로 막히지 않도록 스케줄 풀2를 사용한다.
- PostgreSQL microsecond 정밀도에 맞춰 새 작업의 timestamp를 정규화한다. 고정 clock에서 나노초 반올림으로 즉시 처리할 작업을 놓치던 경계도 검사한다.

## 마이그레이션과 설정

로컬 전용 testDB용 V11, 공개용 V12는 `member_mail_outbox`와 `member_mail_rate_limit`만 추가한다. 이미 적용된 메일/수집 마이그레이션은 수정하지 않았다. 기존 회원·인증 강제 조건·거래·수집 원장은 변경하지 않는다.

현재 공개 프로필 target11은 유지한다. 실제 연결 시 공개 V12를 적용하도록 `SPRING_FLYWAY_TARGET=12`를 지정해야 한다. outbox 스키마 없이 RESEND를 켜면 기동을 거부한다.

| 변수 | 설정 |
|---|---|
| ORIPA_MAIL_DELIVERY | RESEND, 연결 검증 전 DISABLED |
| ORIPA_RESEND_API_KEY | 해당 발신 도메인으로 제한한 Sending access 키 |
| ORIPA_MAIL_FROM | 인증 완료한 도메인의 실제 주소. 표시 이름은 서버가 ORIPA로 고정 |
| ORIPA_MAIL_OUTBOX_KEY | 독립 생성한32-byte 키의 Base64. API 키/DB 암호와 다름 |
| SPRING_FLYWAY_TARGET | 12 |
| ORIPA_MAIL_WORKER_ENABLED | 기본 true. 점검 시 false로 발송/정리 중지 |

키를 채팅·Git·프런트·빌드 인자에 넣지 않는다. outbox 암호화 키를 바꾸기 전 유효 pending/SENDING 작업을 끝내거나 토큰 만료·payload 정리를 확인한다. 기존 key 없이 pending payload를 읽으면 실패 처리되며 사용자가 새 안내를 요청해야 한다.

## 실제 연결의 남은 순서

1. 소유 도메인을 확인한다. Resend에 발신용 서브도메인을 등록하고 제시되는 SPF/DKIM 레코드를 소유 DNS에서 확인한다. 인증·재설정 메일의 open/click tracking은 끈다.
2. 사용자 계정으로 공급자 가입/이메일 인증과 도메인 검증을 마친다. 새 가입의 약관 동의나 새 API 키 생성 단계에서 필요한 확인은 실제 화면과 구체 범위를 제시해 진행한다. 비밀번호 입력은 사용자가 직접 한다.
3. 제한된 발송 키와 별도 payload 키를 보안 변수에 저장한다. 검수용 발송은 지정 이메일로 수신까지 확인한다. API 접수 성공과 실제 받은편지함 수신은 구분한다.
4. 기존 백업 작업으로 최신 복구본을 확보하고 공개 V12를 별도 DB에서 확인한다. 검증된 코드·추가 스키마를 메일 DISABLED 상태로 배포한 뒤 연결 상태를 확인한다.
5. 확인된 발신 주소·키와 RESEND 설정을 활성화한다. 명시한 검수 계정에서 인증·재설정·이전 세션 무효화·재발급/만료/중복 소모를 확인한다. 기존 사용자 전체에게 자동 발송하지 않는다.

소유 도메인이 없으면 임의 도메인 구매나 Gmail 발신 주소 위조로 진행하지 않는다. 별도 구매·비용 결정과 도메인 확보가 필요하다. 테스트 발송만으로 일반 사용자 메일 연결이 완료됐다고 표시하지 않는다.

공식 근거: [발송 API](https://resend.com/docs/api-reference/emails/send-email), [24시간 멱등 키](https://resend.com/docs/dashboard/emails/idempotency-keys), [소유 도메인 검증·tracking](https://resend.com/docs/dashboard/domains/introduction).

## 검증 증거

Java/공개 스키마·UI 결과와 실제 외부 연결 상태는 로컬 `test-results/mail-delivery-final.json`에 기록한다. 최초 78개 검사에서 신규 lease2개가 시간 정밀도 경계로 실패한 기록은 `mail-delivery-preflight_2026-11-03.log`에 남기고, 수정 후 결과는 `mail-delivery-final-preflight_2026-11-03.log`로 구분한다. 운영과 실제 외부 발송 검증은 별도다.

- 수정 후 실제 PostgreSQL17.11 + random-port HTTP Java79/79, 실패·오류·skip0. 기존65개와 신규발송규칙5개/outbox9개를 포함한다. 공개 V12는 기존 수집 데이터 보존 검증과 함께 별도 schema에서 확인했다.
- 프런트42/42와 타입 검사/서버 UI 빌드 PASS. 메일 화면8/8, page error0, 실제 API 쓰기0/외부 발송0. RESEND 접수 문구는 375px 화면에서 확인했다. 이 브라우저 검사는 실제폰/실제 받은편지함 검증을 대신하지 않는다.
- 검증된 공개 JAR은 `.local/deploy-check-345d221c97844edaa82a96c2cf646749/backend/target`에 별도 생성했다. 기존 API JAR·개발 DB·프로세스·main 배포는 교체하지 않았다. 브랜치 게시만으로 운영 연결 완료라고 표시하지 않는다.
