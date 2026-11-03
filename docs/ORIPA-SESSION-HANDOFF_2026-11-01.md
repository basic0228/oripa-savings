# ORIPA 이어가기 요약 — 2026-11-03 갱신

이는 프로젝트 인계 문서이며 실제 세션 압축 기능을 실행했다는 뜻이 아니다. 다른 게임 작업은 별도 담당이다.

> 2026-11-03 팩 스케일 정리: 사용자가 오리지널 팩이 너무 크게 보인다며 포켓몬 팩과 비슷한 스케일로 UI 수정을 요청했다. [팩 스케일 정리](pack-scale-alignment_2026-11-03.md)에 따라 두 종류 모두 공통 진열 프레임을 사용하고 오리지널 전용 파란 배경을 제거한다. 모바일 진열 높이는200px로 고정한다. 원본 그림·카드·가격·확률·DB는 유지하며, 실제 검증·운영 배포는 `test-results/pack-scale-release.json`을 확인한다.

> 2026-11-03 팩 배경 정리: 사용자가 흰 여백·체크무늬·회전/원형 배경 문제를 지적했다. [팩 배경 정리](pack-background-cleanup_2026-11-03.md)에 따라 외부 팩 고유 원본106개/도감121개를 확인하고 SVG 표시 좌표를 적용한다. 목록·상세·도감·개봉 전 화면을 흰 배경/정방향으로 통일한다. 원본 픽셀·DB·가격·확률·권리 상태·오리지널 고정 그림은 변경하지 않는다. 실제 검증·운영 배포 상태는 `test-results/pack-background-release.json`을 우선한다.

> 2026-11-03 팩 금액 수정: 사용자는 오리지널뿐 아니라 기존 도감 팩도 금액 선택 없이 팩당 금액 하나만 쓰도록 요청했다. [고정 금액 작업](fixed-pack-prices_2026-11-03.md)과 [금액 대장](fixed-pack-price-register_2026-11-03.json)을 따른다. 오리지널은 봄불1천/달빛5천/눈꽃1만원, 도감121개는 각각 독립 팩·고정 금액이며 기존 카드·확률·지급 이력을 보존한다. 공개 V15 준비→V16 활성화 순서이고 이후 메일 파일은 공개V17 이상을 사용한다. 실제 완료 상태는 `test-results/fixed-pack-price-release.json`을 확인한다. 아래 9개 선택지·3개 금액 계획은 수정 전 기록이다.

> 2026-11-03 저축 보상 연결: 사용자가 추천 계획대로 진행을 승인했다. [오리지널 보상 연결 기록](original-reward-integration_2026-11-03.md)의 범위는 세 시리즈 각50종/3개 금액/성공 한 건당 한 장/각2%/중복 수량 누적/회수 연결이다. 기존 팩·정책·이력은 유지한다. 공개 V13에서 DRAFT 등록 후 호환 앱 확인, V14에서 별도 활성화한다. 최신 실제 상태는 `test-results/original-rewards-production-release.json` 및 단계별 `original-rewards-production-*.json`을 우선하며, 아래 이전 “지급 미연결/target11”은 당시 기록이다. 메일·실제 은행·외부 감시는 활성화하지 않는다. 메일 브랜치의 미적용 공개 V12는 향후 V15 이상으로 재번호해야 한다.

> 2026-11-03 운영 반영 요청: 사용자가 세 오리지널 팩150종의 도감·미리보기 공개 배포를 승인했다. [배포 기록](original-series-production-release_2026-11-03.md)의 범위로 기존 앱/main에 반영한다. backend/DB migration·지급 규칙은 운영a905960과 같고 target11을 유지한다. 아래의 “운영 미반영”은 제작 당시 기록이며, 현재의 실제 완료 상태·운영 커밋·배포ID·공개 검증은 `test-results/original-series-production-release.json`을 우선한다. 실제 저축 보상 연결·메일 활성화는 이번 배포 범위가 아니다.

