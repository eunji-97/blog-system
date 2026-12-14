# 도메인 문서 06 — 회원 프로필 이미지 (Profile Image)

이 문서는 `blog-system`의 회원 도메인에 추가되는 **프로필 이미지(Profile Image)** 기능의 보편 언어, 금지어, 비즈니스 불변식(`R41`–`R47`), 그리고 각 규칙을 강제하는 위치를 정의합니다.
기존 회원·인증·게시물 보편 언어와 규칙(`R1`–`R40`)은 `docs/domain/01-member.md`–`05-post.md`를 그대로 계승합니다.

---

## 1. 추가 보편 언어 및 금지어

에이전트와 개발자는 코드, 테스트, API 명세, 문서 전반에서 아래 표준 용어만 사용해야 합니다 (**MUST**).
에이전트와 개발자는 금지어 열에 나열된 단어를 코드 식별자와 문서 본문에 사용해서는 안 됩니다 (**MUST NOT**).

| 표준 용어 (한글) | 표준 용어 (영문 식별자) | 정의 | 금지어 |
| :--- | :--- | :--- | :--- |
| 프로필 이미지 키 | `ProfileImageKey` | 서버가 UUID v4와 정규화 확장자(`.jpg`, `.png`, `.webp`)로 생성하는 불변 저장소 파일 키 값 객체 | 아바타명, 썸네일명, 원본파일명 (`AvatarName`, `Thumbnail`, `OriginalFileName`) |
| 프로필 이미지 형식 | `ProfileImageType` | 허용된 이미지 포맷(`JPEG`, `PNG`, `WEBP`)과 표준 MIME 타입·확장자를 정의하는 열거형 | 이미지확장자 (`FileExt`, `MimeType`) |
| 프로필 이미지 URL | `ProfileImageUrl` | 클라이언트가 프로필 이미지를 조회하는 공개 API 경로(`/api/v1/profile-images/{fileName}`) | 아바타주소, 사진링크 (`AvatarUrl`, `PhotoLink`) |
| 프로필 이미지 저장소 | `ProfileImageStorage` | 프로필 이미지 바이트의 저장·조회·삭제를 추상화하는 저장소 포트 인터페이스 | 파일매니저, 업로더 (`FileManager`, `Uploader`) |
| 작성자 프로필 이미지 URL | `AuthorProfileImageUrl` | 게시물 응답에 표시하는 작성자의 프로필 이미지 URL(미등록 또는 탈퇴 회원은 `null`) | 글쓴이사진 (`WriterPhotoUrl`) |

---

## 2. 비즈니스 불변식 (규칙 R41–R47)

### 이미지 형식, 용량 및 안전한 파일 키 (`ProfileImageType` / `ProfileImageKey`)
- **R41 (허용 이미지 형식, 매직 바이트, 해상도 제한 및 실제 디코딩 검증)**: 시스템은 `JPEG`, `PNG`, `WEBP` 3가지 형식의 이미지 파일만 프로필 이미지로 허용해야 합니다 (**MUST**). 시스템은 업로드 바이트의 실제 매직 바이트 시그니처(`JPEG`: `FF D8 FF`, `PNG`: `89 50 4E 47 0D 0A 1A 0A`, `WEBP`: `RIFF`+`WEBP`)를 검증하고, 요청에 선언된 `Content-Type`이 실제 매직 바이트로 판별된 형식과 불일치하면 요청을 거절해야 합니다 (**MUST**). 시스템은 이미지 픽셀 버퍼를 메모리에 할당하기 전에 이미지 헤더 메타데이터로 가로·세로 해상도를 먼저 검사하여 각 축이 `1px` 이상 `4,096px` 이하(최대 `16,777,216`픽셀)인 경우에만 허용해야 합니다 (**MUST**). 시스템은 해상도 검증을 통과한 파일에 대해 이미지 라이브러리(`ImageIO` + `TwelveMonkeys WebP`)로 실제 디코딩을 수행하여 손상·절단·위조된 파일을 거절해야 합니다 (**MUST**).
- **R42 (프로필 이미지 용량 제한)**: 시스템은 업로드된 프로필 이미지 파일이 비어 있는 경우(0바이트) 요청을 거절해야 합니다 (**MUST**). 시스템은 프로필 이미지 파일 크기를 5MB(5,242,880바이트) 이하로 제한해야 합니다 (**MUST**).
- **R43 (UUID 파일 키 및 경로 탐색 차단)**: 시스템은 클라이언트가 전달한 원본 파일명을 저장 경로에 절대 사용해서는 안 됩니다 (**MUST NOT**). 시스템은 소문자 UUID v4와 허용 확장자(`.jpg`, `.png`, `.webp`) 조합만 `ProfileImageKey`로 허용하여 경로 탐색(`../`, 경로 구분자, 제어 문자)을 원천 차단해야 합니다 (**MUST**).

