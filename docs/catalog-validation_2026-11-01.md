# 로컬 카탈로그 이관 검증 결과 — 2026-11-01

로컬 적용과 검증을 완료했다. 원본 MySQL·회원/장부 및 운영 DB/Railway/Git 원격은 변경하지 않았다.

- 화면: http://127.0.0.1:5176/ · 도감: http://127.0.0.1:5176/#/catalog
- 실제 DB: PostgreSQL 17.11, oripa_mock_dev, localhost:55437. API 8087/UI 5176 실행 상태. 기존 UI 5175 HTTP 200 유지.
- 이관: 카드 10,896 · 시리즈 144 · 박스 144 · 팩 142 · 구성 관계 10,896.
- 팩 21개는 구성 없음으로 숨기고 121개 노출. 희귀도 누락 650장은 미분류. 612쌍의 출처 ID가 다른 중복 후보를 모두 보존했다.
- 팩이 없는 박스의 카드 483장도 전체 10,896장 도감/미리보기 풀에 포함했다.

| 검사 | 실제 결과 |
|---|---|
| Java/PostgreSQL 전체 | 39개, 실패·오류·skip 0 |
| 프런트 단위·회귀 | 39개, 실패 0 |
| 타입 검사·BROWSER_MOCK/SERVER 빌드 | 모두 통과 |
| 도감 UI | 9개 통과 |
| 실제 A/B 가입·로그인·소유권 UI | 8개 통과 |
| 공개 탐색·조건부 로그인·안전한 복귀 UI | 11개 통과 |
| 기존 replay UI 회귀 | 8개 통과 |
| 개발 DB 읽기 전용 실제 이미지·모바일 검사 | 4개 통과 |
| 이관 수량·관계·멱등성·원복·실제 테스트 백업 복구 | 5개 항목 통과 |
| 기존 개발 데이터 보존 | 적용 전/후 및 API 재시작 후 전체 행 지문 일치 |

기존 회원·계좌·opening·transfer·draw·grant·원래 pack_version/card_catalog를 비교했다. 기존 개발 DB의 사용자 1명·계좌 3개·거래/발급 각 1건·원래 팩/카드 각 3개의 내용과 참조가 유지됐다. 새 가입자에게 기존 자료를 귀속하지 않았고, 합성 테스트 회원은 테스트 DB에만 생성했다.

테스트 재실행 시 과거 합성 미확정 outbox가 유한 단계 worker 검사를 방해하지 않도록 테스트에서만 기존 일정을 잠시 보관·복원한다. 제품 worker는 수정하지 않았다. 실행 중인 테스트 API와 Java 검사가 같은 DB를 동시에 사용하면 Backend.ps1이 먼저 거부한다. 중간 경합 실패는 기록에 남겼으며 위 숫자는 해결 후 검사 결과다.

초기 브라우저 이미지 표시가 CSP로 막히는 것을 확인했다. Vite의 로컬 SERVER 개발 실행에서만 포켓몬코리아 이미지 호스트 네 개를 img-src에 허용했다. script-src/connect-src와 빌드 산출물의 self-only 이미지 정책, 운영 CSP는 유지했다. 공개 이미지 3개의 HTTP 200·JPEG/PNG 헤더와 실제 체렌 이미지의 1280px/320px 표시를 확인했다. 모든 이미지의 유효성을 보장하는 검사는 하지 않았다.

주요 화면 증거는 test-results/catalog-preview-real-image.png, catalog-mobile-real-image.png, catalog-pack-grid.png, catalog-cards.png다. 앞의 두 파일은 최종 CSP 반영 후 실제 이미지 표시 증거이며, 실패 대체 화면도 별도 검사했다. source URL을 참조할 뿐 이미지 파일을 프로젝트 자산으로 복제하거나 업로드하지 않았다.

재시작 과정에서 종료 직후 포트 해제가 잠깐 늦어 Start가 중단된 적이 있다. 실제 리스너가 사라진 것을 확인한 뒤 정상 시작했다. Stop은 기록된 프로젝트 프로세스를 종료한 뒤 포트 해제를 최대 10초 기다리도록 보완했다. 관련 없는 프로세스는 종료하지 않았다.

최종 코드·데이터 근거: test-results/catalog-final.json, catalog-import.json, catalog-dev-import.json, catalog-dev-before.json, catalog-dev-after.json, catalog-final-runtime.json 및 backend/target/surefire-reports. 비밀값·의존성·생성물의 변경 소스 혼입 검사에서 발견 사항 없음. 백업 경로는 기존 사용자 전용 private 접근 제한을 상속한다.

운영은 c6ee44a 그대로이며 이 변경을 커밋/push하지 않았다. 공개 반영에는 별도의 배포 승인과 콘텐츠/이미지 이용 범위 확인이 필요하다. 가져온 팩의 모의 저축 금액·지급 가중치도 미정이다. 현재 도감과 랜덤 미리보기는 저장/지급되지 않으며, 실제 모의 저축 보상은 기존 직접 만든 예시 카드다.

실행/원복/API/구조: [로컬 이관 안내](catalog-import-local-v1_2026-11-01.md).
