# 도메인 문서 04 — 회원 탈퇴 (Member Withdrawal)

이 문서는 `blog-system` 회원 도메인에서 **회원 탈퇴** 기능에 적용되는 보편 언어, 금지어, 비즈니스 불변식(`R25`–`R30`), 그리고 각 규칙을 강제하는 위치를 정의합니다.
기존 회원, 리프레시 토큰, 회원 정보 수정 보편 언어와 규칙(`R1`–`R24`)은 `docs/domain/01-member.md`, `docs/domain/02-refresh-token.md`, `docs/domain/03-member-profile.md`를 그대로 계승합니다.

---

## 1. 추가 보편 언어 및 금지어

에이전트와 개발자는 코드, 테스트, API 명세, 문서 전반에서 아래 표준 용어만 사용해야 합니다 (**MUST**).
에이전트와 개발자는 금지어 열에 나열된 단어를 코드 식별자와 문서 본문에 사용해서는 안 됩니다 (**MUST NOT**).

| 표준 용어 (한글) | 표준 용어 (영문 식별자) | 정의 | 금지어 |
| :--- | :--- | :--- | :--- |
| 회원 상태 | `MemberStatus` | 회원의 활성(`ACTIVE`) 또는 탈퇴(`WITHDRAWN`) 생애주기 상태를 나타내는 열거형 | 계정상태, 삭제여부 (`AccountStatus`, `IsDeleted`) |
| 회원 탈퇴 | `Withdraw` | 활성 회원이 본인 확인을 거쳐 상태를 `WITHDRAWN`으로 전이하고 개인정보를 비식별화하는 행위 | 계정삭제, 유저삭제, 해지 (`DeleteAccount`, `Unregister`) |
| 탈퇴 시각 | `WithdrawnAt` | 회원의 탈퇴가 확정된 UTC 기준 시점(`Instant`) | 삭제일시, 해지일시 (`DeletedAt`) |
| 회원 탈퇴 이벤트 | `MemberWithdrawnEvent` | 회원 탈퇴가 완료되었을 때 인증 슬라이스에 리프레시 토큰 일괄 폐기를 알리는 내부 도메인 이벤트 | 삭제이벤트 (`UserDeletedEvent`, `AccountDeletedEvent`) |

---

## 2. 비즈니스 불변식 (규칙 R25–R30)

### 회원 상태 및 비식별화 (`Member` / `MemberStatus`)
- **R25 (회원 상태 및 탈퇴 시각 불변식)**: 시스템은 활성 상태(`ACTIVE`) 회원의 `withdrawnAt`을 `null`로 유지하고 유효한 `Email`, `Nickname`, `PasswordHash`를 모두 보유하도록 강제해야 합니다 (**MUST**). 시스템은 탈퇴 상태(`WITHDRAWN`) 회원의 `withdrawnAt`을 `null`이 아닌 UTC `Instant` 값으로 기록해야 합니다 (**MUST**).
- **R26 (단방향 상태 전이 및 탈퇴 후 변경 금지)**: 시스템은 활성 상태(`ACTIVE`) 회원만 탈퇴 상태(`WITHDRAWN`)로 전이하도록 허용해야 합니다 (**MUST**). 시스템은 이미 탈퇴 상태(`WITHDRAWN`)인 회원의 재탈퇴, 닉네임 수정, 비밀번호 수정을 허용해서는 안 됩니다 (**MUST NOT**).
- **R27 (탈퇴 시 개인정보 비식별화 및 동일 값 재가입 허용)**: 시스템은 회원 탈퇴 시 해당 회원의 `email`, `nickname`, `passwordHash`를 모두 `null`로 비식별화해야 합니다 (**MUST**). 시스템은 탈퇴한 회원이 기존에 사용하던 이메일과 닉네임으로 신규 회원이 가입하는 요청을 허용해야 합니다 (**MUST**).

