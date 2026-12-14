# 구현 계획 07 — 블로그 댓글 및 대댓글 (How)

이 문서는 `blog-system`의 게시물 댓글·1뎁스 대댓글 작성, 목록 조회(작성자 닉네임·프로필 이미지 URL 포함), 수정, 삭제(부모 삭제 시 대댓글 일괄 삭제) 기능의 구현 순서, 단계별 체크리스트, 단계별 검증 항목을 정의합니다.
모든 용어는 `docs/domain/01-member.md`–`07-comment.md`의 보편 언어를 따릅니다.
모든 구현은 `docs/spec/07-comment.md`의 인수 조건(`AC94`–`AC108`)과 `docs/adr/0001`–`0011`의 아키텍처 결정을 충족해야 합니다 (**MUST**).

---

## 1. 공통 진행 원칙

- 에이전트는 아래 단계를 한 번에 1개씩 순차적으로 구현해야 합니다 (**MUST**).
- 에이전트는 현재 단계의 검증을 통과하고 사용자 확인을 받기 전에 다음 단계를 시작해서는 안 됩니다 (**MUST NOT**).
- 에이전트는 매 코드 변경 단계마다 Spotless 포맷 적용과 `./gradlew check` 전체 검증을 통과시켜야 합니다 (**MUST**).
- 에이전트는 도메인 또는 서비스 비즈니스 로직을 작성한 단계마다 `./gradlew pitest` 변이 테스트를 실행하여 결함 탐지력을 검증해야 합니다 (**MUST**).
- 에이전트는 매 단계 완료 시 작업 내용과 검증 결과를 `docs/journal/YYYY-MM-DD.md`에 기록해야 합니다 (**MUST**).

---

## 2. 완료된 사전 기반 단계 (Phase 0)

- [x] 회원 프로필 이미지 기능 및 학습용 문서(커밋 `a976fbf`)를 완료하고 푸시했다.
- [x] 댓글 삭제 권한(댓글 작성자 본인만)과 댓글 목록 정렬(부모 기준 페이징 + `replies` 중첩, 등록순 오름차순) 요구사항을 확정했다.
- [x] 댓글 도메인 문서(`docs/domain/07-comment.md`), API 명세(`docs/spec/07-comment.md`), ADR(`docs/adr/0011-comment-slice-single-table-depth1-soft-delete-and-batch-read.md`), 이 구현 계획서(`docs/plan/07-comment.md`)를 작성했다.

---

## 3. 단계별 구현 체크리스트 및 검증 항목

### Phase 1: 댓글 도메인 모델, 리포지토리 및 게시물 삭제 이벤트 연동 구현
- **연관 규칙 및 인수 조건**: `R48`, `R50`–`R53`, `AC105`–`AC107`
- **체크리스트**:
  - [x] `com.blog.comment.domain` 패키지에 `CommentContent`(트리밍 후 1~1,000자 값 객체), `CommentStatus`(`ACTIVE`, `DELETED`), `CommentErrorCode`, `CommentDomainException`, `Comment`(부모 댓글·1뎁스 대댓글 생성 팩토리, 소유권·소속 게시물·1뎁스 검증, 수정, 소프트 삭제, 복합 인덱스 2종)를 구현한다.
  - [x] `com.blog.comment.infrastructure` 패키지에 `CommentRepository`(활성 단건 조회, 활성 부모 댓글 페이지 조회, 활성 대댓글 `IN` 배치 조회, 부모 댓글 기준 하위 대댓글 일괄 소프트 삭제, 게시물 기준 소속 댓글 일괄 소프트 삭제)를 구현한다.
  - [x] `com.blog.post.application` 패키지에 `PostDeletedEvent`를 추가하고 `PostService.delete()`에서 게시물 소프트 삭제 시 이벤트를 발행한다.
  - [x] `com.blog.comment.application` 패키지에 `CommentPostEventListener`를 구현하여 `PostDeletedEvent` 수신 시 같은 트랜잭션에서 소속 `ACTIVE` 댓글·대댓글을 일괄 소프트 삭제한다.
  - [x] `CommentContentTest`, `CommentTest`, `CommentRepositoryTest`, `CommentPostEventListenerTest` 단위·JPA 테스트를 작성하고 기존 `PostMutationServiceTest`를 정합성 있게 갱신한다.
