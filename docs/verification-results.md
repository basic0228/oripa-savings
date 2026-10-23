# 실제 실행 검증 결과

2026-10-23 / Windows / Node 22.17.1 / npm 10.9.2 / 설치된 Microsoft Edge headless.

이 결과는 로컬 브라우저 데모 범위다. 서버 인증·DB 트랜잭션·실제 금융 멱등성 검증이 아니다.

| 검사 | 실행 | 실제 결과 |
| --- | --- | --- |
| Vue/TypeScript 타입 검사 | `npm run typecheck` | 종료 코드 0 |
| 정적 프로덕션 빌드 | `npm run build` | 종료 코드 0, 45 modules, dist/index.html·CSS·JS 생성 |
| 원장/설정 자동 테스트 | `npm test` | 25 tests / 25 pass / 0 fail |
| UI 흐름·반응형 | `npm run test:browser` | 14 checks / 14 pass, browser errors 0, attempted external requests 0 |
| 두 탭 실제 Web Locks 동시성 | `npm run test:cross-tab` | 종료 코드 0, 동시 10회→opening 1 / transfer 1 / provider submit 1 |

## 테스트가 확인한 내용

- 사전 조회·부분 슬라이더·닫기에서 opening/transfer 생성 없음.
- 같은 키·같은 payload 동시 10회가 opening/transfer/모의 provider 각각 1건과 grant 1건으로 수렴. 같은 키의 다른 payload는 IDEMPOTENCY_CONFLICT.
- 요청 amount/userId/card 주입, 잘못된 식별자, 구버전 팩, 수취 UNKNOWN 샘플 차단.
- UNKNOWN·DEBIT_ONLY에서 모의 합계 0, 카드 0, 새 송금 차단, 재진입 후 동일 거래 조회. DEBIT_ONLY는 opening UNKNOWN, 직접 FAILED 금지.
- 최종 실패는 카드 미지급. 실패 확정 뒤 새 키로 만든 다음 시도는 새 opening.
- 저장된 outbox 의도 복원, 모의 provider 수락 응답 유실 fixture에서 같은 provider key 조회 우선. 이는 브라우저 상태 fixture이며 독립 금융사 장애/서버 재기동 보장이 아니다.
- 지급 지연 시 고정 draw 재사용. 이미 수취 성공한 지급 대기 건은 다음 금융 거래를 막지 않음.
- 재개봉·reveal 반복·새로고침 시 같은 grant/card 재사용.
- 지연 실패 이벤트로 성공 상태 후퇴 없음. 환입은 종결 REVERSED와 REVOKED, 이력 보존. 지급/환입 직렬 경합의 최종 활성 지급 0.
- KST 월 경계, 환입 원금 제외, 같은 카드 ×수량 집계와 일부 지급 철회.
- LIVE provider, ALLOW_LIVE_TRANSFERS=true, 금융 HTTP URL, 자격증명 참조 설정 각각 시작 거부.
- Edge에서 데스크톱 홈/처리/결과/컬렉션/내역·미확정 복구·실패·출금만 확인, 390px 모바일 송금·결과. 가로 overflow 없음, 실제 외부 HTTP 요청 시도 없음.

## 실행 중 발견하고 수정한 사항

- 초기 상대 import 경로·Web Locks 함수 타입을 수정한 뒤 타입 검사/빌드를 통과했다.
- 첫 UI 테스트는 시나리오 사이의 테스트 초기화가 자동 거래 복구와 경합해 시간 초과했다. 테스트가 저장소를 먼저 비우고 새 문서를 열도록 수정한 뒤 14항목 전체 통과했다. 첫 실패를 통과로 집계하지 않았다.
- Computer Use 브라우저 연결은 2회 시간 초과했다. 설치된 Edge를 사용하는 프로젝트 Playwright 검증으로 대체했다. 브라우저/시스템 런타임을 다운로드·설치하지 않았다.
- 첫 두 탭 테스트는 앱 첫 로딩 30초 제한에서 실패했다. 탭을 순서대로 준비하고 동시 요청 단계만 병렬로 다시 검증했다. 초기 실패를 통과로 집계하지 않았다.
- 스크린샷을 읽어 모바일 대표 팩의 텍스트·카드 간격을 조정했다. 이후 정적 빌드를 다시 통과했다.

## 증거 파일

- `test-results/browser-report.json`: 14개 UI 검증 결과와 오류/외부 요청 목록
- `test-results/desktop-home.png`, `desktop-result.png`, `desktop-unknown.png`
- `test-results/mobile-home.png`, `mobile-result.png`
- `test-results/cross-tab-report.json`: 성공한 경우 두 탭의 실제 Web Locks 결과

스크린샷은 샘플 데이터만 포함한다. Library 업로드·외부 공유는 하지 않았다.

## 아직 검증하지 않은 것

Spring Boot/MyBatis/PostgreSQL/Flyway 실행, 받은 DDL 구문 실행·DB 동시성, 서버 재시작/outbox lease/행 잠금, 인증·다른 사용자 404, 동의 만료·실제 권리 만료, 완전한 이벤트 dedup·대사 케이스, 실제 은행·계좌·API, Android/iOS 실기기, 스크린리더·전체 접근성, 실금융·외부 배포. AT-13~AT-26의 서버 수용 검증을 완료했다고 표시하지 않는다.

## 후속 실행 패키지 인계

UI/브라우저 Mock 단계로 범위를 고정한 뒤 `delivery-tools/`에 정적 로컬 실행 도구만 추가했다. 업무 서버/DB 범위를 확장하지 않았다. 이번 패키징에서 `npm test` 25/25와 타입 검사 포함 빌드를 다시 통과했다.

실행 ZIP은 `deliverables/ORIPA-UI-Demo-2026-10-23.zip`, 자체 포함 보고서는 `deliverables/ORIPA-UI-Report.html`이다. 보고서에는 정적 생산 빌드에서 새로 캡처한 화면 8장과 구현/미구현/실제 테스트 결과를 내장했다. 개발 종속성·node_modules·캐시·원본 개인 문서·브라우저 저장값·다른 프로젝트 자료를 넣지 않았다.

포트 4173이 이미 사용 중이어서 기존 프로세스를 건드리지 않고 안내된 대체 명령 `node .\serve-demo.mjs --port 4174`를 사용했다. 정적 실행 패키지는 npm 설치 없이 시작했고 실행/UI/안전 경계 8개 검사를 통과했다. ZIP을 새 디렉터리에 재추출한 뒤 같은 8개 검사를 반복했다. 최종 실제 경로·크기·SHA-256 및 최종 재추출 검증 결과는 `deliverables/DELIVERY-VERIFICATION.json`과 `deliverables/SHA256SUMS.txt`를 기준으로 확인한다.
