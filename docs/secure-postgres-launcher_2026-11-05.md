> 최신 결과: [일회용 PostgreSQL 실제 검증](disposable-postgres-validation_2026-11-05.md). 기존 암호/DB/금지 경로에 접근하지 않고 DB116/116, Java237/237 통과(실패·오류·skip0). MyBatis3.6 Ledger/Catalog Map 바인딩 호환을 추가했고, 임시 클러스터·계정·암호 파일·서버 정리 확인. 기존55437/PID3384 보존. 아래 DB116 미실행/인증 대기 기록은 과거 체크포인트다.

# PC에서 직접 실행하는 보안 입력 PostgreSQL 검사기

상태: **실행기 구현 및 합성 검증 완료. 실제 인증/DB116개 실행은 사용자 입력 대기.**

## 현재 연결 확인

DBeaver 실행과 로컬 PostgreSQL의 `127.0.0.1:55437` 응답을 확인했다. DBeaver의 현재 표시된 연결 목록에는 오리파 테스트 연결이 없었다. 이름이 `postgres`인 기존 연결은 다른 원격 DB였으므로 열거나 쿼리하지 않았다. 다른 업무 DB의 데이터/인증을 사용하지 않았다.

DBeaver의 JDBC 세션은 별도의 Maven 프로세스에 자동 공유되지 않는다. 저장된 비밀번호를 표시·복사·추출하지 않았고, `.local/private`에도 접근/재시도/우회하지 않았다.

## 사용자가 PC에서 할 일

1. Windows PC에서 PowerShell을 열고 프로젝트 폴더로 이동한다.

```powershell
cd C:\workspace\oripa-savings
powershell.exe -NoProfile -File .\scripts\Run-SecurePostgresTests.ps1 -CheckOnly
```

이 명령은 기존 도구 파일 존재만 확인한다. 보안 입력창/DB 접속/테스트는 없다. 현재 PC에서 이 명령의 정상 종료를 확인했다. 실행 정책에 의해 차단되면 메시지만 알려주고 정책을 임의로 변경하지 않는다.

2. 실제 실행을 원할 때 아래 명령을 실행한다.

```powershell
powershell.exe -NoProfile -File .\scripts\Run-SecurePostgresTests.ps1
```

3. 이어지는 두 보안 입력창에 **이미 존재하는 오리파 전용 DB 역할**의 인증정보를 직접 입력한다.

| 순서 | 역할 | 용도 |
|---|---|---|
| 1 | `oripa_owner` | 기존 로컬 클러스터 확인 및 이번 실행의 새 임시 DB 생성/정리 |
| 2 | `oripa_app` | 새 임시 DB의 마이그레이션·테스트만 수행 |

Windows/웹사이트 비밀번호가 아니라 해당 ORIPA DB 역할의 기존 비밀번호다. 새 암호를 만들거나 역할/권한을 바꾸지 않는다. 기존 암호를 모르면 입력창을 취소한다. 비밀번호를 일반 채팅에 보내거나 금지된 파일을 대신 읽어 전달하도록 요청하지 않는다. 이 실행기는 비밀번호를 찾아 주지 않는다.

검사 중 창을 닫지 말고 결과를 기다린다. 이 두 입력을 아직 받지 않았으며 실제 PostgreSQL 테스트는 실행하지 않았다. iOS 대화창으로 이 입력을 전달할 수 있다고 주장하지 않는다.

## 기존 자료를 보호하는 방식

- 원래 `oripa_mock_dev`, `oripa_mock_test`, 운영 DB를 시험 대상으로 사용하지 않는다. 기존 테이블 자료를 복사·조회·수정하지 않는다.
- 기존 로컬 클러스터(프로젝트 `.local/postgres-data`, TCP 127.0.0.1:55437), 관리자 역할, 앱 역할의 낮은 권한을 확인한다. 일치하지 않으면 중단한다.
- 예측하기 어려운 `oripa_mock_test_run_<UUID>`라는 **새 빈 DB**만 만든다. 계정/비밀번호/시스템 서비스/포트/방화벽을 새로 만들거나 변경하지 않는다. 클러스터 메타데이터에는 이 임시 DB 생성/표시/정리만 반영한다.
- 빈 DB는 현재 저장소의 마이그레이션과 합성 fixture로 준비한다. 과거 테스트 DB의 V11 이력이나 회원/거래 데이터를 가져오지 않는다.
- 테스트가 고정 DB명을 요구하므로 `.local/secure-db-tests-<UUID>` 빌드 사본에서만 기존 `oripa_mock_test` 토큰을 정확히 이번 DB명으로 바꾼다. 해당 변경 파일과 원본 해시를 기록한다. 제품 원본의 DB 가드/테스트/SQL은 변경하지 않는다.
- Maven은 기존 캐시를 쓰는 offline 모드이고 은행 기능은 기본 비활성화한다. 기존 합성 금융 테스트의 fake transport만 사용한다. 기존 API/UI 서버의 JAR나 프로세스는 교체하지 않는다.
- 끝나면 자신이 생성한 DB의 OID·앱 소유자·실행 marker를 다시 확인한 뒤 그 DB만 정리한다. 강제 DROP이나 다른 연결 종료는 하지 않는다. 이름이 같다는 이유만으로 삭제하지 않는다.
- 생성 결과 불명/소유 정보 변경/정리 실패는 성공이 아니다. 안전 보고서의 상태를 보존하며, 미해결 실행이 있으면 다음 실행을 막는다. 임시 DB가 남을 수 있으므로 이때는 재실행하지 말고 보고서 경로와 오류 코드만 전달한다.

