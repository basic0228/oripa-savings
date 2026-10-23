# 구현 상태와 검증 경계

2026-10-23 / 브라우저 UI 데모 단계. 서버 포함 Mock MVP 완료를 의미하지 않는다.

## 근거 자료

Library `read`로 전체 내용을 확인했다. 로컬 바이트가 필요하지 않아 materialize하지 않았다. 부모 경로를 이 컴퓨터의 파일로 사용하지 않았다.

| 자료 | Library ID | 읽은 버전 |
| --- | --- | --- |
| 서비스 기획서 | 사용자 제공 Library 문서 | 4 (문서 표기 1.3) |
| 개발환경 | 사용자 제공 Library 문서 | 2 (문서 표기 1.1) |
| 화면 상세 | 사용자 제공 Library 문서 | 1 (화면 1.4) |
| DB 정의 | 사용자 제공 Library 문서 | 1 |
| 프로그램 상세 | 사용자 제공 Library 문서 | 1 |

이후 받은 r2.0 계약·최신 정합성 결정을 `handoff-v2.0.md`에 보존했다. Library 최신화·업로드는 별도 담당이며 이 작업에서 하지 않았다.

## 환경

- 작업 폴더는 신규 `oripa-savings/`. 기존 구현은 없었다. 이 폴더와 허용된 상위 작업 지침 경로만 확인했다. 다른 프로젝트는 접근하지 않았다.
- 기본/상위 AGENTS.md, .agents, .codex 지침은 검사 경로에서 발견되지 않았다.
- 가용 Node 22.17.1 / npm 10.9.2 / Java 17.0.12. Docker, psql, Maven 명령은 발견되지 않았다.
- 문서 목표 Node 24·Java 21·PostgreSQL 17과 다르다. 시스템 설치·변경 없이 현재 Node로 UI를 빌드한다. Vite 공식 요구 Node 22.12+ 범위에 해당한다: https://vite.dev/guide/
- Vue3 / TypeScript / Vite8 / Pinia / Vue Router의 정확한 버전은 package-lock.json에 고정했다.

## 화면 매핑

| 화면 | 로컬 경로 | 상태 |
| --- | --- | --- |
| SC-01 홈 | / | 대표 팩·금액대·월 모의 합계·최근 카드 |
| SC-02 오리파 | /oripa | 3개 샘플 팩·금액 필터 |
| SC-03 팩 상세 | /packs/:id | 고정 금액·가상 후보 3종·시연 동일 가중치 |
| SC-04/11 가상 계좌 | /accounts 및 상세 하단 | 사전 샘플 선택만, 계좌 원문 입력 없음 |
| SC-05 확인 | 상세의 확인 시트 | 계좌·금액·모의 문구·끝까지 밀기 |
| SC-06 처리 | /transaction/:id | 잠금·동일 거래 조회·재진입 복구 |
| SC-07 개봉/결과 | 같은 거래 경로 | 저장된 카드 공개·건너뛰기·재조회 |
| SC-08 마이 | /my | 모의 총액·이번 달·진입 링크 |
| SC-09 내역 | /history | 월/상태 필터·실패/미확정 포함 |
| SC-10 컬렉션 | /collection | ACTIVE 카드 ×수량·희귀도 필터 |
| SC-12 예외 | 같은 거래 경로 | 실패·UNKNOWN·DEBIT_ONLY·카드 지연·환입 |
| AD-01 운영 | 미구현 | 계약만 보존 |

## 브라우저 구현과 서버 계약의 차이

- `SavingsApi` TypeScript 포트와 provider-neutral Mock 구현은 있지만 HTTP 서버/엔드포인트는 없다. 메서드 응답은 data/meta 구조이나 실제 HTTP 202/200, cursor pagination, 완전한 오류 DTO/nextAction 계약은 서버 연결 단계 작업이다.
- 가상 사용자 1명을 고정하며 인증·세션·다른 사용자 접근통제 검증은 하지 않았다. 기기 localStorage는 사용자가 수정할 수 있어 보안 원장이 아니다.
- localStorage 단일 JSON 저장 + Web Locks로 같은 origin 탭 간 직렬화한다. opening/transfer/outbox 의도를 먼저 저장하고 모의 provider 기록을 만든다. 서버 트랜잭션, worker lease, 독립 금융사 수락 내구성·장애 복구를 증명하지 않는다.
- 같은 사용자·키·canonical payload SHA-256 중복 수렴, 다른 payload 충돌, 금융 미확정 중 신규 생성 차단을 데모에서 구현했다.
- draw를 grant 전에 저장하며 지급 지연 복구는 동일 draw를 재사용한다. 환입은 기존 이력을 남기고 ACTIVE→REVOKED 처리한다.
- 이벤트 주입은 시연 전용 UI 메서드다. 서버의 인증된 fixture 이벤트 API와 정식 감사·eventDedupKey·reconciliation_case는 미구현이다. 지연 이벤트의 상태 후퇴만 방지하며 모순 이벤트의 대사 케이스 생성은 후속이다.
- 계좌 depositCapability는 r2.0의 uppercase enum을 사용한다. accountType과는 분리되어 UNKNOWN 수취를 차단한다.
- fixture는 자체 기하학 CSS 도안, 희귀도 N/R/SR, 동일 가중치 3종이다. 실제 콘텐츠·상품 확률 정책이 아니다. 실제 이미지 권리 검증 시스템은 미구현이다.
- 송금 사전 확인과 중간 슬라이더 해제는 거래를 만들지 않는다. 요청 키는 접수 응답 불명일 때 localStorage에 남겨 같은 요청으로 복구한다.
- 기본 처리 조회는 2초. UNKNOWN/DEBIT_ONLY는 수동 상태 조회와 명시적 시연 이벤트만 사용한다. 장기 백그라운드 대사·30초 전환·15분 경보는 미구현이다.
- 실제 월 합계는 KST 수취 성공 월로 집계한다. 내역 목록의 월 필터는 생성 월 기준이다. 서버 연결 시 수취 월 필터와 별도 정합화가 필요하다. 캘린더·월별 추이·컬렉션 팩 필터는 아직 없다.
- Capacitor·Android/iOS·Spring Boot·MyBatis·PostgreSQL·Flyway·관리자·실제 금융 HTTP 어댑터는 만들거나 실행하지 않았다.

## 후속 범위 보존

몬스터볼·홀로그램 보상 선호는 유지한다. 이번 버전은 중복 ×수량만 제공하며 전환·교환·결제 UI가 없다. PLUS, 유료 팩, 자동 저축, 전체 잔액, 챌린지, 목표, 연속일, 다중 통화는 확장하지 않았다. 타사 IP 이미지·금융 가입/키·실계좌·개인정보·외부 배포·Git 원격·push는 사용하지 않는다.
