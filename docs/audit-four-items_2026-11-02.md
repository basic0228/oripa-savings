# 현재 공개판 4항목 검수 — 2026-11-02

기준7432e88c509b19c0b158d4a321e8d01939821b72 / Railway49b9a7bb-ad9c-437f-a046-337b237697ae SUCCESS 읽기 확인. 이 문서는 후속 로컬 인증/운영 구현과 별개다. 운영 코드·DB 변경/삭제/새 계정·자격증명 생성은 하지 않았다.

## 로그인 복귀

알려진 내부 화면 경로는 returnTo로 복귀하며 외부URL/역슬래시/중첩인코딩/쿼리/해시는 허용하지 않는다. 기본값/my, 보호 화면 취소는공개홈, 공개 팩에서 취소는같은 공개팩이다. 가입 후 같은returnTo의 로그인 화면을 거친다. 로그인은 송금/개봉 POST를 자동 재실행하지 않는다. 현재 source는 to.path만 저장하므로 원래 URL의 query/hash까지 복원하는 구현은 아니다. 이 차이를 이번 검수에서 결함 후보/정책 제한으로 보고하며 임의 수정하지 않는다.

기존 공개 실제 가입/로그인·A/B 분리·재로그인/재시작 복구 PASS 증거는 railway-ui.json과 virtual-rewards-deployment-final.json이다. 기존 합성 QA 비밀번호는 메모리에만 사용해 현재 남아 있지 않다. 이번 실제 로그인 성공 재검수는 안전한 기존 로그인 세션 또는 새 운영 QA 계정 생성 동의 없이 완료했다고 하지 않는다. 브라우저 응답 fixture 검사는 별도로 표시한다.

## 휴대폰

현재 제공 도구에 실제 휴대폰 실행 surface가 없고 PC에서 adb/idevice/xcrun/연결된 Android·iPhone 실행환경을 찾지 못했다. 실제폰 검수는 미실행이다. 기존320/375/460px Edge headless 검사는 실제폰 검증이 아니다.

최소 사용자 절차: 본인 휴대폰 Chrome/Safari로 공개URL 열기→테스트 가입→1,000원 모의팩/계좌 확인→명시적 모의송금→팩 공개→컬렉션→새로고침/재로그인 후 같은 카드 확인. 실제 은행/구매는 하지 않는다. 비밀번호는 채팅에 공유하지 않고 기종/OS/브라우저와 막힌 단계만 알려주면 된다. 이 과정은 새 합성 계정·모의 거래를 생성하므로 수행 전 그 필요성을 구분한다.

## 운영 QA 정리 후보와 제한

과거 생성 보고서에서 명시적으로 확인되는 우리 합성 QA 회원은 총18개다. current DB에서 존재/활동/전체 연결 건수를 SELECT한 것은 아니다. source member ID가 없는 기록이나 닉네임/이메일 접두어만 비슷한 일반회원은 제외한다. 구체 ID와 생성 증거는 test-results/qa-cleanup-identification.json에 있다.

- 0ec43d3d-1a19-4292-8bb1-94c431b1702e
- bdcbaf4a-ba08-4524-8f37-c11308d508d8
- ebf1c3fa-df07-4af4-b442-68f40ef986fe
- 58cfa93c-49e2-45e8-9c3a-9302eaf90e04
- 6bcd2f58-3249-40b9-950e-602e23825324
- 9c6fe0bb-9ea4-4a8f-b1a2-f042ca398058
- da31a25f-f7a6-483c-99a8-c55bec31bc12
- a8347fae-29a7-48f8-bd85-e57faa23be43
- 75e67111-50ff-40e0-b491-9ab023a1be17
- ac3bcca6-f6a7-4cac-b6ba-17763ff4b6fd
- ceb888a2-d6c0-4282-8da5-96cb32210f57
- 50b5321c-bed1-4332-ab2e-f68c84b2b14b
- 0ab1460a-47c4-4f6a-9eb8-2a8991216f28
- 35e32f96-83ec-4997-a1e5-1b37ec66ba20
- 4288d39a-627f-4733-be65-762f1e7d84c6
- e0d60858-3f0d-4915-9483-f47d687404e2
- 90db7b42-d8ab-41bd-beac-cbdb5b148bd9
- f0172887-a6c4-41df-a7dd-0fa40f6aefc2

