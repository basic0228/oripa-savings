# 팩 이미지 B안 — 로컬 구현·검증 완료 (2026-11-01)

## 디자인 근거와 범위

사용자가 선택한 B 둥근 무대형이다. PNG libfile_637c942520308191bdbbb0586887c2ef는 Windows 공식 Library materialize의 os.setxattr 미지원으로 소비자 파일 설치 전 실패했고 직접 보지 못했다. 이후 디자이너가 실제 제작·픽셀 검수한 원본 SVG 디자인 사양을 전달했으므로 **원본 디자인 사양 기준 구현**으로 진행했다. PNG를 봤거나 동일 픽셀이라고 주장하지 않는다.

- 홈: 패널 #ede9de/radius20, 기준598×390. 회전하지 않는 원212/#d5dfca, art228×280/right15/top43. 팩만+7도/이미지 높이253 제한, 이미지 중심5px 위. 카피 최대52%.
- 준비·개봉 전: 패널 #f8f8f3/radius20, 원250/#dce6cf, 팩245/-6도, 중앙정렬. 모바일 높이260/원220/팩215.
- 420–599px 홈은 카피55%/원160/팩195, 419px 이하는 카피→중앙 아트→금액·버튼으로 세로 배치(원190/팩215).
- 기존 pack.imageUrl과 원본 비율을 유지한다. object-fit:contain/width:auto/안전여백으로 제한하며 자르기·왜곡·그림자·필터·테두리·안쪽 사각판을 넣지 않았다. 원이나 전체 패널은 회전하지 않는다. 원본 파일 내부 여백은 그대로 보존한다.

## 변경 파일

공통 PackArtwork.vue 추가, PackCover.vue와 홈/목록 Dashboard.vue·상세 PackFlow.vue·개봉 전 Transaction.vue에서 재사용. style.css는 둥근 패널/반응형 배치/제목 줄바꿈만 변경했다. tests/pack-stage-b-ui.mjs는 실제 API 쓰기를 차단하는 검수다. 기존 원본 이미지·카탈로그·추첨·저축액·확률·API/서버·DB를 바꾸지 않았다.

## 실제 검증

- npm test:41/41, 실패0. npm run build / npm run build:server: 타입 검사 포함 두 모드 PASS. CSS/UI 변경이므로 Java/DB 통합검사를 이번에 다시 실행하지 않았다.
- B UI13/13 PASS. 실제 공개 GET으로 홈/목록/상세를 렌더하고 CSS 색/원 크기/회전 각도/contain/정사각 배경 제거를 검사했다. 320/375/460/1024px, 긴 제목·긴 카피, 이미지 지연/오류, 넓은600:160 이미지 fixture를 확인했다.
- 개봉 전과 결과 전환/25회 연타/키보드/reduced-motion은 합성 세션·고정 결과 응답 fixture로 검증했다. reveal2회는 브라우저에서 가로챘고 서버에 전달하지 않았다. 실제 전달 API는 모두 GET이며 실제 금융·카드 지급·DB 쓰기0이다. 실사용자의 새 거래를 만들지 않았다.
- 데스크톱/375px 홈·개봉 전 캡처4장과 내부 fixture 캡처2장을 실제 픽셀로 검수했다. 모바일 글자/이미지 잘림·가로 overflow0, 원본 비율 유지, 추가 애니메이션 없음. 실제 팩 이미지 자체에 포함된 여백은 잘라내지 않았다.

## 캡처·Library 제한

test-results/pack-stage-b-home-desktop.png, pack-stage-b-before-desktop.png, pack-stage-b-home-375.png, pack-stage-b-before-375.png. 크기/바이트/SHA256은 test-results/pack-stage-b-screenshots.json에 보존했다.

현재 Library skill의 새 prepared-upload helper와 companion을 받아 4장 한 배치로 실행했으나, helper가 Library prepare_uploads is not available로 준비 단계 전에 종료했다. Library ID가 반환되지 않았으며 업로드 완료를 주장하지 않는다. 직접 업로드나 다른 전송 방식으로 바꾸거나 중복 재시도하지 않았다. 로컬 원본4장은 확인되어 디자이너 비교에 사용할 수 있다.

## 실행·배포 상태

로컬 http://127.0.0.1:5176/ 에서 새로고침하면 확인 가능하다. API8087/DB 및 사용자5175/다른 프로젝트는 변경하지 않았다. 17시 로컬 검수 당시 baseline은502c268d4b58015ba9c30958bd941472c31dffa4/배포003c19af-ffea-42d9-8457-2422ece09b0e였다. 이후 23:51 UTC 사용자가 온라인 반영을 승인했다. 이 UI와 관련 검수·문서만 기존 Git 자동 배포로 반영하며 최종 상태는 아래 배포 기록과 최종 결과 JSON을 우선한다.

증거: test-results/pack-stage-b-ui.json, pack-stage-b-tests.log, pack-stage-b-browser-build.log, pack-stage-b-server-build.log, pack-stage-b-final.json.

## 온라인 반영 승인 — 23:51 UTC

사용자가 B안 UI 배포를 승인했다. 기존 baseline502c268 이후의 이 문서·화면·검수 파일만 검토해 커밋/main push하고 기존 Railway Git 자동 배포를 사용한다. DB·마이그레이션·자격증명·SSH·백업·다른 서비스 변경은 하지 않는다. 공개 검수는 ORIPA_STAGE_URL=https://oripa-app-production.up.railway.app 로 같은 스크립트를 실행하며 실제 API 쓰기를 차단하고 개봉은 합성 UI 응답으로만 검사한다. 이미지 URL 누락 검사를 추가했다. 최종 원격 커밋·SUCCESS·공개 검수 결과는 test-results/pack-stage-b-deployment-final.json에 기록한다.

배포 전 재검증: 프런트41/41, 로컬 UI14/14(이미지 URL 누락 추가), 타입 검사 포함 두 빌드 PASS. Java/DB/보상/API 계약 파일 변경0. 공개 검수도 서버 쓰기 없이 같은 UI fixture 방식을 사용한다.

배포 전 재검증: 프런트41/41, 로컬 UI14/14(이미지 URL 누락 추가), 타입 검사 포함 두 빌드 PASS. Java/DB/보상/API 계약 파일 변경0. 공개 검수도 서버 쓰기 없이 같은 UI fixture 방식을 사용한다.
