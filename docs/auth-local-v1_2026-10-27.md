# ORIPA 로컬 회원 기능·데이터 소유권 v1.0 — 2026-10-27

> 최신 UX: 홈·팩 카탈로그·팩 소개는 비로그인 공개이며 개인 기능을 선택할 때만 로그인합니다. 안전한 returnTo, 취소·복귀와 자동 POST 금지는 [공개 탐색 v1.0](public-browse-v1_2026-10-27.md)을 참고하세요. 아래 인증·소유권·마이그레이션 규칙은 유지됩니다.

현재 SERVER 모드는 이메일·비밀번호·닉네임 회원가입과 서버 세션 로그인을 사용한다. 고정 데모 사용자 헤더로 로그인하는 이전 방식은 폐쇄했다. 금융 동작은 여전히 MOCK이며 실제 돈은 이동하지 않는다. 이메일 소유 확인, 본인 인증, 실제 은행 연결을 제공한다는 뜻은 아니다.

## 바로 사용하기

- 회원가입: **http://127.0.0.1:5176/#/register**
- 로그인: **http://127.0.0.1:5176/#/login**
- 상태 확인: `http://127.0.0.1:8087/api/v1/mock/health`
- 프로젝트: `C:\workspace\oripa-savings`

개발 DB에 로그인용 공용 계정이나 미리 알려진 비밀번호를 심지 않았다. 화면에서 직접 가입하고 본인이 정한 비밀번호로 로그인한다. 실제 이메일로 메일을 보내지 않으며 이메일은 인증되지 않은 로그인 식별자다. 실제 금융정보를 입력하지 않는다. 테스트 자동화는 별도 테스트 DB에서만 무작위 합성 이메일·비밀번호를 사용했다.

```powershell
cd C:\workspace\oripa-savings
.\scripts\Local-App.ps1 -Action Status
# 꺼져 있을 때:
.\scripts\Local-App.ps1 -Action Start
# API/UI 종료:
.\scripts\Local-App.ps1 -Action Stop
# 전용 DB도 종료할 때:
.\scripts\Stop-LocalDb.ps1
```

Start는 기존 전용 PostgreSQL과 개발 DB를 재사용하고 API8087/UI5176을 시작한다. 이미 실행 중이면 반복 실행하지 않는다. Stop은 기록된 PID와 명령 경로가 일치하는 이 프로젝트 프로세스만 종료한다. 사용자5175 서버와 다른 서비스를 종료하지 않는다. 현재 Java17.0.12, PostgreSQL17.11, Maven3.10.0, Spring Boot3.5.16, MyBatis Starter3.0.5, Spring Security6.5.11, Node22.17.1을 사용한다.

## 회원 규칙과 초기 데이터

- 이메일: 앞뒤 공백 제거 후 Locale.ROOT 소문자로 정규화한다. 최대254자 ASCII 이메일 형식을 검증하고 DB UNIQUE로 중복 가입을 막는다. 점 제거·플러스 별칭 합치기는 하지 않는다.
- 비밀번호: 12~64자, UTF-8 72바이트 이하, 제어문자 불가. 앞뒤 공백을 임의 제거하지 않는다. BCrypt 비용12의 단방향 해시만 DB에 저장한다.
- 닉네임: 앞뒤 공백 제거 후 글자·숫자·공백·점·밑줄·하이픈 2~24자. 고유 닉네임 정책은 없다.
- 새 회원은 본인 소유의 가상 계좌3개(모의 출금, 모의 수취 가능, 수취 능력 UNKNOWN)를 받는다. UNKNOWN 계좌는 송금 생성이 차단된다. 시작 컬렉션과 송금 내역은 비어 있다.
- 가입과 초기 계좌·시험용 동의·Mock 제어 설정 생성은 같은 DB 트랜잭션이다. 이 동의는 합성 시연 설정이며 실제 금융약관 동의를 대체하지 않는다.
- 기존 데모 사용자와 거래·카드·계좌의 소유자는 유지한다. 새 회원에게 복사하거나 자동 귀속하지 않는다. 기존 브라우저 localStorage 원장은 삭제·자동 이관하지 않는다.
- 회원가입 후 자동 로그인하지 않는다. 로그인 화면으로 이동해 로그인한다. 모든 응답의 `emailVerified`는 false다.

## 실제 인증 API

기본 경로는 `/api/v1`이다. JSON의 `userId`/`ownerId`를 인증 근거로 받지 않는다. 성공/오류에 기존 MOCK meta(`mode`, `realMoneyMoved`, `requestId`)를 유지하며 인증 응답에는 본인 `memberId`만 추가한다. 비밀번호 해시·세션 값·CSRF 값을 JSON으로 반환하거나 로그에 남기지 않는다.

