# 백업·복구·오류 관측 — 로컬 도구와 운영 적용 계획

## 완료한 범위

운영/개발DB·기존 SSH·서비스·권한을 변경하지 않았다. 새 키/계정/외부 저장소·알림업체/스케줄러를 만들지 않았다. 이번 실제 DB 작업은 승인된 전용 로컬 테스트DB와 검수용 새 임시 복구DB에만 한정했다. 현재 운영은7432e88c/SUCCESS 그대로다.

scripts/Local-EncryptedBackup.ps1은 PowerShell7.2 이상에서만 동작한다. loopback55437/oripa_mock_test 또는 dev만 허용하고 기존 private DB 설정을 자식 프로세스 환경에만 전달한다. 암호를 출력/명령인수/새 파일에 저장하지 않는다. 현재 사용자 전용 ACL을 검사하며 ACL을 자동 변경하지 않는다. pg_dump custom archive를 RAM에서 Windows DPAPI CurrentUser로 암호화하고 암호문/원문 SHA-256 및 manifest를 저장한다. 평문 덤프 파일은 만들지 않는다. 최대64MiB의 로컬 시범 도구다.

VerifyRestore는 manifest 경로·암호문/복호문 해시를 검증하고 오직 새 oripa_ops_restore_UUID DB를 만들어 pg_restore한다. FK 검증/주요 수량을 확인한 뒤 자신이 만든 임시 DB만 삭제한다. 실패 시에도 finally 정리를 시도하며 기존 DB에 restore/clean/drop하는 옵션은 없다. 복구 실패 응답의 cleanupPending=true는 정리가 필요할 수 있다는 보수적 표시이므로 남은 임시 DB 존재 여부를 별도 확인한다. 원본 운영DB 덮어쓰기는 이 도구의 범위가 아니다.

DPAPI는 이 Windows 사용자/시스템에 묶인다. 다른 PC/계정에서의 재해복구·독립 키 복구를 보장하지 않으며 외부 보관용 암호화 방안으로 확정하지 않았다. 로컬 디스크 전체 손실에는 별도 독립 암호화·저장 경로가 필요하다.

## 실제 백업·복구 검증

- testDB 백업 암호문 5563782bytes, SHA-256 27e8f9fdd202cc665e6722bad29ff9a2a6e4d3c92814860eccf2ed7e6d1eb186.
- manifest: .local/private/ops-backups/oripa-test-20261102T050910Z-141086537731480a937cc2cd19f314dc.manifest.json (Git 제외/현재 사용자 전용).
- 해당 스냅샷을 새 임시 DB에 실제 복구: 회원200/opening337/grant288, 미검증 FK0, 복구 임시 DB 삭제 확인. 숫자는 테스트 스냅샷의 합성 자료이며 운영 수량이 아니다.
- 변조 암호문 거부, 실제 local8087/공개 health GET, 자체 loopback503 응답3회에 로컬 경고/exit1/민감 probe 미기록:4/4 PASS.
- 증거: test-results/ops-backup-result.json / ops-restore-result.json / ops-health-verification.json. 과거 운영 백업·별도 복구2회 기록은 기존 인계문서/virtual-rewards-production-backup.json에 보존한다. 이번 최신 운영 백업을 수행한 것은 아니다.

## 로컬 실행

프로젝트 루트에서 PowerShell7(pwsh) 사용. 현재 설치 경로는 Get-Command pwsh.exe로 찾을 수 있다. 새 설치 불필요.

~~~powershell
pwsh -NoProfile -File scripts/Local-EncryptedBackup.ps1 -Action Backup -Database test
pwsh -NoProfile -File scripts/Local-EncryptedBackup.ps1 -Action VerifyRestore -ManifestPath '<이전 명령의 manifest 경로>'
pwsh -NoProfile -File scripts/Local-EncryptedBackup.ps1 -Action PlanRetention -RetentionDays 14
pwsh -NoProfile -File scripts/Test-OripaHealth.ps1 -BaseUri http://127.0.0.1:8087
pwsh -NoProfile -File scripts/Test-OripaHealth.ps1 -BaseUri https://oripa-app-production.up.railway.app
~~~