> 2026-11-03 최신 추가 제작: 사용자가 추천한 [달빛나루·눈꽃산성 SF02/SF03](springfire-series-02-03_2026-11-03.md) 제작을 승인했다. 각각50종, 신규100종이며 SF01 포함 세 팩150종이다. 새 표지2·배경2·atlas2를 내장imagegen으로 생성하고 자체 기존 아트를 조합했다. 두 신규 공개 열람 경로는 `/catalog/series/moonharbor`, `/catalog/series/snowfort`이며 기존SF01과 같이 선택·분류·팩 미리보기를 제공한다. 기본260px/내보내기630×880 유지, 미리보기만 각2% 균등이고 실제 지급·컬렉션 쓰기·운영 배포0이다. 원본 봄불 게임·기존 금융/DB·포켓몬 권리 상태 변경0이다. 작업 브랜치 `springfire-series-02-03`; 최종 검수와 커밋은 `test-results/springfire-series-02-03-final.json`을 기준으로 한다.

> 2026-11-03 추가 후속: 사용자는 소유 도메인이 없으며 정식 공개 직전에 구매·메일 연결하기로 했다. 운영 메일은 계속 비활성이다. 자체 신규 시리즈 요청에 따라 [봄불 원정대 SF01](springfire-series-01_2026-11-03.md) 팩 표지와 카드50종을 제작했다. 원본 봄불 프로젝트는 읽기·자산 복사만 했고 변경하지 않았다. `/catalog/series/springfire`는 도감·균등 미리보기이며 운영 저축팩 지급/컬렉션 저장과 연결하지 않았다. 팩·카드는63:88, 기본표시260px, 내보내기630×880px. 운영 배포·DB·기존 카탈로그 권리 상태 변경0이며 구체적인 최종검수는 `test-results/springfire-series-final.json`을 확인한다.

> 2026-11-03 최신 후속: 운영 수집 정책은 main `a905960`/공개V11 배포·검증 완료. 자동 백업은 별도 `ops-backup-alerts` 브랜치에서 매일03:00 KST, 사용자 승인 보존기간 일별14일/주별56일로 동작하고 첫 복구 검증 완료. 감시는 미연결이다. 운영자 기본 이메일은 `basic0228@gmail.com`. 복구 키 별도 보관은 장소 선택 대기다. 메일 연결 코드는 별도 `mail-delivery` 브랜치 `d4dd412`에서 Java79/프런트42/UI8 검증 완료했으나 소유 발신 도메인·계정/키·운영 활성화는 대기 중이다. 현재 `image-rights` 브랜치의 [이미지·명칭 권리 정리](image-rights-review_2026-11-03.md)는 대장11,187행·외부URL11,023개의 출처와 미확인 권리를 정리한 것이며 허락 취득이 아니다. 문의 초안은 미발송, 운영 이미지·DB·권리 상태 변경0이다. 이전 기록보다 이 후속 상태와 각 실제 test-results를 우선한다.

> 최신 정책 상태: 사용자가 운영 배포와 이번 백업용 일회 SSH를 승인했다. 최신 백업·복구와 호환 운영 배포가 완료됐고 V11 활성화 릴리스를 진행한다. 아래의 이전 미승인/미반영 기록보다 이 상태를 우선한다. [운영 배포 기록](collection-policy-production-release_2026-11-02.md)과 로컬 `test-results/collection-policy-production-release.json`의 실제 완료 결과를 확인한다. 임시 키는 해지·삭제됐으며 후속 등록 승인이 아니다.

## 현재 상태와 경계