### 회원 상태 연계 및 트랜잭션 파일 정리
- **R44 (활성 회원 전용 변경 및 삭제 멱등성)**: 시스템은 활성 상태(`MemberStatus.ACTIVE`) 회원만 자신의 프로필 이미지를 업로드·교체·삭제하도록 허용해야 합니다 (**MUST**). 시스템은 이미 프로필 이미지가 없는 활성 회원의 삭제 요청을 오류 없이 정상 완료(멱등)로 처리해야 합니다 (**MUST**).
- **R45 (탈퇴 시 프로필 이미지 비식별화)**: 시스템은 회원 탈퇴 시 `Member`의 `profileImageKey`를 `null`로 비식별화해야 합니다 (**MUST**).
- **R46 (트랜잭션 정합성 기반 파일 정리 및 고아 파일 주기 청소)**: 시스템은 프로필 이미지 교체, 프로필 이미지 삭제, 회원 탈퇴 시 기존 저장 파일의 물리 삭제를 데이터베이스 트랜잭션 커밋 이후(`AFTER_COMMIT`)에만 수행해야 합니다 (**MUST**). 시스템은 신규 파일 저장 후 데이터베이스 트랜잭션이 롤백되면 방금 저장한 신규 파일을 롤백 이후(`AFTER_ROLLBACK`)에 정리해야 합니다 (**MUST**). 시스템은 삭제 실패나 롤백 전 프로세스 비정상 종료로 잔존한 고아 파일을 회수하기 위해 유예 기간(`grace-period`, 기본 1시간)이 경과한 저장소 파일 중 DB `members.profile_image_key`에서 참조되지 않는 파일만 배치 대조로 주기 청소해야 합니다 (**MUST**).
- **R47 (응답 노출 규칙)**: 시스템은 프로필 이미지가 등록된 활성 회원의 회원 응답과 게시물 응답에 `/api/v1/profile-images/{fileName}` 형식의 프로필 이미지 URL을 포함해야 합니다 (**MUST**). 시스템은 프로필 이미지가 미등록이거나 탈퇴 상태(`WITHDRAWN`)인 회원의 프로필 이미지 URL을 `null`로 반환해야 합니다 (**MUST**).

---

## 3. 규칙 강제 위치 (Enforcement Map)

| 규칙 ID | 요약 | 1차 강제 위치 (도메인 / 앱) | 2차 강제 위치 (경계 / DB) | 검증 테스트 위치 |
| :--- | :--- | :--- | :--- | :--- |
| **R41** | `JPEG`/`PNG`/`WEBP` 매직 바이트, `Content-Type` 일치, 헤더 해상도(`1~4,096px`) 선검증 및 실제 디코딩 검증 | `ProfileImageType.detect(byte[])`, `ProfileImageValidator.validate()` (`ImageReader` 2단계 검증) | 멀티파트 요청 수신 경계 | `ProfileImageValidatorTest`, `ProfileImageApiTest` |
| **R42** | 0바이트 거절 및 최대 5MB(5,242,880바이트) 제한 | `ProfileImageValidator.validate()` | Spring Multipart 크기 제한 및 `GlobalExceptionHandler` `413` 매핑 | `ProfileImageValidatorTest`, `GlobalExceptionHandlerTest`, `ProfileImageApiTest` |
| **R43** | UUID 파일 키 정규식 및 경로 탐색 차단 | `ProfileImageKey` 값 객체 생성자 | `LocalProfileImageStorage` 정규화 경로 접두사(`startsWith`) 검증 | `ProfileImageKeyTest`, `LocalProfileImageStorageTest`, `ProfileImageApiTest` |
| **R44** | 활성 회원 전용 변경 및 미등록 삭제 멱등성 | `Member.changeProfileImage()`, `Member.removeProfileImage()`, `MemberService` | `MemberRepository.findByIdAndStatus(..., ACTIVE)` | `MemberTest`, `MemberProfileImageServiceTest`, `ProfileImageApiTest` |
| **R45** | 회원 탈퇴 시 `profileImageKey` `null` 비식별화 | `Member.withdraw(Instant)` | DB `members.profile_image_key` `NULL` 허용 | `MemberWithdrawalTest`, `MemberRepositoryTest`, `ProfileImageApiTest` |
| **R46** | `AFTER_COMMIT` 기존 파일 삭제, `AFTER_ROLLBACK` 고아 파일 정리 및 유예 기간 기반 주기 고아 청소 | `ProfileImageDeletedEvent`·`ProfileImageStoredEvent`, `ProfileImageStorageEventListener`, `ProfileImageOrphanCleaner` | `@TransactionalEventListener` 및 `@Scheduled` `ProfileImageOrphanCleanupScheduler` (`MemberRepository.findReferencedProfileImageKeys`) | `MemberProfileImageServiceTest`, `ProfileImageStorageEventListenerTest`, `ProfileImageOrphanCleanerTest`, `ProfileImageOrphanCleanupIntegrationTest` |
| **R47** | 회원·게시물 응답 URL 노출 및 미등록·탈퇴 회원 `null` 반환 | `ProfileImageUrlResolver` / `MemberResult` / `PostService` 배치 해석 | `MemberResponse`, `PostResponse`, `PostSummaryResponse` | `PostServiceTest`, `ProfileImageApiTest`, `BlogPostFlowE2ETest` |
