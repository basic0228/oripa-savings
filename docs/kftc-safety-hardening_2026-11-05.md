> 최신 재현은 [일회용 DB 검증](disposable-postgres-validation_2026-11-05.md)의 `-DisposableCluster`를 사용한다. 최종 Java237/237(DB116 포함) 및 프런트50/50/화면fixture6 통과. 아래는 이전 단계의 검사 경위이며 기존 인증파일을 읽는 과거 명령을 현재 권장 경로로 사용하지 않는다. 릴리즈 경계는 [보안 수정 릴리즈](security-release_2026-11-05.md)를 따른다.

# 금융결제원 연동 안전성 보완 — 로컬 완료

기준 main62e4ef78bafdde6a71f118c32451236334a59468에서 시작했다. 기존 미커밋 PPT는 바이트 보존했다. 현재 변경은 미커밋이며 push/배포/운영DB 접근/새 키·계정·권한 생성/실제 또는 테스트베드 이체 요청을 하지 않았다. 기존 금융결제원 연동은 이미 구현돼 있어 중복 작성하지 않고 이체 정합성의 실제 빈틈을 보완했다.

## 발견과 변경

| 상황 | 이전 경로의 문제 | 현재 처리 |
|---|---|---|
| 출금 성공 뒤 입금 실패/타임아웃 | 전체 FAILED로 끝나 예약·새 요청 제한이 해제될 수 있음 | transfer DEBIT_ONLY / opening UNKNOWN. 보상·합계0, 예약 유지, 은행/체험계좌 새 요청 모두409 |
| 출금 접수 후 인증·연결 변경 | 예외가 최종 FAILED로 매핑됨 | 접수 가능성이 있으면 UNKNOWN, 출금이 확인됐으면 DEBIT_ONLY 유지 |
| 미확정 테스트 중단 | 사용자 취소가 자금 미접수 증거처럼 FAILED를 만듦 | UNKNOWN이고 두 금융 단계가 모두 NEW일 때만 중단. STARTED/UNKNOWN/SUCCEEDED 단계가 있으면409 |
| 다른 거래의 실패 응답 | 성공에만 거래 일치 검증을 적용함 | 실패도 원거래번호·금액·계좌/순번 일치 검증 후에만 확정. 불일치는 미확정 |

응답 bankTest.canStop을 추가하고 화면/클릭 핸들러도 이 값을 확인한다. 최종 판단은 서버 행 잠금과 단계 확인이다. 기존 원장·카드·보상금액·현재 일일100회 정책은 바꾸지 않았다. 신규 DB migration도 없다. 이미 예전 코드에서 종결된 거래를 소급 변경하지 않았다.

KftcTransferResultApi는 고정 원거래번호/요청 당시 일자/원금액으로 결과조회 요청을 구성한다. 날짜·금액·순번·선택 단계의 계좌 참조와 응답을 대조한다. 공식 명세 표의 res_list와 예시의 req_list를 각각 허용하되 혼합/복수/건수 불일치는 거부한다. 결과조회 때 새 이체번호를 발급하거나 출금·입금을 다시 보내지 않는다. 기존 DB의 고정 ID 저장을 재사용하며 전역 거래번호 발급 등록부를 새로 구현했다는 뜻은 아니다.

400/803/804/822 및 API 오류·잘못된 응답·타임아웃을 성공/최종 실패로 낙관 확정하지 않는다. 일반 참가은행 거절도 일치하는 원거래 증거가 있어야 한다. 입금 확정 거절 후 출금만 남은 경우는 자동 재송금·환입 없이 대사 대기다. 인증·연결이 바뀌어 후속 조회를 실행할 수 없는 경우도 미확정 상태를 보존하며 자동 해결했다고 하지 않는다. 이 경우의 독립적인 결과조회/환입·수동 대사 절차는 후속 범위다.

## 실제 검증

- 실제 PostgreSQL17.11/전용 oripa_mock_test, Spring random-port HTTP, Java206/206·실패/오류/skip0, Tomcat10.1.61 공개 JAR BUILD SUCCESS.
- SandboxBankPostgresTest24개에는 신규 동일 요청 동시10회→opening/transfer/은행2단계 각1회·카드1회, 출금/입금 응답 유실 후 고정 원거래 조회, 복구 worker 인스턴스, 실패·미확정·변경된 연결·타인ID·CSRF·미지급/예약 유지·중단 제한이 포함된다. worker 객체 재생성을 실제 JVM/OS 재시작 시험이라고 부르지 않는다.
- SDK 결과조회6개는 원거래/날짜/금액/계좌 불일치, 중복/처리중 코드, 두 공식 응답 모양, 모순된 목록을 확인했다.
- 프런트50/50, 두 모드 타입/빌드 PASS. 별도 결과 UI6/6은 합성 응답이며 실제 은행/운영 요청0.1280/390/320px 캡처를 확인했다.

기존 bank-sandbox-ui.mjs는 계좌 설정이 중앙화되기 전 화면 선택자를 사용해 시작 단계에서 멈췄다. 그 실행을 PASS로 집계하지 않고 별도 kftc-result-safety-ui.mjs로 이번 변경을 검수했다. 기존 파일에 반영한 안전성 검수 변경은 보존했다. 소스 초기화로 덮어쓰는 정리는 자동 승인 검토가 미커밋 변경 손실 위험으로 거절해 실행하지 않았다.

테스트 환경에는 별도 mail-delivery 브랜치의 V11__member_mail_outbox.sql이 이미 적용돼 있었다. 엄격한 Flyway 검증을 유지하려고 이름/체크섬(-155338405)/성공 기록을 확인한 뒤 기존 d4dd412 원문을 **검증 사본에만** 포함했다. main에 해당 migration을 추가하거나 DB repair/reset/이력 변경하지 않았다. 일반 Verify-PublicBuild는 이 특정 기존 testDB 이력과 맞지 않으므로 이번 재현은 아래 전용 스크립트를 쓴다.

~~~powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Verify-KftcSafety.ps1
npm test
npm run build
npm run build:server
node tests/kftc-result-safety-ui.mjs
~~~

검증기는 새 PowerShell 프로세스에서 실행한다. 실제 KFTC 환경값은 해당 검사 프로세스에서 비활성화하며 합성 provider만 사용한다. 테스트 DB가 꺼져 있으면 기존 scripts/Start-LocalDb.ps1로 전용 데이터 디렉터리만 시작하고 pg_isready로 실제 수신을 확인한다. 이번 기동 도우미는 오류를 반환했지만 stdout과 accepting connections로 실제 기동을 확인했으므로 중복 시작하지 않았다. 기존 DB/서비스 초기화는 하지 않았다.

증거: test-results/kftc-security-final_2026-11-05.json, kftc-safety-java-final_2026-11-05.log, kftc-safety-check-path.json, kftc-result-safety-ui/result.json. 이전 실패 기록은 연결 거절/누락된 별도 브랜치 migration/테스트 기대값·격리 문제로 분리 보존했다.

공식 근거: [금융결제원 출금이체](https://developers.kftc.or.kr/dev/openapi/open-banking/withdraw), [입금이체](https://developers.kftc.or.kr/dev/openapi/open-banking/deposit), [사용자인증 개요](https://openapi.kftc.or.kr/openapi/openbanking/userAuth). 기존 공개 이용기관 명세서 v3.3.6 PDF의 SHA-256 4b04efcd91fd9e764e65d9c02759fe428be7047f01920b3c849c40420ec606ff 및 이체결과조회/에러 처리 항목과 대조했다. 공식 심사나 실제 기관 연결 성공을 의미하지 않는다.
