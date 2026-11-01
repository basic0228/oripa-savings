# ORIPA 이어가기 요약 — 2026-11-01

이 파일은 프로젝트 인계 요약이다. 현재 도구에 실제 세션 컨텍스트 압축 명령은 없어서 컨텍스트 압축을 수행했다고 표시하지 않는다. 새 세션/프로젝트는 만들지 않았다. 게임 작업은 별도 담당이다.

## 요구·결정

- C:\workspace\oripa-savings만 작업. 실제 돈/은행 연결/결제는 금지. 기존 회원·거래·획득 카드와 TCM 원본을 보존한다.
- 사용자가 신규 팩 보상을 도감 카드로 바꾸도록 승인했다. 로컬 구현 후 16:06 UTC에 push/운영 적용도 승인됐다. 최신 운영 백업 경로를 확인 중이며 새 임시 SSH 키는 별도 승인 전 생성·등록하지 않는다.
- 기존 1,000/5,000/10,000 모의 저축액 유지. 기존 weight=1 규칙 유지, 실제 원본 구성의 N장에 대해 1/N. 별도 희귀도 티어 설정은 원래 없었으며 가격/hitCard/pullRank는 사용하지 않는다. 가상 수집이며 실물·금전 보상은 없다.

## 현재 상태

- 원격 main은 bd2c8316e58d898f0e94f9aa1b43dd9ac1f6f464다. 로컬 단계 1 호환 커밋은 46389957e8bf361f1f26b652b5526383b8516fb9이며, 그 다음 로컬 커밋에 공개 V8 활성화와 보존 검수를 분리했다. 모두 아직 미push다. 정확한 로컬 최종 커밋은 git log -1 또는 test-results/virtual-rewards-release-checkpoint.json에서 확인한다.
- 온라인: https://oripa-app-production.up.railway.app/ ; Railway 앱 25ffecad-1976-476b-a9dd-c926486fd5a8, 프로젝트 c1c801cb-29c7-4558-a2c0-a41db9af4457. 배포 e0ea4170-0ff3-4438-bf0a-c92b44be39d1 SUCCESS, repo basic0228/oripa-savings main 자동 배포. 온라인에는 이전 도감/랜덤 미리보기 릴리스만 있으며 신규 실제 개봉 연결은 아직 없다.
- 로컬: PostgreSQL 17.11 / localhost 55437 / oripa_mock_dev, API 8087, Vue 5176 실행 중. 실제 로컬 스키마 v6, 세 새 팩 버전 활성화 완료. 원본 구성 121팩 / 지급 후보 10,413장. 전체 도감·미리보기 10,896장, 구성 없는 팩 21개와 소속 팩 없는 카드 483장은 지급 후보 제외.
- 기존 개발 데이터 8범주의 행 수·지문 동일. 기존 사용자 1/계좌3/opening1/transfer1/draw1/grant1/기존 카드3·팩버전3 보존. 개발 DB에는 신규 회원·거래를 만들지 않았다. 검수용 회원·거래는 전용 test DB에만 있다. test 활성 포인터는 기존 버전으로 복귀했다.
- 기존 Railway 임시 SSH 키는 이전 배포 작업에서 해지·로컬 삭제 완료한 상태다. 이번 구현에는 새 키·자격증명·DB 역할·서비스·네트워크 설정을 만들지 않았다. 다른 프로젝트/5175 프로세스는 변경하지 않았다.

## 완료 변경·검증

- pack_active_version/reward_pack_version/reward_catalog_card와 opening 원본 팩 문맥을 추가. 로컬 V5/V6, 공개 준비 V6/V7 호환 스키마와 V8 활성화. 과거 published 버전과 draw/grant는 유지한다.
- 선택 팩의 원본 포함관계만 서버 SecureRandom으로 선택. sourceCardId·sourceSnapshotId·이름·이미지 참조가 고정되며 DB 트리거가 구성 일치를 검사한다. 기존 요청 해시 호환, 새 catalogPackId도 멱등 비교에 포함.
- 팩 선택→로그인 복귀→개봉/결과/컬렉션/재로그인 이미지 연결. 중복 입력 잠금, 이미지 로딩·오류/누락 대체, 모바일, 미리보기 무지급 분리. 이미지 권리 PENDING과 원본 URL 참조 유지.
- 실제 PG Java 46/46, 프런트 41/41, 두 UI 타입·빌드 PASS. 실제 test DB 브라우저 10/10, 최종 dev 익명 GET 검수 3/3. FK 미검증0. 이름/이미지/ID 일치, 동시 요청 한 건, 이전 결과 보존, 실패·미확정 무지급, A/B 404를 검증했다. 전체 외부 이미지의 유효성·권리 검증은 하지 않았다. 이미지 URL 누락 항목은 UI fixture다.

