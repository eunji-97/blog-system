# blog-system Project Harness

이 파일은 `blog-system` 저장소 전용 프로젝트 하네스(실행 가드레일 및 아키텍처 기준)입니다.
전역 규칙(`~/.gemini/GEMINI.md`)과 함께 누적 적용됩니다.

## 1. 기술 스택 및 환경 고정
- 에이전트는 `blog-system` 백엔드를 Java 21 LTS, Gradle `9.5.1` (Groovy DSL), Spring Boot `4.2.0`, Spring Data JPA, Spring Security, JJWT `0.13.0` 기준으로 구현해야 합니다 (**MUST**).
- 에이전트는 Spring Boot 4 모듈 스타터(`spring-boot-starter-webmvc`, `spring-boot-starter-webmvc-test`, `spring-boot-starter-data-jpa-test`, `spring-boot-starter-security-test`)를 사용해야 합니다 (**MUST**).
- 에이전트는 자동화 테스트 환경(`test` 프로파일)에서 H2(`MODE=MySQL`) 구성을 유지해야 합니다 (**MUST**).
- 에이전트는 로컬 실행 환경(`local` 프로파일, `application-local.yml`)에서 Docker MySQL(`ddl-auto: update`) 구성을 유지해야 합니다 (**MUST**).
- 에이전트는 운영 환경(`prod` 프로파일)에서 MySQL(`ddl-auto: validate`) 구성을 유지해야 합니다 (**MUST**).
- 에이전트는 기본 루트 패키지 `com.blog` 아래에 기능을 배치해야 합니다 (**MUST**).

## 2. 검증 게이트 (필수 실행 명령)
- 에이전트는 Java 코드를 수정한 뒤 포맷을 맞추기 위해 아래 명령을 실행해야 합니다 (**MUST**).
  - `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew spotlessApply`
- 에이전트는 모든 구현 단계 완료 전 Spotless, Checkstyle, PMD, SpotBugs, ArchUnit, 단위·통합 테스트를 포함한 아래 전체 검증 명령을 통과시켜야 합니다 (**MUST**).
  - `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew check`
- 에이전트는 도메인 또는 서비스 로직을 구현한 뒤 아래 변이 테스트 명령을 실행하여 테스트의 결함 탐지력을 검증해야 합니다 (**MUST**).
  - `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew pitest`
- 에이전트는 `./gradlew check`가 실패한 상태에서 단계 완료를 보고해서는 안 됩니다 (**MUST NOT**).

## 3. 아키텍처 경계 (ArchUnit 강제 규칙)
모든 규칙은 `src/test/java/com/blog/ArchitectureTest.java`로 자동 검증합니다.
- 에이전트는 `..domain..` 패키지에서 `..web..`, `..application..`, `..infrastructure..`, `org.springframework.web..`, `org.springframework.security..` 클래스를 참조해서는 안 됩니다 (**MUST NOT**).
- 에이전트는 `@RestController` 클래스에서 `Repository`를 직접 주입하거나 호출해서는 안 됩니다 (**MUST NOT**).
- 에이전트는 모든 의존성 주입에 생성자 주입을 사용해야 합니다 (**MUST**).
- 에이전트는 필드 주입(`@Autowired`)을 사용해서는 안 됩니다 (**MUST NOT**).
- 에이전트는 `System.out` 또는 `System.err`를 직접 호출해서는 안 됩니다 (**MUST NOT**).
- 에이전트는 애플리케이션 로그 출력에 SLF4J 로거를 사용해야 합니다 (**MUST**).
- 에이전트는 `com.blog` 하위 최상위 패키지 슬라이스 사이에 순환 의존성을 만들어서는 안 됩니다 (**MUST NOT**).

## 4. JPA 및 보안 가드레일
- 시스템은 `spring.jpa.open-in-view: false` 설정을 유지해야 합니다 (**MUST**).
- 시스템은 HTTP 세션을 생성하지 않는 Stateless JWT 인증 방식을 사용해야 합니다 (**MUST**).
- 시스템은 회원의 비밀번호를 단방향 해시(`PasswordEncoder`)로만 저장해야 합니다 (**MUST**).
- 시스템은 API 응답 본문과 애플리케이션 로그에 비밀번호 평문 또는 비밀번호 해시를 포함해서는 안 됩니다 (**MUST NOT**).
- 에이전트는 JWT 서명 키와 데이터베이스 비밀번호를 소스 코드에 하드코딩해서는 안 됩니다 (**MUST NOT**).
- 에이전트는 JWT 서명 키와 데이터베이스 비밀번호를 환경 변수 또는 설정 프로퍼티로 주입해야 합니다 (**MUST**).

## 5. 테스트 및 인지 부채 해소 규칙
- 에이전트는 도메인 모델, 서비스 유스케이스, 컨트롤러 API를 구현할 때마다 정상 경로와 예외 경로를 검증하는 자동화 테스트를 함께 작성해야 합니다 (**MUST**).
- 에이전트는 모든 단계에서 `docs/domain/`, `docs/spec/`, `docs/adr/`, `docs/plan/`, `docs/journal/` 문서와 코드의 일관성을 유지해야 합니다 (**MUST**).
- 에이전트는 기능 단위의 구현이 완료된 뒤 PR 또는 머지 전에 `/explain-diff` 스킬을 사용하여 학습용 HTML 문서 생성을 권장합니다 (**SHOULD**).
