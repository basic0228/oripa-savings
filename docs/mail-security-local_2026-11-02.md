# 이메일 인증·비밀번호 재설정 — 로컬 구현/검증

2026-11-02. 소스는 로컬 미커밋 상태다. 운영은 기존7432e88c이며 이번 기능은 push/배포하지 않았다. 실제 메일 발송기·발송업체·외부 API 키는 연결하지 않았다. 기본 DISABLED이며 기존 가입/로그인/가상 수집은 계속 사용 가능하다.

## 동작과 API

JSON /api/v1, 기존 MOCK 메타·오류 형식을 사용한다. 모든 POST는 기존 세션 CSRF/Origin 검사와 알 수 없는 필드 거부를 유지한다. 사용자ID는 principal에서만 읽는다.

| POST 경로 | 요청 | 동작 |
|---|---|---|
| /auth/password-reset/request | email | 알려진/없는 계정 모두 같은200 accepted/문구. 사용자별 발송 실패도 같은 응답이며 기존 유효 링크는 유지 |
| /auth/password-reset/confirm | token,newPassword | 일회성 소모, BCrypt12 변경, 소유자 credential_version+1, 기존 세션 다음 요청부터 무효화, 현재 브라우저도 로그아웃 |
| /auth/email-verification/request | 빈 객체 | 로그인한 본인의 주소만 발송 대상으로 선택; 이미 인증됨이면 안전하게 종료 |
| /auth/email-verification/confirm | token | 이메일 소유 확인만 갱신. 로그인·송금·카드 지급 없음 |

GET /auth/session은 실제 emailVerified와 mailCapabilities를 반환한다. 기본 두 capability=false, delivery=DISABLED. LOCAL_STUB은 정확한 loopback oripa_mock_test DB에서만 허용하고 개발DB/공개모드/SMTP·LIVE 설정은 시작 거부한다. 테스트 JVM 메모리함 최대100건이며 외부 발송·공개 inbox·파일 저장은 없다. 실제 사용자가 로컬 페이지에서 메일을 받도록 만든 상태가 아니다.

인증24시간/재설정30분, SecureRandom32바이트 bearer를 SHA-256으로만 DB 저장한다. email hash/purpose/credential version/만료/소모·재발급 상태를 함께 확인한다. 사용자→토큰 행 잠금 순서로 동시10회 중1회만 성공한다. 재발급은 같은 목적의 이전 토큰을 무효화하며 발송 실패 시 트랜잭션이 롤백된다. 비밀번호 재설정은 해당 사용자의 남은 링크를 모두 무효화한다. 실제 외부 발송기를 붙일 때는 네트워크 호출을 현재 DB 트랜잭션에 넣지 말고 별도 mail outbox/비동기 전송·재시도 설계를 추가해야 한다.

계정 존재 여부에 따라 정상 응답·발송 실패 응답이 달라지지 않는다. 정상 처리에 최소300ms 응답시간을 두었다. 이는 부하·지연에 대한 완전한 constant-time 증명이 아니다. 실제 발송 연동 전 비동기 처리와 계측 기반 열거 방지 점검이 필요하다. IP30/이메일 hash3/15분, 인증 재요청 사용자3/15분, 토큰 확인 IP30/15분의 bounded JVM 메모리 제한이다. 재시작/다중 인스턴스에 걸친 공유 제한은 미구현이다.

## 화면·호환

/forgot-password, /reset-password, /verify-email 및 보호 /account/security를 추가했다. 토큰은 URL hash 안에서 읽은 뒤 router.replace로 제거하고 메모리에서만 사용한다. GET 진입만으로 소모하지 않고 확인 버튼이 필요하다. localStorage/sessionStorage에 저장하지 않는다. 토큰 없는 새로고침은 원래 안내 링크를 다시 열도록 안내한다. 만료·실패·재요청·429·375px·키보드 흐름을 검사했다.

확인·재설정 경로는 returnTo로 사용할 수 없고 안전한 내부 화면만 허용한다. 외부 redirect/사용자 임의 redirect 필드는 받지 않는다. 재설정 후 자동 로그인·행위 재전송 없이 로그인 화면으로 보낸다. 비밀번호/개인 화면 캐시를 비우고 다른 탭에 세션 변경을 알린다. 이메일 인증 성공은 로그인 상태를 만들지 않는다. 동일 회원의 세션 재확인으로 결과 화면이 재마운트되던 로컬 UI 문제는 App watcher를 사용자ID/readiness의 개별 소스로 바꿔 해결했다.

기존 회원을 강제 차단하거나 인증됨으로 일괄 변경하지 않는다. 기존 email_verified=false 유지, 새 컬럼 version=0으로 보완한다. 계정별 계좌/기록/컬렉션 소유권과 이전 draw/grant는 변경하지 않는다. 로컬 개발DB에는 이번 migration을 적용하지 않았고 기존 API8087 JAR도 교체하지 않았다.

## 마이그레이션·적용 보류

로컬 V7 / 공개 V9는 app_user 컬럼3개와 member_mail_token/index를 추가한다. 기존 migration/팩/보상/금액/원장은 수정하지 않는다. PostgreSQL 테스트DB와 별도 공개 bootstrap schema에서 실제 실행했다. 운영/개발DB 적용은 아직이다. 배포 전 최신 복구 가능 백업과 migration 검토가 필요하다. 롤백은 테이블/기존 비밀번호/기록 삭제 없이 메일 기능을 끄고 호환 앱으로 복귀한다. 버전 검사 없는 구버전으로 내려갈 경우 모든 앱 인스턴스 세션을 무효화해야 하며 운영 DB를 과거 덤프로 통째로 덮어쓰지 않는다.

## 재현과 실제 결과

- npm test:42/42; npm run build 및 npm run build:server: 타입검사/빌드 PASS.
- powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Verify-PublicBuild.ps1: 실제 PostgreSQL17.11/전용 oripa_mock_test, Java55/55, 실패/오류/skip0, 공개 JAR BUILD SUCCESS. 원래46개 회귀+메일/운영9개. 실제 random-port Spring HTTP/세션/CSRF를 사용하며 H2 대체가 아니다.
- 로컬 서버UI5176 실행 중 node tests/member-mail-ui.mjs:7/7. 이 브라우저 검사는 메일 API 응답 fixture이며 실제 API/DB 검증은 위 Java와 분리한다. 외부 발송/DB 쓰기0.
- test-results/mail-ops-java-final.log, mail-ops-frontend-final.log, mail-ops-ui.json. 사전검수 격리 위치: C:/workspace/oripa-savings/.local/deploy-check-3fdd040660064ff4a5af57cd0145793d . 기존 API JAR/프로세스는 교체하지 않는다.

실제 발송 연동 전 결정/별도 승인: 발송업체·발신도메인/주소·DNS 검증 범위, 비용, 자격증명 보관/지속 접근 설정, 메일 outbox와 발송 실패 관측. 실제 사용자 메일 전송·신규 가입/키·OAuth 설정은 실행하지 않았다. 비밀번호를 채팅으로 요구하지 않는다.

기준 문서: [Spring Security CSRF/SPA](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html), [OWASP Forgot Password](https://github.com/OWASP/CheatSheetSeries/blob/master/cheatsheets/Forgot_Password_Cheat_Sheet.md). 기본 CSRF와 일회성·만료·동일 응답 원칙에 맞춰 구현했으며 전체 보안 인증을 받았다는 뜻은 아니다.
