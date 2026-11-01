> 과거 DB 미승인 체크포인트입니다. 승인 후 완료된 현재 상태는 local-backend-v2_2026-10-27.md / postgres-validation_2026-10-27.md를 따릅니다.

# ORIPA 로컬 백엔드 v0.2 — 2026-10-27

현재는 **백엔드·Vue 연결 코드와 빌드 준비 단계**다. 실제 PostgreSQL 초기화·연결·서버 재시작 보존·DB 동시성·서버 모드 UI 전체 흐름 검증은 별도 DB 인증 설정 승인 대기다. 브라우저 테스트 통과가 DB 보장을 증명하지 않는다.

## 환경과 경계

- 프로젝트: `C:\workspace\oripa-savings`
- 기존 Java: Oracle JDK 17.0.12. 프로젝트 내부 도구: Maven 3.10.0, PostgreSQL 17.11 ZIP. 시스템 서비스·전역 PATH는 변경하지 않았다.
- 서버: Spring Boot 3.5.16 / MyBatis Starter 3.0.5 / PostgreSQL JDBC / Flyway. 공식 호환표에서 Java 17 지원을 확인했다.
- 예정 포트: DB `127.0.0.1:55437`, API `127.0.0.1:8087`, 서버 모드 UI `http://127.0.0.1:5176/`.
- `.local/`은 Git 제외다. 도구는 `.local/tools`, Maven 캐시는 `.local/m2`, 예정 DB는 `.local/postgres-data`, 예정 암호 파일은 `.local/private/database.json`이다.
- 새 DB 역할·암호 저장·ACL은 미승인으로 생성하지 않았다. 기존 사용자 DB·볼륨·계정·다른 프로젝트는 조회하거나 초기화하지 않는다.
- PostgreSQL ZIP은 공식 Windows 페이지가 연결하는 EDB 배포다. 수신 파일 SHA256은 `80379b2c04d51c30225532e0ae04509899141e9957ed096fe749d7fd9df8f82f`다. 별도 서명 검증 완료라는 뜻은 아니다. Maven ZIP은 공식 공개 SHA512와 비교했다.

## 승인 후 초기화와 실행

별도 확인이 필요한 정확한 범위: 오리파 전용 새 클러스터, 초기 관리 역할 `oripa_owner`, 앱 역할 `oripa_app`, `oripa_mock_dev` / `oripa_mock_test` DB, 무작위 암호를 Git 제외 파일에 저장하고 해당 비밀 폴더의 ACL을 현재 Windows 사용자 전용으로 설정. 기존 DB/계정/서비스/방화벽 변경은 없다. 앱 역할은 superuser/createdb/createrole/replication 권한이 없으며 전용 DB 소유자로 Flyway를 실행한다. 운영용 권한 분리는 범위 밖이다.

승인을 받은 뒤 PowerShell에서 다음을 실행한다. **현재는 초기화 명령을 실행하지 않는다.**

```powershell
cd C:\workspace\oripa-savings
.\scripts\Install-LocalTools.ps1
.\scripts\Initialize-LocalDb.ps1 -ConfirmDedicatedDatabase
.\scripts\Backend.ps1 -Action test
.\scripts\Backend.ps1 -Action run
```

다른 창:

```powershell
cd C:\workspace\oripa-savings
npm.cmd run dev:server
```

예정 UI 주소는 `http://127.0.0.1:5176/`이다. API 첫 기동 시 Flyway가 전용 개발 DB에 합성 seed를 적용한다. 테스트는 별도 테스트 DB만 사용한다. H2 대체는 없다. 암호를 명령줄·문서·Git에 복사하지 않는다.

다음 실행부터 초기화를 반복하지 않는다:

```powershell
.\scripts\Start-LocalDb.ps1
.\scripts\Backend.ps1 -Action run
```

종료는 자신이 실행한 UI/API 창에서 각각 `Ctrl+C`, 이후 `.\scripts\Stop-LocalDb.ps1`이다. 중지 스크립트는 이 프로젝트의 정확한 데이터 디렉터리만 지정한다. 기존 사용자 프로세스를 검색해 강제 종료하지 않는다. DB drop·자동 reset·데이터 폴더 삭제 기능은 없다.

초기화는 데이터 폴더나 암호 파일이 이미 있으면 중단한다. 중간 실패 후에는 상태를 먼저 확인하며, 암호를 재발급하거나 폴더를 지우면서 재시도하지 않는다. 시작·종료의 실제 PostgreSQL 검증은 아직 미실행이다.

