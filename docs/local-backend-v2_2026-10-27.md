> 기록 보존: 이 문서는 회원 인증 도입 전 상태입니다. 현재 SERVER 모드의 로그인·데이터 소유권·실행 방법은 [회원 기능 v1.0](auth-local-v1_2026-10-27.md), [회원 검증 기록](auth-verification_2026-10-27.md)을 기준으로 합니다. 아래 고정 데모 사용자/헤더 설명은 현재 로그인 방법이 아닙니다.

# ORIPA 로컬 서버 실행 안내 v0.2 — 2026-10-27

이 PC의 전용 PostgreSQL 구축과 실제 백엔드·Vue 연결 검증을 완료했다. 현재 실행 주소는 **http://127.0.0.1:5176/** 이다. 모든 계좌·송금·카드는 합성 Mock이며 실제 돈이 이동하지 않는다. 고정된 개발용 데모 사용자이고 실제 로그인이나 본인 인증이 아니다.

## 현재 구성

| 구성 | 실제 값 |
|---|---|
| 프로젝트 | `C:\workspace\oripa-savings` |
| 서버 화면 | `http://127.0.0.1:5176/` (SERVER 모드) |
| API | `http://127.0.0.1:8087/api/v1` |
| 상태 확인 | `http://127.0.0.1:8087/api/v1/mock/health` |
| PostgreSQL | 17.11, `127.0.0.1:55437` |
| 개발 DB | `oripa_mock_dev`, 팩·계좌·카드 seed만 적용. 검수 거래는 없음 |
| 테스트 DB | `oripa_mock_test`, 합성 검수 이력 보존 |
| DB 파일 | `.local/postgres-data` |
| 로컬 암호 파일 | `.local/private/database.json` — Git 제외, 현재 Windows 사용자 전용 ACL |
| 도구 | 기존 Java17.0.12 / 프로젝트 Maven3.10.0 / Spring Boot3.5.16 / MyBatis Starter3.0.5 |

사용자의 기존 `http://127.0.0.1:5175/` 브라우저 데모와 저장 데이터는 보존했다. 서버 모드는 기존 localStorage 원장을 삭제하거나 자동 이관하지 않는다. 두 모드는 별도이며 서버 장애 시 브라우저 원장으로 대체하지 않는다.

## 시작·상태·종료

이미 실행 중이므로 지금은 주소를 열면 된다. PowerShell에서 상태를 확인할 수 있다:

```powershell
cd C:\workspace\oripa-savings
.\scripts\Local-App.ps1 -Action Status
```

중지한 뒤 다음에 실행할 때:

```powershell
cd C:\workspace\oripa-savings
.\scripts\Local-App.ps1 -Action Start
```

이 명령은 전용 PostgreSQL이 꺼져 있으면 시작하고, API와 서버 모드 Vue를 숨김 프로세스로 실행한다. 시작 시 필요한 Flyway 마이그레이션을 검증·적용한다. 기존 데이터는 유지한다. 8087/5176이 다른 프로세스에서 사용 중이면 거부하며 그 프로세스를 종료하지 않는다.

종료:

```powershell
cd C:\workspace\oripa-savings
.\scripts\Local-App.ps1 -Action Stop
.\scripts\Stop-LocalDb.ps1
```

Stop은 `.local/app-processes.json`의 PID와 실제 명령 경로가 모두 일치하는 API/UI만 종료한다. DB 중지는 정확한 전용 데이터 디렉터리만 지정한다. 사용자5175와 다른 서비스는 종료하지 않는다. DB파일 삭제·초기화는 하지 않는다. 이미 만든 DB에서 `Initialize-LocalDb.ps1`을 다시 실행하면 거부한다.

다른 PC에서 새로 구성할 때에만 공식 도구 준비와 별도 승인된 초기화가 필요하다. `Install-LocalTools.ps1`은 프로젝트 안에 도구를 두며 전역 설치/서비스 등록을 하지 않는다. 새 역할·암호 파일·접근 제한 설정은 실행 전에 해당 사용자의 승인을 받아야 한다.

## 개발·검증

```powershell
npm.cmd run typecheck
npm.cmd test
npm.cmd run build
npm.cmd run build:server
.\scripts\Backend.ps1 -Action test -Offline
.\scripts\Backend.ps1 -Action build -Offline
```

Java 검사에는 실제 `oripa_mock_test` PostgreSQL 통합12개가 포함된다. DB를 켜 둬야 하며 H2 대체는 없다. `-UnitOnly`를 추가하면 DB 검사는 skip되므로 결과를 구분해야 한다. 테스트 전용 종결 outbox 정리도 검증된 테스트 DB 안에서만 수행하고 거래·카드 이력은 삭제하지 않는다.

백엔드 소스를 바꾼 경우 먼저 API/UI를 Stop하고 build 뒤 Start한다. 프런트는 Vite가 갱신한다. 개발 DB를 초기화해서 빌드를 맞추지 않는다.

로그는 `.local/api.stdout.log`, `api.stderr.log`, `ui.stdout.log`, `ui.stderr.log`, `postgres.log`에 있다. 암호를 문서·명령 인수·로그·Git에 복사하지 않는다. 앱 프로세스에는 앱 암호만 환경 변수로 넘기며 UI에는 DB 암호를 주지 않는다.

## 안전 경계와 남은 범위

- 승인된 `oripa_owner`는 전용 클러스터 관리자이며 앱은 superuser/createdb/createrole/replication 권한이 없는 `oripa_app`으로만 접속한다. 암호는 SCRAM이다.
- DB/API/UI는 localhost만 사용한다. 서비스 등록·방화벽 변경·외부 배포는 하지 않았다.
- 서버는 금액과 데모 사용자·카드 결과를 결정한다. 동일 사용자·키·동일 요청은 기존 건을 재사용하고, 다른 payload는409다. 미확정/출금만 확인 상태에서 새 출금하지 않는다.
- 수취 성공 뒤 고정 draw와 유일 grant로 카드 한 장만 지급한다. 환입은 REVERSED/REVOKED로 보존하고 합계·활성 컬렉션에서 제외한다.
- 실제 인증·은행 API·API키·실계좌번호·결제·구독·공개 배포는 없다. 현재 사용자 헤더는 로컬 개발 경계이며 다른 로컬 프로그램에 대한 보안 격리가 아니다.
- 운영 대사 알림, UNKNOWN 15분 자동 케이스, 다중 사용자 인증, 실제 금융 SLA/웹훅, 운영용 DB 권한 분리/백업은 구현하지 않았다. 개발용 시간값은 금융사 보증이 아니다.

실제 검증 범위·증거·수정 과정은 `postgres-validation_2026-10-27.md`를 참고한다. 기존 v3.0 화면설계 원본은 변경하지 않았다.
