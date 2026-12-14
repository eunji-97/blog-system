# 도메인 문서 07 — 블로그 댓글 및 대댓글 (Comment)

이 문서는 `blog-system`의 **댓글(Comment)** 도메인에서 사용하는 보편 언어, 금지어, 비즈니스 불변식(`R48`–`R55`), 그리고 각 규칙을 강제하는 위치를 정의합니다.
기존 회원·인증·게시물·프로필 이미지 보편 언어와 규칙(`R1`–`R47`)은 `docs/domain/01-member.md`–`06-profile-image.md`를 그대로 계승합니다.

---

## 1. 추가 보편 언어 및 금지어

에이전트와 개발자는 코드, 테스트, API 명세, 문서 전반에서 아래 표준 용어만 사용해야 합니다 (**MUST**).
에이전트와 개발자는 금지어 열에 나열된 단어를 코드 식별자와 문서 본문에 사용해서는 안 됩니다 (**MUST NOT**).

| 표준 용어 (한글) | 표준 용어 (영문 식별자) | 정의 | 금지어 |
| :--- | :--- | :--- | :--- |
| 댓글 | `Comment` | 게시물에 작성되는 최상위 댓글 또는 1뎁스 대댓글 애그리거트 루트 엔티티 | 리플, 코멘트아이템 (`ReplyEntity`, `Memo`, `Note`) |
| 부모 댓글 | `ParentComment` | `parentId`가 `null`인 최상위(0뎁스) 댓글 | 원댓글, 루트글 (`RootPost`, `TopMemo`) |
| 대댓글 | `Reply` | `parentId`가 부모 댓글의 식별자를 가리키는 1뎁스 하위 댓글 | 답글노드, 서브메모 (`SubMemo`, `ChildPost`) |
| 댓글 본문 | `CommentContent` | 앞뒤 공백 트리밍 후 1자 이상 1,000자 이하를 만족하는 댓글 내용 값 객체 | 댓글텍스트 (`BodyText`, `Message`) |
| 댓글 상태 | `CommentStatus` | 댓글의 생존 상태를 나타내는 열거형(`ACTIVE`, `DELETED`) | 삭제플래그 (`IsDeleted`, `DeleteYn`) |
| 부모 댓글 식별자 | `ParentId` | 대댓글이 참조하는 부모 댓글의 식별자(부모 댓글은 `null`) | 상위번호 (`UpperId`, `GroupId`) |
| 댓글 스레드 | `CommentThread` | 댓글 목록 조회 시 부모 댓글과 그 하위 대댓글 목록(`replies`)을 함께 표현하는 조회 모델 | 트리노드 (`TreeNode`, `CommentGroup`) |

---

## 2. 비즈니스 불변식 (규칙 R48–R55)

### 댓글 본문, 게시물 접근 및 1뎁스 계층 규칙
- **R48 (댓글 본문 형식 및 길이 제한)**: 시스템은 댓글 본문의 앞뒤 공백을 제거한 결과가 1자 이상 1,000자 이하인 경우에만 댓글을 허용해야 합니다 (**MUST**). 시스템은 `null`이거나 공백 문자만으로 구성된 댓글 본문을 거절해야 합니다 (**MUST**).
- **R49 (게시물 존재 및 공개 범위 접근 통제)**: 시스템은 활성 상태(`PostStatus.ACTIVE`)인 게시물에 대해서만 댓글 작성과 댓글 목록 조회를 허용해야 합니다 (**MUST**). 시스템은 비공개(`PostVisibility.PRIVATE`) 게시물의 댓글 작성과 조회를 해당 게시물의 활성 작성자 본인에게만 허용해야 하며, 비로그인 요청이나 타인의 요청에는 게시물 존재 여부를 노출하지 않도록 `404` 오류를 반환해야 합니다 (**MUST**).
- **R50 (1뎁스 대댓글 제한 및 동일 게시물 소속 검증)**: 시스템은 `parentId`가 `null`인 부모 댓글 하위에만 대댓글 작성을 허용해야 합니다 (**MUST**). 시스템은 이미 대댓글(`parentId != null`)인 댓글에 대댓글을 작성하려는 요청을 `400` 오류로 거절해야 합니다 (**MUST**). 시스템은 지정된 부모 댓글이 존재하지 않거나 삭제 상태(`DELETED`)이거나 요청 경로의 `postId`와 다른 게시물에 속하면 `404` 오류로 거절해야 합니다 (**MUST**).

### 댓글 수정, 삭제 및 연쇄 소프트 삭제 규칙
- **R51 (댓글 수정 권한 및 상태 제한)**: 시스템은 활성 상태(`CommentStatus.ACTIVE`)인 댓글과 대댓글만 수정하도록 허용해야 합니다 (**MUST**). 시스템은 활성 상태(`MemberStatus.ACTIVE`)인 댓글 작성자 본인만 자신의 댓글과 대댓글을 수정하도록 허용해야 하며, 타인의 수정 요청은 `403` 오류로 거절해야 합니다 (**MUST**). 시스템은 댓글 수정 시 본문과 최종 수정 시각(`updatedAt`)을 갱신해야 합니다 (**MUST**).
- **R52 (댓글 소프트 삭제 및 부모 댓글 삭제 시 대댓글 일괄 삭제)**: 시스템은 댓글과 대댓글 삭제 시 물리 삭제 대신 상태를 `DELETED`로 전환하고 삭제 시각(`deletedAt`)을 기록해야 합니다 (**MUST**). 시스템은 활성 상태인 댓글 작성자 본인만 자신의 댓글과 대댓글을 삭제하도록 허용해야 하며, 타인의 삭제 요청은 `403` 오류로 거절해야 합니다 (**MUST**). 시스템은 부모 댓글이 삭제될 때 같은 트랜잭션 안에서 해당 부모 댓글 하위의 모든 `ACTIVE` 대댓글도 `DELETED` 상태로 일괄 전환해야 합니다 (**MUST**).
- **R53 (게시물 삭제 시 소속 댓글 일괄 소프트 삭제)**: 시스템은 게시물이 삭제될 때 도메인 이벤트(`PostDeletedEvent`)를 통해 같은 트랜잭션 안에서 해당 게시물에 속한 모든 `ACTIVE` 댓글과 대댓글을 `DELETED` 상태로 일괄 전환해야 합니다 (**MUST**).

