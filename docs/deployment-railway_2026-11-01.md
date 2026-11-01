# ORIPA GitHub/Railway 배포 준비 — 2026-11-01

상태: **소스·배포 설정과 로컬 사전 검증 준비. Railway 신규 프로젝트 생성은 무료 플랜 리소스 한도로 거절됨. 공개 배포 성공 아님.**

대상 저장소는 비공개 `basic0228/oripa-savings`, 배포 브랜치는 `main`이다. 기존 GitHub/Railway 로그인 계정이 모두 basic0228임을 확인했다. 새 로그인·OAuth·토큰·플랜 변경을 수행하지 않았다. 소스 연결/자동 배포는 실제 Railway 서비스 생성 뒤 확인할 단계이며 아직 연결되었다고 표시하지 않는다.

## 이번 변경

- 기존 LOCAL 실행은127.0.0.1과 전용 dev/test DB만 허용하는 상태를 유지한다.
- `railway` Spring 프로필은 명시적 `RAILWAY_MOCK` 모드다. HTTPS Railway 출처, Secure 세션/CSRF 쿠키, 동일 출처 검사, private Railway PostgreSQL 및 `oripa_mock_public` DB명, SSL 연결을 요구한다. LIVE/실제 은행 URL·키 설정은 계속 거부한다.
- 같은 Spring Boot 서비스가 Vue 정적 빌드와 `/api/v1`을 제공한다. 쿠키/CSRF와 API가 동일 출처다. 정적 공개 페이지와 공용 카탈로그만 비로그인 허용하며 기존 개인 API 소유권 검사를 유지한다.
- 공개 응답에는 CSP·HSTS·프레임/출처 보호를 적용하고 health 응답의 DB명/역할은 숨긴다. Railway health 전용 hostname은 정확한 health GET에만 예외를 둔다.
- `db/public`은 새 DB 전용 마이그레이션이다. 기존 V1/V3와 동일한 스키마/인증 정의, 카탈로그만 포함한 V2를 사용한다. 데모 회원·계좌·동의·거래·카드를 삽입하지 않는다. 가입한 회원에게만 본인 체험 계좌를 만든다.
- 기존 `db/migration`의 바이트/이력과 로컬 데이터는 바꾸지 않았다. 두 초기화 경로를 섞거나 기존 DB에 공개 경로를 적용하지 않는다.
- Dockerfile은 Node22 → Maven/Java17 → 비root Java17 런타임으로 빌드한다. `.dockerignore`와 명시적 COPY로 `.local`, DB/암호, 의존성, 캐시, 테스트 결과, 전달 ZIP을 제외한다. 금융 동작은 계속 프로세스 내부 MOCK이다.

## 필요한 새 Railway 구성

리소스 한도가 해결되어 생성이 가능한 경우에만 아래 단계로 이어간다. 기존 게임/포털/봄불 프로젝트를 재사용하거나 수정하지 않는다.

1. 사용자 승인한 오리파 전용 프로젝트와 새 Postgres 서비스를 만든다. 기본 DB명을 `oripa_mock_public`으로 지정하고 저장 볼륨을 사용한다. 로컬 회원/거래/덤프를 가져오지 않는다. DB는 private networking만 사용하고 불필요한 public TCP 노출은 만들지 않는다.
2. 빈 오리파 앱 서비스를 만들고 Dockerfile/healthcheck/단일 replica를 구성한다. 생성된 서비스의 HTTPS 도메인을 확인한 뒤 출처를 고정한다.
3. 아래 환경 변수는 Railway의 서비스 참조로 설정한다. DB 비밀을 읽어 복사하거나 소스/로그에 기록하지 않는다. 생성된 DB의 실제 버전·기본 역할 권한은 프로비저닝 뒤 확인한다.

| 변수 | 값/의미 |
|---|---|
| `ORIPA_PUBLIC_ORIGIN` | 생성된 앱의 정확한 `https://…up.railway.app` |
| `ORIPA_DB_URL` | `jdbc:postgresql://${{Postgres.PGHOST}}:${{Postgres.PGPORT}}/oripa_mock_public?sslmode=require` |
| `ORIPA_DB_USER` | `${{Postgres.PGUSER}}` |
| `ORIPA_DB_PASSWORD` | `${{Postgres.PGPASSWORD}}` — 참조만 사용 |
| `FINANCE_PROVIDER` | `MOCK` |
| `ALLOW_LIVE_TRANSFERS` | `false` |

서비스 이름 Postgres는 실제 생성 결과와 일치해야 한다. `.env`/로컬 DB 암호 파일을 업로드하지 않는다. 배포 이미지의 기본 Spring 프로필은 railway이며 PORT는 플랫폼 주입값을 사용한다. 실제 DB 기본 역할의 범위/최소 권한 분리는 실제 리소스가 생긴 뒤 검토할 항목이다. 현재 새 DB 자격증명 생성/앱 변수 설정 단계까지 도달하지 않았다.