| 메서드·경로 | 요청/결과 | 인증 |
|---|---|---|
| GET `/auth/session` | authenticated, member(id/email/nickname/emailVerified), csrfReady, sessionExpired | 공개, 익명 세션 발급 가능 |
| POST `/auth/register` | email, password, nickname →201 회원 정보 | CSRF 필요, 자동 로그인 없음 |
| POST `/auth/login` | email, password →200 본인 정보, 세션 교체 | CSRF 필요 |
| POST `/auth/logout` | 빈 요청 →200 signedOut | CSRF 필요, 세션 무효화 |
| GET `/mock/health` | DB 상태와 LOCAL_MEMBER_SESSION 경계 | 공개 |
| GET `/packs`, `/packs/{id}` | 공용 Mock 팩·카탈로그 | 공개 |
| 그 외 존재하는 API | 개인 계좌·preview·거래·추첨결과·지급·컬렉션·내역·Mock 이벤트/진단 | 서버 세션 필요 |
| POST `/mock/session` | 인증된 요청에도410 LEGACY_DEMO_DISABLED | 데모 로그인 우회 불가 |

가입 중복은409 EMAIL_ALREADY_REGISTERED, 입력 오류는400 VALIDATION_ERROR, 미로그인은401 AUTH_REQUIRED, 잘못된 로그인은401 INVALID_CREDENTIALS, CSRF 오류는403 CSRF_INVALID, 시도 제한은429 TOO_MANY_ATTEMPTS다. 로그인 실패는 존재하지 않는 이메일/잘못된 비밀번호/사용 중지 계정에 같은 문구를 사용한다. 다른 회원 리소스는 존재 여부를 숨겨404로 응답한다. 요청 DTO의 미정의 항목은400으로 거부한다.

## 세션과 로컬 보안 경계

세션 쿠키 `ORIPA_SESSION`은 HttpOnly, SameSite=Strict, Path=/api다. 서버 메모리 세션의 기본 유휴 만료는30분이다. 로그인 시 세션 ID와 CSRF를 교체하고 로그아웃 시 서버 세션을 무효화한다. API를 재시작하면 다시 로그인해야 하지만 회원·거래·카드는 PostgreSQL에 남는다.

CSRF는 Spring Security6.5의 SPA 패턴을 사용한다. 먼저 `/auth/session`을 읽고 브라우저의 `ORIPA_XSRF` 쿠키를 같은 출처 POST의 `X-ORIPA-CSRF` 헤더로 보낸다. CSRF 쿠키는 이 동작을 위해 JavaScript가 읽을 수 있고 Path=/, SameSite=Strict다. 세션 쿠키는 JavaScript에서 읽지 못한다. 쿠키 교환 외에 토큰을 응답 JSON·문서·로그·localStorage에 저장하지 않는다. 로그인 직후 새 session 조회로 회전된 CSRF 쿠키를 확보한다.

현재 HTTP loopback 전용이므로 두 쿠키의 Secure=false다. HTTPS 운영 환경에서는 Secure=true, 별도의 출처·프록시·세션 운영 설계를 검토해야 한다. CORS는 `http://127.0.0.1:5176`과 로컬 API 자신의 출처만 허용하고 쿠키 사용을 허용한다. Host/Origin/원격주소 검사와127.0.0.1 바인딩을 유지한다. `localhost`와127.0.0.1을 혼용하지 않는다. 동일 Windows 사용자의 악성 프로그램·다른 로컬 프로그램에 대한 보안 경계까지 제공하는 것은 아니다.

기본 시도 제한은15분 동안 이메일+IP별 로그인 실패5회, IP별40회, 가입 시도20회다. 메모리에 최대 약1000개의 윈도우를 보관하고 재시작하면 초기화한다. 분산/운영용 공격 방어, 이메일 존재 여부 완전 은닉, 계정 복구 체계는 아니다. 로그에는 요청 본문·비밀번호·쿠키·인증 헤더를 출력하지 않는다.

