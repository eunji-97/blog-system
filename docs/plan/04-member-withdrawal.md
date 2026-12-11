# 구현 계획 04 — 회원 탈퇴 (How)

이 문서는 `blog-system` 회원의 탈퇴 기능 구현 순서, 단계별 체크리스트, 단계별 검증 항목을 정의합니다.
모든 용어는 `docs/domain/01-member.md`–`04-member-withdrawal.md`의 보편 언어를 따릅니다.
모든 구현은 `docs/spec/04-member-withdrawal.md`의 인수 조건(`AC47`–`AC57`)과 `docs/adr/0001`–`0008`의 아키텍처 결정을 충족해야 합니다 (**MUST**).

---

## 1. 공통 진행 원칙

- 에이전트는 아래 단계를 한 번에 1개씩 순차적으로 구현해야 합니다 (**MUST**).
- 에이전트는 현재 단계의 검증을 통과하고 사용자 확인을 받기 전에 다음 단계를 시작해서는 안 됩니다 (**MUST NOT**).
- 에이전트는 매 코드 변경 단계마다 Spotless 포맷 적용과 `./gradlew check` 전체 검증을 통과시켜야 합니다 (**MUST**).
- 에이전트는 도메인 또는 서비스 비즈니스 로직을 작성한 단계마다 `./gradlew pitest` 변이 테스트를 실행하여 결함 탐지력을 검증해야 합니다 (**MUST**).
- 에이전트는 매 단계 완료 시 작업 내용과 검증 결과를 `docs/journal/YYYY-MM-DD.md`에 기록해야 합니다 (**MUST**).

---

## 2. 완료된 사전 기반 단계 (Phase 0)

- [x] 회원 프로필 수정 및 이벤트 기반 토큰 폐기 확장(커밋 `ec70725`)을 완료하고 푸시했다.
- [x] 회원 탈퇴 도메인 문서(`docs/domain/04-member-withdrawal.md`), API 명세(`docs/spec/04-member-withdrawal.md`), ADR(`docs/adr/0008-member-soft-delete-anonymization-and-withdrawal.md`), 이 구현 계획서(`docs/plan/04-member-withdrawal.md`)를 작성했다.

---

## 3. 단계별 구현 체크리스트 및 검증 항목

### Phase 1: 회원 탈퇴 도메인 상태·비식별화·저장소·인증 연동 및 이벤트 리스너 구현
- **연관 규칙 및 인수 조건**: `R25`–`R27`, `R29`–`R30`, `AC48`, `AC49`, `AC51`, `AC52`
- **체크리스트**:
  - [x] `com.blog.member.domain` 패키지에 `MemberStatus` 열거형(`ACTIVE`, `WITHDRAWN`)을 추가한다.
  - [x] `MemberErrorCode`에 이미 탈퇴한 회원 상태 전이·변경 시 사용하는 `ALREADY_WITHDRAWN`(`CONFLICT`) 에러 코드를 추가한다.
  - [x] `Member` 엔티티에 `status`(`NOT NULL`), `withdrawnAt`(`NULL` 허용) 필드를 추가하고 `email`, `nickname`, `passwordHash` 컬럼의 `NULL` 허용을 반영한다.
  - [x] `Member` 엔티티에 `isWithdrawn()`과 `withdraw(Instant withdrawnAt)` 도메인 메서드를 추가하고, `withdraw` 호출 시 `withdrawnAt` 필수 검증, 재탈퇴 거절, 상태 `WITHDRAWN` 전이, 개인정보(`email`, `nickname`, `passwordHash`) `null` 비식별화를 수행한다.
  - [x] `Member.changeNickname()`과 `Member.changePassword()`가 이미 탈퇴한 회원에 대해 `ALREADY_WITHDRAWN` 예외를 발생시키도록 방어 로직을 추가한다.
  - [x] `MemberRepository`에 활성 회원 기준 조회 메서드(`findByIdAndStatus`, `findByEmailAndStatus`, `existsByIdAndStatus`)를 추가한다.
  - [x] `com.blog.member.application` 패키지에 `MemberWithdrawnEvent(Long memberId)` 이벤트 레코드를 추가하고, `RefreshTokenRevocationEventListener`에 `MemberWithdrawnEvent` 동기 구독 메서드를 추가한다.
  - [x] `AuthService`의 로그인과 리프레시 토큰 재발급 경로가 활성 회원(`MemberStatus.ACTIVE`)만 허용하도록 갱신한다.
  - [x] `MemberTest`, `MemberRepositoryTest`, `RefreshTokenRevocationEventListenerTest`, `AuthServiceTest`, `AuthRefreshServiceTest` 단위·`@DataJpaTest` 테스트를 작성하고 확장한다.
