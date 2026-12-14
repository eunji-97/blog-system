# ADR-0010: 프로필 이미지 로컬 저장소 추상화, 매직 바이트 검증 및 트랜잭션 이벤트 기반 파일 정리

- **상태**: 채택됨 (Accepted)
- **날짜**: 2026-12-14

## 1. 배경
회원이 프로필 이미지를 업로드·교체·삭제하고, 회원 정보 및 게시물 응답에서 프로필 이미지 URL을 노출하며, 공개 엔드포인트로 이미지를 조회할 수 있어야 합니다.
로컬 개발·테스트 환경에서 외부 클라우드 의존성 없이 즉시 동작하면서도 향후 S3 같은 객체 스토리지로 교체할 수 있어야 하며, 위조 파일 업로드, 경로 탐색 공격, DB 롤백 시 고아 파일 잔존 문제를 구조적으로 차단해야 합니다.

## 2. 채택한 대안
- 시스템은 `com.blog.member.application.ProfileImageStorage` 인터페이스를 정의하고 1차 구현체로 로컬 디스크 기반 `LocalProfileImageStorage`를 제공해야 합니다 (**MUST**).
- 시스템은 저장 디렉터리 경로를 `storage.profile-image.root-dir` 프로퍼티로 외부 주입하고, 자동화 테스트(`test` 프로파일)에서는 격리된 임시 디렉터리를 사용해야 합니다 (**MUST**).
- 시스템은 업로드 파일에 대해 확장자나 `Content-Type`만 신뢰하지 않고 5MB(5,242,880바이트) 이하 용량 제한, 실제 바이트 시그니처(매직 바이트: `JPEG`, `PNG`, `WEBP`) 일치 검증, `ImageIO` + `TwelveMonkeys ImageIO WebP`(`3.15.3`) `ImageReader` 기반의 1단계 헤더 해상도 선검증(가로·세로 각 `1px`~`4,096px`, 최대 `16,777,216`픽셀)과 2단계 실제 디코딩 검증을 순서대로 수행해야 합니다 (**MUST**).
- 시스템은 원본 파일명을 폐기하고 서버 생성 UUID v4 + 정규화 확장자 조합의 `ProfileImageKey` 값 객체만 DB(`members.profile_image_key`)와 파일 시스템 경로에 사용해야 합니다 (**MUST**).
- 시스템은 `PUT /api/v1/members/me/profile-image`(업로드·교체), `DELETE /api/v1/members/me/profile-image`(삭제), `GET /api/v1/profile-images/{fileName}`(공개 조회, `SecurityConfig` `permitAll`) API를 제공해야 합니다 (**MUST**).
- 시스템은 기존 파일 삭제를 `ProfileImageDeletedEvent` + `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)`으로, DB 롤백 시 신규 업로드 파일 정리를 `ProfileImageStoredEvent` + `@TransactionalEventListener(phase = TransactionPhase.AFTER_ROLLBACK)`으로 즉시 처리하고, 삭제 실패나 롤백 전 프로세스 종료로 잔존한 고아 파일은 `ProfileImageOrphanCleaner` + `@Scheduled`(`ProfileImageOrphanCleanupScheduler`)로 유예 기간(`storage.profile-image.cleanup.grace-period`, 기본 `PT1H`)이 경과한 미참조 파일만 배치 청소해야 합니다 (**MUST**).
- 시스템은 `MemberResponse`의 `profileImageUrl`과 `PostResponse`·`PostSummaryResponse`의 `authorProfileImageUrl`에 프로필 이미지 URL(미등록·탈퇴 회원은 `null`)을 포함해야 합니다 (**MUST**).

## 3. 탈락한 대안
1. **클라이언트가 전달한 외부 이미지 URL 문자열만 저장**
   - 탈락 사유: 사용자가 직접 파일을 업로드할 수 없으며, 외부 URL 깨짐(hotlink 차단)·SSRF·혼합 콘텐츠(Mixed Content) 위험을 서비스가 제어할 수 없습니다.
2. **초기 단계부터 AWS S3 / Docker MinIO 연동 강제**
   - 탈락 사유: 로컬 실행 및 CI/테스트 복잡도가 크게 증가합니다. `ProfileImageStorage` 포트 인터페이스를 먼저 분리해 두면 추후 S3 구현체로 서비스 코드 수정 없이 교체할 수 있습니다.
3. **DB 트랜잭션 커밋 전에 기존 이미지 파일 즉시 삭제**
   - 탈락 사유: 기존 파일을 먼저 삭제한 뒤 DB 커밋이 실패해 롤백되면, 회원의 기존 프로필 이미지가 영구 유실되어 깨진 링크가 남습니다.
4. **이미지 파일을 DB `BLOB` 컬럼에 직접 저장**
   - 탈락 사유: 최대 5MB 바이너리가 `members` 테이블에 적재되면 DB 버퍼 풀과 백업 용량이 급격히 팽창하고, 게시물 목록 작성자 배치 조회(`findAllById`) 성능까지 악화됩니다.
5. **Spring 정적 리소스 핸들러(`file:` 매핑)로 직접 노출**
   - 탈락 사유: `ProfileImageKey` 도메인 검증, 표준 오류 JSON(`400`/`404`), `Cache-Control: immutable` 헤더, 향후 S3 스트리밍·리다이렉트 전환 일관성을 컨트롤러 계층에서 명시적으로 통제하기 어렵습니다.

## 4. 결정 근거 및 트레이드오프
- `ProfileImageStorage` 인터페이스 분리로 향후 S3/CloudFront 전환 시 `LocalProfileImageStorage`와 URL 해석기만 교체하면 도메인·서비스 로직은 변경하지 않아도 됩니다.
- `AFTER_COMMIT` / `AFTER_ROLLBACK` 이벤트 리스너는 기존 `ADR-0007`·`ADR-0008`의 이벤트 패턴과 일관되며, `MemberService`가 트랜잭션 동기화 인프라에 직접 결합하지 않도록 유지합니다.
- 트레이드오프 1: 다중 서버 인스턴스 수평 확장 환경에서는 로컬 디스크가 인스턴스 간 공유되지 않으므로, 운영 다중화 시점에 S3 구현체로 전환해야 합니다 (**MUST**).
- 트레이드오프 2: `AFTER_COMMIT`/`AFTER_ROLLBACK` 직전 프로세스 비정상 종료나 일시적 디스크 I/O 장애로 남은 고아 파일은 `ProfileImageOrphanCleanupScheduler`가 유예 기간(`grace-period`) 경과 후 배치 조회로 자동 회수하며, 유예 기간 설정으로 업로드 진행 중인 정상 파일의 오삭제를 방지합니다. 향후 수백만 파일 규모로 확장 시 삭제 Outbox 테이블이나 S3 Inventory 기반 배치로 보강할 수 있습니다 (**MAY**).
