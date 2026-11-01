> 과거 DB 미승인 체크포인트입니다. 승인 후 완료된 현재 상태는 local-backend-v2_2026-10-27.md / postgres-validation_2026-10-27.md를 따릅니다.

# 백엔드 연결 준비 검증 기록 — 2026-10-27

현재 단계: **DB 없이 가능한 코드·문서·검사를 완료한 체크포인트**. 전용 DB 역할/암호/ACL 설정은 별도 사용자 승인 대기다. 실제 PostgreSQL 저장소가 실행·검증되었다고 보고하지 않는다.

## 복구와 보존

- 연결 복구 후 확인 결과, 중단 직전 문서 3개와 MapperTest는 존재하지 않았다. 부재 확인 뒤 새 파일로 저장하고 읽기를 확인했다.
- 기존 화면설계 v3.0 HTML은 2721040 bytes, SHA256 `36da29b9f20627b132e1fb238e0a1130ce8e2c738dde1cfc38112eed493c4a93`로 이전 검증값과 일치한다. 기존 설계 원본을 덮어쓰지 않았다.
- 사용자 5175 서버를 종료/초기화하지 않았다. 기존 사용자 브라우저 저장소에 접근하지 않고 별도 Headless Edge 컨텍스트와 합성 자료를 사용했다.
- 5173은 복구 직후 이미 종료되어 있었다. 후속 UI 검사는 자체 Vite 서버를 만들고 finally에서 닫았다. 최종 포트 상태는 별도 확인했다.
- DB 데이터 디렉터리와 private 암호 폴더는 존재하지 않는다. initdb/역할/암호 생성·저장·ACL 설정·서비스/방화벽 변경은 실행하지 않았다.

## 실행한 검사

| 환경/명령 | 실제 결과 | 해석 |
|---|---|---|
| `npm.cmd run typecheck` | 통과 | 최신 Vue/TypeScript |
| `npm.cmd test` | 30/30 통과 | 기존 브라우저 원장25 + 서버 전송 단위5. 서버/DB 보장 아님 |
| `npm.cmd run build` | 통과 | 브라우저 모드 dist |
| `npm.cmd run build:server` | 통과 | 명시적 SERVER 모드 dist-server |
| `scripts/Backend.ps1 -Action test -UnitOnly -Offline` | Java5 + Mapper XML1 통과, PostgreSQL9 skip | SQL 실행/DB 트랜잭션 증명 아님 |
| `scripts/Backend.ps1 -Action build -Offline` | 통과 | Java17 실행 JAR 생성 |
| `node tests/backend-startup.mjs` | 4/4 통과 | JAR이 LIVE/실제 전송 허용/금융URL/미설정 DB암호를 DB 연결 전에 차단 |
| `node tests/server-offline.mjs` | 5/5 통과 | 실제 API 미실행 상태에서 안내·Mock 고지·합성 기존 원장 보존·브라우저 대체 금지 |
| `node tests/server-request-ui.mjs` | 2/2 통과 | HTTP fixture로422 재진입/503 동일 키 유지 확인. 실제 API/DB 통합 아님 |
| `tests/browser.mjs` | 14/14 통과 | 자체5173 Vite, Headless Edge, 기존 브라우저 데모 회귀 |
| `tests/cross-tab.mjs` | 동시10회→원장/송금/Mock submit 각1 | 실제 navigator.locks/localStorage. 서버 보장 아님 |
| PowerShell Parser 5개 | 문법 오류0 | 초기화/기동/종료의 실제 DB 실행 검증 아님 |

서버 오프라인 검사 중 초기 홈이 API 팩 목록 도착 전에 첫 항목을 참조하는 오류를 발견해 수정했다. 초기 복구/목록 로딩을 기다리고 빈 목록을 방어하도록 했다. 수정 뒤 오프라인 검사·타입·두 빌드·기존 UI 회귀를 다시 실행해 통과했다. 오프라인 캡처 `test-results/server-offline.png`도 눈으로 확인했다.

명확한 사전 거부(400/422/팩 버전409)는 서버 모드 요청 캐시만 정리한다. OPENING_IN_PROGRESS는 기존 거래를 조회한다. 접수 여부가 불명확한503/타임아웃/유효하지 않은 응답 및 멱등 충돌은 원래 요청 키를 유지한다. 브라우저 데모의 기존 원장 키는 변경하지 않는다.

## 산출물과 증거

- JAR: `backend/target/oripa-mock-backend-0.2.0.jar`, 27551042 bytes, SHA256 `b880cfc92c4b7e5aa14a0949c6b5015a62668508d0546033b0f9bfcae280a496`.
- 실제 Java 결과: `backend/target/surefire-reports/`.
- 런타임 결과: `test-results/backend-startup.json`, `server-offline.json`, `server-request-ui.json`.
- 브라우저 회귀 결과와 캡처: `test-results/`.
- 실행/승인 안내: `local-backend-v1_2026-10-27.md`.
- 계약/차이: `api-backend-v1_2026-10-27.md`, `screen-v3-backend-supplement_2026-10-27.md`.

## 승인 후에만 진행할 항목

전용 데이터 폴더, localhost:55437, oripa_owner/oripa_app, 개발/테스트 DB, 무작위 암호의 Git 제외 저장 및 현재 Windows 사용자 전용 ACL을 승인받아야 한다. 복구 알림은 이 승인으로 해석하지 않았다.

승인 뒤 실제 PostgreSQL에서 Flyway/트리거, 동시 요청·멱등성·실패/미확정·수취/지급·환입 경합·KST 합계·서버 재시작/outbox 복구와 Vue 전체 흐름을 검증해야 한다. 아직9개 통합 검사를 통과로 집계하지 않으며, 별도의 프로세스 재시작 검증도 필요하다. 현재 DB/API 서버는 실행하지 않는다. Git commit/push·Library 업로드·외부 배포·실제 은행 연결은 하지 않았다.