PlanRetention은 삭제 예정 목록만 만들며 deleted=0이다. 자동 삭제나 정기 작업을 등록하지 않았다. dev 백업은 사용자가 명시적으로 -Database dev를 선택할 때 읽기만 수행한다. tests/local-ops-check.mjs는 기존 test backup 결과와 ORIPA_PWSH의 PowerShell7 경로가 필요하다. 변조된 자신 소유 복사본만 만들고 제거하며 운영 DB에는 접근하지 않는다.

## 오류 관측

RequestObservability는 서버가 생성한 requestId를 X-Request-Id/API meta에 통일하고 5xx·429에 route 패턴/code/status/duration만 남긴다. body/query/이메일/비밀번호/토큰/원문 예외는 기록하지 않는다. 토큰 URL은 hash 안에서 읽고 지우며 사용자에게는 일반 오류와 재시도 행동을 안내한다. 실제 PG/HTTP 검사에서 응답·추적 로그의 민감 probe가 제거됨을 확인했다. 외부 오류수집 SDK/추적 서비스/데이터 전송은 없다.

Test-OripaHealth는 정확한 공개 origin 또는127.0.0.1만 GET한다. UP/MOCK/realMoneyMoved=false를 확인하고 기본3초 초과·통신 실패를 기록한다. 연속3회 실패이면 로컬 record.alert=true/exit1이다. 결과는 .local/private/ops-health에 requestId/code/시간만 저장하며 서버 응답 본문은 저장하지 않는다. 자동 실행/이메일·Slack 알림은 미설정이다. 프로세스가 실행하지 않으면 관측도 동작하지 않는다.

## 운영 적용 제안 — 아직 미실행

1. 목표 RPO24시간/RTO2시간, 암호화 일별14개+주별8개와 월1회 격리 복구훈련을 제안한다. 아직 합의된 SLA나 실행 스케줄이 아니다. 최신 성공시각·해시·FK·소유권·로그인·기존 draw/grant·새 opening 회귀까지 확인한다.
2. 기존 Hobby 계정의 수동 backup 호출은 이전 작업에서 플랜 제한으로 거절됐다. 현재 공식 [Railway backups](https://docs.railway.com/volumes/backups)는 일/주/월 스케줄과 동일 project/environment 복원을 설명한다. 그 문서만으로 이 계정의 실행 가능 권한/가격을 확정하지 않는다. 새 비용·서비스/볼륨/스케줄·접근 설정 전 실제 허용 범위를 읽기로 다시 확인한다. 운영 backup/restore는 아직 등록하지 않았다.
3. 운영 백업 실행주체·읽기 접근수단·독립 암호화/키복구·보관 위치/보관기간·실패 알림 수신자를 먼저 정한다. 새 임시 SSH 또는 지속 접근, 외부 저장/메일/알림 비밀 등록은 각각 승인 후 진행한다. 과거 SSH 승인을 재사용하지 않는다. 기존 영구 credential을 외부 서비스로 복사하지 않는다.
4. 운영 복원은 우선 별도 환경/DB에 수행해 현재 데이터와 차이를 검수한다. 전체 운영 덮어쓰기·스위치·파괴적 정리는 대상/영향/복구경로에 대한 별도 확인 후에만 한다. 현재 원장 append-only 트리거를 끄는 정리는 구현하지 않았다.
5. 백업 실패/최근24시간 성공 없음·health3회 실패·5xx 증가를 담당자에게 통지할 채널과 권한을 정한다. 운영 오류 관측과 외부 알림 delivery는 미완료이며 이번 로컬 테스트를 실제 알림 성공으로 표시하지 않는다.