- C:/workspace/oripa-savings. GitHub private basic0228/oripa-savings main. 로컬HEAD/원격/public 기준7432e88c509b19c0b158d4a321e8d01939821b72, Railway49b9a7bb-ad9c-437f-a046-337b237697ae SUCCESS를2026-11-02 읽기로 확인했다. https://oripa-app-production.up.railway.app/ . 이번 auth/ops 변경은 **로컬 미커밋/미배포**다.
- Railway project c1c801cb-29c7-4558-a2c0-a41db9af4457 / env5bc60a02-c262-4237-a7be-24b7eb0577bf / app25ffecad-1976-476b-a9dd-c926486fd5a8 / DB8eb77ee6-741f-4dd1-8de3-dfc41e74c3c2. 다른 서비스·원본TCM·운영 데이터 불변. 실제 금융/구매/실물 지급 없음.
- 공개 도감10896/공개121팩/신규 가상 보상 후보10413, 금액1000/5000/10000·각팩 균등1/N 유지. 기존GEO/획득/거래를 소급 변경하지 않는다. 랜덤 체험은 열 때1회 선택/다시체험은 닫힘/지급·저장0. 개봉/결과/컬렉션 이미지와 B둥근 무대는 이미 운영 완료. 이미지 외부URL 참조·이용권리PENDING.
- 사용자5175/기존브라우저데이터/DB역할/암호/ACL/서비스/네트워크/SSH 변경 금지. 현재 승인 범위는 로컬 인증·운영 준비 및 읽기 audit와 정책제안. push/배포·실제 발송·새 외부접근·운영정리/백업 설정은 후속 승인 필요.

## 이번 완료한 로컬 작업

- 이메일 인증/비밀번호 재설정 API+Vue, hash-only 만료/일회성/재발급/동시소모1회/credential version 세션무효화/CSRF/기존회원 호환. 기본DISABLED, LOCAL_STUB은 전용testDB JVM만 허용, 실제 발송기 없음. 로컬 V7/공개 V9는 additive이며 testDB/격리 public schema에서만 적용. 개발/운영DB 및 API8087 JAR은 그대로.
- 요청ID/5xx·429 민감정보 제거 로그, loopback/공개 GET health 로컬 경고, WindowsDPAPI local backup·별도 임시DB 실제 복구. 스케줄/외부 알림/운영 자동 백업/독립키 재해복구는 미설정. 새 자격증명·SSH·ACL 변경0.
- 최종 Java55/55 실제 PostgreSQL17.11+random HTTP, 프런트42/42, 두 모드 타입/빌드·공개JAR PASS. Vue메일7/7은 응답fixture이며 실제발송0/DB쓰기0. backup검수4/4+실제 test snapshot 복구(회원200/opening337/grant288/FK미검증0/임시DB삭제). 최종 상세 test-results/mail-ops-final.json 및 docs/mail-security-local_2026-11-02.md, operations-readiness_2026-11-02.md.

## audit·정책에서 남은 것

- 공개 로그인 복귀: 알려진 내부 path는 복귀/외부return차단/취소·실패·재시도/자동POST없음. 원래 query/hash는 버려지는 제한 발견, 임의 수정하지 않음. 이번 실제 성공로그인 재검수는 기존QA암호 미보관 때문에 미실행; 성공 UI 검사는 fixture. 과거 실제 A/B/IDOR/재로그인·개봉·리로드 검수 기록은 유지.
- 실제폰 surface/adb 등을 찾지 못해 실제폰 검수 미실행;375px자동검사를 실제폰이라고 하지 않는다. docs/audit-four-items_2026-11-02.md에 최소절차. 우리 QA18명은 생성 증거로 식별했으나 현재 DB 건수 SELECT/삭제0. 기존Railway 콘솔은 Login/404이므로 새접근 없이 중단. 추정삭제/원장트리거우회 금지, 현재목록+영향+최신복구본+action-time 확인 필요.
- 이미지4허용호스트 직접img/no-referrer/contain/lazy. 앱복제/프록시/자체CDN없음, 원본sourceURL저장/개별UI링크없음. Catalog.vue:38 “저축 보상으로 지급되지 않아요”는 최신 가상지급과 혼동하는 오래된 문구; 읽기audit에서만 지적하고 미수정.
- 정책은 후속 “정책적용해줘” 요청으로 승인됐다. 70/20/8/2, 미분류41팩 균등 유지, 기본1장 보존+3+5장 강화, 마지막 단계 되돌리기를 로컬 구현/검증했다. 개발/운영에는 미반영이다. docs/collection-policy-implementation_2026-11-02.md.

## 실행·검증 재현

