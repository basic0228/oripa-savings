# Trading Card Manager → ORIPA 로컬 카탈로그 이관 v1

이번 변경은 로컬 도감·팩 구성 열람·저장되지 않는 체험 미리보기다. 운영 DB, Railway, Git 원격에는 반영하지 않는다. 가져온 상품은 저축/송금/카드 지급 상품으로 활성화하지 않는다. 기존 모의 저축팩 3종과 카드 3종의 ID·발급 결과·회원 소유권은 유지한다.

## 원본과 실제 실행 설정

- 원본: `C:\ogok`, MySQL `localhost:3306/trading_card_manager`.
- `backend/run-backend.ps1:14`, `start-stable.ps1:67`, `backend/.vscode/launch.json`은 기존 `backend/.env.local`을 읽는다. 실제 프로필은 `local`이다.
- 초기 조사 도구가 이 환경 파일을 놓치고 YAML의 빈 암호 기본값을 사용했던 것이 인증 실패 원인이었다. 현재 이관 도구는 기존 환경 파일의 DB 설정만 메모리에 읽고 로컬 MySQL 클라이언트에 전달한다. 비밀값을 인수·출력·새 파일·Git에 쓰지 않는다.
- MySQL 8.0.46에서 TLS 1.3 접속을 확인했다. DBeaver 공개키·TLS 옵션, 서버 설정, 계정, 암호, 권한은 변경하지 않았다. Java 앱을 실행하거나 JPA `ddl-auto=update`를 실행하지 않는다.
- 읽는 테이블은 `cards`, `card_series`, `box_products`, `pack_products`, `card_inclusions` 다섯 개다. 원본 회원·장부·주문·계좌 테이블은 읽지 않는다. 하나의 일관된 읽기 전용 트랜잭션 후 ROLLBACK한다.

## 보존된 자료와 누락 처리

| 대상 | 원본·이관 수량 | 처리 |
|---|---:|---|
| 카드 | 10,896 | 모두 보존, 한국어 KOR와 원래 카드번호·희귀도·출처 ID 유지 |
| 시리즈 | 144 | 원본 ID·이름·코드·언어·출처 보존 |
| 박스 | 144 | 시리즈 관계 보존 |
| 팩 | 142 | 구성 없는 21개는 DB에 보존하고 목록·상세에서 숨김. 노출 121개 |
| 카드-박스 구성 | 10,896 | 원본 관계를 복합 FK로 검증. 팩은 해당 박스 구성을 조회 |
| 희귀도 누락 | 650장 | 원래 빈 값을 보존하고 화면에 ‘미분류’ 표시 |
| 번호·언어·시리즈 중복 후보 | 612쌍, 1,224행 | 출처 ID가 서로 달라 자동 병합하지 않음 |

팩이 없는 박스에 속한 483장도 카드 도감과 로컬 미리보기에는 포함한다. 이것은 끊어진 FK와 다르다. 팩 상세는 그 팩의 박스 구성만 표시한다. 실제 원본 언어는 KOR뿐이며 다국어 필터는 PostgreSQL의 합성 KOR/ENG/JPN fixture로 별도 검사한다.

원본 `sourceProvider/sourceId`와 별도로 Trading Card Manager 내부 숫자 ID를 보존한다. 공개 카탈로그 UUID는 `md5('TCM:<table>:<internal-id>')::uuid`로 고정한다. 번호·이름으로 합치지 않는다. 원본 JSON은 버전별 payload에 보관한다. 상품 참고 가격·hitCard·pullRank는 원본 메타데이터로만 보존하며 저축액·봉입 가중치·보장 보상으로 변환하지 않는다.

## 비파괴 저장과 원복

Flyway V4는 기존 테이블을 수정하지 않고 다음 테이블만 추가한다.

- `catalog_snapshot`: 원본 JSONL SHA-256으로 버전 식별. 같은 자료는 같은 스냅샷을 재사용한다.
- `catalog_current`: 현재 도감을 가리키는 포인터 하나.
- `catalog_series`, `catalog_box`, `catalog_pack`, `catalog_card`, `catalog_inclusion`: 원본 ID와 payload 및 관계.

