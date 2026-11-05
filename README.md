# ORIPA 로컬 모의 저축 앱

## 최신 보안 수정과 DB 검증 (2026-11-05)

[릴리즈 범위·검증·한계](docs/security-release_2026-11-05.md). PostgreSQL17.11의 일회용 DB에서 116개를 포함한 Java237/237, 프런트50/50 및 두 모드 빌드를 확인했습니다. 미확정 결과의 재송금/부적절한 중단을 막고 요청 크기 제한·의존성 패치·MyBatis UUID 바인딩 호환을 적용했습니다. DB 마이그레이션·실제 키 설정/회전·보상/금액 정책은 바꾸지 않습니다.

기존 PostgreSQL/Maven/Java/Python이 준비된 현재 Windows PC에서는 아래 명령으로 **기존 DB 암호 없이** 새 테스트 클러스터를 만들고 검사 후 정리할 수 있습니다. 새 도구를 자동 설치하지 않으며 기존 개발/운영 DB나 `.local/private`는 사용하지 않습니다.

```powershell
cd C:\workspace\oripa-savings
powershell.exe -NoProfile -File .\scripts\Run-SecurePostgresTests.ps1 -DisposableCluster -CheckOnly
powershell.exe -NoProfile -File .\scripts\Run-SecurePostgresTests.ps1 -DisposableCluster
```

실행기 검사만 다시 하려면 준비된 Python으로 `python -m unittest discover -s tests -p test_disposable_postgres_runner.py`, `python -m unittest discover -s tests -p test_secure_postgres_runner.py`를 실행합니다. [실제 DB 검증 기록](docs/disposable-postgres-validation_2026-11-05.md)을 참조하세요. 아래 초기 시연 기록은 해당 날짜의 과거 범위입니다. 실제 금융거래/공식 보안심사를 통과했다는 의미는 아닙니다.

> 공개 체험: **https://oripa-app-production.up.railway.app/** · [배포·검증·운영 설정 안내](docs/deployment-railway_2026-11-01.md). 비공개 GitHub main과 연결되어 push 시 자동 배포됩니다. 실제 돈은 이동하지 않으며 로컬 회원 데이터는 옮기지 않았습니다.

현재 메인 **http://127.0.0.1:5176/** 은 로그인 없이 볼 수 있습니다. 팩 소개는 공개이고 개인 계좌·모의 송금·컬렉션·내역을 선택하면 로그인 후 원래 준비/조회 화면으로 돌아옵니다. PostgreSQL·Spring Boot/MyBatis·Vue의 **회원별 데이터 분리**를 유지하며 로그인만으로 송금·개봉을 자동 실행하지 않습니다. 모든 금융 동작은 MOCK이며 실제 돈은 이동하지 않습니다.

- 가입: **http://127.0.0.1:5176/#/register** / 로그인: **http://127.0.0.1:5176/#/login**
- 미리 만든 공용 로그인 계정은 없습니다. 직접 가입하세요. 이메일 소유 확인·메일 발송·비밀번호 재설정은 미구현입니다.
- 상태: `scripts/Local-App.ps1 -Action Status`, 시작/종료: `-Action Start` / `-Action Stop`, DB 종료: `scripts/Stop-LocalDb.ps1`.
- [사용자 문구·정보 정리와 전후표](docs/ux-copy-v1_2026-10-27.md)
- [첫 저축팩 미리보기 기획·검증](docs/first-pack-preview-v1_2026-10-27.md)
- [최신 공개 탐색·로그인 복귀 흐름](docs/public-browse-v1_2026-10-27.md)
- [회원·실행·API·보안·마이그레이션 안내](docs/auth-local-v1_2026-10-27.md) · [실제 검증 결과](docs/auth-verification_2026-10-27.md)

기존5175 브라우저 데모와 localStorage 자료는 보존합니다. 새 회원은 본인 가상 계좌3개와 빈 컬렉션·내역으로 시작하며 기존 데모 자산을 자동 상속하지 않습니다. 서버 재시작 시 로그인은 다시 필요하고 DB 데이터는 유지됩니다.

## 기존 BROWSER_MOCK 시연과 초기 산출물 기록

아래의 브라우저 저장 방식·서버 미구현 설명·배포 ZIP은 초기 UI 시연에 관한 기록입니다. 최신 SERVER 모드 상태는 위 회원 안내를 기준으로 합니다. 서버 모드는 브라우저 원장을 진실 원천으로 사용하지 않습니다.
Vue 3 / TypeScript로 만든 로컬 브라우저 시제품입니다. **모든 계좌·송금·저축액·카드는 모의 데이터이고 실제 돈이 움직이지 않습니다.** 샘플 팩 선택 → 가상 계좌 선택 → 슬라이더 확인 → 처리/성공/실패/미확정 → 저장된 카드 개봉 → 컬렉션·내역 흐름을 제공합니다.

## 실행

소스를 받은 폴더에서 실행합니다:

