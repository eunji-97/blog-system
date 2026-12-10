# 구현 계획 03 — 회원 닉네임 수정 및 비밀번호 수정 (How)

이 문서는 `blog-system` 회원의 닉네임 수정과 비밀번호 수정 기능의 구현 순서, 단계별 체크리스트, 단계별 검증 항목을 정의합니다.
모든 용어는 `docs/domain/01-member.md`–`03-member-profile.md`의 보편 언어를 따릅니다.
모든 구현은 `docs/spec/03-member-profile.md`의 인수 조건(`AC34`–`AC46`)과 `docs/adr/0001`–`0007`의 아키텍처 결정을 충족해야 합니다 (**MUST**).

---

## 1. 공통 진행 원칙

- 에이전트는 아래 단계를 한 번에 1개씩 순차적으로 구현해야 합니다 (**MUST**).
- 에이전트는 현재 단계의 검증을 통과하고 사용자 확인을 받기 전에 다음 단계를 시작해서는 안 됩니다 (**MUST NOT**).
- 에이전트는 매 코드 변경 단계마다 Spotless 포맷 적용과 `./gradlew check` 전체 검증을 통과시켜야 합니다 (**MUST**).
- 에이전트는 도메인 또는 서비스 비즈니스 로직을 작성한 단계마다 `./gradlew pitest` 변이 테스트를 실행하여 결함 탐지력을 검증해야 합니다 (**MUST**).
- 에이전트는 매 단계 완료 시 작업 내용과 검증 결과를 `docs/journal/YYYY-MM-DD.md`에 기록해야 합니다 (**MUST**).

---

## 2. 완료된 사전 기반 단계 (Phase 0)

- [x] 1차 회원·인증 MVP 및 2차 리프레시 토큰 확장(커밋 `3626e92`)을 완료하고 푸시했다.
- [x] 회원 정보 수정 도메인 문서(`docs/domain/03-member-profile.md`), API 명세(`docs/spec/03-member-profile.md`), ADR(`docs/adr/0007-member-profile-update-and-event-revocation.md`), 이 구현 계획서(`docs/plan/03-member-profile.md`)를 작성했다.

---

## 3. 단계별 구현 체크리스트 및 검증 항목

### Phase 1: 닉네임 수정 도메인·서비스·API 구현 (`PATCH /api/v1/members/me/nickname`)
- **연관 규칙 및 인수 조건**: `R10`–`R12`, `R21`, `AC34`–`AC38`, `AC46`
- **체크리스트**:
  - [x] `Member` 엔티티에 `changeNickname(Nickname newNickname)` 도메인 메서드를 추가하고 `null` 입력을 거절한다.
  - [x] `MemberService`에 `changeNickname(Long memberId, String rawNickname)` 유스케이스를 구현한다 (본인 현재 닉네임과 동일하면 DB 중복 조회 없이 멱등 반환, 타인 닉네임 중복 시 `DUPLICATE_NICKNAME` `409` 거절).
  - [x] `com.blog.member.web.request` 패키지에 `ChangeNicknameRequest` DTO(Bean Validation 2차 방어)를 구현하고 `MemberController`에 `PATCH /api/v1/members/me/nickname`(`200 OK`) 엔드포인트를 추가한다.
  - [x] `MemberTest`, `MemberServiceTest` 단위 테스트와 `MemberProfileApiTest` 통합 테스트를 작성한다.