정리 관계: app_user→linked_account/user_consent/account_verification/mock_control 및 opening→transfer/transfer_leg/transfer_event/mock_provider_transfer, card_draw_result/card_grant, provider_outbox/reconciliation_case. 공유 카탈로그·팩·카드·이미지 자산은 대상이 아니다. 원장은 삭제 금지/append-only 트리거가 있어 단순 회원 DELETE로 정리할 수 없다. 우선 비활성/아카이브 방안을 권하며 이것도 별도 변경 승인 후 구현한다. 영구삭제를 원하면 현재 정확한 회원ID·연결 건수·실제 사용자 제외·최신 복구 가능한 백업·불변 이력 정책을 확인한 뒤 **그 목록과 영향에 대한 action-time 확인**을 다시 받는다. 현재 삭제0이며 추정 삭제 금지다.

현재 기존 임시 SSH 키는 이미 해지되어 정상 DB 읽기 세션이 없고 공개 API에는 관리용 회원 조회 기능이 없다. 새 SSH/키/보안 변경은 하지 않는다. 현재 DB 대조가 필요하면 기존 정상 인증된 ORIPA DB 콘솔/읽기 세션이 필요하며 비밀번호를 일반 채팅에 요청하지 않는다. 과거 백업은 이후 생성된 QA4명을 포함하지 않아 무조건 최신 복구용으로 재사용하지 않는다.

## 이미지 코드 현황

카드/팩 URL은 허용된 pokemonkorea계열4호스트 외부 참조다. 브라우저 img가직접 GET하며 contain/lazy/async/no-referrer를 사용한다. 서버 이미지 프록시·일괄 다운로드·자체 CDN 복제는 구현하지 않았다. 브라우저 자체 HTTP 캐시는 별개이며 원본 URL을 지우거나 바꾸지 않는다. 권리 상태는PENDING, 원문sourceProvider/sourceURL을 보존한다. 도감 하단에 포켓몬코리아 출처 텍스트는 있지만 개별 원본 출처 링크/별도 저작권 표시를 전부 노출하지는 않는다. Catalog.vue:38의 “저축 보상으로 지급되지 않아요”는 실제 가상 카드 지급 연결 전 문구가 남아 있어 현재 동작과 혼동할 수 있다. 감사에서 발견한 문구 불일치로 기록하며 이번에 임의 수정하지 않는다. 공개 사용 허용 판정은 별도 공식자료 조사 담당이며 포괄 권리를 확인했다고 주장하지 않는다.

## 이번 최종 읽기 검수 증거

공개7432 UI의 고유7항목을 분리 실행해 확인했다. 최초 실행5개 PASS 후 잘못된 returnTo 입력 단계의 자동화 대기로 중단된 원본 결과를 보존했다. 남은 외부/프로토콜 상대/인코딩/쿼리/해시 타깃5종과 source팩 취소·가입 링크는 후속2개 PASS다. test-results/audit-public-return_2026-11-02.json 및 audit-public-return-remaining_2026-11-02.json. 같은 입력의 차단은 재현됐으며 제품 코드 수정은 하지 않았다. 성공 로그인 부분은 브라우저 fixture, 실제 서버 호출은 없는 계정 로그인 실패1회뿐이다. 새 운영 회원/DB 쓰기/송금 POST0. 이 검수는 실제 인증 성공 재검증을 대신하지 않는다.

기존 Railway Data 콘솔의 정상 인증 세션을 확인하려고 IAB 임시 탭을 열었으나 Login/404 상태여서 DB 조회를 실행하지 않았다. 임시 탭은 닫았다. 새 로그인/OAuth/키/자격증명/보안 설정은 시도하지 않았다. 현재 QA 기록의 존재·정확한 관련 건수 확인과 실제 영구정리는 기존 정상 인증된 읽기 세션 및 구체 삭제/복구 승인 전까지 미실행이다.