- 기존UI http://127.0.0.1:5176/ / API8087 / PostgreSQL localhost55437. 시작·상태·종료: powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Local-App.ps1 -Action Start|Status|Stop (Start -Database dev). 이번에는 기존 프로세스를 재시작하지 않았다.5175는 최종조회에서 LISTENING없음이나 우리 작업에서 종료하지 않았다.
- npm test / npm run build / npm run build:server; powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Verify-PublicBuild.ps1 (기존개발API JAR대신 .local/deploy-check에 격리).
- 로컬UI메일fixture: node tests/member-mail-ui.mjs. PowerShell7 backup/health 명령은 operations-readiness 문서. 비밀/백업/생성물/test-results는Git제외. 현재 공개 QA를 다시생성하는 --allow-synthetic-writes 명령은 별도 승인 없이 실행하지 않는다.
- 이전 운영백업 .local/private/virtual-rewards-backup-20261101-1631/oripa_mock_public-pre-virtual-rewards.dump SHA256 a47ae261e951af225e5364bb3b8dd184f8cd158869f70cf502913136dea1bf7d, 실제분리복구 완료/임시SSH 해지·로컬키삭제 완료. 이후 생성 QA를 모두포함한 최신운영백업은 아니므로 전체덮어쓰기에 사용하지 않는다. 새SSH 승인으로 재사용 금지.

## 다음 결정

메일업체/발신도메인/키·발송권한/비동기outbox, 운영백업 실행주체·독립암호화/보관·알림수신자 및 필요접근, 실제폰검수, 정확한QA정리대상·행위, 확률/중복소모정책을 구분해 확인한다. 현재 소스를 운영에 반영하려면 별도 검토·배포 승인을 먼저 받아야 한다. 기존회원 인증을 강제로 막지 않는다.

## 2026-11-02 후속: 운영 전 구성안 준비

사용자는 운영 전 남은 일을 순서대로 진행하고 확률/중복 정책 제안서를 보여달라고 요청했다. 메일업체·발신 도메인, 백업 보관 장소, 장애 알림 채널이 아직 없으므로 우선 구성안을 준비하도록 답했다. 따라서 신규 가입·도메인/DNS·키/비용·운영 설정을 확정한 것으로 해석하지 않는다.

- docs/preproduction-configuration-proposal_2026-11-02.md 작성: Resend와 소유 발신 도메인→운영 백업 지원 확인/R2 암호문 보관→Better Stack health/heartbeat 이메일 알림→실제폰→배포 검토 순서. 공식 가격/제한과 실제 구현이 더 필요한 항목을 명시했다.
- 기존 docs/virtual-collection-policy-proposal_2026-11-02.md 원문과 70/20/8/2, 중복3+5·기본1장 보존 요약을 제공했다. 정책 승인·적용은 아니다.
- 현재 소스로 npm test 42/42, npm run build, npm run build:server, 격리 Verify-PublicBuild Java55/55(실패/오류/skip0)·공개 JAR PASS. 로그 test-results/preproduction-verify_2026-11-02.log, 새 격리 빌드 .local/deploy-check-f1888862b1234ce384fea44d50874062. 기존 API JAR/프로세스는 교체하지 않았다. 전용 PostgreSQL은 상태 재확인에서 이미 실행 중이어서 재시작하지 않았다.
- 이번 후속에는 실제 메일·운영 백업·외부 알림·새 운영 QA·실제폰 검수·push/배포를 실행하지 않았다. 실제폰 검수는 기존 미완료 상태이며 새 PC UI 검사를 실제폰 증거로 추가하지 않았다.
- 다음 준비 정보: 소유하거나 마련할 도메인, 발신/회신 주소, 알림 수신 이메일, 서비스 계정·예상 비용 한도. 비밀은 채팅으로 받지 않는다. 현재 메일 모드는 DISABLED 유지. Resend 어댑터·암호화 outbox와 공유 발송 제한은 구성안의 후속 구현으로 남아 있다.


## 2026-11-02 후속: 승인된 정책 로컬 구현 완료