### 댓글 조회 정렬, N+1 방지 및 작성자 표시 규칙
- **R54 (부모 댓글 기준 페이징, 등록순 정렬 및 N+1 방지)**: 시스템은 게시물 댓글 목록을 부모 댓글 기준 페이지네이션(`page >= 0`, `1 <= size <= 100`)으로 조회해야 합니다 (**MUST**). 시스템은 부모 댓글 목록과 각 부모 댓글의 `replies` 목록을 모두 작성 시각 오름차순과 식별자 오름차순(`createdAt ASC, id ASC`)으로 정렬해야 합니다 (**MUST**). 시스템은 `DELETED` 상태인 댓글과 대댓글을 목록 조회 결과에 포함해서는 안 됩니다 (**MUST NOT**). 시스템은 현재 페이지의 대댓글 목록과 작성자 정보를 배치 `IN` 조회로 한 번씩만 조회하여 N+1 쿼리를 방지해야 합니다 (**MUST**).
- **R55 (작성자 닉네임·프로필 이미지 URL 노출 및 탈퇴 회원 표시)**: 시스템은 모든 댓글과 대댓글 응답에 작성자의 식별자(`authorId`), 닉네임(`authorNickname`), 프로필 이미지 URL(`authorProfileImageUrl`)을 포함해야 합니다 (**MUST**). 시스템은 작성자가 활성 상태(`ACTIVE`)이면 현재 닉네임과 프로필 이미지 URL(미등록 시 `null`)을 반환해야 하며, 작성자가 탈퇴 상태(`WITHDRAWN`)이면 닉네임은 `"탈퇴한 회원"`으로, 프로필 이미지 URL은 `null`로 반환해야 합니다 (**MUST**). 시스템은 댓글 응답에 작성자의 이메일, 비밀번호 평문, 비밀번호 해시를 포함해서는 안 됩니다 (**MUST NOT**).

---

## 3. 규칙 강제 위치 (Enforcement Map)

| 규칙 ID | 요약 | 1차 강제 위치 (도메인 / 앱) | 2차 강제 위치 (경계 / DB) | 검증 테스트 위치 |
| :--- | :--- | :--- | :--- | :--- |
| **R48** | 댓글 본문 트리밍 후 1~1,000자 제한 | `CommentContent` 값 객체 생성자 | `CommentCreateRequest`/`CommentUpdateRequest` `@NotBlank`/`@Size`, DB `NOT NULL VARCHAR(1000)` | `CommentContentTest`, `CommentCreateAndReadApiTest`, `CommentMutationApiTest` |
| **R49** | 활성 게시물 및 `PRIVATE` 게시물 접근 통제 | `CommentService`의 게시물 조회 및 소유권 검증 | `PostRepository.findByIdAndStatus(..., ACTIVE)` | `CommentServiceTest`, `CommentCreateAndReadApiTest` |
| **R50** | 1뎁스 대댓글 제한 및 동일 게시물 소속 검증 | `Comment.ensureCanHaveReply()`, `Comment.belongsToPost()`, `CommentService.create()` | `CommentRepository.findByIdAndStatus(..., ACTIVE)` | `CommentTest`, `CommentServiceTest`, `CommentCreateAndReadApiTest` |
| **R51** | 활성 댓글 작성자 본인만 수정 및 `updatedAt` 갱신 | `Comment.isOwnedBy()`, `Comment.update()`, `CommentService.update()` | `CommentRepository.findByIdAndStatus(..., ACTIVE)` | `CommentTest`, `CommentMutationServiceTest`, `CommentMutationApiTest` |
| **R52** | 댓글 소프트 삭제 및 부모 삭제 시 대댓글 일괄 삭제 | `Comment.delete()`, `CommentService.delete()` | `CommentRepository.softDeleteActiveRepliesByParentId()` | `CommentTest`, `CommentRepositoryTest`, `CommentMutationServiceTest`, `CommentMutationApiTest` |
| **R53** | 게시물 삭제 시 소속 댓글 일괄 소프트 삭제 | `PostDeletedEvent`, `CommentPostEventListener` | `CommentRepository.softDeleteActiveByPostId()` | `CommentPostEventListenerTest`, `CommentFlowE2ETest` |
| **R54** | 부모 페이징, 등록순 정렬, 삭제 제외, 배치 N+1 방지 | `CommentService.findByPost()` | `comments` 복합 인덱스 2종, `findAllByParentIdInAndStatusOrderByCreatedAtAscIdAsc()`, `MemberRepository.findAllById()` | `CommentRepositoryTest`, `CommentServiceTest`, `CommentCreateAndReadApiTest` |
| **R55** | 작성자 닉네임·프로필 이미지 URL 및 탈퇴 회원 마스킹 | `CommentService`의 `AuthorSummary` 배치 해석 | `CommentResponse`, `CommentThreadResponse` 필드 제한 | `CommentServiceTest`, `CommentCreateAndReadApiTest`, `CommentFlowE2ETest` |
