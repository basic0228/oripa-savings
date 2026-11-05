# 일회용 PostgreSQL 실제 검증 — 2026-11-05

현재 결과는 아래 최종 검증 표와 `test-results/disposable-postgres-<UUID>.json`을 기준으로 한다. 합성 실행기 검사와 실제 PostgreSQL 검사는 별개다.

## 재현

```powershell
cd C:\workspace\oripa-savings
powershell.exe -NoProfile -File .\scripts\Run-SecurePostgresTests.ps1 -DisposableCluster -CheckOnly
powershell.exe -NoProfile -File .\scripts\Run-SecurePostgresTests.ps1 -DisposableCluster
```

기존 설치 PostgreSQL 17.11, Maven 3.10.0, Java 17, Python 3.13을 사용한다. 추가 설치·네트워크 다운로드·운영 접속은 하지 않는다. 실행은 현재 Windows 사용자의 새 파일·프로세스 생성 권한으로 수행한다. `-DisposableCluster`를 생략하는 기존 모드는 기존 계정 암호 입력을 요구하므로 이번 검증에 사용하지 않는다.

## 격리와 인증

- `.local/disposable-pg-tests-<UUID>` 새 폴더를 단독 생성하고 현재 Windows 사용자만 접근하는 ACL을 확인한 뒤 초기화한다. 기존 폴더와 병합하지 않는다.
- DB는 `127.0.0.1:55438`에서만 실행한다. 포트가 사용 중이면 중단하며 다른 프로세스를 종료하지 않는다.
- 별도 클러스터 안에만 일회용 `oripa_owner`, 제한된 `oripa_app`을 생성한다. 이름이 같아도 기존 55437 클러스터의 계정과 독립적이다. 기존 암호·역할·pg_hba.conf·방화벽·시스템 서비스는 읽거나 변경하지 않는다.
- 무작위 암호를 생성하고 SCRAM 인증을 사용한다. initdb용 평문 암호 파일은 위 ACL 안에서 잠시 생성하고 초기화 성공·실패와 관계없이 삭제한다. 암호는 인수·대화·결과 보고서에 기록하지 않는다. `trust` 인증은 사용하지 않는다.
- `.local/private`에 접근하지 않는다. Railway·기존 개발/테스트 DB·사용자 자료를 조회하거나 복사하지 않는다.
- OS·런타임에 필요한 환경변수만 전달하고 기존 금융키·PG 인증정보는 상속하지 않는다. Maven은 `-o`로 실행한다. 테스트의 금융결제원 호출은 합성 게이트웨이/로컬 HTTP fixture이며 실제 이체가 아니다.

## 실행과 정리

DB의 데이터 경로·host·port·현재 역할·시스템 ID를 확인한 뒤 `oripa_mock_test_run_<UUID>`만 생성한다. 테스트는 앱의 제한된 역할로 실행한다. Java/설정의 고정 테스트 DB 이름은 새 빌드 사본 안에서만 정확히 치환한다. 원본 `backend/src`, POM, `dist-server`는 실행 전후 SHA-256 목록으로 비교한다.

원시 테스트 출력은 메모리에서 처리한다. Surefire 원시 파일·JVM heap dump 생성을 끄고 숫자 결과, 실패 예외 타입/자체 소스 위치만 저장한다. 별도 서버 시작/종료 로그에는 암호가 없다. 검사가 끝나면 DB OID·소유자·실행 표식이 일치하는 해당 DB만 제거하고, 해당 UUID의 PID·데이터 폴더를 확인해 자체 PostgreSQL만 정상 종료한다. 폴더 안에 두 일회용 암호의 평문이 남았는지 검사한 뒤 새 실행 폴더를 제거한다. 정리 미확정 결과가 있으면 다음 생성을 중단한다.

Windows pg_ctl의 데몬 출력 핸들 상속 때문에 PIPE 대신 자체 제어 로그 파일을 사용한다. PostgreSQL inet의 `/32` 표기와 OID JSON 타입도 명시적으로 정규화한다. 런타임이 먼저 만든 자체 HOME 캐시를 허용하되 재분석 지점은 거부한다. 이는 실제 엔진 연결 중 발견한 실행기 수정이며 제품 거래·보상 정책 변경이 아니다.

## 실제 검사에서 발견한 MyBatis 호환 문제

첫 전체 실행은 227개 중 통과 123, 실패 59, 오류 45, 건너뜀 0이었다. 19개 DB 클래스가 시작됐지만 초기화 오류로 116개 중 111개만 집계됐다. 이 결과를 통과로 취급하지 않는다. 해당 실행의 DB·클러스터·암호 파일은 모두 정리됐다.

