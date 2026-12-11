# ADR-0008: 회원 소프트 삭제, NULL 비식별화 및 이벤트 기반 탈퇴 처리

- **상태**: 채택됨 (Accepted)
- **날짜**: 2026-12-10

## 1. 배경
회원 도메인에 회원 탈퇴 기능을 추가해야 합니다.
블로그 시스템에서는 향후 게시글과 댓글이 회원 식별자(`members.id`)를 참조할 예정이므로 참조 무결성과 탈퇴 감사 시각을 보존하면서도, 탈퇴한 회원의 개인정보를 제거하고 동일 이메일·닉네임으로 재가입할 수 있어야 합니다.
동시에 비밀번호 변경(`ADR-0007`)과 일관된 본인 확인 보안 수준과 `ADR-0004`의 `auth → member` 단방향 패키지 경계를 유지해야 합니다.

## 2. 채택한 대안
- 시스템은 회원 탈퇴에 소프트 삭제(`MemberStatus.WITHDRAWN` 및 UTC `withdrawnAt` 기록)와 `NULL` 비식별화를 결합하여 적용해야 합니다 (**MUST**).
- 시스템은 회원 탈퇴 시 `members` 테이블의 `email`, `nickname`, `password_hash` 컬럼을 `NULL`로 비식별화하여 개인정보를 제거하고 동일 이메일·닉네임 재가입을 허용해야 합니다 (**MUST**).
- 시스템은 회원 탈퇴 엔드포인트를 `DELETE /api/v1/members/me`로 제공하고 성공 시 HTTP `204 No Content`를 반환해야 합니다 (**MUST**).
- 시스템은 회원 탈퇴 요청 본문에 `currentRawPassword`를 필수로 요구하며, 불일치 시 HTTP `400 Bad Request`(`INVALID_CURRENT_PASSWORD`)로 거절해야 합니다 (**MUST**).
- 시스템은 회원 탈퇴 완료 시 `com.blog.member.application`에서 `MemberWithdrawnEvent(Long memberId)`를 `ApplicationEventPublisher`로 발행하고, `com.blog.auth.application`의 `RefreshTokenRevocationEventListener`가 동일 트랜잭션 안에서 `RefreshTokenRepository.revokeAllByMemberId(memberId)`를 동기 실행해야 합니다 (**MUST**).
- 시스템은 회원 조회, 수정, 탈퇴, 로그인, 리프레시 토큰 재발급 경로에서 모두 활성 회원(`MemberStatus.ACTIVE`)만 유효한 대상으로 처리해야 합니다 (**MUST**).

## 3. 탈락한 대안
1. **하드 삭제 (Hard Delete — `members` 행 물리 삭제)**
   - 탈락 사유: 향후 게시글·댓글이 회원 식별자를 참조할 때 외래 키 참조 무결성을 유지하기 어렵고 탈퇴 시각 감사 이력을 보존할 수 없습니다.
2. **소프트 삭제 + 기존 이메일·닉네임 점유 유지**
   - 탈락 사유: 탈퇴 후에도 개인정보(이메일·닉네임)가 데이터베이스에 잔존하며, 탈퇴한 회원이 동일 이메일·닉네임으로 재가입할 수 없습니다.
3. **소프트 삭제 + 치환 문자열 비식별화 (예: `withdrawn_1@invalid`, `탈퇴회원1`)**
   - 탈락 사유: `Nickname` 도메인 규칙(`R10`, `R11`: 완성형 한글·숫자 2자 이상 20자 이하) 내에서 치환 문자열을 생성하면 실제 신규 회원이 요청하는 닉네임과 우연히 충돌할 위험이 있고, `PasswordHash` 컬럼에도 의미 없는 가짜 문자열을 남겨야 합니다. 반면 `NULL` 비식별화는 `Email`·`Nickname`·`PasswordHash` 값 객체의 도메인 불변식을 전혀 훼손하지 않으며, MySQL과 H2(`MODE=MySQL`)의 `UNIQUE` 제약조건에서 다수의 `NULL` 행 공존을 표준 SQL 규약으로 지원합니다.
4. **현재 비밀번호 검증 생략 (액세스 토큰 단독 탈퇴)**
   - 탈락 사유: 탈취된 액세스 토큰만으로 회원이 영구 탈퇴될 위험이 있으며, 보안 민감 작업인 비밀번호 수정(`ADR-0007`)의 본인 확인 기준과 일관성이 떨어집니다.
5. **`POST /api/v1/members/me/withdraw` 액션 엔드포인트**
   - 탈락 사유: 현재 프로젝트의 회원 리소스 경로(`/api/v1/members/me`)에서 `DELETE` 메서드가 리소스 삭제 의도를 가장 직관적으로 표현하며, Spring MVC와 주요 HTTP 클라이언트에서 `DELETE` 요청 본문 전달을 안정적으로 지원합니다.

## 4. 결정 근거 및 트레이드오프
- `NULL` 비식별화는 개인정보(이메일, 닉네임, 비밀번호 해시)를 즉시 완전히 파기하면서도 `members.id`와 `status`, `withdrawn_at`을 보존해 향후 블로그 콘텐츠 도메인 확장에 대비합니다.
- `MemberWithdrawnEvent`를 `member` 슬라이스에 두고 `auth` 슬라이스가 구독하면 `ADR-0004`의 ArchUnit `NO_PACKAGE_CYCLES` 규칙을 위반하지 않고 탈퇴와 전 기기 리프레시 토큰 폐기를 단일 트랜잭션으로 원자 처리합니다.
- 트레이드오프 1: `ADR-0001`의 Stateless JWT 정책에 따라 탈퇴 직후 아직 만료되지 않은 액세스 토큰은 보안 필터의 서명 검증을 통과할 수 있으나, 모든 보호된 회원 유스케이스가 `MemberStatus.ACTIVE` 기준으로 조회하므로 즉시 `404 MEMBER_NOT_FOUND`로 차단됩니다.
- 트레이드오프 2: 로컬 MySQL 환경(`ddl-auto: update`)에서 기존 `members` 테이블에 데이터가 남아 있는 상태에서 `status` `NOT NULL` 컬럼이 추가되면 기존 행 마이그레이션 또는 로컬 스키마 초기화가 필요할 수 있습니다.