- **단계 검증 항목**:
  - 정상 닉네임 수정(`200 OK` 및 DB 반영), 본인 동일 닉네임 멱등 수정(`200 OK`), 타인 닉네임 중복(`409`), 형식·길이 위반(`400`), 인증 누락·무효(`401`), 미존재 회원(`404`), `JSESSIONID` 미생성을 검증해야 합니다 (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 2: 비밀번호 수정 도메인·이벤트 및 전 기기 리프레시 토큰 일괄 폐기 구현
- **연관 규칙 및 인수 조건**: `R5`–`R9`, `R22`–`R24`, `AC40`
- **체크리스트**:
  - [x] `MemberErrorCode`에 `INVALID_CURRENT_PASSWORD`(`400`), `SAME_AS_CURRENT_PASSWORD`(`400`) 에러 코드를 추가한다.
  - [x] `Member` 엔티티에 `changePassword(PasswordHash newPasswordHash)` 도메인 메서드를 추가하고 `null` 입력을 거절한다.
  - [x] `com.blog.member.application` 패키지에 `MemberPasswordChangedEvent(Long memberId)` 이벤트 레코드를 생성한다.
  - [x] `RefreshTokenRepository`에 `revokeAllByMemberId(Long memberId)` 일괄 폐기 쿼리를 추가한다.
  - [x] `com.blog.auth.application` 패키지에 `RefreshTokenRevocationEventListener`(`@EventListener`)를 구현하여 `MemberPasswordChangedEvent` 수신 시 해당 회원의 모든 리프레시 토큰을 일괄 폐기한다.
  - [x] `MemberTest`, `RefreshTokenRepositoryTest`, `RefreshTokenRevocationEventListenerTest` 단위·`@DataJpaTest` 테스트를 작성한다.
- **단계 검증 항목**:
  - `revokeAllByMemberId`가 대상 회원의 서로 다른 토큰 패밀리(다중 기기) 토큰을 모두 폐기하고 타 회원의 토큰은 유지함을 `@DataJpaTest`로 검증해야 합니다 (**MUST**).
  - `member` → `auth` 순환 의존이 발생하지 않음을 ArchUnit `NO_PACKAGE_CYCLES`로 검증해야 합니다 (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 3: 비밀번호 수정 서비스·API 구현 (`PATCH /api/v1/members/me/password`)
- **연관 규칙 및 인수 조건**: `R5`–`R9`, `R22`–`R24`, `AC39`–`AC46`
- **체크리스트**:
  - [x] `MemberService`에 `changePassword(Long memberId, String currentRawPassword, String newRawPassword)` 유스케이스를 구현한다 (회원 조회, 현재 원문 비밀번호 일치 검증, `RawPassword` 도메인 검증, 동일 비밀번호 재사용 거절, 신규 해시 저장, `MemberPasswordChangedEvent` 발행).
  - [x] `com.blog.member.web.request` 패키지에 `ChangePasswordRequest` DTO(`@NotBlank`, 신규 비밀번호 길이 검증, `toString()` 전체 마스킹)를 구현하고 `MemberController`에 `PATCH /api/v1/members/me/password`(`204 No Content`) 엔드포인트를 추가한다.
  - [x] `MemberServiceTest` 단위 테스트와 `MemberProfileApiTest` 통합 테스트를 확장한다.
- **단계 검증 항목**:
  - 정상 비밀번호 변경(`204 No Content`), 구 비밀번호 로그인 실패(`401`) 및 신 비밀번호 로그인 성공(`200`), 다중 기기 리프레시 토큰 일괄 폐기 확인(`401`), 현재 비밀번호 불일치(`400 INVALID_CURRENT_PASSWORD`), 동일 비밀번호 거절(`400 SAME_AS_CURRENT_PASSWORD`), 신규 비밀번호 정책 위반(`400`), 빈 입력(`400`), 미인증(`401`), 미존재 회원(`404`), 원문·해시 비노출 및 `JSESSIONID` 미생성을 검증해야 합니다 (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 4: 회원 프로필 수정 포함 전체 E2E 통합 검증 및 마무리
- **연관 인수 조건**: `AC1`–`AC46` 전체
- **체크리스트**:
  - [x] `MemberAuthFlowE2ETest`에 가입 → 다중 기기 로그인(기기 A·B) → 닉네임 수정 → 내 정보 조회 확인 → 비밀번호 수정 → 기기 A·B 리프레시 토큰 모두 차단(`401`) → 구 비밀번호 로그인 실패(`401`) → 신 비밀번호 로그인 성공(`200`) 전체 E2E 시나리오를 추가한다.
  - [x] 모든 응답에서 `Set-Cookie` / `JSESSIONID` 미생성과 비밀번호·해시·토큰 비노출을 검증한다.
  - [x] `docs/domain/03-member-profile.md`, `docs/spec/03-member-profile.md`, `docs/adr/0007-member-profile-update-and-event-revocation.md`, `docs/plan/03-member-profile.md`와 구현 코드 간 불일치가 없는지 대조한다.
  - [x] 구현 완료 후 커밋·PR 전 `/explain-diff` 스킬로 학습용 HTML 문서 생성을 권장한다 (**SHOULD**).
- **단계 검증 항목**:
  - 전체 `./gradlew spotlessApply check pitest` 명령이 오류 0건으로 통과해야 합니다 (**MUST**).
  - ArchUnit 규칙 5건, Checkstyle 경고 0건, PMD 위반 0건, SpotBugs 결함 0건, PITest 변이 탐지 리포트를 확인해야 합니다 (**MUST**).