MyBatis 3.6.0의 Describe-before-bind가 UUID를 문자열로 추론해 `UUID cannot be cast to String`이 발생하는 경로를 합성 PreparedStatement로 재현했다. 메타데이터 조회가 PostgreSQL 트랜잭션에 영향을 주는 문제는 [공식 3.6.0 알려진 문제](https://github.com/mybatis/mybatis-3/releases/tag/mybatis-3.6.0)와 [공식 이슈 #3829](https://github.com/mybatis/mybatis-3/issues/3829)에도 기록돼 있다.

`LedgerLanguageDriver`와 `LedgerMyBatisConfiguration`을 추가했다. 지원되는 LanguageDriver SPI를 사용하며 Ledger/Catalog 네임스페이스의 Map 매개변수만 실제 Java 값·명시적 JDBC 타입에 따라 바인딩한다. 사용자 값은 SQL에 삽입하지 않는다. SQL/소유권 조건/보상/이체/DB 마이그레이션/버전은 바꾸지 않으며, 다른 네임스페이스는 기존 핸들러를 유지한다. MyBatis 3.6.0 및 포함된 보안 수정 OGNL도 유지한다.

`LedgerBindingCompatibilityTest`는 UUID·문자열, null·byte[]·정수, foreach 추가 변수, 다른 네임스페이스의 기존 처리 유지를 검증하며 최초 4개를 실제 DB 접속 없이 통과했다. 이후 Catalog UUID 필터 회귀 1개를 추가했고 최종 전체 실행에서 5개 모두 통과했다. 실제 DB 전체 결과는 다음 표와 분리한다.

## 최종 검증

직전 실제 실행 `e2de248897d94a8d9cce288b6cc80fd2`: DB116개 모두 실행, 전체236개 중232 통과/실패1/오류3/건너뜀0. 네 가지는 Catalog Map 바인딩 경로였다. 해당 실행의 임시 환경은 정리됐고 원본 소스 SHA 비교는 일치했다.

최종 재실행 `76d59406989b46f9b40f31255ef29cdc`는 **통과**했다.

| 항목 | 실제 결과 |
| --- | --- |
| PostgreSQL | 17.11, 새 SCRAM 클러스터, 127.0.0.1:55438 |
| Java 전체 `-Ppublic-web verify` | **237/237 통과**, 실패0/오류0/skip0, BUILD SUCCESS |
| 실제 DB 검사 | **19클래스 116/116 통과**, H2/DB mock 대체 아님 |
| MyBatis 호환 회귀 | 최종 전체 실행 안에서 5/5 통과 |
| 일회용 실행기 합성 검사 | 16/16 통과 |
| 기존 보안 실행기 회귀 | 25/25 통과, 합성 인증정보 사용 |
| 정리 | 자체 PG 종료, 새 포트55438 닫힘, UUID 실행 폴더 잔여0 |
| 비밀정보 | 초기 암호 파일 삭제, 실행 폴더의 두 DB 암호 평문 파일0, 등록·영구 저장 없음 |
| 기존 환경 | 기존55437/PID3384 그대로, 사용자 UI/API 포트는 실행 전후 모두 미가동 상태로 보존 |
| 소스 보존 | 테스트 시작 전후 backend/src/POM/dist-server SHA-256 목록 동일 |
| Git/운영 | HEAD62e4ef78bafdde6a71f118c32451236334a59468 그대로, commit/push/deploy0 |

증거: `test-results/disposable-postgres-final_2026-11-05.json`, 실제 실행 `test-results/disposable-postgres-76d59406989b46f9b40f31255ef29cdc.json`, `test-results/disposable-postgres-launcher-tests.json`, `test-results/secure-postgres-launcher-tests.json`.

이전 227개/236개 실패 실행 기록은 삭제하지 않았다. 해당 실행들도 모두 `cleanup: REMOVED`이며 마지막 수정본 결과와 구분한다. 결과의 `failureDetails`에는 테스트가 의도적으로 발생시킨 HTTP 예외 타입이 남을 수 있다. 실제 실패 여부는 Surefire 숫자·BUILD SUCCESS·필수 클래스 실행 여부로 판정한다.

## 한계

일회용 새 DB에서 마이그레이션과 합성 데이터를 검증한다. 기존 개발/운영 DB의 현재 내용·스키마 드리프트·실제 자격증명·실은행 연동·운영 복구를 확인하는 검사가 아니다. 앱의 실제 사용자 데이터, 기존 DB 암호 및 금지된 인증 파일을 읽지 않는다. Windows 관리자·메모리 덤프·OS 페이징에 대한 절대적인 비밀 소거를 보증하지 않는다. Git commit/push·배포는 수행하지 않는다.
