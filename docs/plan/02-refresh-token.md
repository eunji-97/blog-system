# 구현 계획 02 — 리프레시 토큰 재발급 및 로그아웃 (How)

이 문서는 `blog-system` 리프레시 토큰 확장의 구현 순서, 단계별 체크리스트, 단계별 검증 항목을 정의합니다.
모든 용어는 `docs/domain/01-member.md`와 `docs/domain/02-refresh-token.md`의 보편 언어를 따릅니다.
모든 구현은 `docs/spec/02-refresh-token.md`의 인수 조건(`AC22`–`AC33`)과 `docs/adr/0001`–`0006`의 아키텍처 결정을 충족해야 합니다 (**MUST**).

---

## 1. 공통 진행 원칙

- 에이전트는 아래 단계를 한 번에 1개씩 순차적으로 구현해야 합니다 (**MUST**).
- 에이전트는 현재 단계의 검증을 통과하고 사용자 확인을 받기 전에 다음 단계를 시작해서는 안 됩니다 (**MUST NOT**).
- 에이전트는 매 코드 변경 단계마다 Spotless 포맷 적용과 `./gradlew check` 전체 검증을 통과시켜야 합니다 (**MUST**).
- 에이전트는 도메인 또는 서비스 비즈니스 로직을 작성한 단계마다 `./gradlew pitest` 변이 테스트를 실행하여 결함 탐지력을 검증해야 합니다 (**MUST**).
- 에이전트는 매 단계 완료 시 작업 내용과 검증 결과를 `docs/journal/YYYY-MM-DD.md`에 기록해야 합니다 (**MUST**).

---

## 2. 완료된 사전 기반 단계 (Phase 0)

- [x] 1차 회원 가입·로그인·내 정보 조회 MVP(Phase 1–8) 구현, 검증, 학습용 diff 문서 생성, 커밋 및 푸시를 완료했다.
- [x] 리프레시 토큰 도메인 문서(`docs/domain/02-refresh-token.md`), API 명세(`docs/spec/02-refresh-token.md`), ADR(`docs/adr/0006-refresh-token-rotation-jpa.md`), 이 구현 계획서(`docs/plan/02-refresh-token.md`)를 작성했다.

---

## 3. 단계별 구현 체크리스트 및 검증 항목

### Phase 1: 리프레시 토큰 도메인 모델 및 영속성 계층 구현
- **연관 규칙**: `R14`, `R15`, `R16`, `R17`, `R20`
- **체크리스트**:
  - [x] `com.blog.auth.domain` 패키지에 리프레시 토큰 관련 에러 코드(유효하지 않은 리프레시 토큰, 만료된 리프레시 토큰, 재사용 탐지된 리프레시 토큰)를 `AuthErrorCode`에 추가한다.
  - [x] `com.blog.auth.domain` 패키지에 `RefreshTokenHash` 임베디드 값 객체를 구현하여 64자 소문자 16진수 SHA-256 형식 검증(`R15`)과 `toString()` 마스킹(`R20`)을 강제한다.
  - [x] `com.blog.auth.domain` 패키지에 `RefreshToken` JPA 엔티티를 구현하여 원문 토큰 필드 미보유(`R14`), `token_hash` 고유 제약조건(`R15`), 만료 시각 검증(`R16`), 신규 발급 및 동일 패밀리 회전 팩토리(`R17`), 폐기 상태 전이, `toString()` 해시 제외(`R20`)를 강제한다.
  - [x] `com.blog.auth.infrastructure` 패키지에 `RefreshTokenRepository`를 구현하여 해시 기준 단건 조회와 `tokenFamily` 기준 일괄 폐기 업데이트 메서드를 제공한다.
  - [x] `RefreshTokenHashTest`, `RefreshTokenTest` 단위 테스트와 `RefreshTokenRepositoryTest`(`@DataJpaTest`) 통합 테스트를 작성한다.
