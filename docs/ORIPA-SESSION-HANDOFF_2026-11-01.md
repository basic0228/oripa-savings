# ORIPA 이어가기 요약 — 2026-11-01

프로젝트 인계용 요약이다. 실제 컨텍스트 압축 기능은 제공되지 않아 실행하지 않았다. 새 세션을 만들지 않았다. 게임 작업은 별도 담당이다.

## 현재 기능·배포

- 작업 폴더 C:\workspace\oripa-savings. 공개 주소 https://oripa-app-production.up.railway.app/ . GitHub private basic0228/oripa-savings main이 Railway 자동 배포 원본이다.
- 기능 호환 커밋 46389957e8bf361f1f26b652b5526383b8516fb9 → 배포 f261d5f0-6404-4c3d-9c05-403e1491411e SUCCESS. 이후 활성화 커밋 786d3bdef62a8cd8bf803f3ed2e04590de3c40cc → 배포 3c74d753-a9a7-4f80-9b93-2c870f19f87b SUCCESS. 최신 문서·검수 보완 커밋까지 포함한 최종 tip/배포 ID는 test-results/virtual-rewards-deployment-final.json과 git log -1에서 확인한다.
- Railway 프로젝트 c1c801cb-29c7-4558-a2c0-a41db9af4457 / production 5bc60a02-c262-4237-a7be-24b7eb0577bf / 앱 25ffecad-1976-476b-a9dd-c926486fd5a8 / DB 8eb77ee6-741f-4dd1-8de3-dfc41e74c3c2. 기존 PostgreSQL 배포·자격증명·서비스 설정·도메인은 변경하지 않았다.
- 공개 Flyway V8 활성화 완료. 모의 저축액 1,000/5,000/10,000 유지, 실제 원본 구성이 있는 121팩의 10,413카드가 신규 가상 보상 후보다. 전체 도감/미리보기는 10,896카드, 빈 팩21·소속팩 없는 카드483은 지급 후보 제외. 가격/hitCard/pullRank는 금액·확률에 사용하지 않는다. 기존 weight=1을 유지해 선택 팩의 N장 각각 1/N이다. 별도 희귀도 티어를 발명하지 않았다.
- 신규 개봉은 서버에서 카드 ID·이름·원본 ID·이미지 참조를 고정하고 결과/컬렉션/리로드에 같은 카드를 표시한다. 기존 GEO 카드·거래·draw/grant를 소급 변경하지 않는다. 실제 송금·구매·실물 상품 지급은 없다. 외부 이미지 URL 참조만 사용하며 이용 권리는 PENDING이다.

## 보존·임시 접근

- 최신 운영 백업 C:/workspace/oripa-savings/.local/private/virtual-rewards-backup-20261101-1631/oripa_mock_public-pre-virtual-rewards.dump (1354606 bytes), SHA256 a47ae261e951af225e5364bb3b8dd184f8cd158869f70cf502913136dea1bf7d. 현재 Windows 사용자만 접근할 수 있는 Git 제외 폴더다. PostgreSQL18 전체 archive를 별도 로컬 PostgreSQL17.11 DB에 실제 복구했고 FK 미검증0, V6/V7/V8도 실제 복구본에서 사전 실행했다. 복구용 임시 DB는 삭제했다.
- 백업 시 기존 회원15/계좌45/opening37/transfer37/draw25/grant25, 기존 팩/카드3씩이었다. V8 트랜잭션은 원래 23개 핵심 테이블의 원래 행 지문과 새 거래·회원 미생성을 확인했다. 운영 로그 VIRTUAL_REWARD_RELEASE_VERIFIED 시각 2026-11-01T16:38:27.318185566Z. 이전 회원·결과와 세 저축액을 보존했다.
- 이번 새 임시 SSH 키는 사용자가 16:31 UTC 승인했고 최신 백업·복구 검수 후 등록 해지 및 부재 확인, 개인/공개 키·task host pin 삭제를 완료했다. 실패 경로에도 해지하는 finally를 사용했다. 새 영구 접근/보안 설정 변경은 없다. 과거 인증 설정 파일 직접 읽기를 재시도하지 않았다.
- 공개 QA는 새 합성 회원만 사용한다. 첫 실행은 합성 회원2/모의 opening1을 만들었다. 최종 전체 재검사 시 같은 수가 추가될 수 있으며 실제 결과 JSON에 기록한다. 검수 자격증명은 메모리에만 두고 출력/저장하지 않는다. 기존 사용자 및 원본 Trading Card Manager/다른 서비스는 변경하지 않았다.

