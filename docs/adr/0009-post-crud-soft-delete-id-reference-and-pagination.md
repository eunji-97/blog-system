# ADR-0009: 게시물 애그리거트 ID 참조, 공개 범위(PUBLIC/PRIVATE) 분리, 소프트 삭제 및 페이지네이션 설계

- **상태**: 채택됨 (Accepted)
- **날짜**: 2026-12-11

## 1. 배경
`blog-system`에 블로그 핵심 기능인 게시물 CRUD(작성, 단건 조회, 공개 목록 조회, 내 게시물 목록 조회, 수정, 삭제)를 추가해야 합니다.
회원 탈퇴(`ADR-0008`), OSIV 비활성화(`spring.jpa.open-in-view: false`), `ADR-0004`의 슬라이스 단방향 경계(`NO_PACKAGE_CYCLES`)와 충돌 없이 전체 공개(`PUBLIC`)·비공개(`PRIVATE`) 열람 제어와 소프트 삭제를 지원하는 구조를 결정해야 합니다.

## 2. 채택한 대안
- 시스템은 `com.blog.post` 슬라이스를 신설하고 `post → member` 단방향 의존만 허용해야 합니다 (**MUST**).
- 시스템은 `Post` 엔티티가 `Member` 엔티티를 `@ManyToOne`으로 직접 연관 매핑하지 않고 불변 `Long authorId` 식별자로만 참조해야 합니다 (**MUST**).
- 시스템은 게시물의 생애주기 상태(`PostStatus`: `ACTIVE`, `DELETED`)와 열람 공개 범위(`PostVisibility`: `PUBLIC`, `PRIVATE`)를 직교하는 별도 열거형 필드로 분리해야 합니다 (**MUST**).
- 시스템은 게시물 작성 시 `visibility`가 생략되면 `PUBLIC`을 기본값으로 적용하되, 게시물 수정(`PUT /api/v1/posts/{postId}`) 시에는 `visibility`를 필수로 요구하여 비공개 게시물이 실수로 전체 공개로 전환되는 사고를 방지해야 합니다 (**MUST**).
- 시스템은 공개 목록 조회(`GET /api/v1/posts`, `permitAll`, `ACTIVE` + `PUBLIC` 전용)와 내 게시물 목록 조회(`GET /api/v1/posts/me`, `authenticated`, 본인 `ACTIVE` 전체 및 선택적 `visibility` 필터)를 별도 엔드포인트로 분리해야 합니다 (**MUST**).
- 시스템은 `SecurityConfig`에서 `GET /api/v1/posts/me`의 `.authenticated()` 규칙을 `GET /api/v1/posts`·`GET /api/v1/posts/*`의 `.permitAll()` 규칙보다 먼저 선언하여 경로 충돌을 원천 차단해야 합니다 (**MUST**).
- 시스템은 비공개(`PRIVATE`) 게시물의 단건 조회(`GET /api/v1/posts/{postId}`)를 활성 상태인 작성자 본인에게만 허용하고, 비인증 요청과 타 회원 요청에는 존재 여부를 노출하지 않도록 `404 Not Found`(`POST_NOT_FOUND`)를 반환해야 합니다 (**MUST**).
- 시스템은 게시물 목록·단건 조회 시 `MemberRepository.findAllById()`로 페이지 내 작성자 닉네임을 일괄 조회하고, 탈퇴 상태(`WITHDRAWN`) 또는 미존재 회원은 `"탈퇴한 회원"`으로 표시해야 합니다 (**MUST**).
- 시스템은 게시물 삭제에 소프트 삭제(`PostStatus.DELETED`, UTC `deletedAt`)를 적용하고, 타인의 수정·삭제는 `ErrorCategory.FORBIDDEN`(HTTP `403 Forbidden`, `POST_ACCESS_DENIED`)으로 거절해야 합니다 (**MUST**).
- 시스템은 목록 조회에 오프셋 기반 페이지네이션(`page >= 0`, `1 <= size <= 100`, 기본 `page=0, size=20`)과 결정적 최신순 정렬(`createdAt DESC, id DESC`)을 적용하며, 목록 항목에는 본문을 제외한 요약 DTO(`PostSummaryResponse`)를 반환해야 합니다 (**MUST**).

## 3. 탈락한 대안
1. **공개 목록과 내 게시물 목록을 `GET /api/v1/posts` 하나로 통합**
   - 탈락 사유: `WHERE status = ACTIVE AND (visibility = PUBLIC OR author_id = ?)` 형태의 `OR` 조건으로 인해 복합 인덱스 효율이 떨어지고, 같은 URL이 인증 여부에 따라 다른 응답을 반환하여 공용 캐시 적용이 불가능하며 비공개 글 노출 버그 위험이 높아집니다.
2. **`PostStatus` 단일 열거형에 `PUBLIC`, `PRIVATE`, `DELETED` 통합**
   - 탈락 사유: 공개 범위와 삭제 상태는 직교하는 개념이며, 하나로 합치면 삭제 이전 공개 범위 이력이 소실되고 모든 조회 조건이 복잡해집니다.
3. **비공개 게시물 단건 조회 시 `401` / `403` 반환**
   - 탈락 사유: 임의의 `postId`를 순차 탐색할 때 `403 Forbidden`이 반환되면 해당 ID의 비공개 게시물이 존재한다는 사실 자체가 외부에 노출됩니다. `404 Not Found`로 통일하면 비공개 게시물의 존재 여부를 완전히 감출 수 있습니다.
4. **`Post`에서 `@ManyToOne(fetch = FetchType.LAZY) Member author` 직접 연관 매핑**
   - 탈락 사유: `open-in-view: false` 환경에서 지연 로딩 실수(`LazyInitializationException`)와 목록 N+1 쿼리 위험이 커집니다. ID 참조(`Long authorId`) + 배치 `IN` 조회는 쿼리 횟수를 상수로 고정합니다.
5. **게시물 물리 삭제 (Hard Delete) 및 목록 응답에 10,000자 본문 포함**
   - 탈락 사유: 물리 삭제는 향후 댓글·감사 이력 확장 시 참조 무결성 보존에 불리하며, 목록 응답에 전체 본문을 포함하면 불필요한 대역폭과 직렬화 비용이 과도해집니다.

## 4. 결정 근거 및 트레이드오프
- 공개 목록(`(status, visibility, created_at, id)`)과 내 게시물 목록(`(author_id, status, created_at, id)` / `(author_id, status, visibility, created_at, id)`) 각각에 최적화된 복합 인덱스를 사용할 수 있습니다.
- `post → member` 단방향 의존과 `SecurityConfig` URL 패턴 허용만 추가하므로 `auth`, `member`, `post` 간 순환 의존성이 전혀 발생하지 않습니다 (`ArchUnit NO_PACKAGE_CYCLES` 준수).
- 트레이드오프 1: 오프셋 페이지네이션은 깊은 페이지에서 `OFFSET` 스캔 비용이 증가할 수 있으므로, 대용량 트래픽 단계에서 필요 시 별도 ADR로 커서 기반 엔드포인트를 확장할 수 있습니다 (**MAY**).
- 트레이드오프 2: `PUT /api/v1/posts/{postId}`는 제목·본문·공개 범위를 모두 전달해야 합니다. 공개 범위만 단독 전환하는 수요가 커지면 향후 `PATCH /api/v1/posts/{postId}/visibility` 엔드포인트를 추가할 수 있습니다 (**MAY**).
