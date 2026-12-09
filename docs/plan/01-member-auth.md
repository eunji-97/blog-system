# 구현 계획 01 — 회원 가입 및 JWT 인증 (How)

이 문서는 `blog-system` 회원 도메인의 구현 순서, 단계별 체크리스트, 단계별 검증 항목을 정의합니다.
모든 용어는 `docs/domain/01-member.md`의 보편 언어를 따릅니다.
모든 구현은 `docs/spec/01-member-auth.md`의 인수 조건(`AC1`–`AC21`)과 `docs/adr/0001`–`0005`의 아키텍처 결정을 충족해야 합니다 (**MUST**).

---

## 1. 공통 진행 원칙

- 에이전트는 아래 단계를 한 번에 1개씩 순차적으로 구현해야 합니다 (**MUST**).
- 에이전트는 현재 단계의 검증을 통과하고 리뷰어 확인을 받기 전에 다음 단계를 시작해서는 안 됩니다 (**MUST NOT**).
- 에이전트는 매 코드 변경 단계마다 Spotless 포맷 적용과 `./gradlew check` 전체 검증을 통과시켜야 합니다 (**MUST**).
- 에이전트는 도메인 모델 또는 서비스 비즈니스 로직을 작성한 단계마다 `./gradlew pitest` 변이 테스트를 실행하여 결함 탐지력을 검증해야 합니다 (**MUST**).
- 에이전트는 매 단계 완료 시 작업 내용과 검증 결과를 `docs/journal/YYYY-MM-DD.md`에 기록해야 합니다 (**MUST**).

---

## 2. 완료된 사전 기반 단계 (Phase 0)

- [x] 프로젝트 디렉터리, Git 저장소, 5개 문서 디렉터리(`domain`, `spec`, `adr`, `plan`, `journal`)를 초기화했다.
- [x] Spring Boot `4.2.0`, Java 21 LTS, Gradle `9.5.1`, H2·MySQL 프로파일 구성을 포함한 실행 뼈대를 생성했다.
- [x] Spotless, Checkstyle, PMD, SpotBugs, ArchUnit(`ArchitectureTest`), PITest 6종 품질 하네스를 구성하고 검증했다.
- [x] 회원 도메인 문서(`docs/domain/01-member.md`), API 명세(`docs/spec/01-member-auth.md`), ADR 5건(`docs/adr/0001`–`0005`)을 작성했다.
- [x] 이 구현 계획서(`docs/plan/01-member-auth.md`)를 작성했다.

---

## 3. 단계별 구현 체크리스트 및 검증 항목

### Phase 1: 도메인 값 객체 구현 (`Email`, `RawPassword`, `PasswordHash`, `Nickname`)
- **연관 규칙**: `R1`, `R2`, `R3`, `R5`, `R6`, `R8`, `R10`, `R11`
- **체크리스트**:
  - [x] `com.blog.member.domain` 패키지에 도메인 검증 실패 예외 클래스를 생성한다.
  - [x] `Email` 값 객체를 구현하여 형식 검사(`R1`), 254자 이하 제한(`R2`), 앞뒤 공백 제거 및 소문자 정규화(`R3`)를 생성 시점에 강제한다.
  - [x] `RawPassword` 값 객체를 구현하여 8자 이상 72자 이하 길이 제한(`R5`)과 영문 대문자·영문 소문자·숫자·특수문자 각 최소 1자 포함 규칙(`R6`)을 생성 시점에 강제한다.
  - [x] `PasswordHash` 값 객체를 구현하여 비어 있지 않은 해시 문자열만 허용(`R8`)하고 `toString()`에서 해시 원문을 마스킹하여 노출을 차단(`R9`)한다.
  - [x] `Nickname` 값 객체를 구현하여 완성형 한글(`가`-`힣`)과 숫자(`0`-`9`) 문자 제한(`R10`)과 2자 이상 20자 이하 길이 제한(`R11`)을 생성 시점에 강제한다.
  - [x] `EmailTest`, `RawPasswordTest`, `PasswordHashTest`, `NicknameTest` 단위 테스트를 작성한다.
