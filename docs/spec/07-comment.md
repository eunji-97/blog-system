# 기능 명세서 07 — 블로그 댓글 및 대댓글 API (What)

이 문서는 `blog-system`의 게시물 댓글·대댓글 작성, 목록 조회, 수정, 삭제 기능에 대한 검증 가능한 인수 조건(`AC94`–`AC108`)을 정의합니다.
기존 회원·인증·게시물·프로필 이미지 명세(`AC1`–`AC93`)는 `docs/spec/01-member-auth.md`–`06-profile-image.md`를 그대로 유지합니다.
모든 API 경로는 `WebMvcConfig`의 공통 접두사 `/api/v1` 아래에 제공됩니다.

---

## 1. 엔드포인트 개요

| 메서드 | 경로 | 인증 | 설명 | 성공 응답 |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/posts/{postId}/comments` | 필수 (Bearer JWT) | 게시물에 부모 댓글 또는 1뎁스 대댓글 작성 | `201 Created` (`CommentResponse`) |
| `GET` | `/api/v1/posts/{postId}/comments` | 선택 (`PUBLIC` 허용, `PRIVATE` 본인만) | 게시물 댓글 목록 조회 (부모 페이징 + `replies` 중첩) | `200 OK` (`PageResponse<CommentThreadResponse>`) |
| `PATCH` | `/api/v1/comments/{commentId}` | 필수 (Bearer JWT, 작성자 본인) | 댓글 또는 대댓글 본문 수정 | `200 OK` (`CommentResponse`) |
| `DELETE` | `/api/v1/comments/{commentId}` | 필수 (Bearer JWT, 작성자 본인) | 댓글 또는 대댓글 소프트 삭제 (부모 삭제 시 대댓글 일괄 삭제) | `204 No Content` |

---

## 2. 요청·응답 스키마

### 댓글/대댓글 작성 요청 (`POST /api/v1/posts/{postId}/comments`)
- `content`: 필수 문자열, 앞뒤 공백 트리밍 후 1자 이상 1,000자 이하
- `parentId`: 선택 정수(`Long`), `null` 또는 생략 시 부모 댓글 작성, 부모 댓글의 식별자 전달 시 대댓글 작성

### 댓글/대댓글 수정 요청 (`PATCH /api/v1/comments/{commentId}`)
- `content`: 필수 문자열, 앞뒤 공백 트리밍 후 1자 이상 1,000자 이하

### 댓글 단건 응답 (`CommentResponse`)
- `id`: 댓글 식별자 (`Long`)
- `postId`: 소속 게시물 식별자 (`Long`)
- `parentId`: 부모 댓글 식별자 (`Long`, 부모 댓글이면 `null`)
- `authorId`: 작성자 회원 식별자 (`Long`)
- `authorNickname`: 작성자 닉네임 (`String`, 탈퇴 회원은 `"탈퇴한 회원"`)
- `authorProfileImageUrl`: 작성자 프로필 이미지 URL (`String`, 미등록·탈퇴 회원은 `null`)
- `content`: 댓글 본문 (`String`)
- `createdAt`: 작성 시각 (`Instant`, ISO-8601 UTC)
- `updatedAt`: 최종 수정 시각 (`Instant`, ISO-8601 UTC)

### 댓글 스레드 응답 (`CommentThreadResponse`) 및 공통 페이지 응답 (`PageResponse<CommentThreadResponse>`)
- `CommentThreadResponse`: `id`, `postId`, `authorId`, `authorNickname`, `authorProfileImageUrl`, `content`, `createdAt`, `updatedAt`, `replies`(`CommentResponse` 배열)
- `PageResponse<CommentThreadResponse>`: `items`(`CommentThreadResponse` 배열), `page`(0 이상 정수), `size`(1~100 정수), `totalElements`(활성 부모 댓글 총 개수), `totalPages`(전체 페이지 수), `hasNext`(다음 페이지 존재 여부)

---

## 3. 인수 조건 (AC94–AC108)

### 댓글 및 대댓글 작성 (`POST /api/v1/posts/{postId}/comments`)
- **AC94 (부모 댓글 작성 성공)**: 인증된 활성 회원이 활성 `PUBLIC` 게시물(또는 본인이 작성한 활성 `PRIVATE` 게시물)에 `parentId` 없이 유효한 본문으로 댓글 작성을 요청하면, 시스템은 `201 Created`와 함께 `parentId == null`, 작성자 `authorNickname`, 작성자 `authorProfileImageUrl`이 포함된 `CommentResponse`를 반환해야 합니다 (**MUST**).
- **AC95 (1뎁스 대댓글 작성 성공)**: 인증된 활성 회원이 같은 게시물에 속한 활성 부모 댓글의 식별자를 `parentId`로 지정해 요청하면, 시스템은 `201 Created`와 함께 `parentId == 부모댓글ID`가 설정된 `CommentResponse`를 반환해야 합니다 (**MUST**).
- **AC96 (2뎁스 대댓글 거절)**: 인증된 활성 회원이 이미 대댓글(`parentId != null`)인 댓글의 식별자를 `parentId`로 지정해 요청하면, 시스템은 `400 Bad Request`와 에러 코드 `COMMENT_DEPTH_EXCEEDED`를 반환해야 합니다 (**MUST**).
- **AC97 (잘못된 부모 댓글·타 게시물 부모 댓글·미존재/비공개 게시물 거절)**: 시스템은 존재하지 않거나 삭제되었거나 다른 게시물에 속한 `parentId`가 전달되면 `404 Not Found` (`COMMENT_NOT_FOUND`)를 반환해야 합니다 (**MUST**). 시스템은 존재하지 않거나 삭제된 게시물 또는 타인의 `PRIVATE` 게시물에 댓글 작성을 요청하면 `404 Not Found` (`POST_NOT_FOUND`)를 반환해야 합니다 (**MUST**).
- **AC98 (본문 검증 및 인증/활성 회원 검증)**: 시스템은 본문이 비어 있거나 공백만 있거나 트리밍 후 1,000자를 초과하면 `400 Bad Request`를 반환해야 합니다 (**MUST**). 시스템은 미인증 요청에 `401 Unauthorized`를, 탈퇴 회원의 유효한 액세스 토큰 요청에 `404 Not Found` (`MEMBER_NOT_FOUND`)를 반환해야 합니다 (**MUST**).

### 댓글 목록 조회 (`GET /api/v1/posts/{postId}/comments`)
- **AC99 (공개 게시물 댓글 목록 조회 — 비인증 허용, 계층·정렬·프로필 표시)**: 비인증 또는 인증 사용자가 활성 `PUBLIC` 게시물의 댓글 목록을 요청하면, 시스템은 `200 OK`와 함께 부모 댓글 기준 페이지네이션 결과(기본 `page=0`, `size=20`)를 반환해야 합니다 (**MUST**). 시스템은 부모 댓글과 각 부모 댓글의 `replies`를 모두 등록순(`createdAt ASC, id ASC`)으로 정렬해야 하며, 각 댓글과 대댓글에 작성자의 `authorNickname`과 `authorProfileImageUrl`을 포함해야 합니다 (**MUST**).
- **AC100 (비공개 게시물 댓글 목록 접근 통제)**: 시스템은 활성 `PRIVATE` 게시물의 댓글 목록을 게시물 작성자 본인이 요청하면 `200 OK`를 반환해야 합니다 (**MUST**). 시스템은 비로그인 사용자나 타인이 `PRIVATE` 게시물의 댓글 목록을 요청하거나 삭제·미존재 게시물의 댓글 목록을 요청하면 `404 Not Found` (`POST_NOT_FOUND`)를 반환해야 합니다 (**MUST**).
- **AC101 (페이지 파라미터 경계 검증)**: 시스템은 `page < 0`, `size < 1`, 또는 `size > 100`인 댓글 목록 조회 요청에 `400 Bad Request` (`INVALID_PAGE_REQUEST`)를 반환해야 합니다 (**MUST**).
- **AC102 (탈퇴 회원 작성 댓글 표시 및 민감 정보 비노출)**: 시스템은 탈퇴 상태(`WITHDRAWN`)인 회원이 작성한 댓글·대댓글을 조회할 때 `authorNickname`을 `"탈퇴한 회원"`, `authorProfileImageUrl`을 `null`로 반환해야 합니다 (**MUST**). 시스템은 댓글 응답에 작성자의 이메일, 비밀번호 평문, 비밀번호 해시를 포함해서는 안 됩니다 (**MUST NOT**).

### 댓글 및 대댓글 수정 (`PATCH /api/v1/comments/{commentId}`)
- **AC103 (댓글·대댓글 수정 성공)**: 댓글 또는 대댓글의 활성 작성자 본인이 유효한 본문으로 수정을 요청하면, 시스템은 `200 OK`와 함께 본문과 `updatedAt`이 갱신된 `CommentResponse`를 반환해야 합니다 (**MUST**).
- **AC104 (댓글 수정 권한·대상·본문 오류)**: 시스템은 타인의 댓글·대댓글 수정 요청에 `403 Forbidden` (`COMMENT_ACCESS_DENIED`)을, 미존재 또는 이미 삭제된 댓글 수정 요청에 `404 Not Found` (`COMMENT_NOT_FOUND`)를, 유효하지 않은 본문에 `400 Bad Request`를, 미인증 요청에 `401 Unauthorized`를 반환해야 합니다 (**MUST**).

### 댓글 및 대댓글 삭제 (`DELETE /api/v1/comments/{commentId}`) 및 게시물 삭제 연계
- **AC105 (부모 댓글 삭제 시 하위 대댓글 일괄 삭제)**: 부모 댓글의 활성 작성자 본인이 삭제를 요청하면, 시스템은 `204 No Content`를 반환하고 해당 부모 댓글과 하위의 모든 `ACTIVE` 대댓글을 `DELETED` 상태로 전환해야 합니다 (**MUST**). 이후 댓글 목록 조회에서는 해당 부모 댓글과 하위 대댓글이 모두 제외되어야 하며, 해당 대댓글에 대한 수정·삭제 요청은 `404 Not Found` (`COMMENT_NOT_FOUND`)를 반환해야 합니다 (**MUST**).
- **AC106 (대댓글 단독 삭제 및 삭제 권한·대상 오류)**: 대댓글의 활성 작성자 본인이 삭제를 요청하면, 시스템은 `204 No Content`를 반환하고 해당 대댓글만 `DELETED` 상태로 전환하며 부모 댓글과 형제 대댓글은 유지해야 합니다 (**MUST**). 시스템은 타인의 댓글·대댓글 삭제 요청에 `403 Forbidden` (`COMMENT_ACCESS_DENIED`)을, 미존재 또는 이미 삭제된 댓글 삭제 요청에 `404 Not Found` (`COMMENT_NOT_FOUND`)를, 미인증 요청에 `401 Unauthorized`를 반환해야 합니다 (**MUST**).
- **AC107 (게시물 삭제 시 소속 댓글 일괄 소프트 삭제)**: 게시물 작성자가 게시물을 삭제하면, 시스템은 같은 트랜잭션 안에서 해당 게시물의 모든 `ACTIVE` 댓글과 대댓글을 `DELETED` 상태로 전환해야 합니다 (**MUST**). 이후 해당 게시물의 기존 댓글에 대한 수정·삭제 요청은 `404 Not Found` (`COMMENT_NOT_FOUND`)를 반환해야 합니다 (**MUST**).

### 보안 및 무상태 불변식
- **AC108 (무세션 유지)**: 시스템은 댓글 작성·조회·수정·삭제 전 구간에서 HTTP 세션(`JSESSIONID` 쿠키)을 생성해서는 안 됩니다 (**MUST NOT**).
