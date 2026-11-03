# 오리지널 세 팩 운영 반영

사용자가 “운영에 반영해줘”로 봄불 SF01·달빛나루 SF02·눈꽃산성 SF03의 운영 배포를 승인했다. 세 팩의 도감·분류·팩 미리보기, 각50종으로 합계150종을 공개한다. 실제 저축 보상 지급·컬렉션 저장 연결을 추가하는 배포는 아니다.

## 대상과 변경 경계

- 기존 ORIPA 프로젝트 `c1c801cb-29c7-4558-a2c0-a41db9af4457`, production `5bc60a02-c262-4237-a7be-24b7eb0577bf`, 앱 `25ffecad-1976-476b-a9dd-c926486fd5a8`만 대상이다.
- 공개 주소: https://oripa-app-production.up.railway.app/ . 연결된 비공개 GitHub 저장소 `basic0228/oripa-savings`의 main 자동 배포를 사용한다.
- 배포 전 운영 커밋은 `a905960ec84cd2a2ed6bb7f98c27c960ddeb6411`, 배포는 `479a0b75-0841-4604-b705-29236718f4ea` SUCCESS, 미적용 인프라 변경0이었다.
- 기능 소스 `8528a25802008787f601d80b0139daa5cebf95b9`와 운영 소스의 차이는 프런트·그림·문서다. backend 전체·Dockerfile·의존성·빌드 스크립트는 동일하며 공개 Flyway target11을 유지한다.
- DB·환경변수·백업/알림 서비스·메일·외부 권리 상태는 변경하지 않는다. 새로운 SSH·키·계정·요금제 변경도 없다. 다른 게임 프로젝트와 기존 로컬 앱을 중지하지 않는다.

## 공개 화면

- `/#/catalog/series/springfire`: 봄불 원정대 — 다시 나누는 봄, SF01-001~050.
- `/#/catalog/series/moonharbor`: 달빛나루 — 물결에 띄운 약속, SF02-001~050.
- `/#/catalog/series/snowfort`: 눈꽃산성 — 꺼지지 않는 불씨, SF03-001~050.
- 팩 목록·도감의 세 팩 링크, 현재 팩 안에서만 고르는 장당2% 균등 미리보기, 분류와 시리즈 전환 초기화가 포함된다. 미리보기는 모의 송금·지급·컬렉션 쓰기를 하지 않는다.

## 검증 및 배포 방식

운영용 설정 `VITE_CATALOG_PUBLISHED=true`로 타입 포함 SERVER UI를 빌드하고 프런트42개 검사를 통과했다. 별도 작업 폴더에서 Docker와 동일한 `public-web / -DskipTests package`를 수행했으며 기존 API JAR·프로세스를 교체하지 않았다. 백엔드 변경이 없으므로 DB를 사용하는 전체 Java 검사를 반복하지 않고, 실제 운영과 동일한 target11과 패키지 정적 파일을 검사했다.

JAR 안의 이미지22개가 자산 대장의 SHA와 모두 일치하고, index/CSP/JS도 빌드 결과와 일치하는지 확인했다. 기존 포켓몬 이미지 허용 CSP를 보존하며 신규 원작 이미지는 같은 출처의 `/assets/originals/**`에서 제공한다.

main은 검수한 브랜치를 fast-forward로 반영하며 강제 push하지 않는다. 성공한 배포의 실제 커밋·배포 ID·상태는 아래 실제 결과 파일을 기준으로 한다. 운영 후에는 공개 GET과 비회원 브라우저로 그림·150종·분류·미리보기·375px/PC 표시를 확인하며 회원 생성이나 거래를 만들지 않는다.

- `test-results/original-series-production-before.json`: 배포 전 서비스·설정.
- `test-results/original-series-live-before.json`: 배포 전 공개 상태·메일 비활성·기존 팩 버전.
- `test-results/original-series-package.json`: 분리 JAR·이미지 해시·target11 검증.
- `test-results/original-series-production-live.json`: 실제 공개 UI·정적 파일 및 배포 전후 비교.
- `test-results/original-series-production-release.json`: 최종 운영 반영 결과.

이전 배포는 Railway에서 롤백 가능한 상태다. 새 UI 문제가 확인되면 그 앱 빌드만 이전 버전으로 되돌릴 수 있고, DB 복원이나 기존 기록 삭제는 필요하지 않다. 실제 롤백 여부도 최종 결과 파일에 기록한다.