- 확률: 새 팩 버전/고정 후보·그룹 질량/정수 SecureRandom/개별 확률 공개. 실제 공개 카탈로그80차등+41균등, 3개 금액별363정책·31239후보 행 검증. 기존 pools/draw/grant와 금액 보존.
- 강화: 같은 카드의 기본1장 보존+3장/5장, 수동 확인, 별도 append-only UPGRADE/UNDO/재료 원장, 단계 역순 되돌리기, 환입 시 효과 중지, 회원·카드 잠금 및 멱등 처리. 컬렉션에 획득/사용/보유와 효과를 표시한다.
- 전환 보호: 새 Create의 probabilityVersionId·별도 opening 확정 기록 필수, 새 draw의 secure-random-group-v1 필수. 구버전 UI/API/worker가 새 정책을 균등으로 처리하면 거래 commit 또는 draw를 차단한다. 과거 요청 해시 형식은 유지한다.
- 로컬 V8/V9/V10, 공개 V10/V11 추가. 적용은 전용 testDB와 새 격리 공개 schema에서만 수행했다. 테스트 종료 시 원래 활성 포인터 복원. 개발/운영DB·기존 API JAR/프로세스 교체·운영 쓰기·push/배포0.
- 최종 Java65/65, frontend42/42, Vue fixture8/8, 두 모드 빌드와 공개 JAR PASS. 증거 test-results/collection-policy-java-verified_2026-11-02.log 및 collection-policy-final.json. 현재 backend와 검증 스냅샷 해시 일치 확인. 이전 문자열 작성/컴파일 실패 로그는 별도 보존했다.
- 사용자 확인이 이미 끝난 정책 수치·매핑·소모 비용을 다시 미승인으로 취급하지 않는다. 남은 운영 반영은 최신 운영 백업/복구·메일/알림 구성·실제폰 검수·호환 배포 절차이며 별도 운영 배포 요청 전에는 실행하지 않는다. 원래 구버전 앱으로 rollback하면 소모분을 잘못 표시할 수 있으므로 호환 빌드가 필요하다.


## 2026-11-02 후속: 운영 배포 승인·백업 접근 대기

사용자가 “운영에 반영”으로 배포를 승인했다. 현재 GitHub/Railway 인증·운영7432e88 SUCCESS·미적용 인프라 변경0을 확인했다. 메일은 DISABLED 유지한다. 계정 전체의 접근 설정을 바꾸는 신규 SSH 키 등록은 별도 질문에 아직 답이 없어 실행하지 않았다.

- 운영 플랜 HOBBY, 현재 관리형 백업0, 등록 SSH키0. 수동 백업 생성1회가 Pro 전용이라는 공식 API 오류로 거절됐다. 요금제 변경0. test-results/production-managed-backup-attempt_2026-11-02.json.
- 호환 릴리스는 Railway Flyway target10으로 준비했다. V9메일 비활성 스키마와 V10정책 스키마/호환 코드만 먼저 적용한다. 새 V11 파일은 있어도 이 단계에서는 실행되지 않는다. 기존 replica가 제거된 뒤 target11 활성화 릴리스를 진행한다.
- V11에23개 핵심 테이블 원래 PK별 전체 행 지문 보존/행 수 검사·불변 감사 마커를 추가했다. 공개 격리 bootstrap에서 COLLECTION_POLICY_RELEASE_VERIFIED와 Java65/65(오류/실패/skip0), JAR PASS. 로그 collection-policy-production-preflight_2026-11-02.log.
- scripts/Production-PolicyBackup.ps1은 Plan 기본값이며 -ApprovedOneTimeSsh 없는 실행은 자격증명 읽기/키 등록 전에 거부한다. 명시 승인 시 ORIPA DB 전용 일회 덤프→DPAPI 암호화→등록키 즉시 해지·개인키/host pin 삭제→새 로컬 임시DB 실제복구/V9~V11 검수/임시DB정리만 수행한다. 계획·승인 거부 가드 검증 완료. 실제 BackupAndRehearse 미실행.
- 배포 실행 순서와 정확한 백업 접근 범위는 docs/collection-policy-production-release_2026-11-02.md. 원격 push·운영 migration/정책활성화는 최신 백업·복구 확인 전까지 수행하지 않는다. 로컬 호환 커밋은 준비하며 실제 SHA는 git log와 test-results/collection-policy-production-prepared.json을 참조한다.