버전과 하위 자료는 변경·삭제를 차단한다. 새 자료는 새 버전에 저장하며, 건수 검증과 FK 검증이 모두 끝난 뒤 한 DB 트랜잭션에서 포인터를 바꾼다. advisory lock으로 두 import의 동시 활성화를 직렬화한다. 복사 중 실패하면 전체 트랜잭션이 원복된다. 과거 버전을 다른 활성 버전 위에 재활성화해 원복 대상이 모호해지는 경우는 자동 진행하지 않는다.

적용 전 `pg_dump --format=custom` 백업을 `.local/private/catalog-import/`에 만든다. 이 폴더는 기존 사용자 전용 private 폴더의 접근 제한을 상속한다. 백업에는 로컬 회원 데이터가 포함될 수 있으므로 공유하거나 Git에 추가하지 않는다. 이관 JSONL에도 인증정보·회원 데이터는 포함하지 않는다. `.local/` 전체는 Git 제외 대상이다.

일반 이관 원복은 원본·회원·과거 발급 기록을 지우지 않고 현재 포인터를 직전 스냅샷으로 돌린다. 테스트 DB에서는 실제 `pg_restore`도 검증한다. 개발 DB 전체 백업 복구나 마이그레이션 삭제는 자동 수행하지 않는다.

## 명령

PowerShell에서 `C:\workspace\oripa-savings`를 사용한다. 기존 Java·Maven·PostgreSQL·Node만 사용하며 새 패키지/서비스를 설치하지 않는다.

```powershell
# 단독 Java 테스트: 같은 테스트 DB의 화면 검수 서버는 먼저 종료한다.
.\scripts\Local-App.ps1 Stop
.\scripts\Backend.ps1 test -Offline

# 원본은 읽기만 하는 사전 확인
.\scripts\Import-TcmCatalog.ps1 -Database test

# V4가 적용된 분리 테스트 DB에서 이관·재실행·원복·백업 복구 검증
.\scripts\Verify-CatalogImport.ps1

# 개발 DB 적용도 반드시 사전 백업 후 수행한다.
.\scripts\Import-TcmCatalog.ps1 -Database dev -Apply

# 이관 결과에 기록된 현재 snapshotId를 정확히 지정
.\scripts\Import-TcmCatalog.ps1 -Database dev -Apply -RollbackSnapshot '<snapshot UUID>'

# 앱 실행과 상태
.\scripts\Local-App.ps1 Start -Database dev
.\scripts\Local-App.ps1 Status
```

기존 프로세스가 실행 중이면 `Start`는 교체하지 않는다. `Stop`도 기록된 PID와 이 프로젝트 JAR/Vite 경로가 일치할 때만 종료한다. 사용자 5175 서버, MySQL, 다른 프로젝트는 종료하지 않는다. API는 8087, UI는 5176, 전용 PostgreSQL은 55437을 사용한다. 세션은 서버 재시작 시 만료될 수 있으나 DB의 회원·기록은 유지된다.

## 읽기 API와 화면

새 경로는 로컬에서 익명 GET만 공개한다. 개인 계좌·거래·컬렉션은 기존 세션 인증과 소유권 검사를 유지한다. import HTTP 엔드포인트는 만들지 않는다.

| GET /api/v1 | 내용 |
|---|---|
| `/catalog/packs` | 구성이 있는 팩, q·limit·opaque cursor |
| `/catalog/packs/{id}` | 박스·시리즈·구성 수 |
| `/catalog/cards` | q·rarity·language·packId·limit·cursor |
| `/catalog/cards/{id}` | 원래 번호·언어·희귀도·출처·표시 이미지 URL |
| `/catalog/filters` | 원본 희귀도와 언어 |
| `/catalog/preview-pool` | 현재 카드 UUID 목록. 사용자·컬렉션 정보 없음 |

리스트 기본 24, 최대 100이다. 검색 값은 길이 제한과 바인딩을 사용한다. 커서에 스냅샷 ID를 묶어 이관 중 다른 버전의 페이지가 섞이면 409 `CATALOG_CHANGED`를 반환한다. UI는 24개 단위로 더 보기, 이미지 lazy loading을 사용한다. 원본 10,896장의 이미지·상세를 한 번에 다운로드하지 않는다. 미리보기는 UUID 목록만 먼저 받고 사용자가 열 때 선택한 카드 한 장의 메타데이터만 GET한다.

