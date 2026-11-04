# 이미지 로딩 개선

오리지널 팩과 카드에 화면 크기보다 큰 PNG가 사용되고 있었다. 팩 표지 3개(봄불의 현재 표지·달빛·눈꽃)는 합계 10,631,545바이트였으며, 기존 원본을 보존한 WebP 표시본은 합계 733,168바이트다. 해당 표지 전송량을 약 93.1% 줄였다. 실제 화면 로딩 시간은 네트워크·기기·외부 서버 응답에 따라 달라지므로 같은 비율의 시간 단축을 의미하지 않는다.

| 현재 팩 표지 | 기존 PNG | WebP 표시본 |
| --- | ---: | ---: |
| 봄불 원정대 | 3,198,317B | 177,640B |
| 달빛나루 | 3,738,427B | 279,456B |
| 눈꽃산성 | 3,694,801B | 276,072B |

`scripts/Optimize-OriginalImages.mjs`는 로컬 PNG 15개(고정 보상 자료의 동일 파일 포함)를 내용 기준으로 중복 제거한 8개 WebP로 만든다. 표지는 최대 900px로 줄이고 카드의 배경·아틀라스는 크기를 보존해 압축한다. 투명도와 비율을 유지한다. SHA-256 파일명으로 배포하여 이미지가 달라지면 URL도 달라진다. 원본 이미지, DB에 고정된 보상·카드 정의와 확률은 변경하지 않는다. `optimized-images.json`과 `displayImage`는 화면에서만 표시본을 선택하며 외부 URL은 그대로 둔다.

팩·외부 카드·오리지널 카드의 SVG와 CSS 배경은 공유 IntersectionObserver로 화면 300px 근처에 들어올 때 불러온다. 팩 상세·홈의 주 이미지·받은 팩에는 우선 로딩 힌트를 주고, 일반 이미지 디코딩은 비동기로 처리한다. CSS 프레임을 유지하여 로딩 중 레이아웃이 흔들리지 않게 한다. 팩의 표시본 로딩에 실패하면 원본을 한 번 시도한 뒤 기존 준비 중 화면을 사용한다. 배경색·내부 원·팩 크롭과 비율을 유지한다.

`/assets/optimized/**` 공개 정적 파일만 `Cache-Control: public, max-age=31536000, immutable`로 제공한다. API·기존 가변 원본·없는 파일에는 이 캐시 정책을 적용하지 않는다. 금융결제원 토큰·계좌 API의 기존 보안 캐시 정책은 유지한다. 외부 포켓몬 이미지의 서버·파일을 프록시하거나 재배포하지 않으므로 그 서버 자체의 응답 지연은 이번 작업에서 해결하지 않는다.

검증: 표시 파일의 SHA-256·형식·용량·원본 보존, 실제 SecurityFilterChain을 통한 공개 캐시와 보호 API·404 응답의 비공개 캐시, 목록 스크롤에 따른 요청 지연, 오리지널 카드의 배경·SVG, 표시본 실패 시 복구와 320·390·1280px 배치를 확인한다. 측정·스크린샷은 `test-results/image-loading/`, 최종 운영 확인 기록은 `test-results/image-loading/release.json`에 둔다. 운영 확인은 공개 이미지·상태 조회와 합성 API를 사용한다.

구현 근거: [MDN 이미지 로딩·디코딩·우선순위](https://developer.mozilla.org/en-US/docs/Web/API/HTMLImageElement), [Spring 정적 리소스 캐시](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-config/static-resources.html).
