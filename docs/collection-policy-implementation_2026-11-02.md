# 가상 수집 정책 적용 기록 — 2026-11-02

> 후속 운영 요청으로 최신 백업·분리 복구와 호환 배포가 완료됐다. [운영 배포 기록](collection-policy-production-release_2026-11-02.md)을 우선 참고한다. 아래의 운영 미반영 문구는 최초 로컬 구현 시점의 기록이며, 실제 최종 배포·활성화 결과는 로컬 `test-results/collection-policy-production-release.json`에 기록한다.

사용자의 “정책적용해줘” 승인으로 확률과 중복 업그레이드를 로컬 코드에 구현했다. 전용 PostgreSQL 테스트DB와 격리된 공개 스키마에서 검증했다. 개발/운영DB의 migration·활성 버전 변경, 기존 API JAR 교체, push/배포는 실행하지 않았다. 테스트 후 원래 테스트DB의 활성 팩 포인터를 복원했으며, 신규 정책의 테스트 스냅샷·원장은 보존한다.

## 적용한 동작

| 항목 | 동작 |
|---|---|
| 차등 확률 | BASIC(C/U)70%, RARE(R/RR/RRR)20%, SPECIAL(SR/AR/CHR)8%, TOP(SAR/UR/HR/CSR/MUR/BWR)2% |
| 없는 그룹 | 존재하는 그룹끼리 질량을 비례 정규화한 뒤 그룹 안에서 균등 추첨 |
| 분류 보류 | 미기재/ACE/K/A/TR/PR 등이 포함된 41팩은 전체 후보 균등 유지, 나머지 80팩에 차등 확률 |
| 중복 강화 | 기본 1장 보존, 중복 3장 사용→몬스터볼 효과, 추가 5장 사용→마스터볼 효과 |
| 효과 | 컬렉션의 배지·테두리. 원본 카드 이미지·과거 결과·저축액·추첨 확률을 변경하지 않음 |
| 되돌리기 | 같은 카드의 마지막 유효 강화부터 가능. 별도 UNDO 이벤트로 유효 재료를 반환 |
| 환입 | 기본 카드 또는 사용 재료가 REVOKED되면 효과 중지. 환입된 재료는 되돌려도 보유 수량에 포함하지 않음 |

같은 catalog snapshot/sourceCardId/internal card_id만 같은 재료로 취급한다. 다른 스냅샷·다른 카드ID를 번호나 이름으로 합치지 않는다. GEO 카드는 그대로 유지하고 강화 대상에서 제외한다. 재료는 같은 카드의 사용 가능한 획득분에서 오래된 순서로 선택하며 최초 기본 1장을 계속 남긴다. 사용자는 카드·단계·필요/남는 장수를 확인한 뒤 확정한다.

## 확률 버전과 과거 기록 보존

- 기존 published pack_version/pack_card_pool을 수정하지 않고 새 팩 버전을 복제한다. 3개 금액(1,000/5,000/10,000원)을 유지한다.
- collection_probability_policy/candidate에 sourcePack별 모드·그룹·질량·후보 집합을 고정한다. 공개 카탈로그 검증은 정책 363개(80×3 차등, 41×3 균등), 후보 행31,239개(10,413×3)다.
- 그룹은 SecureRandom의 정수 구간으로 고르고 그룹 내부도 nextInt로 균등 선택한다. per-card 확률은 그룹 질량/(존재 그룹 질량 합×그룹 후보 수)다. 그룹 총확률과 개별 확률을 화면과 최종 확인창에 함께 표시한다.
- CreateOpeningRequest는 새 정책에 한해 probabilityVersionId가 필요하다. 기존 비정책 요청의 해시 형식은 유지한다. 같은 key에 다른 확률 버전을 넣으면 재사용 충돌로 처리한다.
- collection_opening_policy에 확정한 정책을 별도 보관한다. 새 정책 거래에 이 기록이 없으면 DB가 commit을 거부하므로 구버전 서버가 거래를 만들 수 없다. 선택한 팩의 자산/구성도 거래 생성 전에 재검증한다.
- 새 정책 draw는 secure-random-group-v1만 허용한다. 구버전의 균등 추첨 코드가 새 버전 결과를 저장하려 하면 DB가 거부한다. collection_draw_policy_evidence에 정책과 정확한 확률 분자/분모를 보관한다.
- opening/draw/grant 원래 행에 새 기본 컬럼을 덧붙이거나 과거 행을 재작성하지 않았다. 예전 결과·이미지·리플레이는 보존한다. 새 확률로 과거 카드를 다시 뽑지 않는다.

## 강화 원장·API

collection_action은 UPGRADE/UNDO를, collection_material은 사용한 개별 grant를 append-only로 기록한다. 원래 grant의 ACTIVE/REVOKED는 금융 성공/환입 의미를 그대로 유지한다. 전체 획득·유효 획득·사용 중·사용 가능한 보유를 구분하며 컬렉션 count는 사용 가능한 수량이다.

