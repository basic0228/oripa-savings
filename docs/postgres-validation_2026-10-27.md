# 실제 PostgreSQL·백엔드·Vue 검증 — 2026-10-27

2026-10-27 사용자 승인 후 전용 데이터 폴더, 개발/테스트 DB, 관리자/앱 역할, 무작위 암호 저장 및 현재 Windows 사용자 전용 ACL을 구성했다. 기존 사용자 DB·서비스·방화벽·다른 프로젝트는 변경하지 않았다. 비밀값은 이 문서나 Git에 포함하지 않는다.

## 실제 확인 결과

| 검사 | 실제 결과 |
|---|---|
| PostgreSQL17.11 기동 | localhost55437, SCRAM |
| Flyway V1/V2 | 테스트·개발 DB에 각각 실제 적용, 이후 checksum 검증 통과 |
| PostgreSQL 통합 | **12/12 통과**, 실패0·오류0·skip0 |
| Java 규칙/Mapper XML | **6/6 통과**, 전체 Java18/18 |
| JAR 시작 차단 | LIVE/실제 송금 허용/은행URL/미설정 암호 **4/4 통과** |
| 실제 Vue→API→DB | 성공·실패·미확정 복구·DEBIT_ONLY·지급 복구·컬렉션·내역·환입 등 **8/8 통과** |
| 실제 프로세스 재시작/outbox | **4/4 통과**. DB/API 시작보다 오래된 거래·카드 유지, 워커 중지 후 재기동 복구 |
| 프런트 기존 검사 | 단위30/30, 타입·두 모드 빌드 통과. 브라우저 데모14개/두 탭 검사는 별도 범위 |

PostgreSQL 테스트는 JDBC metadata와 `current_database()`를 확인하며 `oripa_mock_test`만 쓴다. H2나 브라우저 저장소를 DB 검증으로 대체하지 않았다. 최종 서비스는 `oripa_mock_dev`로 전환했으며 검수 거래·카드는 테스트 DB에만 남는다.

## 검증 내용

- 같은 키의 동시10회 요청으로 opening/transfer/provider submit/draw/grant가 각1개에 수렴했다. 실제 HTTP 동시 요청과 재시작 후 같은 키10회 재조회도 확인했다.
- 같은 키의 다른 payload409, 버전 변경·계좌 납입 UNKNOWN·동의 만료 차단, 실제 다른 합성 사용자 소유 계좌/opening404, 미정의 요청 금액400을 확인했다.
- UNKNOWN/DEBIT_ONLY는 카드0·재출금0·새 요청409이며 DEBIT_ONLY→FAILED를 거부했다. 새 브라우저 컨텍스트가 DB의 기존 UNKNOWN을 복구했다.
- 수취 실패는 draw/grant0이다. draw 커밋 뒤 지급 실패를 주입해 같은 결과로1회 지급했다. 지급 재시도와 환입의 실제 DB 경합은 활성 grant0으로 수렴했다.
- 중복/역순 이벤트가 성공을 후퇴시키지 않고 모순된 확정 이벤트는 대사 케이스로 남는다.
- KST 월 경계(UTC9/30 14:59:59와15:00:00)의 실제 PostgreSQL 합계, 환입 제외, 카드별 중복 수량을 확인했다.
- PostgreSQL을 실제 중지/기동하고 API도 새 프로세스로 시작했다. 저장된 opening 생성 시각이 새 DB/API 시작 시각보다 앞선 것을 비교했고 UNKNOWN·기존 REVEALED grant ID가 유지됐다.
- 테스트 DB에서 워커를 끈 채 CREATED/READY/outbox를 저장하고 API를 재시작했다. provider submit0→1, draw/grant 각1로 복구됐다.
- UI에서 실제 모의 송금·개봉·재조회·실패·미확정·출금만 확인·지급 지연·컬렉션·내역·환입을 확인했다. 합성 legacy localStorage는 유지됐고 외부 HTTP·미처리 페이지 오류는 없었다.

## 발견한 문제와 처리

첫 실제 DB 검사에서 Spring 저장소 프록시의 필드를 직접 읽는 오류가 드러났다. 스칼라 조회를 저장소 메서드로 바꾸고 내부 필드를 private로 제한한 후 원래9개와 보강3개가 모두 통과했다. DB나 마이그레이션을 지우고 재생성하지 않았다.

재시작 검수 드라이버에서 Windows 지속 프로세스가 출력 파이프를 유지해 대기가 끝나지 않는 문제와, 재기동 전 HTTP keep-alive 연결의 ECONNRESET을 발견했다. 매번 실제 PG 상태와 로그를 먼저 확인하고 중복 기동하지 않았다. pg_ctl의 숨김 제어/전용 로그, 드라이버의 파일 핸들, 재시작 검사 Connection:close로 보완했다. 최종 복구 결과는 `postgres-resume.mjs`와 `postgres-restart.json`에 있다. 초기 드라이버 실패를 DB 통과로 집계하지 않았다.

## 증거

- `backend/target/surefire-reports/TEST-local.oripa.PostgresTest.xml`: 실제12개 결과.
- `test-results/postgres-ui.json`, `postgres-ui-reversed.png`: 실제 UI/API/DB8개 결과와 확인한 캡처.
- `test-results/postgres-restart.json`: 프로세스 시작 시각·persisted opening·복구 전후 row 수·최종 DB.
- `test-results/backend-startup.json`: 실제 JAR 차단 결과.
- `.local/postgres.log`: 자체 DB 중지·체크포인트·새 PID 기동 로그.
- `.local/app-processes.json`: 검증 후 실행 중인 API/UI PID와 DB 이름. 암호 없음.

앱 역할의 superuser/createdb/createrole/replication은 모두 false이며 API 건강 응답도 `databaseRole:oripa_app`을 확인했다. 비밀 폴더의 상속은 차단됐고 파일은 제한된 부모로부터 현재 사용자1개 규칙만 상속한다. Git 제외를 확인했다.

## 남은 한계

실제 금융 연결·실제 사용자 인증·운영 배포·장애 알림/UNKNOWN15분 자동 케이스·운영 백업은 범위 밖이다. 제공자 수락 후 응답 유실은 실제 PostgreSQL의 독립 수락 트랜잭션을 이용한 테스트 모사로 검증했으며, 은행 장애/웹훅/SLA를 검증한 것이 아니다. 단일 개발 PC와 한정된 동시 요청 수의 결과이지 운영 부하 검증이 아니다.

Git commit/push, Library 업로드, 외부 배포는 하지 않았다. 사용자5175와 기존 브라우저 저장소를 보존했다. 최종 실행·종료 명령은 `local-backend-v2_2026-10-27.md`를 따른다.
