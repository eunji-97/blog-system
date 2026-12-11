# 명세 문서 04 — 회원 탈퇴 (What)

이 문서는 인증된 회원의 **회원 탈퇴** API 범위와 검증 가능한 인수 조건(`AC47`–`AC57`)을 정의합니다.
모든 용어는 `docs/domain/01-member.md`, `docs/domain/02-refresh-token.md`, `docs/domain/03-member-profile.md`, `docs/domain/04-member-withdrawal.md`의 보편 언어를 따릅니다.

---

## 1. API 범위

| 기능 | HTTP 메서드 및 경로 | 인증 필요 여부 | 요청 바디 | 정상 응답 |
| :--- | :--- | :--- | :--- | :--- |
| 회원 탈퇴 | `DELETE /api/v1/members/me` | 필수 (`Authorization: Bearer <AccessToken>`) | `currentRawPassword` | `204 No Content` |

---

## 2. 검증 가능한 인수 조건 (AC47–AC57)

### 2.1 회원 탈퇴 (`DELETE /api/v1/members/me`)
- **AC47**: 시스템은 유효한 Bearer 액세스 토큰과 현재 저장된 `PasswordHash`와 일치하는 `currentRawPassword`로 탈퇴 요청을 수신하면 회원의 상태를 `WITHDRAWN`으로 변경하고 `withdrawnAt`을 UTC 시각으로 기록하며 `email`, `nickname`, `passwordHash`를 `null`로 비식별화한 뒤 HTTP 상태 코드 `204 No Content`를 반환해야 합니다 (**MUST**).
- **AC48**: 시스템은 회원 탈퇴가 완료되면 동일 트랜잭션 안에서 해당 회원이 보유한 모든 토큰 패밀리(다중 기기 포함)의 활성 리프레시 토큰을 일괄 폐기해야 합니다 (**MUST**). 시스템은 탈퇴 완료 이후 기존 리프레시 토큰으로 `POST /api/v1/auth/refresh` 요청을 수신하면 HTTP 상태 코드 `401 Unauthorized`로 거절해야 합니다 (**MUST**).
- **AC49**: 시스템은 회원 탈퇴 완료 이후 기존 이메일과 기존 원문 비밀번호로 `POST /api/v1/auth/login` 요청을 수신하면 HTTP 상태 코드 `401 Unauthorized`와 `INVALID_CREDENTIALS` 표준 오류 JSON으로 거절해야 합니다 (**MUST**).
- **AC50**: 시스템은 회원 탈퇴 완료 이후 기존 액세스 토큰으로 `GET /api/v1/members/me`, `PATCH /api/v1/members/me/nickname`, `PATCH /api/v1/members/me/password`, `DELETE /api/v1/members/me` 요청을 수신하면 HTTP 상태 코드 `404 Not Found`와 `MEMBER_NOT_FOUND` 표준 오류 JSON으로 거절해야 합니다 (**MUST**).
- **AC51**: 시스템은 회원 탈퇴 완료 이후 탈퇴한 회원이 기존에 사용하던 동일한 이메일과 동일한 닉네임으로 `POST /api/v1/members` 요청을 수신하면 신규 활성 회원을 생성하고 HTTP 상태 코드 `201 Created`와 신규 회원의 `id`, `email`, `nickname`을 JSON으로 반환해야 합니다 (**MUST**).
- **AC52**: 시스템은 2명 이상의 회원이 순차적으로 탈퇴하여 `email`과 `nickname`이 `null`로 비식별화되더라도 데이터베이스 고유성 제약조건 오류 없이 모든 탈퇴 요청을 정상 처리해야 합니다 (**MUST**).
- **AC53**: 시스템은 `currentRawPassword`가 현재 저장된 `PasswordHash`와 일치하지 않는 탈퇴 요청을 수신하면 HTTP 상태 코드 `400 Bad Request`와 `INVALID_CURRENT_PASSWORD` 표준 오류 JSON으로 거절해야 합니다 (**MUST**). 시스템은 비밀번호 불일치 시 회원의 상태, 개인정보, 리프레시 토큰을 변경해서는 안 됩니다 (**MUST NOT**).
- **AC54**: 시스템은 `currentRawPassword`가 비어 있거나 공백 문자열이거나 요청 본문이 누락된 탈퇴 요청을 수신하면 HTTP 상태 코드 `400 Bad Request`로 거절해야 합니다 (**MUST**).
- **AC55**: 시스템은 `Authorization` 헤더가 누락되었거나 유효하지 않거나 만료된 토큰으로 탈퇴 요청을 수신하면 HTTP 상태 코드 `401 Unauthorized`로 거절해야 합니다 (**MUST**).
- **AC56**: 시스템은 유효한 Bearer 액세스 토큰의 회원 식별자가 데이터베이스에 활성 회원으로 존재하지 않으면 HTTP 상태 코드 `404 Not Found`와 `MEMBER_NOT_FOUND` 표준 오류 JSON으로 거절해야 합니다 (**MUST**).

### 2.2 공통 보안 및 무상태 규칙
- **AC57**: 시스템은 회원 탈퇴 요청을 처리하는 동안 HTTP 세션(`JSESSIONID` 쿠키)을 생성해서는 안 됩니다 (**MUST NOT**). 시스템은 응답 본문과 `toString()` 로그에 `currentRawPassword` 또는 `PasswordHash`를 포함해서는 안 됩니다 (**MUST NOT**).
