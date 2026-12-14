# 구현 계획 05 — 블로그 게시물 CRUD (How)

이 문서는 `blog-system`의 블로그 게시물 CRUD(전체 공개·비공개 포함) 기능 구현 순서, 단계별 체크리스트, 단계별 검증 항목을 정의합니다.
모든 용어는 `docs/domain/01-member.md`–`05-post.md`의 보편 언어를 따릅니다.
모든 구현은 `docs/spec/05-post.md`의 인수 조건(`AC58`–`AC78`)과 `docs/adr/0001`–`0009`의 아키텍처 결정을 충족해야 합니다 (**MUST**).

---

## 1. 공통 진행 원칙

- 에이전트는 아래 단계를 한 번에 1개씩 순차적으로 구현해야 합니다 (**MUST**).
- 에이전트는 현재 단계의 검증을 통과하고 사용자 확인을 받기 전에 다음 단계를 시작해서는 안 됩니다 (**MUST NOT**).
- 에이전트는 매 코드 변경 단계마다 Spotless 포맷 적용과 `./gradlew check` 전체 검증을 통과시켜야 합니다 (**MUST**).
- 에이전트는 도메인 또는 서비스 비즈니스 로직을 작성한 단계마다 `./gradlew pitest` 변이 테스트를 실행하여 결함 탐지력을 검증해야 합니다 (**MUST**).
- 에이전트는 매 단계 완료 시 작업 내용과 검증 결과를 `docs/journal/YYYY-MM-DD.md`에 기록해야 합니다 (**MUST**).

---

## 2. 완료된 사전 기반 단계 (Phase 0)

- [x] 회원 탈퇴 기능(커밋 `4ab99e6`)을 완료하고 푸시했다.
- [x] 게시물 도메인 문서(`docs/domain/05-post.md`), API 명세(`docs/spec/05-post.md`), ADR(`docs/adr/0009-post-crud-soft-delete-id-reference-and-pagination.md`), 이 구현 계획서(`docs/plan/05-post.md`)를 전체 공개(`PUBLIC`)·비공개(`PRIVATE`) 요구사항까지 반영해 작성했다.

---

## 3. 단계별 구현 체크리스트 및 검증 항목

### Phase 1: 공통 403 예외 매핑, 게시물 도메인 모델 및 저장소 구현
- **연관 규칙 및 인수 조건**: `R31`–`R40`
- **체크리스트**:
  - [x] `ErrorCategory`에 `FORBIDDEN`을 추가하고 `GlobalExceptionHandler`에서 HTTP `403 Forbidden`으로 매핑한다.
  - [x] `com.blog.post.domain` 패키지에 `PostTitle`(앞뒤 공백 제거, 1자 이상 100자 이하), `PostContent`(공백 전용 금지, 1자 이상 10,000자 이하, 원문 보존) 값 객체를 구현한다.
  - [x] `com.blog.post.domain` 패키지에 `PostVisibility`(`PUBLIC`, `PRIVATE`), `PostStatus`(`ACTIVE`, `DELETED`), `PostErrorCode`, `PostDomainException`을 구현한다.
  - [x] `com.blog.post.domain` 패키지에 `Post` 엔티티(`authorId`, `title`, `content`, `visibility`, `status`, `createdAt`, `updatedAt`, `deletedAt`, 복합 인덱스 정의, `create`, `isOwnedBy`, `isPrivate`, `isDeleted`, `update`, `delete`)를 구현한다.
  - [x] `com.blog.post.infrastructure` 패키지에 `PostRepository`(`findByIdAndStatus`, `findAllByStatusAndVisibility`, `findAllByAuthorIdAndStatus`, `findAllByAuthorIdAndStatusAndVisibility`)를 구현한다.
  - [x] `GlobalExceptionHandlerTest`, `PostTitleTest`, `PostContentTest`, `PostTest`, `PostRepositoryTest`(`@DataJpaTest`) 테스트를 작성한다.
