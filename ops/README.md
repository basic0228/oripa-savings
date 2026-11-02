# ORIPA 자동 백업·장애 감시

운영자가 지정한 기본 알림 이메일: `basic0228@gmail.com`.

## 실제 적용 상태 — 2026-11-02

- 자동 백업 배포와 첫 실행 완료. 서비스 `91fe0b0a-8fad-47d8-b115-c8c7b46eb818`, 비공개 버킷 `48df03e5-5bfb-44e6-8b7e-c3f270274a11`, 소스 브랜치 `ops-backup-alerts`. 앱 main과 분리한다.
- 첫 운영 백업 `2026-11-02T14:33:33Z`, 암호문7,761,811 bytes. 저장소 GET→hash→복호화→새 로컬 DB 복원 검증 통과. 회원19/개봉39/이체39/추첨27/획득27, FK오류0, Flyway11, 정책 audit23/3/80/41 확인. 임시 DB 삭제 완료. 증거 `test-results/automatic-backup-restore.json`.
- 만료 백업 자동 삭제 설정은 자동 승인 검토에서 처음 거절됐다. 이후 사용자가 일별14일·주별56일 보관을 명시적으로 승인했고 `BACKUP_PRUNE_AFTER_VERIFIED_RESTORE=true` 적용에 성공했다. 원본 DB/수동 백업/다른 경로에는 적용하지 않는다.
- Better Stack 무료 가입·약관동의·지정 이메일로 가입 링크 발송을 사용자가 승인했다. 실제 화면에서 메일 발송을 확인했고 이메일 인증 전 상태다. 후속 “감시까지 해야해?” 질문에 현재 모의 서비스 단계에서는 선택 사항이라고 설명했다. 외부 감시 연결은 사용자 방향 확인까지 대기한다. 감시 리소스/heartbeat/실제 장애 메일 수신은 아직 없다. 가입 절차를 임의로 계속하거나 계정·기존 메일을 삭제하지 않는다.

## 구성

- 기존 Railway production의 전용 `oripa-backup` cron 서비스. 앱과 분리하며 공개 도메인/DB 프록시/새 SSH 키를 만들지 않는다.
- 일정 `0 18 * * *` UTC = 매일 03:00 KST. DB와 동일 iad에서 private network로 읽는다. 실행 후 종료하며 재시작 정책 NEVER, 최대 0.5 CPU/0.5GB.
- `pg_dump18` custom 결과를 파이프로 `age1.3.2` 공개키 암호화한다. 디스크에는 암호문만 쓴다. DB 연결은 기존 앱 변수 참조이며 worker는 read-only 세션으로 실행한다. 별도 읽기 전용 DB 역할을 새로 만들거나 기존 역할 권한을 변경하지 않았다.
- 비공개 `oripa-backups` 저장소(sjc)에 암호문과 manifest를 저장하고 모두 GET하여 SHA-256/길이를 재검증한다. 기존 iad DB 볼륨과 다른 지역이지만 같은 Railway 계정이므로 독립 사업자/계정 재해복구 복제는 아니다.
- 성공을 확인한 뒤에만 heartbeat를 보낸다. 덤프/암호화/업로드/GET 검증 실패는 성공으로 표시하지 않고 `/fail`로 알린다. heartbeat 주소가 없으면 `NOT_CONFIGURED`로 명시하고 백업 자체는 실행한다.
- 일별14일, 한국시간 일요일 주별56일(정규 주기8회, 수동 재실행분 추가 가능) 보존. 첫 실제 저장소 복구 검증 후 `BACKUP_PRUNE_AFTER_VERIFIED_RESTORE=true`로 활성화한다. 삭제 대상은 이 작업의 전용 prefix와 producer·manifest가 확인된 만료 백업뿐이다. DB 원본, 기존 수동 백업, 다른 경로는 삭제하지 않는다.

