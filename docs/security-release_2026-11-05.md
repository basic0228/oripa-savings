# ORIPA 보안 수정 릴리즈 — 2026-11-05

## 범위

- 출금만 확인되거나 결과가 불명확한 요청은 UNKNOWN/DEBIT_ONLY를 유지한다. 실패로 단정해 새 이체·카드 지급을 허용하지 않는다. 중단은 서버가 확인한 출금·입금 요청 전 상태에만 허용하며 UI도 `canStop`을 따른다.
- 고정 원거래 ID·일자·금액·계좌를 대조하는 테스트베드 결과 조회를 분리했다. 조회가 새 이체번호를 만들지 않는다. 실제 기관 연동 검증이나 실거래 승인이 아니다.
- POST JSON 32KiB 제한과 일반화된 413 응답, Tomcat 연결·swallow 제한을 적용했다.
- 같은 Java17/Spring Boot3.5 계열에서 Tomcat10.1.61, Jackson2.21.8, Log4j2.25.5, PostgreSQL JDBC42.7.14, MyBatis3.6.0을 사용한다. 포함된 OGNL3.4.16은 유지한다.
- MyBatis3.6의 Describe-before-bind로 UUID를 문자열로 잘못 판단하는 문제를 실제 DB 검사에서 발견했다. 지원되는 LanguageDriver SPI로 Ledger/Catalog Map 값의 기존 JDBC 바인딩 동작을 유지하며 SQL·소유권 조건은 변경하지 않는다.
- 선택적 v2 암호화 키링의 코드와 합성 검사를 포함한다. 새 키 설정이 없으면 기존 v1 동작을 유지한다. 실제 키 생성·설정·폐기·데이터 재암호화는 수행하지 않는다.

## 검증

PostgreSQL17.11의 새 SCRAM 클러스터에서 DB19클래스116개를 포함한 Java237/237 통과, 실패·오류·skip0. 기존 DB/암호 파일에 접근하지 않고 별도 loopback 포트55438과 UUID 폴더만 사용했으며 서버·DB·일회용 계정·암호 파일을 정리했다. 실행기 합성·회귀41개 통과. 상세는 [일회용 실제 DB 검증](disposable-postgres-validation_2026-11-05.md)을 따른다.

프런트50/50, BROWSER_MOCK/SERVER 타입·빌드 및 Docker와 같은 `VITE_CATALOG_PUBLISHED=true` 빌드를 확인했다. 별도 localhost5188의 API 응답 fixture 화면 검사6개에서 미확정·출금만 성공·새로고침·반복 조회·로그인 복귀·허용된 준비 상태 중단과 1280/390/320px를 확인했다. 실제 기관/운영 쓰기는0이다. 이 화면 검사는 기존 로컬 공개 fixture와 이미지 캐시가 필요하며 해당 캐시·캡처는 Git에 포함하지 않는다.

## 배포와 보존

기존 비공개 `basic0228/oripa-savings` main → Railway `oripa-app` production의 Git 자동 배포 경로를 유지한다. Dockerfile·서비스·DB·변수·키·권한·백업 서비스·추첨·저축 금액은 변경하지 않는다. 이번 릴리즈에는 DB 마이그레이션 변경이 없다. 기존 회원·거래·카드 기록을 초기화하거나 이관하지 않는다.

사용자 PPT, 기존 전체 은행 UI 검사의 미완성 수정, 운영 백업/복구·알림 준비와 관련 로컬 파일은 보존하되 이번 앱 릴리즈에 섞지 않는다. 새 SSH/지속 접근·키 등록은 하지 않는다. 실제 금융 요청은 배포 검증에 사용하지 않는다.

## 남은 한계

실제 금융결제원 인증·기관 승인·독립 대사/환입·운영 키 회전·접속 로그·운영 백업 복구·알림 활성화는 별도 검증 대상이다. Spring MVC6.2.19의 두 권고는 REVIEW_REQUIRED이며 현재 XSLT/SSE fragment 경로 미사용을 경계 검사로 확인한 범위다. 공식 심사 통과나 모든 취약점 해소를 뜻하지 않는다. [후속 권고 검토](security-db-and-advisories-followup_2026-11-05.md)를 참조한다.

배포 성공은 해당 Git 커밋의 Railway SUCCESS 및 공개 읽기/익명 인증 경계 확인 후에만 보고한다. 로컬 검증 결과와 운영 검증 결과를 혼동하지 않는다.
