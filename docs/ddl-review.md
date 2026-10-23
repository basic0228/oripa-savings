# DDL 후보 보존 기록

`schema-candidate-v2.0.sql`은 문서 담당자가 전달한 21개 테이블과 트리거 후보를 로컬에 보존한 파일이다. 공백 배치와 주석을 정리하고 전달문 HTML 엔티티(`&gt;`, `&lt;`, `&amp;`)를 SQL 연산자로 복원했다. 원본 Library 문서를 변경하지 않았다.

PostgreSQL에서 실행하지 않았고, Flyway migration으로 등록하지 않았다. Java 21·PostgreSQL 17·서버 구현도 준비하지 않았다. 따라서 테이블/트리거 구문, DB 동시성, 제약조건, 계좌·사용자 권한, 복구·환입 경합의 서버 보장은 미검증이다. 브라우저 테스트 결과를 이 SQL의 검증으로 간주하지 않는다.

원본 논리 테이블 19개 및 추가 T20 provider_outbox, T21 card_draw_result를 유지한다. `opening_one_financial_in_flight`는 금융 처리 중 상태에만 적용한다. transfer DEBIT_ONLY는 opening UNKNOWN이며 DEBIT_ONLY에서 FAILED로의 전이를 허용하지 않는다.
