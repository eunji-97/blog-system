# ADR-0007: 회원 프로필 수정 엔드포인트 분리 및 도메인 이벤트 기반 리프레시 토큰 일괄 폐기

- **상태**: 채택됨 (Accepted)
- **날짜**: 2026-12-10

## 1. 배경
회원 도메인에 닉네임 수정과 비밀번호 수정 기능을 추가해야 합니다.
비밀번호 수정은 현재 비밀번호 검증과 전 기기 리프레시 토큰 일괄 폐기라는 보안 요구사항을 동반하며, 동시에 `ADR-0004`의 ArchUnit 규칙(`NO_PACKAGE_CYCLES`, `auth → member` 단방향 의존)을 위반하지 않고 두 슬라이스 간 트랜잭션 일관성을 보장해야 합니다.

## 2. 채택한 대안
- 시스템은 닉네임 수정(`PATCH /api/v1/members/me/nickname`)과 비밀번호 수정(`PATCH /api/v1/members/me/password`)을 별도 엔드포인트로 분리해야 합니다 (**MUST**).
- 시스템은 비밀번호 수정 시 `currentRawPassword`가 저장된 `PasswordHash`와 일치하지 않으면 HTTP `400 Bad Request`(`INVALID_CURRENT_PASSWORD`)를 반환해야 합니다 (**MUST**).
- 시스템은 비밀번호 수정 시 `newRawPassword`가 현재 비밀번호와 동일하면 HTTP `400 Bad Request`(`SAME_AS_CURRENT_PASSWORD`)를 반환해야 합니다 (**MUST**).
- 시스템은 비밀번호 수정 완료 시 `com.blog.member.application`에서 `MemberPasswordChangedEvent(Long memberId)`를 `ApplicationEventPublisher`로 발행하고, `com.blog.auth.application`의 `@EventListener`가 동일 트랜잭션 안에서 `RefreshTokenRepository.revokeAllByMemberId(memberId)`를 동기 실행해야 합니다 (**MUST**).
- 시스템은 닉네임 수정 시 회원의 현재 닉네임과 동일한 값이 제출되면 변경 없이 HTTP `200 OK`를 멱등하게 반환해야 합니다 (**MUST**).

## 3. 탈락한 대안
1. **`PATCH /api/v1/members/me` 단일 엔드포인트 통합**
   - 탈락 사유: 일반 프로필 변경(닉네임)과 보안 민감 변경(비밀번호 + 전 기기 세션 폐기)의 요청 검증 규칙, 응답 형태(`200 OK` vs `204 No Content`), 감사 추적 성격이 달라 단일 DTO로 묶으면 조건 분기가 복잡해집니다.
2. **`MemberService`에서 `RefreshTokenRepository` 직접 주입**
   - 탈락 사유: `com.blog.auth`가 이미 `com.blog.member`에 의존하고 있으므로 `member`가 `auth`를 역참조하면 양방향 순환 의존이 발생해 ArchUnit `NO_PACKAGE_CYCLES` 검증에 실패합니다.
3. **현재 비밀번호 불일치 시 HTTP `401 Unauthorized` 반환**
   - 탈락 사유: 인증된 엔드포인트에서 `401 Unauthorized`는 액세스 토큰 만료·무효를 의미하므로, 프론트엔드 인증 인터셉터가 잘못된 현재 비밀번호 입력을 토큰 만료로 오인하여 불필요한 토큰 재발급이나 강제 로그아웃을 유발할 수 있습니다.
4. **비동기(`@Async`) 또는 `AFTER_COMMIT` 이벤트로 리프레시 토큰 폐기**
   - 탈락 사유: 비밀번호 변경 커밋 후 비동기 폐기가 실패하면 기존 탈취 토큰이 활성 상태로 남을 위험이 있습니다. 동기 `@EventListener`를 동일 트랜잭션 안에서 실행하면 비밀번호 변경과 리프레시 토큰 일괄 폐기가 원자적으로 커밋됩니다.

## 4. 결정 근거 및 트레이드오프
- `MemberPasswordChangedEvent`를 `member` 슬라이스에 두고 `auth` 슬라이스가 구독하면 `auth → member` 단방향 의존을 완벽히 유지하면서 두 슬라이스의 결합도를 낮춥니다.
- 동일 트랜잭션 동기 실행으로 비밀번호 변경과 전 기기 리프레시 토큰 폐기의 원자성을 보장합니다.
- 트레이드오프: 향후 `member`와 `auth`가 별도 마이크로서비스로 분리되면 동기 Spring 이벤트 대신 Transactional Outbox 패턴으로 전환해야 합니다 (**MAY**).