### 탈퇴 본인 확인 및 세션·접근 차단
- **R28 (탈퇴 시 현재 원문 비밀번호 검증)**: 시스템은 회원 탈퇴 시 제출된 `CurrentRawPassword`가 회원의 저장된 `PasswordHash`와 일치하는지 `PasswordEncoder.matches`로 검증해야 합니다 (**MUST**). 시스템은 `CurrentRawPassword`가 비어 있거나 일치하지 않으면 회원 상태와 리프레시 토큰을 변경하지 않고 요청을 거절해야 합니다 (**MUST**).
- **R29 (탈퇴 시 전 기기 리프레시 토큰 일괄 폐기)**: 시스템은 회원 탈퇴가 완료되면 동일 트랜잭션 안에서 `MemberWithdrawnEvent`를 발행하여 해당 회원이 보유한 모든 토큰 패밀리의 활성 리프레시 토큰을 일괄 폐기해야 합니다 (**MUST**).
- **R30 (탈퇴 회원의 인증 및 조회 차단)**: 시스템은 탈퇴 상태(`WITHDRAWN`) 회원의 로그인 요청을 거절해야 합니다 (**MUST**). 시스템은 탈퇴 상태(`WITHDRAWN`) 회원의 리프레시 토큰 재발급 요청을 거절해야 합니다 (**MUST**). 시스템은 탈퇴 상태(`WITHDRAWN`) 회원의 내 정보 조회, 닉네임 수정, 비밀번호 수정, 재탈퇴 요청을 활성 회원 미존재(`MEMBER_NOT_FOUND`)로 거절해야 합니다 (**MUST**).

---

## 3. 규칙 강제 위치 (Enforcement Map)

| 규칙 ID | 요약 | 1차 강제 위치 (도메인 / 앱) | 2차 강제 위치 (경계 / DB) | 검증 테스트 위치 |
| :--- | :--- | :--- | :--- | :--- |
| **R25** | 활성/탈퇴 상태별 필드 및 `withdrawnAt` 불변식 | `Member.register()`, `Member.withdraw(Instant)` | DB `members.status` `NOT NULL`, `members.withdrawn_at` `NULL` 허용 | `MemberTest`, `MemberRepositoryTest` |
| **R26** | 단방향 상태 전이 및 탈퇴 후 수정·재탈퇴 금지 | `Member.withdraw()`, `Member.changeNickname()`, `Member.changePassword()`에서 `ALREADY_WITHDRAWN` 검증 | `MemberService`의 활성 회원 전용 조회(`findByIdAndStatus`) | `MemberTest`, `MemberWithdrawalServiceTest`, `MemberWithdrawalApiTest` |
| **R27** | 탈퇴 시 `email`·`nickname`·`passwordHash` `null` 비식별화 및 재가입 허용 | `Member.withdraw()`에서 개인정보 필드 `null` 초기화 | DB `email`·`nickname`·`password_hash` `NULL` 허용 및 `UNIQUE` 다수 `NULL` 공존 | `MemberTest`, `MemberRepositoryTest`, `MemberWithdrawalApiTest`, `MemberAuthFlowE2ETest` |
| **R28** | 탈퇴 시 현재 원문 비밀번호 일치 검증 | `MemberService.withdraw()`에서 공백 검사 및 `PasswordEncoder.matches` 검증 | `WithdrawMemberRequest` `@NotBlank` | `MemberWithdrawalServiceTest`, `MemberWithdrawalApiTest` |
| **R29** | 탈퇴 시 전 기기 리프레시 토큰 일괄 폐기 | `MemberService.withdraw()`의 `MemberWithdrawnEvent` 발행 + `RefreshTokenRevocationEventListener` 동기 처리 | `RefreshTokenRepository.revokeAllByMemberId()` 동일 트랜잭션 커밋 | `RefreshTokenRevocationEventListenerTest`, `MemberWithdrawalApiTest`, `MemberAuthFlowE2ETest` |
| **R30** | 탈퇴 회원의 로그인·재발급·보호 API 차단 | `AuthService`의 `findByEmailAndStatus`·`existsByIdAndStatus` 및 `MemberService`의 `findByIdAndStatus` | `MemberStatus.ACTIVE` 조건 쿼리 및 폐기된 리프레시 토큰 검증 | `AuthServiceTest`, `AuthRefreshServiceTest`, `MemberWithdrawalServiceTest`, `MemberWithdrawalApiTest`, `MemberAuthFlowE2ETest` |