## 검증·한계

- 실제 PostgreSQL Java46/46, 프런트41/41, 두 UI 타입/빌드, 공개 실행 JAR 패키징 PASS. 공개 실제 개봉/중복 클릭/동시10회 재호출/CSRF/소유권/로그인 복귀/동일 이미지/컬렉션/리로드/320px/이미지 오류 확인. 미리보기는 금융 API·저장소 쓰기0이고 다시 체험은 닫힌 상태를 유지한다.
- 첫 공개 전체 검사에서 핵심11개는 통과했으나 마지막 키보드 테스트가 로딩 중 disabled 버튼에 Enter를 먼저 보낸 검수 대기조건 문제로 끝났다. 제품 코드 변경 없이 검수 조건을 존재하고 활성화된 버튼 대기로 고쳤고, 별도 무쓰기 모바일/키보드 검사2개는 PASS. 원본 실패 기록을 보존했으며 최종 전체 재검사 결과는 virtual-rewards-public-ui.json / 최종 집계 JSON에서 확인한다.
- 원본 공개 이미지 전체 유효성/이용 권리는 검증하지 않았다. 이미지 URL 누락은 UI 표시 fixture이며 서버 결과는 바꾸지 않는다. 별도 운영 DB/앱 재시작 명령은 수행하지 않았고 실제 자동 배포 및 브라우저 리로드/재로그인으로 저장을 확인한다. 정적 BrowserMock/과거 ZIP은 GEO3 시연을 유지한다.

## 실행·관련 파일

- 로컬 http://127.0.0.1:5176/ / API8087 / PostgreSQL17.11 localhost55437 oripa_mock_dev. 시작·상태·종료: powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Local-App.ps1 -Action Start|Status|Stop (Start에는 -Database dev). 사용자5175/다른 프로세스는 변경하지 않는다.
- Java 격리 공개 사전검수 scripts/Verify-PublicBuild.ps1 ; 프런트 npm test / npm run build / npm run build:server. 공개 QA는 ORIPA_PUBLIC_URL을 위 HTTPS origin으로 명시하고 node tests/virtual-rewards-public-ui.mjs --allow-synthetic-writes (새 합성 회원2·모의 거래1 생성, 승인된 검수 때만 실행).
- 구현 docs/virtual-card-rewards_2026-11-01.md ; 릴리스 docs/virtual-rewards-release_2026-11-01.md ; 증거 test-results/virtual-rewards-production-backup.json, virtual-rewards-public-ui.json, virtual-rewards-deployment-final.json. 비밀값/백업/종속성/생성 결과는 Git에서 제외한다.
- 후속 기능/운영 변경은 새 요청 범위에서 진행한다. 복구는 호환 앱과 이전 active pointer로 신규 선택만 되돌리고 기존 지급을 삭제하지 않는다. 전체 DB 복구나 새 임시 키 등록은 별도 판단·승인 없이 실행하지 않는다.

## 후속 B안 — 로컬 완료/온라인 반영 승인

PNG 전송은 Windows xattr 문제로 실패했고 직접 보지 못했다. 이후 전달된 검증된 원본 SVG 사양으로 B 둥근 무대를 구현했다. 공통 PackArtwork + 홈/목록/상세/개봉 전, 원본 이미지 contain·작은 회전·사각판 제거·모바일 세로 배치. 프런트41/41, UI13/13, 두 타입/빌드 PASS. 실제 API는 GET만, 개봉 검수는 합성 응답 fixture여서 DB/거래/추첨 변경0.

로컬 http://127.0.0.1:5176/ 유지. 사용자가 23:51 UTC 온라인 반영을 승인했다. 기존 원격502c268을 기준으로 UI/관련 검수·문서만 커밋/main push한다. DB·보상·금액·확률·SSH·백업 접근은 변경하지 않는다. 데스크톱/375px 실제 비교 PNG4장을 test-results에 보존하고 픽셀 검수했다. 공식 Library 업로드 helper는 준비 기능을 찾지 못해 저장하지 못했고 ID없음/재시도없음. 상세/파일/해시는 docs/pack-stage-B_2026-11-01.md 및 test-results/pack-stage-b-final.json. 최종 원격 tip·Railway SUCCESS·공개 데스크톱/375px/중간폭/누락·긴제목/fixture 개봉 검수는 test-results/pack-stage-b-deployment-final.json을 우선 참조한다.
