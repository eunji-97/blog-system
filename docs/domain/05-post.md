# 도메인 문서 05 — 게시물 (Post)

이 문서는 `blog-system`의 **게시물(Post)** 도메인에서 사용하는 보편 언어, 금지어, 비즈니스 불변식(`R31`–`R40`), 그리고 각 규칙을 강제하는 위치를 정의합니다.
기존 회원 및 인증 보편 언어와 규칙(`R1`–`R30`)은 `docs/domain/01-member.md`–`04-member-withdrawal.md`를 그대로 계승합니다.

---

## 1. 보편 언어 (Ubiquitous Language) 및 금지어

에이전트와 개발자는 코드, 테스트, API 명세, 문서 전반에서 아래 표준 용어만 사용해야 합니다 (**MUST**).
에이전트와 개발자는 금지어 열에 나열된 단어를 코드 식별자와 문서 본문에 사용해서는 안 됩니다 (**MUST NOT**).

| 표준 용어 (한글) | 표준 용어 (영문 식별자) | 정의 | 금지어 |
| :--- | :--- | :--- | :--- |
| 게시물 | `Post` | 활성 회원이 작성하여 블로그에 저장하는 제목과 본문 단위 콘텐츠 | 게시글, 글, 아티클, 포스트 (`Article`, `Board`, `Feed`) |
| 게시물 제목 | `PostTitle` | 앞뒤 공백을 제거한 1자 이상 100자 이하의 게시물 제목 값 객체 | 타이틀, 헤더 (`Header`, `Subject`) |
| 게시물 본문 | `PostContent` | 공백만으로 이루어지지 않은 1자 이상 10,000자 이하의 게시물 본문 값 객체 | 내용, 바디 (`Body`, `Description`) |
| 작성자 식별자 | `AuthorId` | 게시물을 작성한 회원의 불변 식별자(`Long`) | 작성자ID, 유저ID (`WriterId`, `UserId`) |
| 작성자 닉네임 | `AuthorNickname` | 게시물 응답에 표시하는 작성자의 현재 닉네임(탈퇴 회원은 `"탈퇴한 회원"`) | 작성자명, 글쓴이 (`WriterName`, `CreatorName`) |
| 공개 범위 | `PostVisibility` | 게시물의 전체 공개(`PUBLIC`) 또는 비공개(`PRIVATE`) 열람 범위를 나타내는 열거형 | 노출여부, 비밀글여부 (`IsPublic`, `IsSecret`, `OpenType`) |
| 게시물 상태 | `PostStatus` | 게시물의 활성(`ACTIVE`) 또는 삭제(`DELETED`) 생애주기 상태를 나타내는 열거형 | 삭제여부, 노출상태 (`IsDeleted`, `Visible`) |
| 삭제 시각 | `DeletedAt` | 게시물의 소프트 삭제가 확정된 UTC 기준 시점(`Instant`) | 삭제일시, 제거시각 (`RemovedAt`) |

---

## 2. 비즈니스 불변식 (규칙 R31–R40)

### 제목 및 본문 (`PostTitle` / `PostContent`)
- **R31 (게시물 제목 정규화 및 길이)**: 시스템은 게시물 제목의 앞뒤 공백을 제거한 뒤 길이를 1자 이상 100자 이하로 강제해야 합니다 (**MUST**). 시스템은 비어 있거나 공백만으로 이루어진 문자열을 게시물 제목으로 허용해서는 안 됩니다 (**MUST NOT**).
- **R32 (게시물 본문 필수 및 길이)**: 시스템은 게시물 본문의 길이를 1자 이상 10,000자 이하로 강제해야 합니다 (**MUST**). 시스템은 비어 있거나 공백만으로 이루어진 문자열을 게시물 본문으로 허용해서는 안 됩니다 (**MUST NOT**). 시스템은 유효한 게시물 본문의 앞뒤 줄바꿈과 들여쓰기를 임의로 절삭해서는 안 됩니다 (**MUST NOT**).

