> 후속 소스 최신화·배포 승인에 따른 최신 후보 검증은 [운영 배포 후보 기록](auth-security-release_2026-11-11.md)을 참고한다. 아래 최초 로컬 작업 당시의 상태와 숫자는 역사적 기록이다.

# 인증·보안 변경 검증 — 2026-11-11

## 반영 범위

원본 `C:\workspace\oripa-savings`에 다음 12개 파일을 반영했다. 기존 main HEAD는 `aa94ba5bc4a8e9eb109e75160f204544d2bcdd99` 그대로다. 다수의 기존 미커밋 등급표·카탈로그·마이그레이션 변경은 보존했다.

- 제품 소스: AuthController, SecurityConfig, SessionVersionFilter, 신규 SessionSecurityPolicy.
- 설정: application.properties의 cookie-only 세션 추적과 절대수명 기본값.
- 테스트: 신규 AuthAttemptsTest, SessionSecurityPolicyTest, SessionVersionFilterTest, AuthSessionBoundaryPostgresTest. 기존 ImageAssetCacheTest의 최소 Spring 구성에 세션 정책 빈 추가.
- 문서: auth-security-design_2026-11-11.md 및 이 검증 기록.

수정 전 기존 대상 파일5개의 SHA-256을 기록했고, 원본에서 모두 일치할 때만 선별 복사했다. 새 파일 존재 충돌도 확인했다. 검증 후 제품 소스·테스트의 원본/독립 사본 SHA-256 일치를 다시 확인했다. Git reset/stash/commit/push/merge, 운영 배포, 환경변수·키·DB 스키마 변경은 하지 않았다.

## 최종 결과

| 검사 | 기준과 결과 |
| --- | --- |
| 독립 실제 PostgreSQL 전체 | aa94ba5 기준 worktree + 이번 변경. PostgreSQL17.11 일회용 loopback 클러스터. `-Ppublic-web verify` **258/258 PASS**, 실패0·오류0·skip0, BUILD SUCCESS. |
| 그중 실제 DB | **119개,20클래스** 모두 실행·통과. H2 또는 DB mock 대체가 아니다. 합성 회원·계좌·거래만 사용했다. |
| 신규 집중 검사 | AuthAttempts6 + SessionSecurityPolicy5 + SessionVersionFilter7 =18개. 전체258에 포함되며 중복 합산하지 않는다. |
| 신규 실제 HTTP/컨테이너 |3개. 정상 쿠키 인증, 만료1ms 전200/정각401, 같은 쿠키로 만료 확인, 익명 세션 복구·재로그인, COOKIE tracking 설정, 쿠키 없이 URL에만 실린 세션 ID 거절. 전체258에 포함. |
| 원본 미커밋 코드와 통합 | 원본 저장소 전체 Java 테스트:316개 발견, **179 PASS / DB137 SKIP**, 실패0·오류0, BUILD SUCCESS. 기존 등급·카탈로그 변경과 함께 컴파일·비DB 회귀를 검사한 결과다. 원본 전체 DB137개 통과라는 뜻이 아니다. |
| 정적 변경 확인 | 선별 대상 `git diff --check` 통과. 독립 읽기 검수에서 차단할 결함 없음. |
| 미실행 | 이번 UI 브라우저 QA/프런트 전체 빌드, 운영 로그인/실메일/실은행/실자금/실백업복원 검증은 하지 않았다. 운영 릴리스 검수로 대체할 수 없다. |

원본 비DB 통합 검사 후 새 DB 경계 테스트만 MockMvc 방식에서 실제 HTTP 방식으로 교체했다. 제품 코드는 동일하며, 교체된 테스트는 최종 독립 전체 검사에서 컴파일·실행·통과하고 원본과 파일 해시가 같다.

최종 실제 실행: `52c6957ce25c491cacc86617ca960d7e`.

## 실패 이력과 수정

