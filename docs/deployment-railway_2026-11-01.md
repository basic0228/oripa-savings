# ORIPA 공개 체험 배포 — 2026-11-01

공개 주소: **https://oripa-app-production.up.railway.app/**

이 배포는 회원별 PostgreSQL 저장을 사용하는 MOCK 체험 서비스다. 실제 은행·송금·결제는 연결하지 않는다. 로컬 회원과 거래는 이전하지 않았으며, 신규 회원은 빈 컬렉션·내역과 본인 전용 합성 모의계좌 3개로 시작한다. 이메일 인증·비밀번호 찾기·소셜 로그인은 미구현이다. 사용자는 화면에서 직접 회원가입해야 한다. 미리 심은 공용 로그인 비밀번호는 없다.

## 배포 대상과 소스

| 항목 | 확인한 값 |
|---|---|
| Railway 계정·플랜 | basic0228 / HOBBY (사용자가 직접 구독, 읽기로 반영 확인) |
| 전용 프로젝트 | oripa-savings / c1c801cb-29c7-4558-a2c0-a41db9af4457 |
| 환경 | production / 5bc60a02-c262-4237-a7be-24b7eb0577bf |
| 앱 서비스 | oripa-app / 25ffecad-1976-476b-a9dd-c926486fd5a8 |
| 전용 새 DB 서비스 | Postgres / 8eb77ee6-741f-4dd1-8de3-dfc41e74c3c2 |
| DB·볼륨 | oripa_mock_public / 116cf1f1-af81-4df0-b3ba-267e7f49e987, 5,000 MB 용량 |
| GitHub | 비공개 basic0228/oripa-savings, main, 커밋 고정 없음 |
| 배포 트리거 | 연결된 main에 push하면 앱 자동 빌드·배포 |

실제 최종 커밋·배포 ID와 상태는 로컬 `test-results/deployment-live-final.json` 및 Railway 배포 화면을 함께 확인한다. 프로젝트·서비스 이름이 비슷한 다른 리소스에 적용하지 않는다. 기존 철령·봄불·PostgreSQL과 로컬 5175/5176/8087은 보존했다.

## 현재 설정 방식

새 Railway 서비스는 `railway.json`/`railway.toml` Config as Code를 받을 수 없다. 실제 설정 요청에서 이 제한을 확인했으므로 저장소의 기존 `railway.json`은 제거하고, 앱의 네이티브 서비스 설정에 아래 값을 적용했다. 참고용 값은 `docs/railway-service-settings_2026-11-01.json`에 보존한다. 이 참고 JSON은 Railway가 자동 읽는 설정 파일이 아니다.

- 루트 Dockerfile: Node22 UI 빌드 → Maven/Java17 JAR → 비root Java17 런타임. Vue와 API가 같은 HTTPS 출처에서 제공된다.
- `Dockerfile`, health GET `/api/v1/mock/health`, 준비 제한 300초, ON_FAILURE 최대3회, iad 1 replica, PORT8080.
- Java `railway` 프로필만 명시적으로 `RAILWAY_MOCK`을 허용한다. 정확한 HTTPS 호스트·Origin, Secure 세션/CSRF 쿠키, SameSite Strict, HttpOnly 세션, CSP/HSTS를 적용한다.
- LIVE/실제 금융 URL·키는 기동 시 거부한다. 로컬 프로필의 loopback·dev/test DB 제한은 유지한다.
- `db/public`의 카탈로그 전용 초기화 3개를 새 빈 DB에 실행했다. 원격 로그에서 Empty Schema와 PostgreSQL18.6의 마이그레이션 3개 성공을 확인했다. 기존 `db/migration`과 로컬 DB 이력은 바꾸지 않았다.
- 새 DB는 private networking만 사용하며 공개 TCP 프록시는 0개다. 비밀번호를 읽거나 소스·로그에 복사하지 않았다. 앱은 Railway의 변수 참조로 연결한다.

| 앱 변수 | 설정 표현식 또는 비밀이 아닌 값 |
|---|---|
| ORIPA_PUBLIC_ORIGIN | https://oripa-app-production.up.railway.app |
| ORIPA_DB_URL | jdbc:postgresql://${{Postgres.PGHOST}}:${{Postgres.PGPORT}}/oripa_mock_public?sslmode=require |
| ORIPA_DB_USER | ${{Postgres.PGUSER}} |
| ORIPA_DB_PASSWORD | ${{Postgres.PGPASSWORD}} |
| FINANCE_PROVIDER | MOCK |
| ALLOW_LIVE_TRANSFERS | false |
| PORT | 8080 |

위 비밀 참조를 `.env`의 실제 값으로 치환하거나 출력하지 않는다. 기본 DB 역할은 플랫폼 전용 Postgres 서비스의 기본 역할이며, 별도 런타임/마이그레이션 최소권한 역할 분리는 아직 하지 않았다. 새 인증정보·역할·OAuth 접근을 추가하지 않았다. 인프라 설정 변경은 앱 소스 push와 별개로 검토해 적용해야 한다. GitHub Actions용 토큰이나 IaC 자동적용 권한은 만들지 않았다.

