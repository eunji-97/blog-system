# ADR-0004: 계층 패키지 구조와 ArchUnit·Spotless 자동 검증 게이트 채택

- **상태**: 채택됨 (Accepted)
- **날짜**: 2026-12-09

## 1. 배경
기능이 늘어날수록 도메인 계층이 Spring Web이나 Spring Security에 오염되거나 컨트롤러가 저장소를 직접 호출하는 결합이 발생하기 쉽습니다.
구두 규칙이나 문서만으로는 새 세션과 반복 수정 과정에서 아키텍처 경계와 코드 포맷이 무너지기 쉽습니다.

## 2. 채택한 대안
- 에이전트는 `com.blog` 아래에 도메인 중심 계층 패키지(`domain`, `application`, `web`, `infrastructure`)를 분리하여 배치해야 합니다 (**MUST**).
- 시스템은 ArchUnit(`com.tngtech.archunit:archunit-junit5` `1.5.1`) 테스트(`ArchitectureTest`)로 아래 규칙을 빌드마다 자동 검증해야 합니다 (**MUST**).
  1. `..domain..` 패키지의 `..web..`, `..application..`, `..infrastructure..`, Spring Web, Spring Security 의존 금지
  2. `@RestController`의 `Repository` 직접 의존 금지
  3. `@Autowired` 필드 주입 금지
  4. `System.out` 및 `System.err` 직접 접근 금지
  5. 최상위 패키지 슬라이스 간 순환 의존 금지
- 시스템은 Spotless(`com.diffplug.spotless` `8.12.0`, Google Java Format AOSP 스타일)로 코드 포맷을 `./gradlew check`에서 자동 검사해야 합니다 (**MUST**).

## 3. 탈락한 대안
1. **문서와 수동 코드 리뷰에만 아키텍처 규칙 의존**
   - 탈락 사유: 사람이 매번 모든 import와 의존 방향을 육안으로 확인해야 하므로 위반이 쉽게 누락됩니다.
2. **멀티 모듈 Gradle 분리 (초기 1차 단계)**
   - 탈락 사유: 단일 회원 도메인 1차 MVP에서는 빌드 설정 복잡도가 이익보다 크며, 단일 모듈에서도 ArchUnit으로 패키지 경계를 충분히 강제할 수 있습니다.

## 4. 결정 근거 및 트레이드오프
- `./gradlew check` 단일 명령으로 코드 포맷, 아키텍처 경계, 단위·통합 테스트를 동시에 검증할 수 있어 AI 협업 시 품질 회귀를 즉시 차단합니다.
- 도메인 엔티티는 1차 단계에서 실용성을 위해 `jakarta.persistence` 애노테이션을 허용하되, 추후 영속성 모델 분리가 필요해지면 별도 ADR로 전환할 수 있습니다 (**MAY**).