### 작성자, 소유권 및 탈퇴 회원 표시 (`Post` / `AuthorId`)
- **R33 (작성자 식별자 불변 및 활성 회원 작성)**: 시스템은 게시물 생성 시 작성자 식별자(`authorId`)를 필수로 기록하며 생성 이후 변경을 허용해서는 안 됩니다 (**MUST NOT**). 시스템은 활성 상태(`MemberStatus.ACTIVE`) 회원만 게시물을 작성, 수정, 삭제하고 내 게시물 목록을 조회하도록 허용해야 합니다 (**MUST**).
- **R34 (작성자 본인 수정·삭제 권한)**: 시스템은 게시물의 `authorId`와 인증된 회원 식별자가 일치하는 경우에만 해당 게시물의 수정과 삭제를 허용해야 합니다 (**MUST**). 시스템은 타인의 게시물에 대한 수정 또는 삭제 요청을 권한 없음(`POST_ACCESS_DENIED`, HTTP `403 Forbidden`)으로 거절해야 합니다 (**MUST**).
- **R35 (탈퇴 회원 작성 게시물 유지 및 표시)**: 시스템은 작성자가 탈퇴하더라도 해당 회원이 작성한 전체 공개(`PUBLIC`) 활성 게시물을 계속 조회할 수 있어야 합니다 (**MUST**). 시스템은 탈퇴 상태(`WITHDRAWN`) 회원이 작성한 게시물의 `authorNickname`을 `"탈퇴한 회원"`으로 표시해야 합니다 (**MUST**).

### 공개 범위 (`PostVisibility`)
- **R36 (공개 범위 필수 및 전환)**: 시스템은 모든 게시물에 전체 공개(`PUBLIC`) 또는 비공개(`PRIVATE`) 공개 범위를 필수로 부여해야 합니다 (**MUST**). 시스템은 게시물 작성 시 공개 범위가 생략되면 기본값으로 `PUBLIC`을 적용하고, 게시물 수정 시에는 공개 범위(`PUBLIC` 또는 `PRIVATE`)를 필수로 입력받아 의도치 않은 비공개 글 공개 전환을 방지해야 합니다 (**MUST**).
- **R37 (비공개 게시물 열람 격리)**: 시스템은 공개 목록 조회(`GET /api/v1/posts`)에서 전체 공개(`PUBLIC`) 활성 게시물만 반환하고 비공개(`PRIVATE`) 게시물을 제외해야 합니다 (**MUST**). 시스템은 비공개(`PRIVATE`) 게시물의 단건 조회를 활성 상태인 작성자 본인에게만 허용하고, 비인증 요청 또는 타인의 조회 요청에는 존재 여부를 노출하지 않도록 `POST_NOT_FOUND`(HTTP `404 Not Found`)로 거절해야 합니다 (**MUST**). 시스템은 내 게시물 목록 조회(`GET /api/v1/posts/me`)에서 인증된 활성 회원 본인이 작성한 활성 게시물(`PUBLIC` 및 `PRIVATE`)을 반환하고 선택적 `visibility` 필터를 지원해야 합니다 (**MUST**).

### 소프트 삭제, 시각 및 페이지네이션 (`PostStatus` / `DeletedAt`)
- **R38 (게시물 상태 및 시각 불변식)**: 시스템은 활성 상태(`ACTIVE`) 게시물의 `createdAt`과 `updatedAt`을 UTC `Instant` 값으로 필수로 기록하고 `deletedAt`을 `null`로 유지해야 합니다 (**MUST**). 시스템은 삭제 상태(`DELETED`) 게시물의 `deletedAt`을 `null`이 아닌 UTC `Instant` 값으로 기록해야 합니다 (**MUST**).
- **R39 (단방향 소프트 삭제 및 삭제 후 접근 차단)**: 시스템은 활성 상태(`ACTIVE`) 게시물만 수정하거나 삭제 상태(`DELETED`)로 전이하도록 허용해야 합니다 (**MUST**). 시스템은 이미 삭제 상태(`DELETED`)인 게시물의 조회, 수정, 재삭제를 허용해서는 안 됩니다 (**MUST NOT**).
- **R40 (목록 페이지네이션 경계 및 결정적 정렬)**: 시스템은 공개 목록 및 내 게시물 목록 조회 시 페이지 번호(`page`)를 0 이상으로, 페이지 크기(`size`)를 1 이상 100 이하로 제한해야 합니다 (**MUST**). 시스템은 대상 활성 게시물을 최신 작성순(`createdAt DESC`, 동시각 시 `id DESC`)으로 정렬하여 반환해야 합니다 (**MUST**).

