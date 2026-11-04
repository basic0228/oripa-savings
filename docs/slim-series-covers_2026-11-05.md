# 달빛나루·눈꽃산성 세로형 표지

상태: 로컬 검증 후 사용자가 2026-11-05에 “배포”로 새 표지의 운영 반영을 승인했다. 아래 미배포 표시는 승인 전 기록이다. 최종 커밋·배포·운영 검증 결과는 test-results/slim-series-covers/release.json을 따른다.

원인: original-pack-covers.ts에 봄불 원정대만 새 표지가 등록되어 달빛나루·눈꽃산성은 넓은 pack-front.png를 계속 사용했다.

built-in image_gen(imagegen 스킬)으로 기존 두 표지를 다시 구성했다. 기존 캐릭터·시리즈 문구·배경 테마를 참조하고, 봄불의 길쭉한 포장 틀을 기준으로 세로 배치를 조정했다. 새 파일명 pack-front-slim-v2.png로 저장했다. 원래 pack-front.png 및 동결된 보상·카드 자료는 유지한다.

## 선택한 자산

- moonharbor: apps/mobile/public/assets/originals/moonharbor/pack-front-slim-v2.png; 988×1592px, PNG 2325697B → WebP 169090B. SHA-256 e0414f93af99c6bb3bd21fed5c6b4e8ae550373cd63647390abd51398f97d4b8.
- snowfort: apps/mobile/public/assets/originals/snowfort/pack-front-slim-v2.png; 887×1774px, PNG 3167713B → WebP 173350B. SHA-256 c812ff5de0df9cbe9832e1204e0a7db68ad444d6ce775debff6dcbbb8d06ba56.

두 표시본의 전송량은 합계 342440B이다. scripts/Optimize-OriginalImages.mjs의 기존 압축 방식을 사용하고 투명도와 자연 비율을 보존한다. 기존 표시본 8개의 연결은 변경하지 않았다.

## 연결과 확인

- original-pack-covers.ts의 moonharbor·snowfort 항목과 optimized-images.json에 새 표지를 연결했다. 공통 OriginalPackCover와 OriginalSeriesShelf를 통해 목록·상세·시리즈·개봉 전 화면에서 같은 표지를 사용한다.
- 로컬 타입 검사·SERVER 빌드 통과. 각 표지의 실제 alpha 영역과 캔버스 크기는 test-results/slim-series-covers/bounds.json에 기록한다.
- Chromium 320·390·1280px, WebKit 390px에서 목록·상세·시리즈·개봉 전 이미지 로딩·가로 넘침을 확인한다. 모든 API는 합성 응답이며 실제 계좌 호출·운영 쓰기·배포는 하지 않는다. 결과: test-results/slim-series-covers/result.json.
- 비교 페이지: deliverables/slim-series-covers-2026-11-05/index.html.

## 생성 프롬프트와 원본

정확한 초기 프롬프트, 포장 틀을 맞춘 편집 프롬프트, 달빛나루 폭 보정 프롬프트는 slim-series-covers-prompts_2026-11-05.json에 보존한다. CLI/API fallback은 사용하지 않았다.

선택한 생성 파일은 exec-b66b8360-326d-4c03-a3b8-c170844ab705.png(달빛)와 exec-6643b653-1c0c-4940-8647-d2cde1f6c22b.png(눈꽃)이며, 이미지 도구의 기본 generated_images 경로에 남겨 두고 프로젝트 폴더로 복사했다.

최종 결과: 로컬 표지 연결 48/48 통과, 비교 HTML 1280/390px 로딩·가로 넘침 검사 통과. 미배포.

배포 준비: 새 표지 2개를 포함하도록 이미지 검사의 고정 파일 개수 조건을 실제 PNG 목록과 최적화 목록의 일치 검사로 바꿨다. 단위 테스트 50개와 공개 SERVER 빌드, 로컬 표지 연결 검사를 다시 확인한다. 금융·DB 설정 변경은 없다.