- **단계 검증 항목**:
  - `Member`의 정상 탈퇴 시 `status == WITHDRAWN`, `withdrawnAt != null`, `email == null`, `nickname == null`, `passwordHash == null`을 검증해야 합니다 (**MUST**).
  - 탈퇴 시각 `null` 입력 거절, 재탈퇴 거절, 탈퇴 회원의 닉네임·비밀번호 수정 거절을 검증해야 합니다 (**MUST**).
  - 2명 이상의 회원이 순차적으로 탈퇴하여 `NULL`로 비식별화된 상태로 DB에 공존하고, 탈퇴한 회원의 기존 이메일과 닉네임으로 신규 회원이 정상 저장됨을 `@DataJpaTest`로 검증해야 합니다 (**MUST**).
  - 탈퇴 회원의 로그인 차단과 활성 회원 미존재 시 리프레시 토큰 재발급 차단, `MemberWithdrawnEvent` 수신 시 전 기기 리프레시 토큰 일괄 폐기, ArchUnit `NO_PACKAGE_CYCLES` 준수를 검증해야 합니다 (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 2: 회원 탈퇴 서비스 유스케이스 및 API 구현 (`DELETE /api/v1/members/me`)
- **연관 규칙 및 인수 조건**: `R25`–`R30`, `AC47`–`AC57`
- **체크리스트**:
  - [x] `MemberService`에 `Clock` 의존성을 주입하고 기존 조회·수정 유스케이스(`findById`, `changeNickname`, `changePassword`)가 활성 회원(`MemberStatus.ACTIVE`)만 조회하도록 통일한다.
  - [x] `MemberService`에 `withdraw(Long memberId, String currentRawPassword)` 유스케이스를 구현한다 (현재 원문 비밀번호 공백 차단, 활성 회원 조회, `PasswordEncoder.matches` 일치 검증, `Member.withdraw(clock.instant())` 실행, `MemberWithdrawnEvent` 발행).
  - [x] `com.blog.member.web.request` 패키지에 `WithdrawMemberRequest` DTO(`@NotBlank`, `toString()` 마스킹)를 추가한다.
  - [x] `MemberController`에 `DELETE /api/v1/members/me`(`204 No Content`) 엔드포인트를 추가한다.
  - [x] `MemberWithdrawalServiceTest` 단위 테스트와 `MemberWithdrawalApiTest` 통합 테스트를 작성하고 기존 테스트의 생성자 인자를 정합성 있게 갱신한다.
- **단계 검증 항목**:
  - 정상 탈퇴(`204 No Content`), DB 상태 `WITHDRAWN`·`withdrawnAt` 기록·개인정보 `NULL` 비식별화, 다중 기기 리프레시 토큰 일괄 폐기(`401`), 탈퇴 후 기존 이메일 로그인 실패(`401`), 탈퇴 후 기존 액세스 토큰으로 `/me`·`/me/nickname`·`/me/password`·`/me` 탈퇴 호출 시 `404 MEMBER_NOT_FOUND` 반환을 검증해야 합니다 (**MUST**).
  - 탈퇴 후 동일 이메일·닉네임 재가입 성공(`201 Created`) 및 2명 이상 순차 탈퇴 공존을 검증해야 합니다 (**MUST**).
  - 현재 비밀번호 불일치(`400 INVALID_CURRENT_PASSWORD` 및 상태·리프레시 토큰 미변경), 공백·누락 입력(`400`), 미인증·무효 토큰(`401`), 미존재 회원(`404`), 원문 비밀번호·해시 비노출 및 `JSESSIONID` 미생성을 검증해야 합니다 (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 3: 회원 탈퇴 포함 전체 E2E 통합 검증 및 마무리
- **연관 인수 조건**: `AC1`–`AC57` 전체
- **체크리스트**:
  - [x] `MemberAuthFlowE2ETest`에 가입 → 다중 기기 로그인(기기 A·B) → 회원 탈퇴(`DELETE /api/v1/members/me`) → 기기 A·B 리프레시 토큰 모두 차단(`401`) → 기존 이메일 로그인 차단(`401`) → 기존 액세스 토큰 보호 API 차단(`404`) → 동일 이메일·닉네임 재가입(`201`) → 신규 회원 로그인(`200`) 및 내 정보 조회(`200`) 전체 E2E 시나리오를 추가한다.
  - [x] 전 구간에서 `Set-Cookie` / `JSESSIONID` 미생성과 원문 비밀번호·해시·토큰 비노출을 검증한다.
  - [x] `docs/domain/04-member-withdrawal.md`, `docs/spec/04-member-withdrawal.md`, `docs/adr/0008-member-soft-delete-anonymization-and-withdrawal.md`, `docs/plan/04-member-withdrawal.md`와 구현 코드 간 불일치가 없는지 대조한다.
  - [x] 구현 완료 후 커밋·PR 전 `/explain-diff` 스킬로 학습용 HTML 문서 생성을 권장한다 (**SHOULD**).
- **단계 검증 항목**:
  - 전체 `./gradlew spotlessApply check pitest` 명령이 오류 0건으로 통과해야 합니다 (**MUST**).
  - ArchUnit 규칙 5건, Checkstyle 경고 0건, PMD 위반 0건, SpotBugs 결함 0건, PITest 변이 탐지 리포트를 확인해야 합니다 (**MUST**).