## 확인한 실행과 검증

- 로컬 사전검사: 타입 검사, 프런트37개, SERVER 빌드, 격리 Maven verify34개 실패·오류·skip0. PostgreSQL17.11 실제 실행을 사용했다.
- Railway 실제 Docker 빌드 및 첫 앱·DB 배포 SUCCESS. 새 DB의 SQL3개 적용과 HTTPS health200을 확인했다.
- 공개 브라우저 검사는 `tests/railway-ui.mjs`를 사용한다. 로컬 서버를 종료하거나 로컬 DB를 바꾸지 않고 전용 공개 주소만 검사한다. 합성 회원 2개를 매 실행마다 만든다. 비밀번호·쿠키·CSRF 값은 메모리에만 두고 결과에는 기록하지 않는다.
- 익명 홈/공개 팩 유지, 보호 API401, 가입 후 빈 컬렉션·내역, 계좌 분리, 안전한 가입 복귀와 자동 송금 없음, Secure/HttpOnly/SameSite·CSRF·다른 Origin403.
- 실제 UI 확인→모의 송금→카드 개봉→새로고침→컬렉션/내역. 동일 키 동시 초기 요청10회가 거래1개·지급1회로 수렴, 다른 payload409, 회원간 키 독립, 타인 상세/결과/개봉/환입/진단/계좌404.
- 실패 카드0, 미확정 재진입 복구·새 송금 차단·성공 확인 후1회 지급, DEBIT_ONLY의 실패 확정 금지, 확정 환입의 카드REVOKED.
- 익명·로그인 체험팩은 송금/추첨/지급뿐 아니라 전체 API 호출0·저장0. 30회 중복 클릭, 재체험, 320px/reduced-motion/키보드, 로그아웃·계정 전환·악성 returnTo를 확인한다.
- `--pause-for-restart`에서는 검사가 대기할 때 **이 프로젝트의 앱 서비스만** 재시작하고 health200 확인 후 Enter를 누른다. DB·다른 서비스를 재시작하지 않는다. 세션 만료 후 로그인하여 기존 카드와 provider 제출1회를 확인한다.

```powershell
Set-Location C:\workspace\oripa-savings
$env:ORIPA_PUBLIC_URL = 'https://oripa-app-production.up.railway.app'
node tests/railway-ui.mjs --pause-for-restart
```

최종 실제 결과는 `test-results/railway-ui.json`에 저장된다. 화면 캡처는 같은 폴더의 `railway-*.png`이며 Git·Docker 빌드에서 제외된다. 선행 5회 검수의 실패 기록을 railway-ui-attempt-*.json에 보존했다. 로그인 폼 대기, 비동기 로그아웃 전 다음 화면 이동, 계좌 확인 전 비활성 슬라이더 입력 등의 타이밍 문제가 있었고, 검사 헬퍼에 실제 새로고침과 준비 완료 대기를 추가했다. 제품 인증·거래 코드는 바뀌지 않았다. 최종 공개 HTTPS UI/API 검사는 11항목 PASS, 페이지 오류·다른 출처 요청 0건이다. 실제 앱 재시작 후 세션 만료와 A/B 재로그인·동일 카드 복구까지 확인했다.

## 보존 및 남은 한계

초기 DB에는 카탈로그만 넣었다. 공개 검수 때문에 합성 `배포검수A/B` 회원이 실행별로 남으며, 선행 검수와 최종 재검사에서 총12개를 생성했다. 이 회원들의 자산은 다른 회원에게 노출되지 않으며 로컬 회원 자료를 가져온 것이 아니다. 삭제 API나 이력 삭제를 추가하지 않았다.

세션은 단일 앱 메모리에 있어 재시작 뒤 다시 로그인할 수 있다. 금융·카드 데이터는 PostgreSQL에 남는다. DB 서비스 자체의 재시작·장애복구·백업 복원·부하/침투 검사는 수행하지 않았다. Flyway는 PostgreSQL18.6이 해당 버전의 공식 검증 범위(17)보다 새롭다는 경고를 냈다. 실제 SQL3개 및 앱 흐름의 성공과 별개로 공급자의 전체 호환성 보장을 뜻하지 않는다.

서비스는 체험 단계다. 실제 송금·은행 연결·결제·유료 전환·로컬 개인정보 이전을 하지 않았다. Railway 결제 설정·기존 서비스·방화벽을 변경하지 않았다. 실행 중인 로컬 앱을 원격 배포 결과로 교체하지 않았다.

공식 근거: [Railway IaC와 Config as Code 지원 범위](https://docs.railway.com/infrastructure-as-code), [서비스와 GitHub 자동배포](https://docs.railway.com/services), [healthcheck](https://docs.railway.com/deployments/healthchecks).
