> 최신 재현은 [일회용 DB 검증](disposable-postgres-validation_2026-11-05.md)의 `-DisposableCluster`를 사용한다. 최종 Java237/237(DB116 포함) 및 프런트50/50/화면fixture6 통과. 아래는 이전 단계의 검사 경위이며 기존 인증파일을 읽는 과거 명령을 현재 권장 경로로 사용하지 않는다. 릴리즈 경계는 [보안 수정 릴리즈](security-release_2026-11-05.md)를 따른다.

# 계약 전 보안 사전점검 — 확인·수정·미검증 구분

2026-11-05, 로컬 소스와 전용 PostgreSQL 테스트 환경만 점검했다. 운영 회원/계좌/거래/변수/로그를 읽거나 공격적 스캔·실제 이체·공개 배포를 하지 않았다. 금융결제원 심사 통과, 인증 취득 또는 전체 취약점 부재 판정이 아니다.

| 순서 | 발견/확인 | 이번 적용·검증 | 미검증·남은 위험 |
|---|---|---|---|
| 1 인증·권한 | 콜백 state 일회성, 원래 세션·회원·인증버전·연결세대 결합, 타인 리소스404, CSRF·세션고정 방지·만료가 이미 있음 | 기존 경계를 보존하고 실제 HTTP/PG의 인증·은행연결·소유권 회귀 실행 | 실제 KFTC 인증 화면/기관 권한/브라우저 쿠키 흐름은 실연동 미검증. JVM 메모리 rate limit의 다중 replica 공유 미구현 |
| 2 비밀정보·개인정보 | 토큰/인가코드/계좌 참조는 AES-256-GCM+랜덤IV, 회원/레코드/용도 AAD. 내부 SecretValue·Grant의 문자열 출력은 가림. 계좌는 마스킹 | 변조/타인·다른 용도 복호화 거부, 응답/로그 probe 미노출, 제한된 소스 비밀 패턴 점검 | 실제 운영 키의 엔트로피·보관·회전·폐기·복구, 플랫폼 접근 로그의 URL query 처리 미확인. 비밀 패턴 무검출이 부재 증명은 아님 |
| 3 이체·보상 정합성 | 출금 뒤 입금 실패/연결 변경/중단으로 미확정이 FAILED가 되는 경로 발견. 실패 응답도 거래 대조 필요 | DEBIT_ONLY/UNKNOWN 보존, 새 요청·카드 차단, 원거래 결과조회 모듈, 안전한 중단만 허용. PG24개/SDK6개 및 기존 outbox·멱등성·보상 회귀 | 확정 입금 거절 뒤 환입, 연결 변경 이후 독립 대사, 운영 재시작·실제 은행 수취 증거는 미검증/후속 구현. 과거 종결 기록 소급 보정 없음 |
| 4 웹·서버 취약점 | JSON Bean Validation만으로는 파싱 전 전체 크기를 제한하지 못함. 내장 Tomcat10.1.55가 공식 권고 영향 버전에 포함 | API POST32KiB 초과413(고정 길이/chunked/UTF-8), 본문 미반사, 정상가입/CSRF 유지. swallow32KiB·연결 대기10초를 로컬 설정에 명시. Tomcat10.1.61로 같은 계열 패치·전체 회귀 | 운영 프록시/HTTP2/실제 악용 가능성·WAF·부하/침투시험 미실행. 전체 의존성 SBOM/CVE 감사를 완료한 것이 아님 |
| 5 운영관리 | 소스의 requestId·5xx/429 로그는 body/query/토큰을 기록하지 않음. 테스트 HTTP의 fixed sandbox origin/TLS 기본검증/redirect·자동재전송 차단 유지 | 민감정보 로그 제거 및 runtime/LIVE 거부 회귀. 검사 사본/프로세스/테스트DB로 실행, 기존 실행 JAR 교체 없음 | 이전 기록의 자동 백업·복구 구축과 별개로 이번 최신 성공/보존/독립 키·외부 알림 전달·장애훈련은 운영 접근 없이 미확인. 새 SSH/비밀/권한 생성0 |
| 6 문서·증빙 | 테스트 환경의 별도 메일V11과 오래된 테스트 화면/정책 가정 발견 | 데이터 초기화 없이 동일 원문 검증 사본, 현재100회 정책·ELIGIBLE 표본/테스트별 가입 window로 검수 격리, 실패 원본·최종 결과·해시 보존 | 실제폰·실제 KFTC 테스트베드/운영·공식 보안심사와 로컬/fixture 결과를 혼동하지 않음 |

## 패치 근거와 범위

Tomcat의 [공식 보안 권고](https://tomcat.apache.org/security-10.html)에 현재10.1.55를 포함하는 영향 범위가 기재돼 있다. 예: CVE-2026-86350은10.1.55~10.1.59의 HTTP/2 헤더 처리 관련이다. 해당 구성의 운영 악용 가능성을 공격으로 확인하지 않았다. 수정된10.1.61을 backend/pom.xml의 tomcat.version으로 고정했다. Spring Boot3.5.16/Java17 및 Servlet6.0 계열을 유지했으며 [Boot3.5 지원 범위](https://docs.spring.io/spring-boot/3.5/system-requirements.html)와 대조했다. 공식 Maven Central만 사용해 프로젝트 .local/m2에 받았고 전역 런타임/서비스/자격증명은 설치하지 않았다.

요청 크기 제한은 [OWASP REST Security](https://cheatsheetseries.owasp.org/cheatsheets/REST_Security_Cheat_Sheet.html)의 크기 제한/413 지침과 [Tomcat connector](https://tomcat.apache.org/tomcat-10.1-doc/config/http.html)를 참고했다. API는 현재 파일 업로드를 지원하지 않아32KiB로 한정한다. 제한은 JSON 파싱 앞에서 적용하며 Content-Length가 없는 요청도 실제 읽은 UTF-8 바이트로 검사한다. 연결 제한만으로 완전한 DoS 방어를 검증한 것은 아니다.

검토한 웹 경로에서 Vue v-html/eval/임의 HTML 주입을 찾지 못했다. 카탈로그 SQL은 파라미터 바인딩, 은행 HTTP는 고정 testapi 호스트, 외부 이미지는 승인된 출처 host만 브라우저에 전달하고 서버 프록시는 없다. 이를 전 경로의 정적 taint 분석이나 실제 공격 방어 증명으로 확대하지 않는다. 기존 CSP/CORS/HttpOnly/SameSite·공개 HTTPS Secure 요구를 유지했다.

## 실제 실행 결과와 적용 상태

Java206/206(실패/오류/skip0), 실제 PostgreSQL17.11/실제 Spring HTTP·Tomcat10.1.61, 공개 JAR PASS. 프런트50/50·두 모드 타입/빌드 PASS. 결과 화면 UI6/6은 응답fixture이며 1280/390/320px 캡처를 직접 확인했다. 모든 은행 응답은 합성이고 금융결제원 이체 요청0이다. 확인 파일·실행 명령·테스트 전용 V11 처리 방식은 kftc-safety-hardening 문서와 최종 JSON을 따른다.

운영 코드·DB·배포 설정·등록 키는 변경하지 않았다. 현재 소스를 운영에 반영하려면 별도 배포 검토/승인이 필요하다. 그 전에 독립 대사·환입 처리 정책, 실제 기관/계좌 동의 및 이용 승인, 키 관리와 최신 복구·알림 검증을 마쳐야 한다. 아직 수행하지 않은 항목을 통과로 집계하지 않는다.
