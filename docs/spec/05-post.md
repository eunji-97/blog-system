# 명세 문서 05 — 블로그 게시물 CRUD (What)

이 문서는 **블로그 게시물 작성, 단건 조회, 공개 목록 조회, 내 게시물 목록 조회, 수정, 삭제** API 범위와 검증 가능한 인수 조건(`AC58`–`AC78`)을 정의합니다.
모든 용어는 `docs/domain/01-member.md`–`05-post.md`의 보편 언어를 따릅니다.

---

## 1. API 범위

| 기능 | HTTP 메서드 및 경로 | 인증 필요 여부 | 요청 바디 / 쿼리 | 정상 응답 |
| :--- | :--- | :--- | :--- | :--- |
| 게시물 작성 | `POST /api/v1/posts` | 필수 (`Bearer <AccessToken>`) | `title`, `content`, `visibility`(선택, 기본 `PUBLIC`) | `201 Created` (`id`, `title`, `content`, `visibility`, `authorId`, `authorNickname`, `createdAt`, `updatedAt`) |
| 게시물 단건 조회 | `GET /api/v1/posts/{postId}` | 선택 (`PUBLIC`은 공개, `PRIVATE`은 작성자 본인 인증 필수) | 경로 변수 `postId` | `200 OK` (`id`, `title`, `content`, `visibility`, `authorId`, `authorNickname`, `createdAt`, `updatedAt`) |
| 공개 게시물 목록 조회 | `GET /api/v1/posts` | 불필요 (공개) | 쿼리 `page`(기본 `0`), `size`(기본 `20`) | `200 OK` (`items`, `page`, `size`, `totalElements`, `totalPages`, `hasNext`) |
| 내 게시물 목록 조회 | `GET /api/v1/posts/me` | 필수 (`Bearer <AccessToken>`) | 쿼리 `page`(기본 `0`), `size`(기본 `20`), `visibility`(선택: `PUBLIC` 또는 `PRIVATE`) | `200 OK` (`items`, `page`, `size`, `totalElements`, `totalPages`, `hasNext`) |
| 게시물 수정 | `PUT /api/v1/posts/{postId}` | 필수 (작성자 본인) | `title`, `content`, `visibility`(필수) | `200 OK` (`id`, `title`, `content`, `visibility`, `authorId`, `authorNickname`, `createdAt`, `updatedAt`) |
| 게시물 삭제 | `DELETE /api/v1/posts/{postId}` | 필수 (작성자 본인) | 없음 | `204 No Content` |

---

## 2. 검증 가능한 인수 조건 (AC58–AC78)

### 2.1 게시물 작성 (`POST /api/v1/posts`)
- **AC58**: 시스템은 유효한 Bearer 액세스 토큰과 정책(`R31`, `R32`)을 충족하는 `title`·`content` 및 `visibility`(`PUBLIC` 또는 `PRIVATE`, 생략 시 `PUBLIC`)로 게시물 작성 요청을 수신하면 활성 상태(`ACTIVE`) 게시물을 저장하고 HTTP 상태 코드 `201 Created`와 `id`, `title`(앞뒤 공백 제거 반영), `content`, `visibility`, `authorId`, `authorNickname`, `createdAt`, `updatedAt`을 JSON으로 반환해야 합니다 (**MUST**).
- **AC59**: 시스템은 `title`이 비어 있거나 공백뿐이거나 앞뒤 공백 제거 후 100자를 초과하는 작성 요청을 수신하면 HTTP 상태 코드 `400 Bad Request`로 거절해야 합니다 (**MUST**).
- **AC60**: 시스템은 `content`가 비어 있거나 공백뿐이거나 10,000자를 초과하는 작성 요청을 수신하면 HTTP 상태 코드 `400 Bad Request`로 거절해야 합니다 (**MUST**).
- **AC61**: 시스템은 `visibility`에 `PUBLIC`과 `PRIVATE` 이외의 유효하지 않은 값이 전달된 작성 요청을 수신하면 HTTP 상태 코드 `400 Bad Request`로 거절해야 합니다 (**MUST**).
- **AC62**: 시스템은 `Authorization` 헤더가 누락되었거나 유효하지 않거나 만료된 토큰으로 작성 요청을 수신하면 HTTP 상태 코드 `401 Unauthorized`로 거절해야 합니다 (**MUST**).
- **AC63**: 시스템은 유효한 Bearer 액세스 토큰의 회원 식별자가 활성 회원(`MemberStatus.ACTIVE`)으로 존재하지 않으면(미존재 또는 탈퇴 회원) HTTP 상태 코드 `404 Not Found`와 `MEMBER_NOT_FOUND` 표준 오류 JSON으로 거절해야 합니다 (**MUST**).

