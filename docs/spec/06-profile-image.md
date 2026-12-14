# 명세 문서 06 — 회원 프로필 이미지 (What)

이 문서는 회원의 **프로필 이미지 업로드·교체, 삭제, 공개 조회**와 **회원·게시물 응답의 프로필 이미지 URL 노출**에 대한 API 범위와 검증 가능한 인수 조건(`AC79`–`AC93`)을 정의합니다.
모든 용어는 `docs/domain/01-member.md`–`06-profile-image.md`의 보편 언어를 따릅니다.

---

## 1. API 범위

| 기능 | HTTP 메서드 및 경로 | 인증 필요 여부 | 요청 형식 | 정상 응답 |
| :--- | :--- | :--- | :--- | :--- |
| 프로필 이미지 업로드·교체 | `PUT /api/v1/members/me/profile-image` | 필수 (`Bearer <AccessToken>`) | `multipart/form-data` (`file` 파트) | `200 OK` (`id`, `email`, `nickname`, `profileImageUrl`) |
| 프로필 이미지 삭제 | `DELETE /api/v1/members/me/profile-image` | 필수 (`Bearer <AccessToken>`) | 없음 | `204 No Content` |
| 프로필 이미지 공개 조회 | `GET /api/v1/profile-images/{fileName}` | 불필요 (공개) | 경로 변수 `fileName` | `200 OK` (`image/jpeg`·`image/png`·`image/webp` 바이트 + 불변 캐시 헤더) |
| 기존 응답 확장 | `POST /api/v1/members`, `GET /api/v1/members/me`, `PATCH /api/v1/members/me/nickname` | 기존과 동일 | 기존과 동일 | `MemberResponse`에 `profileImageUrl` 추가 |
| 게시물 응답 확장 | `POST /api/v1/posts`, `GET /api/v1/posts`, `GET /api/v1/posts/me`, `GET/PUT /api/v1/posts/{postId}` | 기존과 동일 | 기존과 동일 | `PostResponse`·`PostSummaryResponse`에 `authorProfileImageUrl` 추가 |

---

## 2. 검증 가능한 인수 조건 (AC79–AC93)

### 2.1 프로필 이미지 업로드·교체 (`PUT /api/v1/members/me/profile-image`)
- **AC79**: 시스템은 유효한 Bearer 액세스 토큰과 5MB(5,242,880바이트) 이하이며 가로·세로 각 `1px` 이상 `4,096px` 이하로 실제 디코딩 가능한 `JPEG`, `PNG`, 또는 `WEBP` 파일(`file` 파트)로 업로드 요청을 수신하면 서버 생성 UUID 파일 키로 이미지를 저장하고 회원 정보를 갱신한 뒤 HTTP 상태 코드 `200 OK`와 `/api/v1/profile-images/{fileName}` 형식의 `profileImageUrl`을 포함한 `MemberResponse`를 반환해야 합니다 (**MUST**).
- **AC80**: 시스템은 이미 프로필 이미지가 등록된 회원이 새 이미지를 업로드하여 교체하면 새 파일로 갱신하고 트랜잭션 커밋 이후 기존 저장 파일을 저장소에서 삭제해야 합니다 (**MUST**).
- **AC81**: 시스템은 `file` 파트가 누락되었거나 빈 파일(0바이트)이거나 허용 포맷(`JPEG`/`PNG`/`WEBP`)이 아니거나 실제 매직 바이트가 위조되었거나 `Content-Type`과 매직 바이트가 불일치하거나 실제 이미지로 디코딩할 수 없거나 가로·세로 해상도가 `4,096px`을 초과하는(픽셀 폭탄) 업로드 요청을 수신하면 HTTP 상태 코드 `400 Bad Request`로 거절해야 합니다 (**MUST**).
- **AC82**: 시스템은 파일 크기가 5MB(5,242,880바이트)를 초과하는 업로드 요청을 수신하면 HTTP 상태 코드 `413` 표준 오류 JSON으로 거절해야 합니다 (**MUST**).
- **AC83**: 시스템은 `Authorization` 헤더가 누락되었거나 무효한 토큰으로 업로드 요청을 수신하면 HTTP 상태 코드 `401 Unauthorized`로, 인증된 회원이 활성 회원으로 존재하지 않으면 HTTP 상태 코드 `404 Not Found`(`MEMBER_NOT_FOUND`)로 거절해야 합니다 (**MUST**).