```powershell
Set-Location .\oripa-savings
npm ci --ignore-scripts --cache .npm-cache
npm run dev
```

브라우저에서 **http://127.0.0.1:5173/** 를 엽니다. 개발 서버는 loopback에만 바인딩됩니다. 이번 환경에서 Node 22.17.1 / npm 10.9.2로 실행했습니다. 문서상 목표 Node 24는 설치하지 않았습니다.

이미 의존성이 설치된 현재 폴더에서는 `npm run dev`만 실행하면 됩니다. 같은 포트의 기존 서버가 실행 중이면 새 프로세스는 실패합니다. 사용자 기존 프로세스를 임의로 종료하지 마세요.

정적 빌드는 `npm run build`, 빌드 미리보기는 `npm run preview`로 실행합니다. 외부 배포 설정은 없습니다. GitHub 소스 저장과 실제 서비스 배포는 별도입니다.

## 체험 순서

1. 홈의 **작은 시작** 또는 오리파 탭에서 팩을 고릅니다. 샘플 금액은 1,000 / 5,000 / 10,000원입니다.
2. 샘플 생활 계좌와 샘플 적금을 확인합니다. 수취 미확인 샘플 적금은 진행을 막습니다. 실제 계좌 입력란은 없습니다.
3. **모의 송금 정보 확인**을 열고 슬라이더를 끝까지 밉니다. 키보드는 `End`로 완료하고, 중간 해제·닫기는 거래를 만들지 않습니다.
4. 기본 수취 성공은 2초 뒤 확인됩니다. 카드 한 장을 먼저 기록한 뒤 개봉 버튼/건너뛰기로 공개합니다.
5. 확인 시트의 **모의 테스트 시나리오**에서 최종 실패, 미확정, 출금만 확인, 카드 지급 지연을 선택할 수 있습니다. 실제 금융 응답을 의미하지 않습니다.
6. 미확정 상태는 새로고침해도 복원되며 새 송금을 차단합니다. 기존 거래를 조회하거나 **시연용 상태 이벤트**로 같은 건만 확정합니다. 출금만 확인한 건을 실패로 바꾸는 버튼은 없습니다.
7. 성공 후 시연용 환입 이벤트는 이력을 보존하고 카드 ACTIVE→REVOKED, 모의 저축 합계 제외로 반영합니다.

## 검증 명령

```powershell
npm test
npm run build
# 위 개발 서버가 실행 중인 별도 터미널에서:
npm run test:browser
npm run test:cross-tab
```

`npm test`는 TypeScript 도메인 코드를 컴파일한 뒤 Node test runner를 사용합니다. `npm run build`에 Vue 타입 검사가 포함됩니다. 브라우저 검증은 설치된 Microsoft Edge를 headless로 사용하며 브라우저를 새로 다운로드하지 않습니다. 다른 기존 Chromium 브라우저를 쓰려면 `$env:ORIPA_BROWSER_PATH`에 해당 실행 파일 경로를 설정합니다. 스크린샷·JSON 증거는 `test-results/`에 남습니다.

## 구조

- `apps/mobile/src/pages/`: 홈/오리파/마이, 계좌·확인, 거래 상태·결과
- `apps/mobile/src/api/`: `SavingsApi` 포트를 구현한 브라우저 Mock, provider-neutral 금융 경계, 샘플 데이터
- `apps/mobile/src/stores/`: Pinia 상태, 응답 불명 요청 키와 거래 복원
- `packages/contracts/`: UI 포트 및 향후 Spring Boot HTTP v2 DTO. HTTP 전송 코드는 없습니다.
- `docs/handoff-v2.0.md`: 전달받은 계약과 최신 정합성 결정
- `docs/schema-candidate-v2.0.sql`: 받은 PostgreSQL DDL 후보. **실행하지 않았으며 마이그레이션이 아닙니다.**
- `docs/implementation-status.md`: 원문 버전·화면 대응·서버 계약과 현재 구현의 차이
- `docs/verification-results.md`: 실제 실행 결과와 미검증 경계

## 현재 단계

브라우저의 Web Locks + localStorage로 동일 origin의 모의 기록을 직렬화합니다. 같은 요청 키·내용은 같은 거래로 수렴하고 다른 내용은 충돌합니다. 고정 추첨 결과·카드 지급은 개봉당 1건이며 실패·미확정에는 지급하지 않습니다. 기록이 손상되거나 Web Locks가 없으면 새 거래를 차단합니다.

브라우저 데이터는 사용자가 수정/삭제할 수 있고 서버 보안 원장이 아닙니다. Spring Boot/MyBatis/PostgreSQL 서버, 인증·다중 사용자 권한, 실제 outbox worker/DB 트랜잭션, 금융사 연계, Capacitor 실기기는 아직 구현·검증하지 않았습니다. 테스트 통과는 이 브라우저 데모 범위입니다.