### 2.2 게시물 단건 조회 (`GET /api/v1/posts/{postId}`)
- **AC64**: 시스템은 인증 헤더 없이도 전체 공개(`PUBLIC`) 활성 게시물의 `postId`로 단건 조회 요청을 수신하면 HTTP 상태 코드 `200 OK`와 게시물 상세 JSON을 반환해야 합니다 (**MUST**).
- **AC65**: 시스템은 비공개(`PRIVATE`) 활성 게시물의 작성자 본인이 활성 회원 상태의 유효한 Bearer 액세스 토큰으로 단건 조회 요청을 수신하면 HTTP 상태 코드 `200 OK`와 게시물 상세 JSON을 반환해야 합니다 (**MUST**).
- **AC66**: 시스템은 비공개(`PRIVATE`) 게시물에 대해 비인증 요청, 타 회원의 요청, 또는 작성자가 탈퇴한 상태의 요청을 수신하면 존재 여부를 노출하지 않고 HTTP 상태 코드 `404 Not Found`와 `POST_NOT_FOUND` 표준 오류 JSON으로 거절해야 합니다 (**MUST**).
- **AC67**: 시스템은 존재하지 않거나 이미 소프트 삭제(`DELETED`)된 `postId`로 단건 조회 요청을 수신하면 HTTP 상태 코드 `404 Not Found`와 `POST_NOT_FOUND` 표준 오류 JSON으로 거절해야 합니다 (**MUST**).
- **AC68**: 시스템은 작성자가 탈퇴(`WITHDRAWN`)한 전체 공개(`PUBLIC`) 활성 게시물의 단건 조회 요청을 수신하면 HTTP 상태 코드 `200 OK`와 `authorNickname`이 `"탈퇴한 회원"`인 상세 JSON을 반환해야 합니다 (**MUST**).

### 2.3 공개 게시물 목록 조회 (`GET /api/v1/posts`)
- **AC69**: 시스템은 인증 헤더 없이 `GET /api/v1/posts` 요청을 수신하면 기본값 `page=0`, `size=20`을 적용해 활성 상태(`ACTIVE`)이면서 전체 공개(`PUBLIC`)인 게시물만 최신순(`createdAt DESC`, `id DESC`)으로 정렬하여 HTTP 상태 코드 `200 OK`와 `items` 요약 목록(`id`, `title`, `visibility`, `authorId`, `authorNickname`, `authorProfileImageUrl`, `createdAt`, `updatedAt`), `page`, `size`, `totalElements`, `totalPages`, `hasNext`를 반환해야 합니다 (**MUST**).
- **AC70**: 시스템은 비공개(`PRIVATE`) 게시물과 소프트 삭제(`DELETED`) 게시물을 공개 목록 응답과 `totalElements` 집계에서 제외해야 합니다 (**MUST**).
- **AC71**: 시스템은 `page`가 0 미만이거나 `size`가 1 미만 또는 100 초과인 목록 조회 요청을 수신하면 HTTP 상태 코드 `400 Bad Request`로 거절해야 합니다 (**MUST**).
- **AC72**: 시스템은 공개 목록 응답에 탈퇴 회원이 작성한 `PUBLIC` 활성 게시물이 포함된 경우 해당 항목의 `authorNickname`을 `"탈퇴한 회원"`으로 반환해야 합니다 (**MUST**).

