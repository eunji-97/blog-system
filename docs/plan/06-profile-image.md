# 구현 계획 06 — 회원 프로필 이미지 (How)

이 문서는 `blog-system` 회원의 프로필 이미지 업로드·교체·삭제·공개 조회 및 회원·게시물 응답 확장 기능의 구현 순서, 단계별 체크리스트, 단계별 검증 항목을 정의합니다.
모든 용어는 `docs/domain/01-member.md`–`06-profile-image.md`의 보편 언어를 따릅니다.
모든 구현은 `docs/spec/06-profile-image.md`의 인수 조건(`AC79`–`AC93`)과 `docs/adr/0001`–`0010`의 아키텍처 결정을 충족해야 합니다 (**MUST**).

---

## 1. 공통 진행 원칙

- 에이전트는 아래 단계를 한 번에 1개씩 순차적으로 구현해야 합니다 (**MUST**).
- 에이전트는 현재 단계의 검증을 통과하고 사용자 확인을 받기 전에 다음 단계를 시작해서는 안 됩니다 (**MUST NOT**).
- 에이전트는 매 코드 변경 단계마다 Spotless 포맷 적용과 `./gradlew check` 전체 검증을 통과시켜야 합니다 (**MUST**).
- 에이전트는 도메인 또는 서비스 비즈니스 로직을 작성한 단계마다 `./gradlew pitest` 변이 테스트를 실행하여 결함 탐지력을 검증해야 합니다 (**MUST**).
- 에이전트는 매 단계 완료 시 작업 내용과 검증 결과를 `docs/journal/YYYY-MM-DD.md`에 기록해야 합니다 (**MUST**).

---

## 2. 완료된 사전 기반 단계 (Phase 0)

- [x] 블로그 게시물 CRUD 및 `/api/v1` 공통 접두사 리팩터링(커밋 `7277a3a`)을 완료하고 푸시했다.
- [x] 프로필 이미지 도메인 문서(`docs/domain/06-profile-image.md`), API 명세(`docs/spec/06-profile-image.md`), ADR(`docs/adr/0010-profile-image-local-storage-magic-bytes-and-tx-cleanup.md`), 이 구현 계획서(`docs/plan/06-profile-image.md`)를 작성했다.

---

## 3. 단계별 구현 체크리스트 및 검증 항목

### Phase 1: 공통 413 예외 매핑, 프로필 이미지 도메인 모델·검증기 및 로컬 저장소 구현
- **연관 규칙 및 인수 조건**: `R41`–`R45`, `AC81`, `AC82`, `AC88`, `AC93`
- **체크리스트**:
  - [x] `ErrorCategory`에 `PAYLOAD_TOO_LARGE`를 추가하고 `GlobalExceptionHandler`에서 HTTP `413` 매핑 및 `MaxUploadSizeExceededException`·`MissingServletRequestPartException` 핸들러를 추가한다.
  - [x] `com.blog.member.domain` 패키지에 `ProfileImageType`(`JPEG`, `PNG`, `WEBP` 매직 바이트 탐지·확장자·MIME 타입), `ProfileImageKey`(UUID v4 + 허용 확장자 값 객체), `ProfileImageValidator`(0바이트·5MB 초과·매직 바이트·`Content-Type` 일치 검증)를 구현한다.
  - [x] `MemberErrorCode`에 `INVALID_PROFILE_IMAGE`(`400`), `PROFILE_IMAGE_TOO_LARGE`(`413`), `PROFILE_IMAGE_NOT_FOUND`(`404`) 에러 코드를 추가한다.
  - [x] `Member` 엔티티에 `profileImageKey`(`@Embedded`, `NULL` 허용) 필드와 `changeProfileImage(ProfileImageKey)`, `removeProfileImage()` 도메인 메서드를 추가하고, `withdraw(Instant)`에서 `profileImageKey`를 `null`로 비식별화한다.
  - [x] `com.blog.member.application` 패키지에 `ProfileImageStorage` 인터페이스, `ProfileImageDeletedEvent`, `ProfileImageStoredEvent`, `ProfileImageStorageEventListener`(`AFTER_COMMIT`·`AFTER_ROLLBACK`)를 구현한다.
  - [x] `com.blog.member.infrastructure` 패키지에 `ProfileImageStorageProperties`와 `LocalProfileImageStorage`(경로 탐색 이중 방어 포함)를 구현하고 `application.yml`, `application-local.yml`, `test/application.yml`에 멀티파트 용량 및 저장소 디렉터리 설정을 추가한다.
  - [x] `GlobalExceptionHandlerTest`, `ProfileImageKeyTest`, `ProfileImageValidatorTest`, `MemberTest`, `MemberWithdrawalTest`, `MemberRepositoryTest`, `LocalProfileImageStorageTest`, `ProfileImageStorageEventListenerTest` 테스트를 작성한다.
