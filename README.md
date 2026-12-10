# blog-system

AI 에이전트를 활용한 **바이브 코딩(Vibe Coding)**과 **하네스 엔지니어링(Harness Engineering)** 적용을 학습하고 실습하는 Spring Boot 블로그 백엔드 프로젝트입니다.

단순히 AI에게 코드를 생성시키는 데 그치지 않고, **명확한 도메인·명세 문서 체계**, **자동화된 정적 분석·아키텍처·변이 테스트 하네스**, **베이비 스텝(Baby Step) 검증 루프**를 결합하여 AI와 협업할 때도 일관된 설계와 코드 품질을 유지하는 방법을 탐구합니다.

---

## 학습 목표

- **바이브 코딩 워크플로우 실습**: AI 에이전트와 작은 단계(Baby Step)로 요구사항을 구체화하고, 구현과 검증을 반복하며 소프트웨어를 발전시키는 협업 방식을 익힙니다.
- **하네스(Harness) 설계 및 적용**: AI가 생성한 코드가 아키텍처 경계, 코딩 컨벤션, 보안 규칙, 테스트 품질 기준을 벗어나지 않도록 기계적으로 강제하는 가드레일을 구축하고 운영합니다.
- **문서 기반 단일 진실 공급원(SSOT)**: 세션이 바뀌어도 동일한 맥락과 결정을 유지할 수 있도록 도메인·명세·ADR·계획·작업 일지를 구조화해 관리합니다.

---

## 적용 중인 하네스(Harness)

### 1. 프로젝트 가드레일
- [`GEMINI.md`](GEMINI.md): 기술 스택, 필수 검증 명령, ArchUnit 경계, JPA/보안 가드레일 고정
- **문서 작성 원칙**: RFC 2119(`MUST`/`MUST NOT`/`SHOULD`/`MAY`) 및 ASD-STE100(단일 요구사항, 능동태, 명확한 용어·단위) 준수
- **개발 원칙**: 백엔드 우선 구현, 베이비 스텝 단위 진행, 정상 경로와 예외 경로 자동화 테스트 동반 작성

### 2. 정적 분석 · 아키텍처 · 변이 테스트 게이트
모든 변경은 포맷팅, 정적 분석, 아키텍처 테스트, 자동화 테스트, 변이 테스트를 통과해야 합니다.

| 도구 | 역할 |
| --- | --- |
| **Spotless** | Google Java Format (AOSP) 기반 자동 코드 포맷팅 |
| **Checkstyle** | 코딩 스타일·네이밍 컨벤션 정적 분석 (`maxWarnings = 0`) |
| **PMD** | 소스 코드 구조·복잡도·잠재 결함 정적 분석 |
| **SpotBugs** | 컴파일된 바이트코드 기반 버그 패턴 탐지 |
| **ArchUnit** | 계층 의존성 경계, 순환 의존성 금지, 필드 주입 금지 자동 검증 ([`ArchitectureTest.java`](src/test/java/com/blog/ArchitectureTest.java)) |
| **PITest** | 도메인·서비스 로직 변이 테스트를 통한 테스트 결함 탐지력 검증 |

### 3. 문서 구조 (`docs/`)
- `docs/domain/`: 보편 언어(Ubiquitous Language), 금지어, 비즈니스 불변식과 강제 위치 ([`01-member.md`](docs/domain/01-member.md), [`02-refresh-token.md`](docs/domain/02-refresh-token.md), [`03-member-profile.md`](docs/domain/03-member-profile.md))
- `docs/spec/`: API 명세 및 검증 가능한 인수 조건(AC) ([`01-member-auth.md`](docs/spec/01-member-auth.md), [`02-refresh-token.md`](docs/spec/02-refresh-token.md), [`03-member-profile.md`](docs/spec/03-member-profile.md))
- `docs/adr/`: 아키텍처 의사결정 기록 (JWT Stateless, BCrypt, 값 객체 불변식, 계층 구조, DB 프로파일 분리, Refresh Token Rotation, 프로필 수정 및 이벤트 기반 토큰 폐기)
- `docs/plan/`: 단계별 구현·검증 체크리스트 ([`01-member-auth.md`](docs/plan/01-member-auth.md), [`02-refresh-token.md`](docs/plan/02-refresh-token.md), [`03-member-profile.md`](docs/plan/03-member-profile.md))
- `docs/journal/`: 날짜별 작업 일지, 논의, 트러블슈팅 기록
- `docs/explain/`: 커밋·PR 전 인지 부채 해소용 오프라인 학습 HTML 문서 (`/explain-diff`)

---

## 기술 스택

