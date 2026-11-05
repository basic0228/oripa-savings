> 최신 결과: [일회용 PostgreSQL 실제 검증](disposable-postgres-validation_2026-11-05.md). 기존 암호/DB/금지 경로에 접근하지 않고 DB116/116, Java237/237 통과(실패·오류·skip0). MyBatis3.6 Ledger/Catalog Map 바인딩 호환을 추가했고, 임시 클러스터·계정·암호 파일·서버 정리 확인. 기존55437/PID3384 보존. 아래 DB116 미실행/인증 대기 기록은 과거 체크포인트다.

# DB 미실행 조건·잔여 권고 후속 점검

기준 HEAD `62e4ef78bafdde6a71f118c32451236334a59468`. 기존 미커밋 변경을 보존한 로컬 후속 작업이다. 운영/개발 DB 데이터, 인증 설정, 실행 서버, 원격 저장소 및 배포를 변경하지 않았다.

## DB 검사 116개가 실행되지 않은 이유

19개 PostgreSQL 테스트 클래스에 `@EnabledIfEnvironmentVariable` 조건이 있다. `ORIPA_TEST_DB_URL`이 `jdbc:postgresql://127.0.0.1:<port>/oripa_mock_test`와 일치해야 실행된다. 직전 로컬 준비 스크립트는 실제 DB에 접근하지 않도록 이 값을 명시적으로 제거했다. 따라서 116개는 실패/타임아웃이 아닌 JUnit의 조건부 skip이었다.

이번 확인 결과:

- `127.0.0.1:55437`의 PostgreSQL은 `pg_isready`에 정상 응답했다. 설치나 서버 부재가 원인은 아니다.
- 현재 실행 세션에는 `ORIPA_TEST_DB_URL`, `ORIPA_DB_USER`, `ORIPA_DB_PASSWORD`, `PGUSER`, `PGPASSWORD`, `PGSERVICE`, `PGPASSFILE`이 없다. 값은 출력하지 않았고 존재 여부만 확인했다.
- 이미 승인된 `oripa_app` 역할로 해당 테스트 DB에 기존 libpq 인증을 쓰는 `psql --no-password` 로그인을 **한 번** 확인했다. 종료 코드 2, `NO_STORED_CREDENTIAL_AVAILABLE`이었다. 암호를 추측하거나 빈 암호를 제공하지 않았다. 사용자 테이블 SELECT 및 쓰기는 수행하지 않았다.
- 기존 `Backend.ps1`/`Verify-KftcSafety.ps1`의 인증 로딩 경로는 `.local/private/database.json`이다. 해당 폴더는 앞서 접근이 거부됐고 재시도/우회 금지가 유지되므로 실행하지 않았다. 과거 로그·테스트 보고서·다른 프로세스에서 암호를 추출하지 않았다.
- `.local/app-processes.json`의 기록된 대상은 `oripa_mock_dev`다. 이 메타데이터만으로 현재 PID의 생존이나 테스트 DB의 배타적 사용을 확인했다고 주장하지 않는다. 프로세스를 종료하지 않았다.

따라서 **현재 조건에서는 DB 116개를 안전하게 실행할 수 없다.** PostgreSQL이나 H2를 새로 만들거나 역할/암호/접근 규칙을 바꿔 대체하지 않았다. 실제 PostgreSQL 통합 검증의 새 통과 결과는 없다.

다음 실행에는 기존 승인된 인증정보를 테스트 프로세스에만 정상적으로 주입하는 경로가 필요하다. 일반 채팅으로 비밀번호를 받거나 출력하면 안 된다. 금지된 파일을 다시 사용하려면 그 정확한 사용에 대한 접근 허용이 먼저 필요하다. 새로운 계정·암호·방화벽 설정을 만들 필요는 없다.

인증이 확보된 뒤에도 실행 전 다음을 확인한다.

1. 대상 DB가 정확히 `oripa_mock_test`인지, 다른 테스트 API/worker가 사용 중인지 확인한다. 사용자 서버를 임의 종료하지 않는다.
2. 테스트가 합성 fixture와 outbox 일정을 변경하므로 기존 테스트 자료의 보존/백업 범위를 확인한다. 개발/운영 DB에는 테스트를 연결하지 않는다.
3. 기존 테스트 DB에는 mail 브랜치 V11 이력이 있었으므로 현재 migration 메타데이터를 조회해 정확한 원본과 대조한다. 직전 검증처럼 인식한 기존 V11 파일만 격리 빌드에 추가할 수 있으며 Flyway repair/reset/DB 초기화는 하지 않는다.
4. 이번 MyBatis 변경까지 포함해 실제 PG의 소유권·동시 요청·멱등성·대사·환입 회귀를 재실행한다. 이번 DB 비접속 검사로 이 항목들을 통과 처리하지 않는다.

## OGNL — 로컬 수정 적용