- **단계 검증 항목**:
  - 정상 입력과 모든 경계값(최소 길이 미만, 최대 길이 초과, 대소문자·공백 정규화, 문자 조합 누락, 한글 단독 자모·영문·특수문자 포함 닉네임)을 단위 테스트로 검증해야 합니다 (**MUST**).
  - `./gradlew spotlessApply check` 명령이 오류 0건으로 통과해야 합니다 (**MUST**).
  - `./gradlew pitest` 명령이 도메인 값 객체 분기 조건의 변이를 탐지하고 통과해야 합니다 (**MUST**).

### Phase 2: 회원 엔티티 및 영속성 계층 구현 (`Member`, `MemberRepository`)
- **연관 규칙**: `R4`, `R7`, `R8`, `R9`, `R12`
- **체크리스트**:
  - [x] `com.blog.member.domain` 패키지에 `Member` JPA 엔티티를 구현한다.
  - [x] `Member` 엔티티가 원문 비밀번호 필드를 보유하지 않고 `PasswordHash`만 수신하도록 구성한다 (`R7`).
  - [x] `members` 테이블의 `email` 컬럼(`VARCHAR(254)`)과 `nickname` 컬럼(`VARCHAR(20)`)에 `NOT NULL`과 `UNIQUE` 제약조건을 정의한다 (`R4`, `R12`).
  - [x] `Member.toString()` 출력에서 비밀번호 해시를 제외한다 (`R9`).
  - [x] `com.blog.member.domain` 또는 `com.blog.member.infrastructure` 계층에 `MemberRepository`를 구현하고 `existsByEmail`, `existsByNickname`, `findByEmail` 조회 메서드를 제공한다.
  - [x] `MemberTest` 단위 테스트를 작성한다.
  - [x] `MemberRepositoryTest`(`@DataJpaTest`) 통합 테스트를 작성한다.