`FINANCE_PROVIDER=MOCK`, `ALLOW_LIVE_TRANSFERS=false`만 허용합니다. LIVE, 실제 금융 URL/자격증명 설정은 시작 단계에서 거부합니다. 실제 송금 HTTP 구현은 없습니다. 결제·구독·실계좌 연결·개인정보·금융 가입/키 발급·외부 배포는 제공하지 않습니다. GitHub에는 검토한 소스만 저장하고 실행 ZIP·보고서는 별도 산출물로 관리합니다.

카드는 CSS로 직접 만든 기하학적 가상 도안입니다. 타사 캐릭터·카드 이미지를 사용하지 않습니다. 중복은 ×수량만 집계하며 몬스터볼·홀로그램 선호는 후속 설계로 보존했습니다.

## 실행 패키지와 자체 포함 보고서

별도 제공하는 `ORIPA-UI-Demo-2026-10-23.zip`에는 검증된 dist와 정적 로컬 실행기만 담았습니다. 생성 ZIP·보고서·dist·테스트 캡처는 이 소스 저장소에 포함하지 않습니다. 압축을 푼 폴더에서 `node .\serve-demo.mjs` 또는 `START.cmd`로 실행하며 npm 설치가 필요하지 않습니다. 기본 포트 4173이 사용 중인 경우 `node .\serve-demo.mjs --port 4174`를 사용합니다. 이번 전달 검증에서는 기존 4173 프로세스를 유지하고 안내된 대체 포트 4174를 사용했습니다.

`deliverables/ORIPA-UI-Report.html`은 새 정적 빌드의 실제 화면 8장과 구현/미구현/검증 결과를 내장한 오프라인 보고서입니다. ZIP 안에도 같은 바이트의 보고서가 있습니다. 최종 ZIP 재추출·실행·파일별 무결성 결과와 실제 파일 경로/크기/SHA-256은 `deliverables/DELIVERY-VERIFICATION.json`, `deliverables/SHA256SUMS.txt`로 인계합니다.

패키지 준비 도구는 `delivery-tools/`에만 추가했습니다. 실행 ZIP에는 node_modules, 개발 종속성, 캐시, 기존 설계 원문, 브라우저 저장 데이터, 다른 프로젝트 자료를 넣지 않았습니다. 로컬 실행기는 업무 API 서버가 아니며 서버/DB 단계로 범위를 확장하지 않았습니다.

## 로컬 백엔드 추가 코드 (2026-10-27)

Spring Boot·MyBatis·PostgreSQL 연결 코드와 서버 UI 모드를 추가했습니다. **실제 DB 초기화 및 통합 검증을 승인 후 완료했습니다. 최신 기록을 참조하세요.** 브라우저 데모 완료와 구분합니다.

- [최신 회원 기능·실행 안내](docs/auth-local-v1_2026-10-27.md)
- [인증 도입 전 DB 구축 기록](docs/local-backend-v2_2026-10-27.md)
- [API 계약과 남은 차이](docs/api-backend-v1_2026-10-27.md)
- [화면설계 v3 보완](docs/screen-v3-backend-supplement_2026-10-27.md)
- [검증 기록](docs/backend-validation_2026-10-27.md)

DB 없이 Java/Mapper 검사: `powershell -File scripts/Backend.ps1 -Action test -UnitOnly -Offline`. PostgreSQL 통합 테스트는 skip되며 pass가 아닙니다. 기존 브라우저 저장 데이터는 서버 모드로 자동 이관하지 않습니다.

## 2026-11-01 로컬 카드 도감

Trading Card Manager의 카드·팩을 기존 기록과 분리된 로컬 도감으로 이관했습니다. 현재 실행 주소는 http://127.0.0.1:5176/#/catalog 입니다. 가져온 카드는 열람·무저장 미리보기용이며 저축 지급 상품으로 활성화하지 않았습니다.

- [구조·이관·실행·원복 안내](docs/catalog-import-local-v1_2026-11-01.md)
- [실제 검증 결과와 남은 경계](docs/catalog-validation_2026-11-01.md)

시작: `scripts/Local-App.ps1 Start -Database dev`, 상태: `scripts/Local-App.ps1 Status`, 종료: `scripts/Local-App.ps1 Stop`. 사용자 5175 서버와 기존 DB를 변경하지 않습니다. 외부 이미지 권리는 확인 중이며 운영 반영/push는 하지 않았습니다.

공개 카드 도감 배포 준비·보존 검사·백업 제한은 [카탈로그 공개 배포 기록](docs/catalog-publication_2026-11-01.md)을 참고하세요. 운영 백업의 실제 복구와 임시 접근 해지를 확인한 뒤 Git 자동 배포로 반영합니다.

가상 카드의 실제 구성 선택·개봉 이미지·컬렉션 연결은 [도감 보상 안내](docs/virtual-card-rewards_2026-11-01.md), 운영 전환은 [릴리스 절차](docs/virtual-rewards-release_2026-11-01.md)를 참고하세요. 신규 보상은 서버 모드에서 사용하며 실제 돈이나 실물 상품은 지급하지 않습니다.