---

## 3. 규칙 강제 위치 (Enforcement Map)

| 규칙 ID | 요약 | 1차 강제 위치 (도메인 / 앱) | 2차 강제 위치 (경계 / DB) | 검증 테스트 위치 |
| :--- | :--- | :--- | :--- | :--- |
| **R31** | 제목 `trim()` 후 1자 이상 100자 이하 | `PostTitle` 값 객체 생성자 | 요청 DTO `@NotBlank`·`@Size(max = 100)`, DB `VARCHAR(100)` `NOT NULL` | `PostTitleTest`, `PostCreateAndReadApiTest`, `PostMutationApiTest` |
| **R32** | 본문 공백 전용 금지, 1자 이상 10,000자 이하, 원문 보존 | `PostContent` 값 객체 생성자 | 요청 DTO `@NotBlank`·`@Size(max = 10000)`, DB `VARCHAR(10000)` `NOT NULL` | `PostContentTest`, `PostCreateAndReadApiTest`, `PostMutationApiTest` |
| **R33** | 작성자 식별자 불변 및 활성 회원만 쓰기·내 목록 허용 | `Post.create()`, `PostService`의 `findByIdAndStatus` / `existsByIdAndStatus` | DB `posts.author_id` `NOT NULL` | `PostTest`, `PostServiceTest`, `PostCreateAndReadApiTest`, `PostMutationApiTest` |
| **R34** | 작성자 본인만 수정·삭제 가능 (`403`) | `Post.isOwnedBy(Long)`, `PostService.update()`·`delete()` | `ErrorCategory.FORBIDDEN` → HTTP `403` 매핑 | `PostTest`, `PostMutationServiceTest`, `PostMutationApiTest` |
| **R35** | 탈퇴 회원 작성 `PUBLIC` 게시물 유지 및 `"탈퇴한 회원"` 표시 | `PostService` 작성자 닉네임 일괄 해석 로직 | `MemberRepository.findAllById()` 배치 조회 (N+1 방지) | `PostServiceTest`, `PostCreateAndReadApiTest`, `BlogPostFlowE2ETest` |
| **R36** | `PostVisibility` 필수, 생성 기본 `PUBLIC`, 수정 시 필수 입력 | `Post.create()`, `Post.update()`, `PostService.create()` | `UpdatePostRequest` `@NotNull`, DB `posts.visibility` `NOT NULL` | `PostTest`, `PostServiceTest`, `PostCreateAndReadApiTest`, `PostMutationApiTest` |
| **R37** | 비공개 글 공개 목록 제외, 타인·비인증 단건 `404`, `/posts/me` 본인 조회 | `Post.isPrivate()`, `PostService.findById()`·`findPublicPosts()`·`findMyPosts()` | `SecurityConfig` `/api/v1/posts/me` 인증 강제 + `PostRepository` 조건 쿼리 | `PostRepositoryTest`, `PostServiceTest`, `PostCreateAndReadApiTest`, `BlogPostFlowE2ETest` |
| **R38** | 상태별 `createdAt`·`updatedAt`·`deletedAt` 불변식 | `Post.create()`, `Post.update()`, `Post.delete()` | DB `status`·`created_at`·`updated_at` `NOT NULL`, `deleted_at` `NULL` 허용 | `PostTest`, `PostRepositoryTest` |
| **R39** | 단방향 소프트 삭제 및 삭제 게시물 조회·수정·재삭제 차단 | `Post.ensureActive()`, `PostService`의 `findByIdAndStatus(..., ACTIVE)` | `PostRepository` 활성 상태 조건 쿼리 | `PostTest`, `PostRepositoryTest`, `PostMutationServiceTest`, `PostMutationApiTest` |
| **R40** | 페이지 경계(`page >= 0`, `1 <= size <= 100`) 및 최신순 정렬 | `PostService` 페이지 경계 검증 및 정렬 생성 | `posts(status, visibility, created_at, id)`·`posts(author_id, status, created_at, id)` 인덱스 | `PostRepositoryTest`, `PostServiceTest`, `PostCreateAndReadApiTest` |