- `/catalog`: 팩/카드 도감, 이름·번호 검색, 희귀도·언어 필터.
- `/catalog/packs/{id}`: 실제 박스 구성에 연결된 카드 목록.
- 메인 체험팩: 전체 도감 UUID 중 클라이언트 균등 선택. 한 번의 명시적 열기에 한 번만 결정하며 연속 같은 카드도 가능하다. 실제 팩의 봉입 확률을 의미하지 않는다.
- 다시 체험하기: 닫힌 팩으로 복귀, 자동 재개봉 없음. 다음 명시적 클릭/Enter/Space 때 다시 선택한다.
- 처리 중 연타 차단, 약 700ms 연출, reduced motion에서는 연출 대기 생략, 화면 이탈 시 타이머와 늦은 응답 무시. 강제 포커스 이동 없음.
- 미리보기는 거래·지급 API를 호출하거나 localStorage/sessionStorage/방문 기록/컬렉션에 저장하지 않는다. 데이터가 없으면 기존 직접 만든 ‘첫걸음’ 예시와 무저장 안내를 사용한다.
- 가져온 상품에는 저축/구매/송금/지급 버튼이 없다. 실제 모의 저축은 기존 직접 만든 카드 팩에서만 진행한다.

## 이미지와 공개 반영 경계

카드 10,896장의 이미지 출처는 `cards.image.pokemonkorea.co.kr`, 팩은 `data1.pokemonkorea.co.kr` 108개와 `pokemonkorea.co.kr` 34개다. 박스 이미지 2개는 원본부터 없다. 외부 이미지 파일을 저장·복제·업로드하지 않고 원본 URL을 참조한다.

표시 URL은 허용된 포켓몬코리아 호스트만 사용하고 HTTPS로 정규화하며 사용자정보·비표준 포트·질의 매개변수·fragment를 노출하지 않는다. `javascript:`, localhost, 사설/임의 호스트는 차단한다. 실패/누락 시 카드 이름과 ‘이미지 준비 중’을 표시한다. `referrerpolicy=no-referrer`로 ORIPA 경로를 외부에 전달하지 않는다. 이미지 로딩 자체는 사용자 브라우저에서 외부 사이트로 요청되므로 IP·일반 요청 메타데이터가 전달될 수 있다.

샘플 3개 HEAD에서 200과 JPEG/PNG Content-Type을 확인했다. 전체 이미지 로딩 성공이나 공개 재사용 권리 확인을 의미하지 않는다. [포켓몬코리아 약관의 콘텐츠·지식재산권 조항](https://pokemoncard.co.kr/member/apply)을 참고했으며, 이 프로젝트에 대한 별도 이용 허락은 확인되지 않았다. 모든 가져온 카드 권리는 `PENDING`으로 유지한다.

`RAILWAY_MOCK` 런타임은 설정값과 무관하게 새 카탈로그 API를 404로 차단한다. Railway 프로필에도 `oripa.catalog-enabled=false`를 명시했다. 기존 운영 CSP나 서비스 설정을 변경하지 않는다. 온라인 적용 전에 이미지/콘텐츠 이용 범위와 운영 반영 승인이 필요하다. 가져온 팩을 모의 저축 지급 상품으로 쓰려면 금액과 지급 가중치 정책도 별도로 결정해야 한다.

## 검증 기록

진행 결과는 `test-results/catalog-import.json`, `catalog-ui.json`, `catalog-dev-before.json` 및 후속 개발 DB 보존 기록에 남긴다. 초기 도감 UUID 매핑 오류는 Map 결과 매핑으로 수정했다. 화면 검사 중 선택 상자 접근성 이름을 보완했다. 테스트용 API 워커와 Java 테스트가 같은 DB를 동시에 사용한 경합은 검수 프로세스를 분리해 처리한다. 실패한 중간 검사를 통과로 집계하지 않는다.

최종 실행 결과·남은 한계는 후속 검증 기록에서 확정한다. 운영 배포 완료를 뜻하는 문서가 아니다.