- **단계 검증 항목**:
  - 정상 회원 저장 및 정규화된 이메일 기준 조회가 통과해야 합니다 (**MUST**).
  - 동일 이메일 중복 저장과 동일 닉네임 중복 저장 시 데이터베이스 `UNIQUE` 제약조건 위반 예외가 발생함을 테스트로 검증해야 합니다 (**MUST**).
  - `Member.toString()` 결과에 비밀번호 해시 문자열이 포함되지 않음을 테스트로 검증해야 합니다 (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 3: 공통 오류 응답 및 전역 예외 처리기 구현
- **연관 인수 조건**: `AC5`, `AC6`, `AC7`, `AC8`, `AC9`, `AC10`, `AC15`, `AC21`
- **체크리스트**:
  - [x] `com.blog.common.exception` 패키지에 도메인 검증 실패(`400`), 중복 충돌(`409`), 인증 실패(`401`), 리소스 미존재(`404`) 공통 예외 체계를 정의한다 (도메인 계층이 웹 계층에 의존하지 않도록 분리).
  - [x] `com.blog.common.web` 패키지에 표준 오류 응답 레코드(`code`, `message`, `timestamp`)를 구현한다 (`AC21`).
  - [x] `com.blog.common.web` 패키지에 `@RestControllerAdvice` 기반 전역 예외 처리기를 구현하여 Bean Validation 실패, 공통 예외, 데이터 무결성 위반(`UNIQUE` 충돌)을 표준 오류 응답으로 변환한다.
  - [x] 전역 예외 처리기의 상태 코드와 응답 필드(`code`, `message`, `timestamp`)를 검증하는 테스트를 작성한다.
- **단계 검증 항목**:
  - 모든 오류 응답 JSON에 `code`, `message`, `timestamp` 3개 필드가 포함됨을 검증해야 합니다 (**MUST**).
  - 오류 응답 본문에 원문 비밀번호, 비밀번호 해시, 내부 스택 트레이스가 노출되지 않음을 검증해야 합니다 (**MUST**).
  - `./gradlew spotlessApply check` 명령이 통과해야 합니다 (**MUST**).

### Phase 4: JWT 토큰 제공자 및 Spring Security Stateless 설정 구현
- **연관 인수 조건**: `AC11`, `AC17`, `AC18`, `AC20`
- **체크리스트**:
  - [x] `application.yml`에 JWT 서명 키 환경 변수 바인딩과 기본 만료 시간 1,800초 설정을 추가한다 (소스 코드 하드코딩 금지).
  - [x] `com.blog.auth.infrastructure` 패키지에 `JwtProperties`와 `JwtTokenProvider`(HMAC-SHA256 발급, 서명 검증, 만료 검증, 회원 식별자 추출)를 구현한다.
  - [x] `JwtPropertiesTest`와 `JwtTokenProviderTest` 단위 테스트를 작성한다.
  - [x] `com.blog.auth.infrastructure` 패키지에 `BCryptPasswordEncoder` 빈을 구성한다.
  - [x] `JwtAuthenticationFilter`를 구현하여 `Authorization: Bearer <AccessToken>` 헤더를 검증하고 유효한 경우에만 `SecurityContext`에 인증 주체를 설정한다.
  - [x] `SecurityConfig`를 구현하여 `SessionCreationPolicy.STATELESS` 적용, CSRF 비활성화, 공개 경로(`POST /api/v1/members`, `POST /api/v1/auth/login`) 허용, 보호 경로(`GET /api/v1/members/me`) 인증 필수를 구성한다.
  - [x] 인증 실패 진입점(`AuthenticationEntryPoint`)이 표준 오류 JSON(`401 Unauthorized`)을 반환하도록 연결한다 (`AC17`, `AC18`, `AC21`).
  - [x] 보안 필터 테스트를 작성한다.
- **단계 검증 항목**:
  - 유효한 액세스 토큰 발급 및 회원 식별자 복원이 통과해야 합니다 (**MUST**).
  - 서명이 변조된 토큰, 형식이 손상된 토큰, 만료된 토큰을 거절함을 테스트로 검증해야 합니다 (**MUST**).
  - 보호 경로 요청 시 `JSESSIONID` 쿠키가 생성되지 않고 `401 Unauthorized` 표준 JSON을 반환함을 검증해야 합니다 (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 5: 회원 가입 유스케이스 및 API 구현 (`POST /api/v1/members`)
- **연관 규칙 및 인수 조건**: `R1`–`R12`, `AC1`–`AC10`, `AC20`, `AC21`
- **체크리스트**:
  - [x] `com.blog.member.application` 패키지에 회원 가입 서비스 유스케이스를 구현한다.
  - [x] 가입 서비스에서 값 객체 생성, 이메일·닉네임 중복 사전 검증, `PasswordEncoder.encode` 단방향 해시 변환, `Member` 저장을 순서대로 수행한다.
  - [x] `com.blog.member.web` 패키지에 가입 요청 DTO(Bean Validation 2차 방어), 가입 응답 DTO(`id`, `email`, `nickname`), `MemberController`를 구현한다.
  - [x] `MemberServiceTest` 단위 테스트와 `MemberApiTest` 통합 테스트를 작성한다.
- **단계 검증 항목**:
  - 정상 가입 시 HTTP `201 Created`와 정규화된 `email`, `id`, `nickname`을 반환하고 DB에 `PasswordHash`가 저장됨을 검증해야 합니다 (`AC1`, `AC2`, `AC4`) (**MUST**).
  - 응답 본문에 원문 비밀번호와 비밀번호 해시가 포함되지 않음을 검증해야 합니다 (`AC3`) (**MUST**).
  - 대소문자·공백 차이 포함 중복 이메일과 중복 닉네임 요청 시 HTTP `409 Conflict`를 반환함을 검증해야 합니다 (`AC5`, `AC6`) (**MUST**).
  - 이메일 형식·길이 위반, 원문 비밀번호 길이·문자 조합 위반, 닉네임 허용 문자·길이 위반 시 HTTP `400 Bad Request`를 반환함을 검증해야 합니다 (`AC7`–`AC10`) (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 6: 회원 로그인 유스케이스 및 API 구현 (`POST /api/v1/auth/login`)
- **연관 규칙 및 인수 조건**: `R3`, `R8`, `R9`, `AC11`–`AC15`, `AC20`, `AC21`
- **체크리스트**:
  - [ ] `com.blog.auth.application` 패키지에 로그인 서비스 유스케이스를 구현한다.
  - [ ] 로그인 서비스에서 이메일 정규화 조회(`R3`), `PasswordEncoder.matches` 검증, `JwtTokenProvider` 액세스 토큰 발급을 수행한다.
  - [ ] 이메일 미존재 실패와 비밀번호 불일치 실패가 동일한 예외·에러 코드·에러 메시지를 반환하도록 구현한다 (`AC15`).
  - [ ] `com.blog.auth.web` 패키지에 로그인 요청 DTO, 로그인 응답 DTO(`accessToken`, `tokenType`, `expiresInSeconds`), `AuthController`를 구현한다.
  - [ ] `AuthServiceTest` 단위 테스트와 `AuthApiTest` 통합 테스트를 작성한다.
- **단계 검증 항목**:
  - 정상 로그인(대문자·공백 포함 이메일 포함) 시 HTTP `200 OK`와 `accessToken`, `tokenType`(`Bearer`), `expiresInSeconds`(1,800초)를 반환함을 검증해야 합니다 (`AC11`, `AC12`) (**MUST**).
  - 미등록 이메일과 불일치 원문 비밀번호 요청 모두 HTTP `401 Unauthorized`와 동일한 `code`·`message`를 반환함을 검증해야 합니다 (`AC13`–`AC15`) (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 7: 내 정보 조회 유스케이스 및 API 구현 (`GET /api/v1/members/me`)
- **연관 규칙 및 인수 조건**: `R9`, `AC16`–`AC21`
- **체크리스트**:
  - [ ] 인증된 회원 식별자(`memberId`)를 조회하는 서비스 유스케이스를 구현한다.
  - [ ] `MemberController`에 `GET /api/v1/members/me` 엔드포인트를 구현하여 `id`, `email`, `nickname`을 반환한다 (`AC16`, `AC19`).
  - [ ] 내 정보 조회 서비스 단위 테스트와 API 통합 테스트를 작성한다.
- **단계 검증 항목**:
  - 유효한 `Authorization: Bearer <AccessToken>` 헤더 요청 시 HTTP `200 OK`와 인증된 회원의 `id`, `email`, `nickname`을 반환하고 비밀번호·해시를 미포함함을 검증해야 합니다 (`AC16`, `AC19`) (**MUST**).
  - `Authorization` 헤더 누락, 잘못된 헤더 접두사, 서명 변조 토큰, 만료 토큰 요청 시 HTTP `401 Unauthorized`를 반환함을 검증해야 합니다 (`AC17`, `AC18`) (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 8: 전체 인증 흐름 E2E 통합 검증 및 마무리
- **연관 인수 조건**: `AC1`–`AC21` 전체
- **체크리스트**:
  - [ ] 회원 가입 → 로그인 → 발급된 액세스 토큰으로 내 정보 조회까지 이어지는 E2E 통합 테스트를 작성한다.
  - [ ] 전체 흐름의 모든 응답에서 `Set-Cookie` 헤더에 `JSESSIONID`가 생성되지 않음을 검증한다 (`AC20`).
  - [ ] `docs/domain/01-member.md`, `docs/spec/01-member-auth.md`, `docs/adr/0001`–`0005`, `docs/plan/01-member-auth.md`와 구현 코드 간 불일치가 없는지 대조한다.
  - [ ] 기능 단위 구현 완료 후 PR 또는 머지 전 `/explain-diff` 스킬로 학습용 HTML 문서 생성을 권장한다 (**SHOULD**).
- **단계 검증 항목**:
  - E2E 통합 테스트를 포함한 전체 `./gradlew spotlessApply check pitest` 명령이 오류 0건으로 통과해야 합니다 (**MUST**).
  - ArchUnit 규칙 5건, Checkstyle 경고 0건, PMD 위반 0건, SpotBugs 결함 0건, PITest 변이 테스트 리포트를 확인해야 합니다 (**MUST**).