### 2.4 내 게시물 목록 조회 (`GET /api/v1/posts/me`)
- **AC73**: 시스템은 유효한 Bearer 액세스 토큰으로 `GET /api/v1/posts/me` 요청을 수신하면 해당 활성 회원 본인이 작성한 활성(`ACTIVE`) 게시물(`PUBLIC`과 `PRIVATE` 모두 포함)을 최신순(`createdAt DESC`, `id DESC`)으로 페이지네이션하여 HTTP 상태 코드 `200 OK`로 반환해야 하며, 타 회원이 작성한 게시물과 삭제(`DELETED`) 게시물을 제외해야 합니다 (**MUST**). 시스템은 선택적 쿼리 파라미터 `visibility`(`PUBLIC` 또는 `PRIVATE`)가 전달되면 해당 공개 범위의 본인 게시물만 필터링하여 반환해야 합니다 (**MUST**).
- **AC74**: 시스템은 `GET /api/v1/posts/me` 요청에 `Authorization` 헤더가 누락되었거나 무효하면 HTTP 상태 코드 `401 Unauthorized`로, 인증된 회원이 활성 회원으로 존재하지 않으면 `404 Not Found`(`MEMBER_NOT_FOUND`)로, `page`·`size` 또는 `visibility` 파라미터가 유효하지 않으면 `400 Bad Request`로 거절해야 합니다 (**MUST**).

### 2.5 게시물 수정 (`PUT /api/v1/posts/{postId}`)
- **AC75**: 시스템은 게시물 작성자 본인의 유효한 Bearer 액세스 토큰과 정책(`R31`, `R32`, `R36`)을 충족하는 `title`·`content`·`visibility`로 수정 요청을 수신하면 `title`, `content`, `visibility`, `updatedAt`을 갱신하고 `createdAt`과 `authorId`를 유지한 채 HTTP 상태 코드 `200 OK`와 갱신된 게시물 상세 JSON을 반환해야 합니다 (**MUST**).
- **AC76**: 시스템은 작성자가 아닌 다른 활성 회원이 게시물 수정 요청을 수신하면 게시물을 변경하지 않고 HTTP 상태 코드 `403 Forbidden`과 `POST_ACCESS_DENIED` 표준 오류 JSON으로 거절해야 합니다 (**MUST**). 시스템은 수정 요청의 `title`·`content`·`visibility`가 누락되거나 정책을 위반하면 `400 Bad Request`로, 미인증이면 `401 Unauthorized`로, 게시물이 미존재·삭제 상태이면 `404 Not Found`(`POST_NOT_FOUND`)로 거절해야 합니다 (**MUST**).

### 2.6 게시물 삭제 (`DELETE /api/v1/posts/{postId}`) 및 공통 무상태 규칙
- **AC77**: 시스템은 게시물 작성자 본인의 유효한 Bearer 액세스 토큰으로 삭제 요청을 수신하면 게시물 상태를 `DELETED`로 전이하고 `deletedAt`을 UTC 시각으로 기록한 뒤 HTTP 상태 코드 `204 No Content`를 반환해야 합니다 (**MUST**). 시스템은 타인의 삭제 요청은 `403 Forbidden`(`POST_ACCESS_DENIED`)으로, 미인증 요청은 `401 Unauthorized`로, 미존재 또는 이미 삭제된 게시물 요청은 `404 Not Found`(`POST_NOT_FOUND`)로 거절해야 합니다 (**MUST**).
- **AC78**: 시스템은 모든 게시물 API 요청을 처리하는 동안 HTTP 세션(`JSESSIONID` 쿠키)을 생성해서는 안 되며, 모든 응답 본문에 회원의 이메일이나 비밀번호 해시를 포함해서는 안 됩니다 (**MUST NOT**).