- 첫 실제 실행 `e8ecd3ea45064ab68ed1a1797a044159`:256개 중252통과, 실패1·오류3·skip0. 새 MockMvc 로그인 검사와 최소 이미지 캐시 Spring 테스트 구성의 세션 정책 빈 누락을 발견했다. 실패 결과는 보존했다.
- 두 번째 `4da31df4f18647f2bf41fb1a3f52fce2`:258개 중257통과, MockMvc 로그인 검사1실패·오류0·skip0. 같은 실행에서 실제 HTTP 로그인 및 URL-only 세션 차단은 통과했다.
- 최종 검사는 합성 CSRF 요청에 의존하는 MockMvc 시험을 실제 HTTP 쿠키/CSRF 왕복과 시험 전용 Clock으로 교체했다. 일반 요청이 절대 수명을 연장하지 않으며 정각에 차단되는지 실제 서버에서 확인했다. 제품의 CSRF 보호를 완화하거나 테스트 우회를 추가하지 않았다.
- 각 실패 실행도 자체 DB와 클러스터를 정리했다. 실패를 최종 통과 숫자에 합산하지 않는다.

## 격리와 정리

저장소의 `Run-SecurePostgresTests.ps1 -DisposableCluster` 실행기를 사용했다. 기존 설치 도구와 offline Maven 캐시만 참조했다. 각 실행은 새 UUID 클러스터와 일회용 SCRAM 자격증명을 사용하며 기존 개발/테스트/운영 DB 및 `.local/private`를 읽지 않는다. 원문 자격증명은 인수·보고서에 출력하지 않는다.

최종 안전 보고서: `cleanup=REMOVED`, `ownServerStopped=true`, `plaintextSecretFilesAfterRun=0`, `sourcePreserved=true`, `existingDatabaseAccess=false`, `privateDirectoryAccessed=false`, `productionAccess=false`. 초기 임시 암호 파일도 제거됐다. 이 검사는 기존 운영 백업을 복호화하거나 운영 복구키를 재발급하지 않았다.

## 운영 적용 전 남은 게이트

Railway 읽기 조회의 최신 성공 배포는 `9dc12f26-a135-4379-850f-29cd6168f00a`, SHA `427bac35ce145ab0d5ee20ac03e93b75cc914a14`로 로컬 HEAD와 다르다. 이번 검사는 이 운영 SHA에 직접 반영·검증한 것이 아니다.

1. 최신 운영 소스와 미커밋 작업을 구분하여 선별 통합하고 최종 릴리스 전체 검사를 한다.
2. 기존 형식 세션의 재로그인 영향과 1000키 메모리 제한의 가용성 한계를 확인한다. 분산 환경/프록시/상위 요청 제한을 검증한다.
3. 실제 메일·MFA·본인확인·동의/탈퇴/법정 보존표·금융결제원/직접이체 경로는 설계의 결정 대기 목록대로 처리한다.
4. 별도 배포 승인을 받은 뒤 정확한 원격 SHA·CI·배포 결과·운영 smoke 검사를 확인한다. main push가 자동배포를 일으킬 수 있으므로 이번에는 push하지 않았다.

## 증거 파일

- `test-results/auth-security-source-reflection_2026-11-11.json`: 최초 반영 전 해시/당시 기존 변경 목록.
- `test-results/auth-security-final_2026-11-11.json`: 최종 파일 해시와 검증 집계.
- `test-results/auth-security-integrated-unit_2026-11-11.log`: 원본 Java179 PASS / DB137 SKIP.
- `test-results/auth-security-isolated-db-first_2026-11-11.json`, `auth-security-isolated-db-second_2026-11-11.json`, `auth-security-isolated-db-final_2026-11-11.json`: 비밀을 제거한 실제 실행 및 정리 기록.

재현하려면 원본의 현재 변경을 검토한 뒤 기존 설치 도구가 있는 PC에서 `powershell.exe -NoProfile -File scripts/Run-SecurePostgresTests.ps1 -DisposableCluster`를 사용한다. 해당 실행은 현재 원본 전체를 새 합성 DB에서 검사하므로 이 문서의 독립 기준258개와 테스트 수가 다를 수 있다.