- **Language / Runtime**: Java 21 LTS
- **Framework**: Spring Boot `4.2.0` (Spring WebMVC, Spring Data JPA, Spring Security, Validation)
- **Auth**: Stateless JWT (`io.jsonwebtoken:jjwt-*` `0.13.0`), `BCryptPasswordEncoder`
- **Build**: Gradle `9.5.1` (Groovy DSL), Lombok
- **Database**:
  - `test` 프로파일: H2 인메모리 (`MODE=MySQL`, `ddl-auto: create-drop`)
  - `local` 프로파일: Docker MySQL `8.4` (`ddl-auto: update`)
  - `prod` 프로파일: MySQL (`ddl-auto: validate`)
  - 모든 프로파일에서 `spring.jpa.open-in-view: false` 유지

---

## 구현 진행 현황

### 1차 MVP: 회원 · 기본 인증
- [x] 프로젝트 뼈대 및 6종 품질 하네스(Spotless, Checkstyle, PMD, SpotBugs, ArchUnit, PITest) 구축
- [x] Phase 1: 회원 도메인 값 객체(`Email`, `RawPassword`, `PasswordHash`, `Nickname`)
- [x] Phase 2: `Member` JPA 엔티티 및 `MemberRepository`
- [x] Phase 3: 공통 예외 체계 및 전역 예외 처리기(`GlobalExceptionHandler`)
- [x] Phase 4: Stateless JWT(`JwtTokenProvider`, `JwtAuthenticationFilter`) 및 Spring Security 설정
- [x] Phase 5: 회원 가입 유스케이스 및 API (`POST /api/v1/members`)
- [x] Docker MySQL `8.4` 로컬 개발 환경 연동
- [x] Phase 6: 회원 로그인 API (`POST /api/v1/auth/login`)
- [x] Phase 7: 내 정보 조회 API (`GET /api/v1/members/me`)
- [x] Phase 8: 전체 인증 흐름 E2E 통합 검증

### 2차 확장: 리프레시 토큰 회전(Rotation) · 재사용 탐지 · 로그아웃
- [x] 설계 문서 작성 (`docs/domain/02-refresh-token.md`, `docs/spec/02-refresh-token.md`, `docs/adr/0006-refresh-token-rotation-jpa.md`, `docs/plan/02-refresh-token.md`)
- [x] Phase 1: `RefreshTokenHash`, `RefreshToken` JPA 엔티티 및 `RefreshTokenRepository`
- [x] Phase 2: `RefreshTokenGenerator`(32B `SecureRandom`), `RefreshTokenHasher`(SHA-256) 및 만료 설정(14일)
- [x] Phase 3: `AuthService` 로그인 확장, 토큰 회전·패밀리 재사용 탐지(`noRollbackFor = AuthException.class`) 및 멱등 로그아웃
- [x] Phase 4: `POST /api/v1/auth/refresh`, `POST /api/v1/auth/logout` 웹 API 및 `SecurityConfig` 확장
- [x] Phase 5: 전체 리프레시 토큰 수명주기 E2E 통합 검증 (10단계 무세션 검증)

### 3차 확장: 회원 프로필 수정 (닉네임 수정 · 비밀번호 수정)
- [x] 설계 문서 작성 (`docs/domain/03-member-profile.md`, `docs/spec/03-member-profile.md`, `docs/adr/0007-member-profile-update-and-event-revocation.md`, `docs/plan/03-member-profile.md`)
- [x] Phase 1: 닉네임 수정 도메인·서비스·API (`PATCH /api/v1/members/me/nickname`, 본인 동일 닉네임 멱등 처리)
- [x] Phase 2: 비밀번호 수정 도메인, `MemberPasswordChangedEvent` 및 `RefreshTokenRevocationEventListener`(전 기기 리프레시 토큰 일괄 폐기)
- [x] Phase 3: 비밀번호 수정 서비스·API (`PATCH /api/v1/members/me/password`, 현재 비밀번호 `400` 검증·동일 비밀번호 거절·동일 트랜잭션 폐기)
- [x] Phase 4: 다중 기기 프로필·비밀번호 수정 전체 E2E 통합 검증

---

## 로컬 실행 및 검증

### 1. 환경 변수 및 로컬 설정 파일 준비
민감정보(`.env`, `application-local.yml`)는 `.gitignore`로 추적에서 제외되어 있습니다.

```bash
cp .env.example .env
cp src/main/resources/application-local.yml.example src/main/resources/application-local.yml
```

`.env`와 `src/main/resources/application-local.yml`에 로컬용 DB 비밀번호 및 32바이트 이상 JWT 서명 키를 설정합니다.

### 2. Docker MySQL 기동 및 애플리케이션 실행

```bash
docker compose up -d
./gradlew bootRun
```

### 3. 하네스 검증 실행

```bash
# 코드 포맷 적용 + 정적 분석 + ArchUnit + 자동화 테스트 (H2)
./gradlew spotlessApply check

# 변이 테스트
./gradlew pitest
```