회원 잠금→해당 회원/카드의 grant 잠금 순서로 처리한다. user/request UUID 유니크 제약과 요청 내용 검사를 함께 사용한다. 같은 요청은 같은 결과를 반환하고, 같은 키의 다른 카드/단계/행위는409다. DB는 기본 카드 보존·재료의 소유자/카드 일치·중복 사용 금지·정확한 사용 장수·마지막 단계의 되돌리기를 검사한다.

| 메서드·경로 (/api/v1) | 입력/기능 |
|---|---|
| GET /me/collection/cards/{card}/upgrade-preview | 현재 단계·획득/사용/보유·다음 비용·중지 상태·마지막 action |
| POST /me/collection/cards/{card}/upgrade | clientRequestId UUID, targetLevel(1 또는2) |
| POST /me/collection/cards/{card}/upgrades/{action}/undo | clientRequestId UUID |

현재 회원은 principal로 결정한다. userId·비용·수량은 클라이언트에서 받지 않으며 알 수 없는 필드를 거부한다. 세션·CSRF·Origin 검사를 유지한다. 응답 유실 시 브라우저에 회원/카드별 요청 키와 행위만 보존하고, 새로고침 시 자동 POST하지 않는다. 사용자가 다시 확정하면 같은 키로 결과를 확인한다. 최종 마스터볼 단계에서도 미확인 요청을 재확인할 수 있다.

## 마이그레이션과 향후 운영 반영

- 로컬: V8__collection_policy, V9__collection_material_limit, V10__collection_policy_confirmation. V8이 테스트DB에 적용된 뒤 추가한 제한은 후속 마이그레이션으로 분리해 체크섬을 보존했다. 활성화는 명시적 activate_collection_policy(snapshot_id) 호출이며 개발DB에서는 호출하지 않았다.
- 공개: V10__collection_policy에 최종 스키마·보호 함수를 포함하고 V11__activate_collection_policy가 새 버전을 활성화한다. 활성화는 current catalog, 3개 금액, 승인한 80/41 분할을 검사하고 다르면 중단한다.
- 실제 운영 적용 전 최신 복구 가능 백업과 별도 복구 확인이 필요하다. GitHub main push는 자동 배포를 일으키므로 이번에는 push하지 않았다.
- 배포 시 기존 worker를 종료/드레인하고 호환 앱으로 전환한다. DB 보호가 있더라도 구버전 UI가 새 확률을 잘못 표시하는 혼합 운영은 피한다. 새 정책 확정/추첨이 필요한 미완료 요청은 호환 worker로 끝낸다.
- 강화 사용 기록이 생긴 뒤 원래 구버전 앱으로 내리면 사용 재료를 다시 보유로 표시할 수 있다. 롤백은 새 원장을 읽는 호환 빌드로 수행한다. 과거 DB 덤프로 전체 덮어쓰기하거나 강화/획득 이력을 삭제하지 않는다.

## 검증 결과

- 실제 PostgreSQL17.11 + random-port Spring HTTP: Java65/65, 실패/오류/skip0. 원래 회귀와 메일 기능을 함께 검사했다.
- 정책7개 통합 검사: 9장→6장→1장, 같은 키10개 동시 요청1회 처리, 다른 키 동시 소모 방지, 부족 수량, 순서에 따른 되돌리기/재사용, 기본/재료 환입, 다른 회원 접근, CSRF/필드 주입, 팩 버전 고정, 거래 전 자산 차단, 구버전 요청/추첨 차단.
- 확률3개 단위 검사: 70/20/8/2 그룹 합과 카드별 유리수 확률, 빈 그룹 재배분/단일 그룹, 정수 선택의 경계·그룹 내 카드 도달 가능성.
- 격리 공개 bootstrap: 전체 카탈로그의 80/41 분할·후보 수, 기존 회원과 opening/transfer/draw/grant 원본 행 해시 보존, GEO 카드 보존.
- 프런트42/42, 브라우저·서버 UI 타입 검사/빌드 PASS. 새 확률 필드를 포함한 공개 JAR 빌드 PASS.
- Vue 화면8/8: 확률 안내·확정창·취소·3+5장·되돌리기·수량 부족·응답 유실/새로고침 후 명시적 재확인·최종 단계 재확인·중지 배지·375px. 응답 fixture 검사이며 실제폰/실제 메일/운영 쓰기를 대신하지 않는다.
- 375px 확률 화면·강화 확인창·마스터볼 효과 캡처를 직접 확인했다. fixture 이미지 공백은 테스트용 데이터이며 실제 외부 이미지를 변경하지 않았다.

증거: test-results/collection-policy-java-verified_2026-11-02.log, collection-policy-frontend-final.log, collection-policy-ui.json, collection-policy-final.json. 최종 빌드 스냅샷과 현재 backend 소스의 SHA-256 일치를 확인했다. 기존 실행 API JAR/프로세스와 개발/운영DB를 교체하지 않았다.
