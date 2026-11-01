# 체험팩 ‘다시 체험하기’ 초기화 수정 — 2026-11-01

범위: 배포 기준 f8d42ebfcf2880565425099a283d3cf518a321a3의 체험팩 UI만 수정했다. 로컬 검증 후 사용자가 온라인 반영을 승인했으며, 기존 비공개 GitHub main과 Railway 자동 배포를 사용한다. DB·회원·거래·서비스 설정·자격증명은 변경하지 않는다. 최종 커밋·배포 상태와 공개 검증 결과는 test-results/preview-reset-deployment.json에 기록한다.

## 원인과 변경

기존 replay 함수는 state를 closed로 바꾼 직후 open()을 호출했다. 실제 수정 전 로컬 화면에서 재체험 클릭 직후 opening, 850ms 뒤 revealed가 확인됐다. API 호출은 없었으나 사용자의 두 번째 개봉 입력 없이 자동으로 다시 열렸다.

현재 replay는 진행 타이머를 정리하고 closed 상태로만 돌아간다. 결과 카드·CTA·개봉 빛과 애니메이션이 제거된 닫힌 팩을 유지하며, ‘체험 팩 열기’를 다시 클릭하거나 Enter/Space로 실행해야 기존 개봉 연출과 같은 예시 카드가 나타난다. 개봉 타이머 700ms, 축소 모션의 즉시 개봉, 저장되지 않는 예시 카드, API·거래·발급·인증 계약은 바꾸지 않았다. 포커스를 자동으로 새 버튼에 옮기지 않으므로 반복 키 입력으로 다시 열리지 않는다. Tab으로 개봉 버튼에 접근할 수 있다.

## 실행한 검증

- `node tests/preview-reset-ui.mjs`: 로컬 Vue 화면 검사 8개 PASS. 익명 화면과 합성 로그인 UI fixture, 초기화 후 850~950ms 유지, 연속 클릭, 명시적 재개봉, Enter/Space, Tab·포커스, 개봉 중 이탈 후 재진입, 320px·reduced-motion을 확인했다.
- 체험 동작 중 API 요청0, localStorage/sessionStorage 변경0, 전체 검사 API 쓰기0·외부 요청0·페이지 오류0. 신규 회원·거래·카드 지급을 만들지 않았다. 로그인 fixture는 UI 상태 검사이며 실제 서버 로그인/DB 통합검증을 대신하지 않는다.
- `npm test`: 37개 PASS, 실패·skip0. 인증 전송/회원 응답 분리, 안전한 복귀 경로, 모의 거래 규칙을 포함한다.
- `npm run build`, `npm run build:server`: vue-tsc 타입 검사와 BROWSER_MOCK/SERVER 빌드 모두 PASS.
- 수정된 기존 first-pack-ui.mjs 및 railway-ui.mjs는 구문 검사 완료. 전체 실행 시 서버 제어 또는 공개 데이터 생성을 하므로 이번에는 실행하지 않았다. 두 스크립트의 재체험 기대값은 닫기→명시적 재개봉으로 맞췄다. Java/PostgreSQL 통합검사는 이번 좁은 UI 변경에서 재실행하지 않았다.

실행 주소: http://127.0.0.1:5176/ (사용자 기존 프로세스 유지). 검사 브라우저는 독립 컨텍스트이며 종료했다. 기존 브라우저 저장 데이터·계정·로컬 DB·5175 서버를 초기화하거나 중지하지 않았다.

결과: `test-results/preview-reset-before.json`, `test-results/preview-reset-ui.json`, `test-results/preview-reset-anonymous.png`, `test-results/preview-reset-member.png`, `test-results/preview-reset-mobile.png`. 캡처의 닫힌 팩과 320px 레이아웃도 시각 검수했다.

## 공개 검증 실행

ORIPA_PREVIEW_ORIGIN 환경 변수를 https://oripa-app-production.up.railway.app 으로 지정하고 node tests/preview-reset-ui.mjs를 실행한다. 허용한 로컬/공개 주소 외에는 거부한다. 공개 결과는 test-results/preview-reset-public.json과 preview-reset-public-*.png에 따로 저장해 로컬 검증을 보존한다. 독립 브라우저의 익명 화면과 합성 로그인 UI fixture만 사용하며, API 쓰기를 차단하고 회원가입·로그인·송금·카드 지급은 실행하지 않는다. 실제 인증/DB 전체 검증이 아니라 이번 UI 초기화 동작에 한정된 검증이다.