대상은 MyBatis 3.5.19에 들어 있는 OGNL 3.4.4였다. [제공자 권고 GHSA-crwc-vw2r-qr6m](https://github.com/orphan-oss/ognl/security/advisories/GHSA-crwc-vw2r-qr6m)은 신뢰할 수 없는 표현식을 느슨한 MemberAccess로 평가하면서 stricter-invocation 목록만 보안 경계로 쓰는 경우를 설명한다. 보조 목록을 샌드박스처럼 취급하면 안 된다. 현재 앱은 서버가 작성한 Mapper의 조건식을 사용하며 외부 문자열을 OGNL 코드로 실행하는 API를 발견하지 못했다.

별도 OGNL 의존성을 추가해도 MyBatis의 relocated/shaded 복사본은 바뀌지 않으므로 그 방법은 쓰지 않았다. 공식 [MyBatis 3.6.0 POM](https://raw.githubusercontent.com/mybatis/mybatis-3/mybatis-3.6.0/pom.xml)은 Java 11과 OGNL 3.4.16을 사용한다. 현재 프로젝트의 Java 17을 유지하면서 MyBatis core만 3.6.0으로 명시적으로 고정했다. starter/mybatis-spring 3.0.5와 Spring Boot 3.5.16은 유지했다.

먼저 `.local/mybatis-advisory-check-*` 사본에서 검증한 뒤 로컬 POM에 반영했다. 새 `MapperSecurityBoundaryTest` 4개는 실제 Mapper 전체 파싱, `${}` 원문 SQL 치환 부재, 표현식처럼 보이는 문자열의 바인딩 유지와 회원 필터, 기존 MyBatis-Spring의 DB 비접속 SqlSessionFactory 생성, **실제 classpath 내 OGNL metadata가 수정 버전인지** 확인한다. 한 테스트에서 두 관련 경계를 함께 검사한다. OS 명령·공격적 exploit PoC는 실행하지 않았다.

최종 JAR/테스트 의존성 재감사에서 OGNL 권고는 사라졌다. 이는 실제 PostgreSQL 연결 회귀까지 끝났다는 뜻은 아니며 배포 전 DB 116개가 여전히 필요하다.

## Spring MVC — 두 건의 현재 영향과 수정 조건

| 권고 | 공식 영향 조건 | 현재 앱 확인 | 수정 조건 |
|---|---|---|---|
| CVE-2026-47884 / GHSA-pc63-qcmh-9cmg | XsltView 사용, `/**` 같은 view rendering 매핑, 명시되지 않은 view name이 결합하면 SSRF/RCE 가능 | 조사한 현재 Controller는 RestController/응답 본문이고 XSLT view/template 구성이 없다. 실제 packs JSON을 MockMvc로 호출해 어떤 view resolver도 호출하지 않는지 확인 | 같은 계열 수정 6.2.20은 Enterprise 전용. OSS 수정은 7.0.9이므로 현 Boot 3.5에 단일 라이브러리로 섞지 않음 |
| CVE-2026-47890 / GHSA-j9f9-w8pj-32f8 | SSE로 view fragment를 보내며 공격자가 다른 사용자에게 전송될 데이터를 제어할 때 stream corruption 가능 | 현재 매핑에 SSE/FragmentsRendering 반환이 없고, packs API에 SSE/XML/HTML Accept를 보내면 JSON을 view로 바꾸지 않고 406을 반환 | 같은 계열/OSS 수정 조건은 위와 같음 |

공식 근거: [XsltView 권고](https://spring.io/security/cve-2026-47884/), [SSE fragments 권고](https://spring.io/security/cve-2026-47890/).

`WebRenderingBoundaryTest` 4개가 실제 클래스 매핑 및 MockMvc 응답 협상 경계를 검사한다. 이는 애플리케이션의 현재 도달 경로 검사이며 Spring 자체를 패치한 것으로 표시하지 않는다. 해당 기능을 나중에 추가하면 재평가해야 한다. 운영 서버의 실제 bean 구성/프록시까지 확인한 것도 아니다.

이번에 유료 지원 등록·라이선스·인증정보·Enterprise 저장소 접근을 시도하지 않았다. 안전한 라이브러리 수정에는 기존 Enterprise 사용권/정상 접근 유무 확인 또는 공식 지원 조합의 주버전 업그레이드와 충분한 회귀가 필요하다. 현 제한과 실제 DB 인증 부재에서 그 작업을 임의 확장하지 않았다.

## 최종 검사

- Java **232개 중 116개 PASS, 실패/오류 0, DB 검사 116개 skip**. 통과/skip이 우연히 같은 수이므로 혼동하지 않는다.
- 이 중 새 Mapper 경계 4개와 MVC 경계 4개가 포함된다.
- 프런트50 PASS, 두 모드 타입/빌드 PASS, 공개용 JAR 생성 PASS.
- Python 운영준비30 PASS, 감사 도구6 PASS 유지.
- OSV **178개 좌표, 미식별0, Spring MVC 1개 좌표의 권고2건 남음**. npm audit 권고0. 컨테이너/OS SBOM은 여전히 미검증.
- 실제 금융 호출·운영 변경·DB 쓰기·새 credential·배포0. `.local/private` 접근0.

재현 명령은 새 프로세스에서 `powershell -NoProfile -ExecutionPolicy Bypass -File scripts/Verify-LocalSecurityPrep.ps1 -AuditOnline`이다. 이 명령은 DB 검사를 의도적으로 비활성화한다. DB 재검사 명령으로 오해하면 안 된다.

증거: `test-results/local-security-prep_2026-11-05.json`, `dependency-audit-final_2026-11-05.json`, `ops-security-final-java.log`, `mybatis-advisory-candidate.log`, `db-advisory-followup_2026-11-05.json`.