- **단계 검증 항목**:
  - `PostTitle` 경계값(0자, 공백 전용, 1자, 100자, 101자, 앞뒤 공백 정규화)과 `PostContent` 경계값(0자, 공백 전용, 1자, 10,000자, 10,001자, 줄바꿈·들여쓰기 보존)을 검증해야 합니다 (**MUST**).
  - `Post`의 생성(`PUBLIC`/`PRIVATE` 필수 검증), 소유자 판별, 수정(제목·본문·공개 범위 전환, `updatedAt` 갱신·`createdAt` 유지), 소프트 삭제(`DELETED` 전이·`deletedAt` 기록), 삭제 후 수정·재삭제 거절(`ALREADY_DELETED`)을 검증해야 합니다 (**MUST**).
  - `PostRepository`의 공개 목록(`ACTIVE` + `PUBLIC`), 내 게시물 목록(`authorId` + `ACTIVE`, 선택적 `visibility` 필터), 삭제 게시물 제외, 최신순(`createdAt DESC, id DESC`) 정렬 및 `totalElements` 집계를 `@DataJpaTest`로 검증해야 합니다 (**MUST**).
  - `com.blog.post` 추가 후 ArchUnit 5종(`NO_PACKAGE_CYCLES`, 도메인 순수성 포함) 통과를 검증해야 합니다 (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 2: 게시물 작성 및 조회(단건·공개 목록·내 게시물 목록) 서비스·API 구현
- **연관 규칙 및 인수 조건**: `R31`–`R33`, `R35`–`R40`, `AC58`–`AC74`, `AC78`
- **체크리스트**:
  - [x] `SecurityConfig`에서 `GET /api/v1/posts/me`를 `.authenticated()`로 먼저 선언한 뒤 `GET /api/v1/posts`와 `GET /api/v1/posts/*`를 비인증 공개 조회(`permitAll`)로 허용한다.
  - [x] `com.blog.post.application` 패키지에 `PostResult`, `PostSummaryResult`, `PostPageResult`, `PostService`(`create`, `findById`, `findPublicPosts`, `findMyPosts`, 작성자 닉네임 배치 조회 및 탈퇴 회원 `"탈퇴한 회원"` 변환, `page`/`size` 경계 검증, 비공개 게시물 작성자 본인만 단건 열람 허용 및 비인증·타인 `404` 차단)를 구현한다.
  - [x] `com.blog.post.web` 패키지에 `CreatePostRequest`(선택 `visibility`, 생략 시 `PUBLIC`), `PostResponse`, `PostSummaryResponse`, `PostPageResponse`, `PostController`(`POST /api/v1/posts`, `GET /api/v1/posts/{postId}`, `GET /api/v1/posts`, `GET /api/v1/posts/me`)를 구현한다.
  - [x] `PostServiceTest` 단위 테스트와 `PostCreateAndReadApiTest`, `PostMyListApiTest` 통합 테스트, `SecurityFilterTest` 갱신을 작성한다.
- **단계 검증 항목**:
  - 게시물 작성(`201 Created`, `visibility` 명시 및 생략 시 기본 `PUBLIC`), 제목·본문·잘못된 `visibility` 위반(`400`), 미인증(`401`), 탈퇴·미존재 회원 작성 거절(`404 MEMBER_NOT_FOUND`)을 검증해야 합니다 (**MUST**).
  - `PUBLIC` 단건 공개 조회(`200 OK`), `PRIVATE` 작성자 본인 단건 조회(`200 OK`), `PRIVATE` 비인증·타인·탈퇴 작성자 단건 조회 차단(`404 POST_NOT_FOUND`), 미존재·삭제 게시물 조회(`404 POST_NOT_FOUND`), 탈퇴 회원 작성 `PUBLIC` 게시물의 `"탈퇴한 회원"` 표시를 검증해야 합니다 (**MUST**).
  - 공개 목록(`GET /api/v1/posts`)에서 `PRIVATE`·`DELETED` 제외, 내 게시물 목록(`GET /api/v1/posts/me`)의 미인증 차단(`401`)·본인 `PUBLIC`/`PRIVATE` 조회·`visibility` 필터·타인 글 제외, 잘못된 `page`/`size`/`visibility` 거절(`400`), 무세션 및 민감 정보 비노출을 검증해야 합니다 (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 3: 게시물 수정 및 소프트 삭제 서비스·API 구현 (`PUT` / `DELETE /api/v1/posts/{postId}`)
- **연관 규칙 및 인수 조건**: `R31`–`R34`, `R36`, `R38`–`R39`, `AC75`–`AC78`
- **체크리스트**:
  - [x] `PostService`에 `update(Long memberId, Long postId, String rawTitle, String rawContent, PostVisibility visibility)`와 `delete(Long memberId, Long postId)` 유스케이스를 구현한다 (활성 회원 확인, 활성 게시물 조회, 작성자 본인 소유권 검증 `403`, 도메인 수정·공개 범위 전환·소프트 삭제).
  - [x] `com.blog.post.web.request` 패키지에 `UpdatePostRequest` DTO(`title`, `content`, `visibility` `@NotNull`)를 추가하고 `PostController`에 `PUT /api/v1/posts/{postId}`(`200 OK`)와 `DELETE /api/v1/posts/{postId}`(`204 No Content`) 엔드포인트를 추가한다.
  - [x] `PostMutationServiceTest` 단위 테스트와 `PostMutationApiTest` 통합 테스트를 작성한다.
- **단계 검증 항목**:
  - 작성자 본인 수정(`200 OK`, 제목·본문·`PUBLIC`↔`PRIVATE` 공개 범위 전환, `updatedAt` 갱신·`createdAt` 보존) 및 공개 목록 노출 변화를 검증해야 합니다 (**MUST**).
  - 작성자 본인 소프트 삭제(`204 No Content`, DB 상태 `DELETED`·`deletedAt` 기록 및 후속 단건·목록 조회 제외)를 검증해야 합니다 (**MUST**).
  - 타인 수정·삭제 요청 시 `403 Forbidden`(`POST_ACCESS_DENIED`) 및 상태 미변경을 검증해야 합니다 (**MUST**).
  - 입력 정책 위반 및 `visibility` 누락(`400`), 미인증(`401`), 탈퇴 회원 쓰기 시도(`404 MEMBER_NOT_FOUND`), 미존재·이미 삭제된 게시물(`404 POST_NOT_FOUND`), 무세션 및 민감 정보 비노출을 검증해야 합니다 (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 4: 게시물·공개 범위·회원 탈퇴 연계 전체 E2E 통합 검증 및 마무리
- **연관 인수 조건**: `AC1`–`AC78` 전체
- **체크리스트**:
  - [x] `BlogPostFlowE2ETest`에 회원 A·B 가입 및 로그인 → 회원 A `PUBLIC` 게시물 1건·`PRIVATE` 게시물 1건 작성 → 비인증 공개 목록에 `PUBLIC`만 노출되고 `PRIVATE` 단건 조회 시 `404` 차단 확인 → 회원 A `GET /api/v1/posts/me`에서 두 글 모두 및 `visibility` 필터 조회 확인 → 회원 B의 수정·삭제 차단(`403`) 및 `PRIVATE` 단건 조회 차단(`404`) 확인 → 회원 A가 `PRIVATE` 글을 `PUBLIC`으로 수정 전환하고 기존 `PUBLIC` 글을 삭제 → 회원 A 탈퇴 → 비인증 조회 시 남은 `PUBLIC` 글이 `"탈퇴한 회원"`으로 정상 조회되고 회원 A 기존 토큰으로 작성·내 목록 조회 시도 시 `404` 차단되는 전체 E2E 시나리오를 작성한다.
  - [x] 전 구간에서 `Set-Cookie` / `JSESSIONID` 미생성과 이메일·비밀번호·해시 비노출을 검증한다.
  - [x] `docs/domain/05-post.md`, `docs/spec/05-post.md`, `docs/adr/0009-post-crud-soft-delete-id-reference-and-pagination.md`, `docs/plan/05-post.md`와 구현 코드 간 불일치가 없는지 대조한다.
  - [x] 구현 완료 후 커밋·PR 전 `/explain-diff` 스킬로 학습용 HTML 문서 생성을 권장한다 (**SHOULD**).
- **단계 검증 항목**:
  - 전체 `./gradlew spotlessApply check pitest` 명령이 오류 0건으로 통과해야 합니다 (**MUST**).
  - ArchUnit 규칙 5건, Checkstyle 경고 0건, PMD 위반 0건, SpotBugs 결함 0건, PITest 변이 탐지 리포트를 확인해야 합니다 (**MUST**).
