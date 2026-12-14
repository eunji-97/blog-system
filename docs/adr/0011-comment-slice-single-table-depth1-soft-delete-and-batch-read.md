# ADR-0011: 댓글 독립 슬라이스, 단일 테이블 1뎁스 대댓글, 일괄 소프트 삭제 및 배치 조회 전략

- **상태**: 채택됨 (Accepted)
- **날짜**: 2026-12-14

## 1. 배경
게시물마다 댓글과 1뎁스 대댓글을 지원하면서 수정·삭제(부모 삭제 시 대댓글 일괄 삭제)와 작성자 닉네임·프로필 이미지 URL 표시를 제공해야 합니다.
동시에 기존 아키텍처 제약(ArchUnit 패키지 순환 의존 금지, `open-in-view: false`, ID 간접 참조, N+1 방지)과 일관성을 유지해야 합니다.

## 2. 채택한 대안
1. **독립 기능 슬라이스 `com.blog.comment` 분리 (`comment → post`, `comment → member`, `comment → common`)**
   - 댓글은 게시물과 별도의 애그리거트 생명주기(빈번한 추가·수정·삭제)를 가지므로 `com.blog.comment` 최상위 슬라이스로 분리합니다 (**MUST**).
   - 게시물 삭제 시 소속 댓글 정리는 `com.blog.post.application.PostDeletedEvent`를 `com.blog.comment.application.CommentPostEventListener`가 동기 `@EventListener`로 구독해 같은 트랜잭션에서 처리함으로써 단방향 의존(`comment → post`)을 유지합니다 (**MUST**).
2. **단일 테이블(`comments`) + `parent_id` 자기 참조 ID 컬럼으로 1뎁스 모델링**
   - `Comment` 엔티티는 `postId`, `authorId`, `parentId`(`NULL` 허용)를 모두 외래키 객체 연관(`@ManyToOne`) 대신 `Long` ID 간접 참조로 보관합니다 (**MUST**).
   - `parentId == null`이면 부모 댓글(0뎁스), `parentId != null`이면 대댓글(1뎁스)로 구분하며, 대댓글에 다시 대댓글을 작성하는 요청은 도메인 규칙(`R50`)으로 차단합니다 (**MUST**).
3. **Soft Delete + 부모 댓글 삭제 시 하위 대댓글 벌크 소프트 삭제**
   - `Member`(ADR-0008), `Post`(ADR-0009)와 일관되게 `CommentStatus(ACTIVE, DELETED)`와 `deletedAt` 기반 Soft Delete를 채택합니다 (**MUST**).
   - 부모 댓글 삭제 시 같은 트랜잭션 안에서 `CommentRepository.softDeleteActiveRepliesByParentId()`(`@Modifying(flushAutomatically = true, clearAutomatically = true)`)로 하위 `ACTIVE` 대댓글을 단일 `UPDATE` 쿼리로 일괄 `DELETED` 전환합니다 (**MUST**).
4. **부모 댓글 기준 오프셋 페이징 + 3단계 고정 배치 조회(N+1 방지)**
   - 목록 조회는 부모 댓글만 페이징(`WHERE post_id = ? AND parent_id IS NULL AND status = 'ACTIVE' ORDER BY created_at ASC, id ASC`)하고, 현재 페이지 부모 댓글 ID 목록으로 하위 대댓글을 1회 `IN` 조회하며, 부모·대댓글 작성자 ID를 모아 `MemberRepository.findAllById()`로 1회 배치 조회합니다 (**MUST**).
   - 조회 성능을 위해 `(post_id, parent_id, status, created_at, id)`와 `(parent_id, status, created_at, id)` 복합 인덱스를 선언합니다 (**MUST**).
5. **댓글 수정·삭제 권한은 댓글 작성자 본인으로 한정**
   - 타인의 댓글을 임의로 삭제하지 않고 작성자 본인에게만 수정·삭제 권한을 부여합니다 (**MUST**).

## 3. 탈락한 대안
1. **댓글을 `com.blog.post` 패키지 안에 합쳐서 구현**
   - 탈락 사유: `post` 슬라이스의 책임이 비대해지고 게시물과 댓글의 변경 빈도·테스트 경계가 섞입니다. `PostDeletedEvent`를 사용하면 순환 의존 없이 슬라이스를 깨끗하게 분리할 수 있습니다.
2. **부모 댓글과 대댓글을 별도 테이블(`comments` / `replies`)로 분리**
   - 탈락 사유: 수정(`PATCH /api/v1/comments/{commentId}`)·삭제(`DELETE /api/v1/comments/{commentId}`) API와 도메인 규칙(본문 검증, 소유권 검증, 상태 전이)이 중복됩니다. 1뎁스 제한은 단일 테이블에서 `parent.isReply()` 검사 한 줄로 명확하게 강제할 수 있습니다.
3. **부모 댓글 삭제 시 "삭제된 댓글입니다" 플레이스홀더를 남기고 대댓글을 유지**
   - 탈락 사유: 사용자 요구사항은 *"댓글 삭제하면 남은 대댓글도 삭제"* 입니다. 부모 삭제 시 하위 대댓글을 함께 소프트 삭제하고 목록에서 제외하는 편이 요구사항과 정확히 일치합니다.
4. **댓글에 작성자 닉네임과 프로필 이미지 URL을 비정규화 컬럼으로 저장**
   - 탈락 사유: 회원이 닉네임이나 프로필 이미지를 변경하거나 탈퇴할 때마다 모든 과거 댓글을 갱신해야 합니다. 현재 페이지 댓글의 작성자 ID를 `findAllById()` 1회 배치 조회로 해석하면 항상 최신 닉네임·프로필 이미지 URL·탈퇴 마스킹이 즉시 반영됩니다.

## 4. 결정 근거 및 트레이드오프
- 부모 댓글 기준 페이징 + 대댓글 `IN` 배치 조회 + 회원 `findAllById()` 배치 조회 구조는 댓글 수와 무관하게 페이지당 고정 3회 조회(+ count 1회)로 N+1을 원천 차단합니다.
- 단일 부모 댓글 아래 대댓글이 극단적으로 많아질 경우 대댓글 별도 페이징이 필요할 수 있으나, 블로그 서비스의 현재 규모에서는 1뎁스 `replies` 중첩 반환이 프론트엔드 연동과 UX 측면에서 가장 단순하고 실용적입니다. 추후 필요 시 대댓글 페이징 엔드포인트를 별도 ADR로 확장할 수 있습니다 (**MAY**).
