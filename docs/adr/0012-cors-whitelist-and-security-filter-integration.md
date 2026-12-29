# ADR-0012: Spring Security 필터 체인 기반 CORS Origin 화이트리스트 채택

- **상태**: 채택됨 (Accepted)
- **날짜**: 2026-12-15

## 1. 배경
`blog-system` 백엔드 API(`/api/v1/**`)에 별도 포트(`8081`)에서 실행되는 웹 프론트엔드 클라이언트를 연동할 때, 브라우저의 동일 출처 정책(Same-Origin Policy)에 의해 교차 출처 요청과 Preflight(`OPTIONS`) 요청이 차단됩니다.
Spring Security Stateless JWT 인증 필터 체인과 충돌하지 않으면서 환경별로 안전하게 허용 출처를 관리할 CORS 정책을 결정해야 합니다.

## 2. 채택한 대안
- 시스템은 `SecurityConfig`의 `SecurityFilterChain`에서 `CorsConfigurationSource` 빈을 연결하여 Spring Security `CorsFilter`로 `/api/v1/**` 경로의 CORS 요청을 처리해야 합니다 (**MUST**).
- 시스템은 `CorsProperties`(`security.cors.*`)를 통해 허용 Origin 목록, 자격 증명 허용 여부(`allowCredentials`), Preflight 캐시 시간(`maxAgeSeconds`)을 외부 설정으로 주입받아야 합니다 (**MUST**).
- 로컬 실행 환경(`local` 프로파일)과 테스트 환경(`test` 프로파일)은 기본 허용 Origin으로 `http://localhost:8081`과 `http://127.0.0.1:8081`을 설정해야 합니다 (**MUST**).
- 기본·운영 환경(`application.yml`, `prod` 프로파일)은 `CORS_ALLOWED_ORIGINS` 환경 변수가 설정되지 않은 경우 빈 허용 목록(`[]`)을 유지하여 미지정 교차 출처 요청을 차단해야 합니다 (**MUST**).
- 시스템은 `Authorization: Bearer` 헤더 기반 Stateless JWT 인증을 사용하므로 `Access-Control-Allow-Credentials` 기본값을 `false`로 유지해야 합니다 (**MUST**).
- 시스템은 `allowCredentials`가 `true`인 상태에서 와일드카드 Origin(`*`)이 설정되면 애플리케이션 시작 시점에 `IllegalArgumentException`으로 기동을 거부해야 합니다 (**MUST**).
- 시스템은 허용 HTTP 메서드를 `GET`, `POST`, `PUT`, `PATCH`, `DELETE`, `OPTIONS`로 제한하고, 요청 헤더는 `*`로 허용하며, 응답 노출 헤더에 `Location`을 포함해야 합니다 (**MUST**).
- 시스템은 Preflight 캐시 시간(`Access-Control-Max-Age`)의 기본값을 3,600초(1시간)로 설정해야 합니다 (**MUST**).

## 3. 탈락한 대안
1. **모든 Origin 전면 허용 (`*`) 기본값 적용**
   - 탈락 사유: 로컬 개발에는 편리하나 운영 환경으로 설정이 그대로 배포될 경우 임의의 외부 출처에서 API 응답을 읽을 수 있어 최소 권한 원칙에 어긋납니다.
2. **`WebMvcConfigurer.addCorsMappings()` 단독 구성**
   - 탈락 사유: Spring MVC의 CORS 처리는 Spring Security 필터 체인보다 뒤에서 실행되므로, 인증이 필요한 경로의 `OPTIONS` Preflight 요청이나 `401 Unauthorized` 응답이 보안 필터에서 먼저 차단되어 브라우저가 CORS 오류로 인식합니다.
3. **컨트롤러별 `@CrossOrigin` 개별 애노테이션 부착**
   - 탈락 사유: 허용 Origin 정책이 여러 컨트롤러에 분산되어 누락이나 환경별 일관성 불일치가 발생하기 쉽습니다.

## 4. 결정 근거 및 트레이드오프
- `SecurityFilterChain`에 `CorsFilter`를 통합하면 `OPTIONS` Preflight 요청이 JWT 인증 필터보다 먼저 처리되어 `200 OK`로 응답되며, `401 Unauthorized` 에러 응답에도 `Access-Control-Allow-Origin` 헤더가 포함되어 프론트엔드가 에러 코드를 읽고 토큰 갱신(`/api/v1/auth/refresh`)을 수행할 수 있습니다.
- `CorsProperties`에서 공백 Origin, 음수·0초 캐시 시간, `allowCredentials: true` + `*` 조합을 기동 시점에 차단하므로 잘못된 운영 설정이 런타임으로 유입되는 위험을 줄입니다.
- 트레이드오프: 프론트엔드 포트나 도메인이 변경될 때 `CORS_ALLOWED_ORIGINS` 환경 변수 또는 프로파일 설정을 갱신해야 합니다.
- 향후 확장: 추후 HttpOnly 쿠키 기반 인증(BFF 등)을 도입하면 별도 ADR로 `allowCredentials: true` 및 CSRF 보호 정책을 함께 확장할 수 있습니다 (**MAY**).