## 이어서 할 일·명령

- 운영 반영은 승인됐다. 최신 백업 확보 전 원격 push/운영 활성화를 보류한다. 기존 14:03 UTC 백업은 복구 검증을 통과했지만 이후 신규 회원·거래를 포함하지 않아 현재 전체 복구용으로 부족하다. 현재 HOBBY 플랜, 관리형 백업 목록 0, SSH 키 0을 확인했다. 새 임시 SSH 키 생성·등록 → ORIPA DB 최신 dump → 별도 로컬 복구 검수 → 즉시 키 해지·부재 확인·로컬 키 삭제에 대한 새 승인이 필요하다. 과거 키 승인은 재사용하지 않는다.
- 승인 후 최신 백업부터 검증하고, 단계 1 호환 커밋 46389957을 먼저 main에 push해 SUCCESS를 확인한다. 이어 단계 2 V8 포함 최종 로컬 HEAD를 push해 SUCCESS 및 VIRTUAL_REWARD_RELEASE_VERIFIED를 확인한다. 공개 실제 개봉/이미지/컬렉션/리로드/중복/로그인을 합성 계정으로 검수한다. V8은 기존 23개 핵심 테이블 원래 행과 저축액 보존을 트랜잭션으로 검사한다. 롤백은 호환 앱과 이전 active pointer를 사용하며 결과/지급을 지우지 않는다. 새 운영 검수는 아직 미실행이다.
- 사용자 실행: http://127.0.0.1:5176/ 새로고침 → 회원가입/로그인 → 모의 저축 금액 선택 → 실제 도감 팩 선택 → 확인 후 가상 개봉. 기존 계정/컬렉션도 그대로다.
- 상태/시작/종료: powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Local-App.ps1 -Action Status|Start|Stop (Start에는 -Database dev). 다른 프로세스를 임의 종료하지 않는다.
- 활성화/이전 포인터: scripts/Prepare-VirtualRewards.ps1 -Database dev -Apply ; 되돌리기는 -Legacy 추가. 데이터 삭제나 Flyway repair를 하지 않는다.
- Java: scripts/Verify-PublicBuild.ps1 ; 프런트: npm test, npm run build, npm run build:server. test API와 Java 검사를 같은 test DB에 동시에 실행하지 않는다.
- 상세: docs/virtual-card-rewards_2026-11-01.md ; 최종 결과 test-results/virtual-rewards-final.json ; UI/보존/활성화 로그도 test-results. 백업·런타임·인증정보는 기존 Git 제외 .local 아래이며 비밀값을 출력하지 않는다.

정적 Browser Mock/기존 실행 ZIP은 기존 기하학 3종 시연을 유지한다. 새 도감 카드 지급은 PostgreSQL과 연결한 서버 모드 5176에서 사용한다.

릴리스 순서와 현재 백업 경계는 docs/virtual-rewards-release_2026-11-01.md를 우선 참조한다. 호환 코드/스키마 배포 후 별도 활성화 마이그레이션으로 전환한다.

최종 공개 배포 사전검수: 실제 PostgreSQL에서 46/46 PASS, V8 이전 완료된 기존 opening/transfer/draw/grant의 전체 행 지문 보존 포함. 공개 서버 타입 검사·번들·Spring Boot 실행 JAR 패키징 PASS. 검수는 격리된 복사본에서 실행해 현재 API JAR/프로세스를 교체하지 않았다. 새 키·운영 DB 쓰기·원격 push·신규 배포는 수행하지 않았다.