- **단계 검증 항목**:
  - `CommentContent`의 공백 트리밍, 1자/1,000자 통과, 빈 문자열·공백·1,001자 거절을 검증해야 합니다 (**MUST**).
  - `Comment`의 부모 댓글·대댓글 생성, 2뎁스 시도 거절(`COMMENT_DEPTH_EXCEEDED`), 타 게시물 부모 거절, 수정·소프트 삭제·이미 삭제된 댓글 재수정/재삭제 거절을 검증해야 합니다 (**MUST**).
  - `CommentRepository`의 부모 페이징(등록순), 대댓글 배치 조회(등록순), 부모 삭제 시 대댓글 일괄 소프트 삭제, 게시물 삭제 시 소속 댓글 일괄 소프트 삭제를 검증해야 합니다 (**MUST**).
  - `PostService.delete()` 호출 시 `PostDeletedEvent` 발행과 `CommentPostEventListener` 연동을 검증해야 합니다 (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 2: 댓글·대댓글 작성 및 목록 조회 서비스·API 구현
- **연관 규칙 및 인수 조건**: `R48`–`R50`, `R54`, `R55`, `AC94`–`AC102`, `AC108`
- **체크리스트**:
  - [x] `SecurityConfig`에서 `GET /api/v1/posts/*/comments`를 비인증 공개 조회(`permitAll`)로 허용한다.
  - [x] `com.blog.comment.application` 패키지에 `CommentResult`, `CommentThreadResult`, 공통 `PageResult<T>`, `CommentService`의 댓글·대댓글 작성(`create`) 및 게시물 댓글 목록 조회(`findByPost`) 유스케이스를 구현한다.
  - [x] `CommentService.findByPost`에서 부모 댓글 페이지 조회 → 대댓글 `IN` 배치 조회 → `MemberRepository.findAllById()` 작성자 배치 조회로 N+1을 방지하고 `authorNickname`과 `authorProfileImageUrl`(미등록·탈퇴 회원 `null`, 탈퇴 회원 닉네임 `"탈퇴한 회원"`)을 해석한다.
  - [x] `com.blog.comment.web` 패키지에 `CommentCreateRequest`, `CommentResponse`, `CommentThreadResponse`, 공통 `PageResponse<T>`, `CommentController`(`POST /posts/{postId}/comments`, `GET /posts/{postId}/comments`)를 구현한다.
  - [x] `CommentServiceTest`, `CommentCreateAndReadApiTest`, `SecurityFilterTest` 테스트를 작성한다.
- **단계 검증 항목**:
  - 부모 댓글 작성(`201`), 1뎁스 대댓글 작성(`201`), 2뎁스 대댓글 거절(`400 COMMENT_DEPTH_EXCEEDED`), 미존재·삭제·타 게시물 부모 댓글 거절(`404`), 미존재·삭제·타인 비공개 게시물 거절(`404`), 본문 검증(`400`), 미인증(`401`), 탈퇴 회원(`404`)을 검증해야 합니다 (**MUST**).
  - 공개 게시물 비인증 댓글 목록 조회(`200`), 부모·대댓글 등록순 정렬, 페이징 및 경계 오류(`400`), 비공개 게시물 본인 조회(`200`) 및 타인·비인증 거절(`404`), 작성자 프로필 이미지 URL·미등록 `null`·탈퇴 회원 마스킹, 민감 정보 비노출 및 무세션을 검증해야 합니다 (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 3: 댓글·대댓글 수정 및 삭제(부모 삭제 시 대댓글 일괄 삭제) 서비스·API 구현
- **연관 규칙 및 인수 조건**: `R48`, `R51`, `R52`, `R55`, `AC103`–`AC106`, `AC108`
- **체크리스트**:
  - [x] `CommentService`에 댓글·대댓글 수정(`update`)과 삭제(`delete`) 유스케이스를 구현한다.
  - [x] `CommentService.delete`에서 삭제 대상이 부모 댓글이면 같은 트랜잭션 안에서 해당 부모 댓글의 소프트 삭제와 하위 `ACTIVE` 대댓글 일괄 소프트 삭제를 함께 수행한다.
  - [x] `com.blog.comment.web` 패키지에 `CommentUpdateRequest`를 추가하고 `CommentController`에 `PATCH /comments/{commentId}`(`200 OK`)와 `DELETE /comments/{commentId}`(`204 No Content`) 엔드포인트를 추가한다.
  - [x] `CommentMutationServiceTest`, `CommentMutationApiTest` 테스트를 작성한다.
- **단계 검증 항목**:
  - 댓글·대댓글 수정 성공(`200`, `updatedAt` 갱신, 작성자 닉네임·프로필 이미지 URL 유지), 타인 수정 거절(`403`), 삭제·미존재 수정 거절(`404`), 본문 오류(`400`), 미인증(`401`), 탈퇴 회원(`404`)을 검증해야 합니다 (**MUST**).
  - 대댓글 단독 삭제 시 부모·형제 대댓글 유지(`204`), 부모 댓글 삭제 시 하위 대댓글 일괄 소프트 삭제(`204`, 목록에서 모두 제외, 하위 대댓글 수정·삭제 시도 `404`), 타인 삭제 거절(`403`), 삭제·미존재 삭제 거절(`404`), 무세션을 검증해야 합니다 (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 4: 댓글·대댓글·프로필 이미지·탈퇴·게시물 삭제 연계 전체 E2E 통합 검증 및 마무리
- **연관 인수 조건**: `AC1`–`AC108` 전체
- **체크리스트**:
  - [x] `CommentFlowE2ETest`에 회원 A(프로필 이미지 등록)·회원 B(프로필 이미지 미등록) 가입·로그인 → 회원 A 게시물 작성 → 회원 A 부모 댓글 작성 → 회원 B 대댓글 작성 → 2뎁스 대댓글 시도 `400` 확인 → 비인증 댓글 목록 조회에서 두 작성자의 닉네임·프로필 이미지 URL(`null` 포함)·등록순 중첩 구조 확인 → 회원 B 대댓글 수정 → 회원 A 부모 댓글 삭제 시 회원 B 대댓글 동반 삭제 및 목록 제외 확인 → 새 댓글 작성 후 회원 B 탈퇴 시 `"탈퇴한 회원"`·`authorProfileImageUrl == null` 표시 확인 → 게시물 삭제 시 소속 댓글 일괄 삭제 확인 전체 E2E 시나리오를 작성한다.
  - [x] 전 구간에서 `Set-Cookie` / `JSESSIONID` 미생성과 이메일·비밀번호·해시 비노출을 검증한다.
  - [x] `docs/domain/07-comment.md`, `docs/spec/07-comment.md`, `docs/adr/0011-comment-slice-single-table-depth1-soft-delete-and-batch-read.md`, `docs/plan/07-comment.md`와 구현 코드 간 불일치가 없는지 대조한다.
  - [x] 구현 완료 후 커밋·PR 전 `/explain-diff` 스킬로 학습용 HTML 문서 생성을 권장한다 (**SHOULD**).
- **단계 검증 항목**:
  - 전체 `./gradlew spotlessApply check pitest` 명령이 오류 0건으로 통과해야 합니다 (**MUST**).
  - ArchUnit 규칙 5건(특히 `comment → post`, `comment → member` 단방향 비순환), Checkstyle 경고 0건, PMD 위반 0건, SpotBugs 결함 0건, PITest 변이 탐지 리포트를 확인해야 합니다 (**MUST**).