4. 기존 GitHub 앱 권한으로 저장소 `basic0228/oripa-savings`, 브랜치 `main`을 연결한다. 커밋 고정은 하지 않아 이후 push 자동 배포가 이어지게 한다. 새 OAuth/지속 접근 확대가 요구되면 그 단계에서 사용자에게 정확한 범위를 요청한다.
5. 배포의 terminal SUCCESS, 소스 repo/branch와 실제 원격 SHA, 공개 HTTPS URL을 읽어 검증한다. 큐 접수/빌드 시작은 성공으로 세지 않는다.
6. 새 회원 A/B의 빈 내역·컬렉션, Secure/HttpOnly/SameSite 세션과 CSRF, 로그아웃/만료, 타인 ID404, 동일 키·동시 요청1건/카드1회, 미확정/실패/환입, 순수 체험팩 API0건을 실제 URL에서 검증한다. 검수 계정은 합성 데이터로만 만들고 생성 수를 별도 기록한다.
7. 앱 재시작 뒤 재로그인하여 같은 기록/카드가 DB에 남는지 확인한다. 메모리 세션 자체는 재시작 때 만료되는 현재 설계다. 운영/분산 세션이나 실제 금융 연결을 구현한 것으로 표시하지 않는다.

## 이번 실제 검사

- 프런트: 타입 검사,37개 단위/전송/금융 규칙 검사, SERVER 정적 빌드 PASS.
- Java:34개, 실패/오류/skip0. 기존 인증·회원 분리·실제 PostgreSQL 금융 회귀25개와 신규 공개 가드5개/공개 보안3개/공개 초기화1개다.
- 새 공개 초기화 SQL은 PostgreSQL17.11의 전용 테스트 DB 안에 UUID로 분리한 임시 스키마에서 실행했다. app_user/linked_account/consent/opening/draw/grant 각각0, 카탈로그/팩 각각3을 확인한 뒤 해당 임시 스키마만 정리했다. 기존 원장 스키마나 dev DB는 초기화하지 않았다.
- 공개 Host/Origin/HTTP 거절, health hostname 예외, CSRF 없는 POST 거절과 Secure/SameSite 쿠키 속성은 PostgreSQL-backed MockMvc에서 확인했다. 실제 Railway HTTPS/프록시에서의 동작은 미검증이다.
- `public-web` Maven 프로필로 정적 UI 포함 JAR를 별도 `.local/deploy-check-*`에 만들었다. 기존 실행 JAR/프로세스는 교체하거나 종료하지 않았다. 재현 명령: `npm.cmd run build:server` 다음 `scripts/Verify-PublicBuild.ps1`.
- Docker 엔진은 이 PC에 없어 Docker 이미지 빌드는 실행하지 않았다. Railway 빌드/새 템플릿 PostgreSQL18/공개 회원 흐름/원격 재시작 영속성도 미실행이다. 이를 로컬 검사 결과로 대체하지 않는다.
- 첫 MockMvc 검사에서 응답 헤더 문자열이 Servlet 쿠키의 SameSite 속성을 생략해 단언1개가 실패했다. 실제 Cookie 속성으로 Secure/SameSite를 검증하도록 고쳤고 전체34개를 재실행했다. 실패 시 쿠키/요청을 자동 출력하는 MockMvc 덤프를 껐으며 로컬의 해당 실패 보고서에서 익명 테스트 CSRF 값도 가렸다. 운영 자격증명은 생성되지 않았다.

## 정확한 차단 상태

작업: Railway `oripa-savings` 신규 프로젝트 생성.

대상: basic0228 개인 workspace `5f5612d7-ce62-4dde-9691-cb9ada0a7e24`.

결과: Railway가 `Free plan resource provision limit exceeded. Please upgrade to provision more resources!`로 거절했다. 재조회한 프로젝트 목록에도 ORIPA가 없었다. 프로젝트/서비스/DB/도메인/배포 ID는 없으며 불확실한 성공으로 처리하지 않는다. CLI나 다른 프로젝트 경유로 재시도/우회하지 않았다. 요금제/결제 변경, 기존 리소스 삭제/변경은 수행하지 않았다.

다음 필요한 조건은 리소스 한도 해소 또는 별도 승인된 플랫폼 용량 변경이다. 현재 사용자 승인은 유료 플랜 변경을 포함하지 않는다. 새로운 관련 확인이 오기 전에는 거절된 생성 작업을 재시도하지 않는다. GitHub의 실제 반영 SHA/파일 검사와 이후 상태는 `test-results/deployment-preflight-final.json` 및 부모 인계 결과를 기준으로 한다.

설정 근거: [Railway healthcheck hostname/PORT](https://docs.railway.com/deployments/healthchecks), [Railway HTTPS networking](https://docs.railway.com/networking/public-networking), [Boot3.5의 프록시 전달 헤더](https://docs.spring.io/spring-boot/3.5/how-to/webserver.html#howto.webserver.use-behind-a-proxy-server). healthcheck는 배포 시 준비 검사이며 지속 모니터링의 증거는 아니다.