### 2.2 프로필 이미지 삭제 (`DELETE /api/v1/members/me/profile-image`)
- **AC84**: 시스템은 프로필 이미지가 등록된 활성 회원의 삭제 요청을 수신하면 회원의 `profileImageKey`를 `null`로 변경하고 트랜잭션 커밋 이후 저장소 파일을 삭제한 뒤 HTTP 상태 코드 `204 No Content`를 반환해야 합니다 (**MUST**).
- **AC85**: 시스템은 프로필 이미지가 아직 등록되지 않은 활성 회원의 삭제 요청을 수신하면 오류 없이 멱등하게 HTTP 상태 코드 `204 No Content`를 반환해야 합니다 (**MUST**).
- **AC86**: 시스템은 미인증 삭제 요청은 `401 Unauthorized`로, 활성 회원이 존재하지 않는 요청은 `404 Not Found`(`MEMBER_NOT_FOUND`)로 거절해야 합니다 (**MUST**).

### 2.3 프로필 이미지 공개 조회 (`GET /api/v1/profile-images/{fileName}`)
- **AC87**: 시스템은 인증 헤더 없이도 저장소에 존재하는 유효한 `fileName`으로 조회 요청을 수신하면 HTTP 상태 코드 `200 OK`, 이미지 포맷에 맞는 `Content-Type`(`image/jpeg`, `image/png`, `image/webp`), `Cache-Control: public, max-age=31536000, immutable` 헤더와 원본 이미지 바이트를 반환해야 합니다 (**MUST**).
- **AC88**: 시스템은 `ProfileImageKey` 형식에 맞지 않는 경로 탐색 문자열이나 잘못된 `fileName`으로 조회 요청을 수신하면 HTTP 상태 코드 `400 Bad Request`로 거절해야 하며, 형식은 유효하나 저장소에 파일이 존재하지 않으면 HTTP 상태 코드 `404 Not Found`(`PROFILE_IMAGE_NOT_FOUND`)로 거절해야 합니다 (**MUST**).

### 2.4 회원 탈퇴 정리 및 응답 확장
- **AC89**: 시스템은 프로필 이미지가 등록된 회원이 탈퇴(`DELETE /api/v1/members/me`)하면 `profileImageKey`를 `null`로 비식별화하고 트랜잭션 커밋 이후 기존 저장 파일을 삭제해야 하며, 이후 기존 프로필 이미지 URL 조회 시 HTTP 상태 코드 `404 Not Found`를 반환해야 합니다 (**MUST**).
- **AC90**: 시스템은 신규 가입 직후 또는 프로필 이미지 삭제 직후의 회원 응답(`MemberResponse`)에서 `profileImageUrl`을 `null`로 반환해야 합니다 (**MUST**).
- **AC91**: 시스템은 게시물 작성·단건 조회·공개 목록 조회·내 게시물 목록 조회·수정 응답에 작성자의 현재 `authorProfileImageUrl`을 포함해야 하며, 작성자가 프로필 이미지를 미등록했거나 탈퇴한 경우 `null`을 반환해야 합니다 (**MUST**).
- **AC92**: 시스템은 게시물 목록 조회 시 작성자 프로필 이미지 URL을 기존 작성자 배치 조회(`MemberRepository.findAllById()`) 결과에서 함께 해석하여 추가 N+1 쿼리를 발생시켜서는 안 됩니다 (**MUST NOT**).

### 2.5 공통 보안 및 무상태 규칙
- **AC93**: 시스템은 프로필 이미지 업로드·삭제·조회 요청을 처리하는 동안 HTTP 세션(`JSESSIONID` 쿠키)을 생성해서는 안 되며, 오류 응답과 로그에 서버 내부 파일 시스템 절대 경로를 노출해서는 안 됩니다 (**MUST NOT**).
