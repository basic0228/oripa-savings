# 도감 카드의 가상 개봉·컬렉션 연결 — 로컬 v1

2026-11-01. 사용자 승인에 따라 앞으로 개봉하는 팩의 지급 대상을 등록 도감 카드로 연결했다. 기존 검수 문서 reward-images-review_2026-11-01.md의 매핑 대기는 이 구현으로 해소했다. 기존 획득 카드·거래를 소급 변경하지 않는다. 이후 16:06 UTC에 온라인 배포도 승인됐으며 단계별 진행·백업 경계는 virtual-rewards-release_2026-11-01.md에 기록한다.

## 동작과 확률

기존 1,000/5,000/10,000 KRW 모의 저축 선택은 유지한다. 준비 화면에서 실제 구성이 있는 도감 팩 121개 중 하나를 고른다. 팩→박스→카드 포함관계에 속하는 후보만 선택하며 구성 없는 팩 21개와 어떤 등록 팩에도 속하지 않은 카드 483장은 실제 개봉 후보에서 제외한다. 도감/체험 미리보기의 전체 카드 10,896장은 유지하고, 실제 개봉에는 구성 관계가 있는 10,413장을 사용한다.

기존 구현은 후보 3개 각각 weight=1이었다. 별도의 희귀도 티어별 가중치 설정은 없었다. 동일 가중치 규칙을 이어 사용하며 선택한 팩에 N종이 있으면 카드별 확률은 1/N이다. 기존 예시 카드 3종의 1/3을 도감 희귀도에 억지로 매핑하지 않는다. hitCard, pullRank, 시세·상품 가격은 가중치나 저축액에 사용하지 않는다. 실제 상품의 봉입 확률이 아니며 실물 카드나 금전적 당첨을 주지 않는다.

## 고정된 카드와 데이터 모델

- 로컬 Flyway V5/V6, 향후 공개용 V6/V7은 추가 스키마·활성화 함수만 준비한다. 기동만으로 카탈로그 보상을 활성화하지 않는다.
- pack_active_version은 세 기존 저축 플랜의 새 버전을 명시적으로 가리킨다. 기존 published 버전, 후보, draw/grant는 그대로 남는다. 구버전으로 새 요청을 하면 PACK_VERSION_CHANGED, 이미 접수된 같은 키 재호출은 원래 결과를 반환한다.
- reward_pack_version은 고정 도감 snapshot을 참조한다. opening은 catalog_snapshot_id/catalog_pack_id/catalog_pack_name_snapshot을 고정한다. 실제 팩 구성 조회도 해당 snapshot을 기준으로 한다.
- reward_catalog_card는 도감 카드와 가상 지급 카드/이미지 자산의 1:1 참조다. 수정·삭제가 금지되며 원본 ID·이미지 URL·원래 희귀도·언어·번호를 보존한다. 기존 GEO 카드 ID를 덮어쓰지 않는다.
- Card.id는 지급용 내부 ID, sourceCardId는 ORIPA 도감 UUID, sourceSnapshotId는 해당 도감 버전이다. 서버가 선택한 이름/희귀도/asset_id와 불변 참조가 draw/grant에 고정되어 개봉·결과·컬렉션에 동일하게 보인다.
- DB draw 트리거가 선택 팩의 실제 구성과 카드·이미지 자산을 다시 검사한다. 지급 실패 재시도는 이미 저장된 draw를 재사용한다.
- 외부 참조 자산은 virtual_reference=true이며 rights_status=PENDING을 유지한다. APPROVED로 허위 변경하지 않는다. 가상 수집에 한정된 정확한 원본 참조만 허용한다.

## API·화면

POST /api/v1/openings의 기존 다섯 UUID 필드에 선택적 catalogPackId를 추가했다. amount/userId/카드 결과/이미지 URL은 클라이언트가 지정할 수 없다. 필드가 있으면 canonical SHA-256에 포함한다. 생략한 과거 요청의 해시는 그대로라 기존 멱등키 복구를 유지한다. 신규 버전에서 생략하면 고정 snapshot의 첫 유효 팩을 선택한다.

