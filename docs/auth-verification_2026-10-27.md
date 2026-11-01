# ORIPA 회원 기능 실제 검증 기록 — 2026-10-27

대상: `C:\workspace\oripa-savings`, Windows 로컬 Java17/Boot3.5.16/Security6.5.11/MyBatis/PostgreSQL17.11/Vue3. 금융은 MOCK, 실제 돈 이동 없음. 승인된 기존 전용 DB·역할·암호를 재사용했고 테스트용 로그인 회원은 `oripa_mock_test`에만 생성했다.

## 실행 결과

| 검사 | 실제 결과 | 증거 |
|---|---|---|
| Java 실제 PostgreSQL 금융 회귀 |12/12 PASS, 실패0·skip0 | `backend/target/surefire-reports/local.oripa.PostgresTest.txt` |
| Java 실제 PostgreSQL/HTTP 인증 |6/6 PASS, 실패0·skip0 | `backend/target/surefire-reports/local.oripa.AuthPostgresTest.txt` |
| Java Rules·Mapper |6/6 PASS, 실패0·skip0 | 해당 RulesTest5·MapperTest1 보고서 |
| 프런트 단위/전송/멱등성 |32/32 PASS | `npm.cmd test` 실제 출력 |
| Vue 타입 검사 |PASS | `npm.cmd run typecheck` |
| BROWSER_MOCK·SERVER 두 빌드 |각 PASS | `npm.cmd run build`, `npm.cmd run build:server` |
| 실제 회원 UI |8개 시나리오 PASS | `test-results/auth-ui.json` |
| 기존 브라우저 Mock 회귀 |14개 PASS, 별도 cross-tab PASS | `browser-report.json`, `cross-tab-report.json` |

24개 Java 검사 중18개가 실제 PostgreSQL 통합이고6개가 DB 없이 가능한 검사다. H2/mock 결과를 실제 DB 통과로 대체하지 않았다. 브라우저 Mock14개 및 Web Locks 검사는 서버 인증/DB 보장 근거로 세지 않는다. 인증 전용 UI8개도 내부 단언 개수를 개별 테스트 개수처럼 부풀리지 않았다.

`AuthPostgresTest`는 정규화 이메일/중복/BCrypt, 데모 비상속, 익명→로그인 세션 ID 교체, HttpOnly/SameSite 쿠키, 로그아웃 후 이전 쿠키401, CSRF 누락403, 잘못된 Origin403, 요청 userId 거부, 옛 데모 헤더 우회 거부, A/B IDOR404, 같은 키의 회원별 독립성, 동일 회원 동시10회 거래·카드1건, 실제 세션 만료 후401/재로그인, 공통 실패 문구/시도 제한429를 검증한다.

금융 회귀12개는 실제 유일 제약/트랜잭션을 사용한 동일 요청·충돌·계좌 재검증·실패 미지급·UNKNOWN/DEBIT_ONLY 차단·provider 접수 후 응답 유실 복구·이벤트 중복/역순·동일 draw 지급 재시도·환입/지급 경합·KST 합계 등을 확인했다. 인증 적용 후 원래 검사를 다시 실행했다.

## 실제 화면8개

1. 비로그인 개인 화면 진입 시 로그인으로 이동. 실제 API가 세션 인증과 테스트 DB를 사용함을 확인.
2. 독립 Edge 컨텍스트 A/B에서 각각 화면으로 회원가입·로그인. 개인 계좌3개가 서로 다르고 시작 컬렉션/내역0, 기존 데모 자산 상속 없음.
3. A가 화면에서 모의 송금·카드 공개 후 새로고침. 동일 grant가 유지되고 본인 컬렉션/내역에 표시.
4. B가 A의 거래 상세/결과/공개/환입/진단/계좌 ID를 직접 호출하면404. B 목록은 비어 있음.
5. A의 UNKNOWN을 새로고침 후 복구하고 A만 새 송금 차단. B는 같은 clientRequestId로 별도 송금 성공. A를 확정 성공으로 복구해 provider 제출1회·카드1회 확인.
6. 로그아웃/뒤로가기에서 개인 화면이 남지 않음. 같은 브라우저를 B로 로그인하면 A 내역이 나타나지 않고 다른 B 컨텍스트 세션은 유지. 기존 localStorage 합성 sentinel도 유지.
7. 테스트 DB에서 실제3초 세션 만료 → 로그인 안내 → 재로그인. API 프로세스 재시작 후 같은 회원·opening·grant가 DB에 남고 다시 조회됨.
8. 개발 DB로 복귀한 최종 로그인/가입 화면 확인. JavaScript page error0, 외부 요청0. `auth-ready-login.png` 저장 후 눈으로 가독성과 실제 MOCK 문구를 확인.

실행 경과를 숨기지 않는다. 첫 UI 실행은 앞6개를 통과한 뒤 API 재시작 제어의45초 드라이버 제한에 걸렸다. 프로세스/로그/health를 먼저 확인해 실제 API가 기동된 상태임을 확인했고 불확실한 시작 작업을 반복하지 않았다. `auth-finish.mjs`로 테스트 DB의 새 합성 회원을 사용해 남은2개를 이어 검증했다. 제어 도구는 파일 FD 출력/비동기120초 한도로 보완했고 앱 기동 readiness는90초다. 최종8개 보고서는 이 두 실행을 합친 기록이다. 이후 제어 도구 수정은 구문 검사했으며 전체8개를 하나의 새 실행으로 재수행했다고 주장하지 않는다.

API 프로세스 재시작 영속성은 이번 회원 UI에서 실제 확인했다. PostgreSQL 자체 중지/재시작 영속성은 인증 전 금융 MVP 검사에서 확인했으며 이번 인증 단계에서 DB 프로세스를 추가 재시작하지 않았다. 백업 dump의 목록 검사는 했으나 전체 복원 훈련은 미실행이다.

## 최종 상태와 데이터 보존

최종 health: `UP / POSTGRESQL / oripa_mock_dev / oripa_app / LOCAL_MEMBER_SESSION`. Flyway 성공 마이그레이션3개, 개발 DB 로그인 자격증명 행0개, 기존 데모 사용자1개의 이메일·해시NULL을 실제 SQL로 확인했다. 기존 계좌·거래·카드 소유자를 옮기지 않았다. 테스트 회원의 무작위 비밀번호·세션·CSRF 값은 문서/JSON 보고서에 기록하지 않는다.

API8087·SERVER UI5176·전용 DB55437을 실행 상태로 남긴다. 사용자 기존5175는 HTTP200이며 종료/초기화하지 않았다. DB/API/UI는 loopback에만 바인딩되어 있다. 앱 DB 역할의 superuser/createdb/createrole/replication은 모두false다. DB 역할·암호·서비스·방화벽 권한 변경 없음. Git commit/push·외부 배포·실제 금융 연결 없음.

원본 화면설계 v3.0 HTML은 변경하지 않는다. 새 인증 화면과 동작은 `auth-local-v1_2026-10-27.md`에 별도 보완했다. 로그/비밀 파일 ACL·Git 제외·원본 무결성의 최종 확인값은 `test-results/auth-final.json`과 `postgres-security.json`에 기록한다.

남은 한계: 이메일 소유 확인·재설정 메일·OAuth/MFA·운영 세션/HTTPS·공개 서비스 보안 검토는 미구현. 15분 메모리 기반 시도 제한은 운영용 분산 방어가 아니다. 동일 PC 로컬 데모용이며 실제 자금/결제/구독을 지원하지 않는다. 현재 구현 범위의 승인 대기나 알려진 실행 차단은 없다.