## 인증·금융 경계

- 고정 합성 사용자 `00000000-0000-4000-8000-000000000001`의 로컬 개발 데모다. 실제 로그인/본인 인증/사용자별 인증을 구현하지 않았다.
- `X-Oripa-Demo: local-only`와 loopback·Host·Origin 검사를 사용한다. 헤더는 비밀 토큰이 아니며 다른 로컬 프로그램에 대한 보안 격리를 제공하지 않는다. 공개 배포에 사용할 수 없다.
- `FINANCE_PROVIDER=MOCK`, `ALLOW_LIVE_TRANSFERS=false`만 허용한다. 금융 URL·키, 외부 DB URL, 외부 listen 주소는 기동 검사에서 거부한다. 은행 HTTP 어댑터·실계좌 입력·결제·구독·실제 본인 인증은 없다.
- Mock 제공자는 `mock_provider_transfer`에 가상 수락 결과만 저장한다. 계좌 분류와 납입 가능성을 별도로 검증한다. 실제 돈은 이동하지 않는다.
- 기본 `npm.cmd run dev -- --port 5175`는 기존 브라우저 데모다. `npm.cmd run dev:server`는 별도 서버 모드다. 기존 localStorage를 삭제·자동 이관하지 않는다.
- 서버 모드에서 거래·카드·대표 합계는 API/DB가 권위다. 브라우저에는 미확정 요청 키와 선택 캐시만 `oripa.server.*`로 보관한다. API 장애 시 브라우저 원장으로 대체하지 않는다.

## 스키마와 처리

V1 마이그레이션은 기존 `docs/schema-candidate-v2.0.sql`을 보존한 별도 사본이며 Flyway가 트랜잭션을 관리한다. T01–T21과 유일키·전이·append-only·deferred consistency 트리거를 유지했다. V2는 영속 Mock 제공자·시나리오 제어·자체 기하학 카드·가상 팩/계좌·30일 데모 동의를 추가한다. 원본 DDL 문서는 실행하지 않는다.

1. 사용자 행 잠금 → 동일 키/정규화 SHA-256 비교 → 진행 중 금융 거래 검사 → 팩·계좌·동의 재검증.
2. opening CREATED + transfer READY + SUBMIT outbox를 한 트랜잭션에 저장.
3. 워커가 SKIP LOCKED/lease로 작업을 잡고 DB 트랜잭션 밖에서 고정 키 lookup을 먼저 수행. Mock 수락은 별도 트랜잭션으로 보존. UNKNOWN/DEBIT_ONLY에서 새 submit 금지.
4. 중복 이벤트 제거와 opening→transfer 잠금 순서로 상태 변경. 지연 이벤트는 확정 상태를 후퇴시키지 않으며 모순은 대사 케이스로 보존.
5. 수취 확정 뒤 고정 draw 커밋, 별도 지급 트랜잭션에서 환입 재검사와 opening당 유일 grant. 지급 재시도는 같은 draw 사용.
6. 환입은 transfer/opening REVERSED + grant REVOKED를 함께 반영. 이력은 삭제하지 않으며 합계는 SUCCEEDED와 수취 시각의 KST 월 경계를 사용.

## 검증

```powershell
npm.cmd run typecheck
npm.cmd test
npm.cmd run build
npm.cmd run build:server
.\scripts\Backend.ps1 -Action test
.\scripts\Backend.ps1 -Action build
```

DB 암호가 없을 때 Java 단위 검사와 Mapper XML 검사만 실행하고 실제 PostgreSQL 테스트는 skip한다. `ORIPA_TEST_DB_URL`이 명시적인 전용 테스트 DB일 때만 통합 검사를 실행하며 실제 DB metadata도 확인한다. 결과는 `backend-validation_2026-10-27.md`에 별도 기록한다.

남은 실제 검증: 마이그레이션/트리거 실행, 동시 요청, 프로세스 재시작, outbox lease 복구, 수락 후 응답 유실, 지급 실패와 환입 경합, 실제 DB KST 합계, 서버 UI 전체 흐름. 현재 코드를 검증 완료 금융 서비스로 사용하면 안 된다.

공식 근거: [Spring Boot 요구사항](https://docs.spring.io/spring-boot/3.5/system-requirements.html), [MyBatis 호환표](https://mybatis.org/spring-boot-starter/mybatis-spring-boot-autoconfigure/), [PostgreSQL Windows](https://www.postgresql.org/download/windows/), [Maven 다운로드](https://maven.apache.org/download.cgi).