GET /packs/{id}?catalogPackId=UUID 및 인증이 필요한 transfer-preview는 선택한 실제 구성·카드별 동일 가중치를 반환한다. 공개 화면 경로 /packs/:id/source/:catalogPackId는 안전한 로그인 복귀 대상으로만 허용하며 로그인 뒤 송금·개봉을 자동 실행하지 않는다.

CatalogArt를 개봉·결과·보관함에도 재사용한다. 이미지 로딩 중 확인을 막고, 실패·누락 시 동일 카드 이름이 있는 대체 화면을 보인다. 현재 표시 중인 카드에 다른 랜덤 이미지를 붙이지 않는다. 확인·개봉의 반복 클릭도 요청 전에 잠근다. 미리보기는 기존처럼 브라우저 랜덤 열람만 하며 송금·발급·컬렉션 저장과 분리한다.

## 실제 검증

PostgreSQL 17.11 Java 46개 실패/오류/skip 0, 프런트 41개 통과, 두 UI 모드 타입 검사·빌드 통과. 합성 테스트 DB 실제 브라우저 10항목: 원본 팩 선택, 안전한 로그인 복귀, 동일 ID/이름/이미지, 중복 확인·개봉, 결과/컬렉션/새로고침, 320px·축소 모션, 이미지 오류·누락, 재로그인, A/B 소유권, 미리보기 무지급. 이미지 누락 한 항목은 브라우저 응답 fixture로 검증했고 실제 DB 결과는 바꾸지 않았다. 최종 개발 DB 익명 GET 검수 3항목도 통과했다.

기존 개발 데이터는 users/accounts/openings/transfers/draws/grants 및 기존 카드·팩 버전의 전후 행 수·지문이 동일하다. 신규 nullable 열만 정규화해 비교했으며 원래 값은 유지했다. FK 미검증 0개다. 개발 DB에는 검수용 회원이나 거래를 생성하지 않았다. 원본 TCM은 이 단계에서 연결·수정하지 않았다.

실제 증거: test-results/virtual-rewards-final.json, virtual-rewards-ui.json, virtual-rewards-dev-smoke.json, virtual-rewards-dev-before/after.json, virtual-rewards-preflight.log. 이미지 전체의 URL 유효성이나 이용 권리를 검증 완료한 것은 아니다.

## 로컬 실행·이전 버전 복귀

현재 UI http://127.0.0.1:5176/ 및 API 8087은 oripa_mock_dev에 연결되어 실행 중이다. 이미 켜져 있으면 브라우저를 새로고침한다.

- 상태: powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Local-App.ps1 -Action Status
- 시작: powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Local-App.ps1 -Action Start -Database dev
- 종료: powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Local-App.ps1 -Action Stop
- 명시적 활성화: scripts/Prepare-VirtualRewards.ps1 -Database dev -Apply (먼저 비공개 백업 생성)
- 바로 이전 버전 포인터 복귀: scripts/Prepare-VirtualRewards.ps1 -Database dev -Apply -Legacy. 첫 활성화 기준 기존 GEO 버전이며, 여러 번 활성화했다면 바로 이전 버전이다. 기록·신규 지급 카드는 삭제하지 않는다.
- Java 전체: scripts/Verify-PublicBuild.ps1 (실제 전용 test DB, 동시에 test API를 띄우지 않는다). UI 검수는 test DB에서만 실행하며 종료 후 test 포인터를 이전 버전으로 되돌린다.

개발 데이터의 전체 백업은 Git 제외·현재 Windows 사용자 전용 .local/private/reward-backups에 있다. 복구 검수는 전용 테스트/격리 DB에만 제한하고 개발 DB를 자동 삭제·초기화하지 않는다. 운영 적용은 별도 승인 후 백업, 새 공개 마이그레이션과 명시적 활성화를 함께 검토해야 한다. 새 SSH/보안 설정을 자동 생성하지 않는다.

정적 Browser Mock/기존 실행 ZIP은 기존 기하학 3종 시연을 유지한다. 새 도감 카드 지급은 PostgreSQL과 연결한 서버 모드 5176에서 사용한다.