- **단계 검증 항목**:
  - `JPEG`/`PNG`/`WEBP` 매직 바이트 판별, 위조 파일 및 `Content-Type` 불일치(`400`), 0바이트(`400`), 5MB 경계값(5,242,880바이트 통과 / 5,242,881바이트 `413`)을 검증해야 합니다 (**MUST**).
  - `ProfileImageKey`의 경로 탐색 문자열 거절과 `LocalProfileImageStorage`의 저장·조회·삭제·미존재 `404`를 검증해야 합니다 (**MUST**).
  - `Member`의 프로필 이미지 변경·삭제·탈퇴 시 `profileImageKey == null` 비식별화와 영속성을 검증해야 합니다 (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 2: 프로필 이미지 업로드·교체·삭제·공개 조회 서비스 및 API 구현
- **연관 규칙 및 인수 조건**: `R41`–`R47`, `AC79`–`AC90`, `AC93`
- **체크리스트**:
  - [x] `SecurityConfig`에서 `GET /api/v1/profile-images/*`를 비인증 공개 조회(`permitAll`)로 허용한다.
  - [x] `MemberResult`와 `MemberResponse`에 `profileImageUrl` 필드를 추가하고 `/api/v1/profile-images/{fileName}` URL 변환 로직을 구현한다(미등록·탈퇴 회원은 `null`).
  - [x] `MemberService`에 `uploadProfileImage(Long memberId, byte[] bytes, String contentType)`, `deleteProfileImage(Long memberId)`, `loadProfileImage(String rawFileName)` 유스케이스를 구현하고, `withdraw()`에서도 기존 프로필 이미지가 있으면 `ProfileImageDeletedEvent`를 발행하도록 연동한다.
  - [x] `MemberController`에 `PUT /members/me/profile-image`(`200 OK`)와 `DELETE /members/me/profile-image`(`204 No Content`)를 추가하고, `ProfileImageController`에 `GET /profile-images/{fileName}`(`200 OK`, `Content-Type`, `Cache-Control: public, max-age=31536000, immutable`)을 구현한다.
  - [x] `MemberProfileImageServiceTest`, `ProfileImageApiTest`, `SecurityFilterTest` 테스트를 작성하고 기존 테스트의 생성자 인자를 정합성 있게 갱신한다.
- **단계 검증 항목**:
  - `JPEG`/`PNG`/`WEBP` 업로드(`200 OK`, `profileImageUrl` 반환), 이미지 공개 조회(`200 OK`, 정확한 `Content-Type`·`Cache-Control`·원본 바이트 일치), 이미지 교체 시 커밋 후 구 파일 삭제(`404`)를 검증해야 합니다 (**MUST**).
  - 삭제(`204 No Content`, 미등록 회원 멱등 `204`), 회원 탈퇴 시 기존 파일 삭제(`404`), 위조·빈 파일·누락 파트(`400`), 5MB 초과(`413`), 경로 탐색(`400`), 미존재 파일(`404`), 미인증(`401`), 미존재·탈퇴 회원(`404`), 무세션 및 내부 경로 비노출을 검증해야 합니다 (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 3: 게시물 응답 `authorProfileImageUrl` 확장 (N+1 방지 유지)
- **연관 규칙 및 인수 조건**: `R47`, `AC91`, `AC92`, `AC93`
- **체크리스트**:
  - [x] `PostResult`, `PostSummaryResult`, `PostResponse`, `PostSummaryResponse`에 `authorProfileImageUrl` 필드를 추가한다.
  - [x] `PostService`의 단건·작성·수정·공개 목록·내 게시물 목록 경로에서 기존 작성자 조회 결과를 활용해 추가 DB 쿼리 없이 `authorProfileImageUrl`을 해석한다(미등록·탈퇴 회원은 `null`).
  - [x] `PostServiceTest`, `PostMutationServiceTest`, `PostCreateAndReadApiTest`, `PostMyListApiTest`, `PostMutationApiTest`에 `authorProfileImageUrl` 노출 및 미등록·탈퇴 회원 `null` 검증을 추가한다.
- **단계 검증 항목**:
  - 프로필 이미지가 있는 작성자의 게시물 작성·단건·공개 목록·내 목록·수정 응답에 `authorProfileImageUrl`이 정확히 포함되고, 미등록 또는 탈퇴 작성자는 `null`이 반환됨을 검증해야 합니다 (**MUST**).
  - `post → member` 단방향 의존과 ArchUnit 5종 통과를 검증해야 합니다 (**MUST**).
  - `./gradlew spotlessApply check pitest` 명령이 통과해야 합니다 (**MUST**).

### Phase 4: 프로필 이미지·게시물·회원 탈퇴 연계 전체 E2E 통합 검증 및 마무리
- **연관 인수 조건**: `AC1`–`AC93` 전체
- **체크리스트**:
  - [x] `MemberProfileImageFlowE2ETest`에 가입(`profileImageUrl == null`) → 로그인 → 프로필 이미지 업로드(`PUT`, `PNG`) → 공개 이미지 조회(`GET`, `200`, 불변 캐시 헤더) → 게시물 작성 및 비인증 공개 목록·단건 조회에서 `authorProfileImageUrl` 일치 확인 → 새 이미지(`JPEG`)로 교체 후 구 이미지 `404`·신 이미지 `200` 확인 → 회원 탈퇴 후 신 이미지 `404` 및 게시물 응답의 `authorNickname == "탈퇴한 회원"`·`authorProfileImageUrl == null` 확인 전체 E2E 시나리오를 작성한다.
  - [x] 전 구간에서 `Set-Cookie` / `JSESSIONID` 미생성과 서버 내부 경로·이메일·비밀번호·해시 비노출을 검증한다.
  - [x] `docs/domain/06-profile-image.md`, `docs/spec/06-profile-image.md`, `docs/adr/0010-profile-image-local-storage-magic-bytes-and-tx-cleanup.md`, `docs/plan/06-profile-image.md`와 구현 코드 간 불일치가 없는지 대조한다.
  - [x] 구현 완료 후 커밋·PR 전 `/explain-diff` 스킬로 학습용 HTML 문서 생성을 권장한다 (**SHOULD**).
- **단계 검증 항목**:
  - 전체 `./gradlew spotlessApply check pitest` 명령이 오류 0건으로 통과해야 합니다 (**MUST**).
  - ArchUnit 규칙 5건, Checkstyle 경고 0건, PMD 위반 0건, SpotBugs 결함 0건, PITest 변이 탐지 리포트를 확인해야 합니다 (**MUST**).