기준 문서: [Boot3.5 관리 의존성](https://docs.spring.io/spring-boot/3.5/appendix/dependency-versions/coordinates.html), [Security6.5 세션과 명시적 저장](https://docs.spring.io/spring-security/reference/6.5/servlet/authentication/session-management.html), [Security6.5 SPA CSRF](https://docs.spring.io/spring-security/reference/6.5/servlet/exploits/csrf.html), [비밀번호 저장](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html).

## 소유권과 거래 보장

서버는 인증된 Member principal에서 UUID를 얻는다. 계좌·거래·내역·컬렉션 목록은 소유자 조건을 포함하고 상세/결과/공개확인/재시도/모의 복구·환입/진단에서도 소유권을 재검사한다. 클라이언트 목록에 `userId`를 붙여도 조회 범위가 바뀌지 않는다. 공개 팩·카탈로그와 개인 자산을 구분한다. 존재하지 않는 목표·설정·결제 API는 새로 만들지 않았다.

멱등키는 사용자+clientRequestId 범위다. 같은 회원의 동일 요청 동시10회는 opening/transfer/grant 각1개로 수렴하며, 다른 payload는409다. 다른 회원이 같은 키를 써도 각각 본인의 거래를 만든다. 금융 미확정 제한도 사용자별이다. outbox/provider/복구는 opening의 DB 소유자와 고정 외부 키를 따라 처리하며 웹 요청의 임의 userId나 전역 데모 사용자로 처리하지 않는다. 복합 FK·유일 제약·트랜잭션·카드 draw 고정·환입 이력 규칙은 유지한다.

브라우저 개인 상태는 로그인 전환/로그아웃 시 즉시 비우며 지연 도착한 다른 회원 응답은 적용하지 않는다. 서버 pending-request/수취계좌 캐시는 회원 UUID를 포함한v2 키로 분리한다. 쿠키가 공유되는 다른 탭에는 인증 변경을 알리고 focus/pageshow에 세션을 확인한다. 이전 localStorage v1 기록은 건드리지 않는다. 서버 장애·로그인 실패를 브라우저 Mock 원장으로 자동 대체하지 않는다.

## V3 마이그레이션·백업·롤백

`backend/src/main/resources/db/migration/V3__local_members.sql`은 app_user에 이메일·닉네임·해시·email_verified 및 UNIQUE/CHECK를 추가한다. V1/V2를 수정하거나 기존 행·거래·카드를 삭제하지 않는다. 기존 데모 행의 이메일/해시는 NULL이고 로그인 자격증명이 없다. 개발·테스트 DB 모두 Flyway1~3 성공을 실제 확인했다. 기존 승인 DB 역할/권한/암호는 바꾸지 않았고 새 DB 계정을 추가하지 않았다.

변경 전 백업: `.local/private/backups/pre-auth-20261027-071230/`의 `dev.dump`, `test.dump`, `source.zip`. PostgreSQL custom dump이며 pg_restore --list로 목록을 확인했다. 실제 전체 복원 시험은 하지 않았다. 디렉터리는 기존 현재 Windows 사용자 전용 private ACL을 상속한다. 비밀 DB 설정과 백업은 Git 제외다.

자동 down migration은 제공하지 않는다. 가입 이후 컬럼을 단순 삭제하면 회원 자격증명을 잃으므로 원복하지 않는다. 복원이 필요하면 앱을 중지하고 현재 DB를 추가 백업한 뒤, 대상/복원 시점/손실 범위를 확인하고 별도 DB에 복원·검증하는 절차를 먼저 정한다. 기존 개발 DB 삭제/초기화/백업 덮어쓰기는 수행하지 않았다.

## 개발 검사와 화면설계 보완

```powershell
cd C:\workspace\oripa-savings
npm.cmd run typecheck
npm.cmd test
npm.cmd run build
npm.cmd run build:server
.\scripts\Backend.ps1 -Action test -Offline
.\scripts\Backend.ps1 -Action build -Offline
```

Backend test는 실행 중인 전용 PostgreSQL 테스트 DB를 사용한다. `-UnitOnly`면 DB 검사는 skip이므로 실제 DB 통과로 세지 않는다. 인증 테스트는 테스트 DB에 무작위 합성 회원만 만든다. JAR 재빌드는 실행 중 API/UI를 해당 스크립트로 중지한 뒤 수행하고 다시 시작한다.

실제 UI 자동화 `tests/auth-ui.mjs`는 별도 Edge 컨텍스트2개와 테스트 DB API를 사용한다. API/UI를 테스트 DB로 시작한 상태에서만 실행 가능하며 스크립트가 프로젝트 API/UI를 재시작하고 끝에 개발 DB로 복귀한다. 사용 중인5176 세션이 있으면 실행하지 않는다. 시연용 비밀번호는 프로세스 메모리에만 있고 출력하지 않는다. `tests/auth-finish.mjs`는 이번 검수의 중간 결과6개를 이어받은 복구 전용 도구이며 일반 반복 검사 진입점이 아니다. 이번 실제 실행 결과는 별도 검증 기록을 참고한다.

기존 화면설계 v3.0 HTML 원본은 보존했다. 신규 AU-01 로그인, AU-02 회원가입 화면과 전역 로그인 가드/본인 닉네임·로그아웃/세션 만료 안내가 추가되었다. SC 화면의 개인 데이터 저장 권위는 서버와 DB이며 기존 고정 데모 로그인 설명은 SERVER 모드에 적용되지 않는다. BROWSER_MOCK 모드는 기존5175/localStorage 시연으로 유지되며 회원 보안을 입증하는 모드가 아니다.

미구현: 이메일 인증/발송, 비밀번호 재설정·변경, OAuth·MFA, 운영 HTTPS·공개 배포·영속/분산 세션, 실서비스 가입 운영정책. 실제 본인확인·계좌 연결·은행 송금·결제·구독도 제외다. 앱은 계속 `FINANCE_PROVIDER=MOCK`, `ALLOW_LIVE_TRANSFERS=false`만 허용한다.