## 비밀번호를 취급하는 방식

`Run-SecurePostgresTests.ps1`는 새 `-NoProfile` 프로세스에서 Windows PowerShell의 기본 보안 입력을 사용한다. PowerShell7 모듈 경로가 상속돼도 해당 Windows PowerShell의 기본 모듈 경로만 이 프로세스에서 사용한다. 사용자/시스템 설정을 지속 변경하지 않는다.

입력은 PSCredential로 받고 anonymous stdin pipe를 통해 검사 worker의 메모리에만 보낸다. 전송용 Base64는 줄 구분을 위한 framing이며 암호화/보관 수단이라고 설명하지 않는다. 자격증명을 명령 인자·임시 파일·로그·사용자 환경변수에 저장하지 않는다.

관리자 암호는 임시 DB 관리용 psql 자식에만, 앱 암호는 앱 확인용 psql 및 검사 Maven 자식에만 전달한다. Maven에는 관리자 암호를 주지 않는다. 다른 은행 토큰·환경 인증을 상속하지 않는다. 원문 stdout/stderr는 메모리에서 처리하고 파일/화면에 재출력하지 않는다. 결과는 숫자·고정 상태 코드·이번 실행 DB 식별자·소스 해시만 기록한다.

빌드 사본에서 Surefire XML/text/원문 출력 파일 생성을 끄고 같은 JVM에서 테스트한다. JVM heap dump와 일반 crash error file 생성도 끈다. 메모리 내 평문은 DB 클라이언트 동작상 잠시 필요하며 OS 관리자/메모리 덤프·페이지 파일 등까지 방어하거나 완전한 메모리 소거를 보장하지 않는다.

## 실제 검증한 범위

- 실행기 합성 검사 **25개**: 정상/취소/입력 오류/DB 이름 제한/기존 자료 보존/충돌/불명 생성/인증 실패/상태 변경/정리 실패/skip 거부/미해결 실행 차단 등.
- 실제 Windows PowerShell 하위 프로세스에 합성 자격증명을 공급해 stdin 전달을 확인했다. 가짜 worker가 그 값을 stdout/stderr에 출력해도 상위 화면과 생성 파일에 나타나지 않았다. 실제 사용자 보안 입력창은 자동 조작하지 않았다.
- 실제 Maven에서 합성 비밀번호를 stdout/stderr로 출력하는 **단일 Java probe**를 실행했다. 실제 DB URL은 없다. 공백 포함 빌드 경로에서도 성공했고 원문 Surefire 보고서 0개, 실행 폴더의 합성 비밀번호 포함 파일 0개였다. 이 한 개는 DB 검사로 집계하지 않는다.
- 실제 도구 경로 `-CheckOnly`도 통과했다. 이것은 DB 인증 성공 증거가 아니다.
- 실제 owner/app 인증, 새 DB 생성/마이그레이션/실제116개 실행/실제 정리는 **아직 미검증**이다. 모의 검증을 실제 PG 검증으로 대체하지 않는다.

증거: `test-results/secure-postgres-launcher-tests.json`, `secure-postgres-launcher-tests.log`, `secure-maven-console-probe_2026-11-05.json`, `secure-launcher-readiness_2026-11-05.json`. 미래 실제 실행은 `test-results/secure-db-run-<UUID>.json`에 별도로 기록한다. 생성 빌드 사본과 결과 폴더는 Git에서 제외된다.

## 남은 한계

첫 실제 실행에서 새 빈 DB의 마이그레이션/fixture 순서와 환경에 따른 실패가 발견될 수 있다. 결과를 보고 그 원인을 수정해야 하며 지금 미리 통과라고 표현하지 않는다. 실제 실패 상세 원문을 저장하지 않으므로 안전한 코드/테스트 클래스 정보만으로 부족하면 합성 환경에서 재현해 진단한다. 별도 실제 복구·실제 금융·외부 알림 검증은 포함하지 않는다.

기존 [실행기 대기 체크포인트](secure-test-launcher-checkpoint_2026-11-05.md)는 작성 당시의 설계 단계 기록이다. 최신 구현 상태는 이 문서를 따른다.