저장소·업로드·작업 실행은 기존 Railway 종량제 요금에 포함된다. 신규 유료 플랜 구독은 하지 않는다. [저장소와 요금/제약](https://docs.railway.com/storage-buckets), [예약 백업 작업](https://railway.com/guides/postgres-backups-restores).

## 비밀 설정

서비스 변수만 사용한다. Git, Docker build args, 프런트, 채팅에 비밀 값을 넣지 않는다.

| 변수 | 값/용도 |
|---|---|
| PGHOST | `${{Postgres.RAILWAY_PRIVATE_DOMAIN}}` |
| PGPORT / PGDATABASE | 5432 / oripa_mock_public |
| PGUSER / PGPASSWORD | 기존 oripa-app의 ORIPA_DB_USER/PASSWORD 참조 |
| BACKUP_AGE_RECIPIENT | age 공개키. 개인키를 넣지 않음 |
| BACKUP_S3_ENDPOINT/BUCKET/REGION/ACCESS_KEY_ID/SECRET_ACCESS_KEY | oripa-backups의 해당 변수 참조 |
| BACKUP_HEARTBEAT_URL | 외부 감시 서비스의 비밀 heartbeat URL |
| BACKUP_PRUNE_AFTER_VERIFIED_RESTORE | 최초 복구 검증 전 false |

복호화 키는 `.local/private/automatic-backup-recovery-20261102/identity.agekey`에 현재 Windows 사용자 전용 ACL로 보관한다. 운영자 소유 암호 관리자 등 Railway와 분리된 복구 경로에 키를 추가 보관해야 PC 분실 시에도 복구할 수 있다. 이 키를 메일/채팅으로 보내지 않는다. Git·운영 컨테이너로 업로드하지 않는다.

## 외부 장애 알림

사용자는 Cloudflare R2/Better Stack 계정이 없다고 확인했다. 현재 기존 Railway 저장소를 사용하며 Better Stack 계정/이메일 인증과 수신 경로 확인 전에는 외부 알림 완료로 표시하지 않는다.

준비한 설정:

- `monitoring/health-monitor.json`: public health GET, 180초 간격, 10초 timeout, 장애 지속360초 후 알림, 정상 지속180초 후 복구. 이것은 시간 기준이며 정확히 3회 실패 조건이라고 표시하지 않는다. JSON의 UP 키워드와 HTTP 정상 상태를 확인한다.
- `monitoring/backup-heartbeat.json`: 24시간 주기 +1시간 유예, 실패 즉시 보고. 최초 실제 성공 heartbeat부터 누락 감시가 시작된다.
- 이메일만 사용하고 SMS/전화/push는 끈다. 기본 수신자를 지정 이메일로 설정하고 다른 팀/기존 on-call에 알리지 않는다.
- 처음에는 둘 다 paused 상태로 만든다. 수신자·실패/복구 알림 검수 후 health를 활성화하고 실제 백업 성공으로 heartbeat를 시작한다.
- 실제 앱/DB를 일부러 끄지 않는다. 별도 검수용 monitor/heartbeat로 알림 수신을 확인한 뒤 검수 리소스를 정리한다.

가입·로그인: https://betterstack.com/uptime . API 키는 사용자 본인이 비밀 변수/로컬 개인 파일에 직접 저장하며 채팅으로 받지 않는다. [감시 API](https://betterstack.com/docs/uptime/api/create-a-new-monitor/), [heartbeat API](https://betterstack.com/docs/uptime/api/create-a-hearbeat/), [실패/누락 감시](https://betterstack.com/docs/uptime/cron-and-heartbeat-monitor/).

## 검증과 운영

`python -B -m unittest discover -s ops/backup -p test_worker.py -v`는 운영에 접속하지 않고 저장 손상·부분 업로드·실패·보존 범위를 검증한다. `verify_crypto.py`는 현재 로컬 테스트 DB를 실제 덤프/암호화/복호화하고 손상 거절을 확인한다.

첫 운영 백업은 반드시 S3에서 암호문을 다시 내려받아 hash 대조→age 복호화→새 임시 DB 복원→FK/핵심 수량/정책 audit 확인을 진행한다. 운영 DB에는 restore/clean/drop하지 않는다. 복구 앱이나 메일/금융 worker를 자동 실행하지 않는다. 자신이 만든 이름 검증된 임시 DB만 삭제한다.

최종 실제 서비스/배포ID, 백업/복구 결과와 알림 연결 상태는 로컬 `test-results/automatic-backup-alerts.json`에 기록한다. 해당 결과 없이 준비만 된 상태를 완료로 간주하지 않는다.