- **단계 검증 항목**:
  - 64자 소문자 16진수 경계값(길이 불일치, 대문자·비16진수 문자, 공백)과 `toString()` 마스킹을 단위 테스트로 검증해야 합니다 (**MUST**).
  - 만료 시각이 발급 시각 이하일 때 생성이 거절되고, 동일 해시 중복 저장 시 DB `UNIQUE` 제약조건 예외가 발생함을 검증해야 합니다 (**MUST**).
  - `tokenFamily` 일괄 폐기 메서드가 대상 패밀리의 모든 토큰만 폐기하고 다른 패밀리의 토큰은 유지함을 `@DataJpaTest`로 검증해야 합니다 (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 2: 리프레시 토큰 생성기·해시 생성기 및 설정 프로퍼티 구현
- **연관 규칙**: `R13`, `R15`, `R16`
- **체크리스트**:
  - [x] `application.yml`과 테스트 설정 파일에 리프레시 토큰 기본 만료 시간 1,209,600초(14일) 프로퍼티를 추가한다.
  - [x] `JwtProperties`에 리프레시 토큰 만료 시간 필드를 추가하고 1초 이상 양수 제약을 강제한다.
  - [x] `com.blog.auth.infrastructure` 패키지에 `RefreshTokenGenerator`(`SecureRandom` 32바이트 URL-safe Base64 발급)와 `RefreshTokenHasher`(UTF-8 입력의 SHA-256 64자 소문자 16진수 `RefreshTokenHash` 변환)를 구현한다.
  - [x] `JwtPropertiesTest`, `RefreshTokenGeneratorTest`, `RefreshTokenHasherTest` 단위 테스트를 작성한다.
- **단계 검증 항목**:
  - 생성된 원문 리프레시 토큰이 URL-safe Base64 문자셋과 32바이트(43자) 길이를 만족하며 연속 생성 시 서로 다른 값을 반환함을 검증해야 합니다 (**MUST**).
  - 동일 원문 토큰이 항상 동일한 64자 소문자 16진수 SHA-256 `RefreshTokenHash`로 변환되고, 빈 문자열·`null` 입력은 거부됨을 검증해야 합니다 (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 3: 로그인 확장, 재발급(Rotation·재사용 탐지) 및 로그아웃 서비스 유스케이스 구현
- **연관 규칙 및 인수 조건**: `R13`–`R20`, `AC22`–`AC32`
- **체크리스트**:
  - [x] `LoginResult`에 `refreshToken`과 `refreshTokenExpiresInSeconds` 필드를 추가하고 `toString()`에서 `accessToken`과 `refreshToken` 모두 마스킹한다 (`R20`).
  - [x] `AuthService.login()`을 확장하여 신규 `TokenFamily`의 리프레시 토큰을 생성하고 해시를 저장한 뒤 액세스 토큰과 함께 반환한다 (`AC22`, `AC23`).
  - [x] `AuthService.refresh()`를 구현하여 해시 조회, 미존재 거절(`AC29`), 폐기 토큰 재사용 탐지 시 동일 패밀리 전체 폐기 커밋(`noRollbackFor = AuthException.class`) 후 거절(`AC26`, `AC27`), 만료 검증(`AC28`), 회원 존재 확인, 기존 토큰 폐기 및 동일 패밀리 신규 토큰 회전 발급(`AC24`, `AC25`)을 수행한다.
  - [x] `AuthService.logout()`을 구현하여 해시 조회 후 미존재 토큰은 거절(`AC32`), 유효 또는 이미 폐기된 토큰은 해당 `TokenFamily` 전체를 폐기하여 멱등 처리(`AC30`, `AC31`)한다.
  - [x] `AuthServiceTest` 단위 테스트를 확장하여 로그인 발급, 정상 회전, 폐기 토큰 재사용 탐지, 만료 토큰, 미존재 토큰, 로그아웃 정상·멱등·미존재 경로를 모두 검증한다.
- **단계 검증 항목**:
  - 정상 재발급 시 기존 토큰이 폐기되고 신규 토큰이 동일 `TokenFamily`로 저장되며, 새로운 액세스 토큰이 발급됨을 검증해야 합니다 (**MUST**).
  - 폐기된 토큰 재사용 시 패밀리 전체 폐기가 호출되고 `401` 예외가 발생함을 검증해야 합니다 (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 4: 재발급·로그아웃 웹 API 및 보안 경로 설정 구현
- **연관 인수 조건**: `AC22`–`AC33`
- **체크리스트**:
  - [x] `SecurityConfig`에서 `POST /api/v1/auth/refresh`와 `POST /api/v1/auth/logout`을 `permitAll`로 허용하고 `SessionCreationPolicy.STATELESS` 구성을 유지한다.
  - [x] `LoginResponse`에 `refreshToken`, `refreshTokenExpiresInSeconds` 필드를 추가하고 `toString()`에서 두 토큰 모두 마스킹한다.
  - [x] `com.blog.auth.web.request` 패키지에 재발급 요청 DTO와 로그아웃 요청 DTO(`@NotBlank`, `toString()` 마스킹)를 구현한다.
  - [x] `AuthController`에 `POST /api/v1/auth/refresh`(`200 OK`)와 `POST /api/v1/auth/logout`(`204 No Content`) 엔드포인트를 추가한다.
  - [x] `AuthApiTest`와 `SecurityFilterTest`를 확장하여 모든 신규 API 정상·예외 경로, 트랜잭션 커밋 후 재사용 탐지 패밀리 무효화(`AC27`), `JSESSIONID` 미생성(`AC33`), 토큰 비노출(`R20`)을 검증한다.
- **단계 검증 항목**:
  - 재사용 탐지로 `401`을 반환한 직후 별도 HTTP 요청으로 정상 회전된 최신 리프레시 토큰을 제출했을 때 실제 DB 커밋 상태로 인해 `401`이 반환됨을 통합 테스트로 검증해야 합니다 (`AC27`) (**MUST**).
  - 로그아웃(`204 No Content`) 이후 동일 리프레시 토큰 재발급 거절(`401`), 중복 로그아웃 멱등성(`204`), 빈 요청 거절(`400`), 미존재 토큰 로그아웃 거절(`401`)을 통합 테스트로 검증해야 합니다 (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 5: 전체 리프레시 토큰 수명주기 E2E 통합 검증 및 마무리
- **연관 인수 조건**: `AC1`–`AC33` 전체
- **체크리스트**:
  - [x] `MemberAuthFlowE2ETest`에 가입 → 로그인(액세스+리프레시 발급) → 내 정보 조회 → 토큰 회전 재발급 → 신규 액세스 토큰으로 내 정보 조회 → 이전 리프레시 토큰 재사용 탐지(`401`) → 정상 최신 리프레시 토큰 차단(`401`) → 재로그인 → 로그아웃(`204`) → 로그아웃 후 재발급 차단(`401`) 전체 E2E 시나리오를 검증한다.
  - [x] 모든 응답에서 `Set-Cookie` / `JSESSIONID` 미생성과 원문 비밀번호·해시·토큰 비노출을 검증한다.
  - [x] `docs/domain/02-refresh-token.md`, `docs/spec/02-refresh-token.md`, `docs/adr/0006-refresh-token-rotation-jpa.md`, `docs/plan/02-refresh-token.md`와 구현 코드 간 불일치가 없는지 대조한다.
  - [x] 구현 완료 후 커밋·PR 전 `/explain-diff` 스킬로 학습용 HTML 문서 생성을 권장한다 (**SHOULD**).
- **단계 검증 항목**:
  - 전체 `./gradlew spotlessApply check pitest` 명령이 오류 0건으로 통과해야 합니다 (**MUST**).
  - ArchUnit 규칙 5건, Checkstyle 경고 0건, PMD 위반 0건, SpotBugs 결함 0건, PITest 변이 탐지 리포트를 확인해야 합니다 (**MUST**).
