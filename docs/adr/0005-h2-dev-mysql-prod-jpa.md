# ADR-0005: 테스트 H2·로컬 Docker MySQL·운영 MySQL 프로파일 분리 및 OSIV 비활성화

- **상태**: 채택됨 (Accepted — 2026-12-09 보완)
- **날짜**: 2026-12-09

## 1. 배경
자동화 테스트는 외부 데이터베이스 컨테이너 없이 빠르게 반복 실행되어야 하며, 로컬 실행과 운영 환경에서는 실제 MySQL 데이터베이스를 안정적으로 연동해야 합니다.
또한 JPA 기본 설정인 Open Session In View(`open-in-view: true`)의 유지 여부를 결정해야 합니다.

## 2. 채택한 대안
- 시스템은 자동화 테스트 환경(`test` 프로파일)에서 인메모리 H2 데이터베이스(`MODE=MySQL`, `ddl-auto: create-drop`)를 사용해야 합니다 (**MUST**).
- 시스템은 로컬 실행 환경(`local` 프로파일, Git 추적 제외 `application-local.yml`)에서 Docker MySQL `8.4` 컨테이너(`127.0.0.1:3308`, 데이터베이스 `blogdb`, `ddl-auto: update`)에 연결해야 합니다 (**MUST**).
- 시스템은 `.env` 파일과 `spring.config.import: optional:file:.env[.properties]`로 로컬 MySQL 접속 정보를 주입하고 소스 코드에 데이터베이스 비밀번호를 하드코딩해서는 안 됩니다 (**MUST NOT**).
- 시스템은 운영 프로파일(`prod`)에서 MySQL 드라이버(`mysql-connector-j`)와 `ddl-auto: validate`를 사용해야 합니다 (**MUST**).
- 시스템은 모든 프로파일에서 `spring.jpa.open-in-view: false`를 유지해야 합니다 (**MUST**).

## 3. 탈락한 대안
1. **자동화 단위·통합 테스트 시 Docker MySQL 필수 구동**
   - 탈락 사유: 매 테스트 실행마다 컨테이너 의존성과 실행 비용이 발생하여 베이비 스텝 피드백 루프가 느려집니다.
2. **별도 `mysql` 프로파일로 로컬 MySQL 연결 분리**
   - 탈락 사유: 로컬 애플리케이션 실행마다 별도 프로파일을 수동 지정해야 하므로, 사용자 합의로 기본 `local` 프로파일(`application-local.yml`)에서 바로 Docker MySQL에 연결하도록 단순화했습니다.
3. **`spring.jpa.open-in-view: true` 유지**
   - 탈락 사유: HTTP 요청이 끝날 때까지 DB 커넥션을 점유하여 커넥션 풀 고갈 위험을 높이고, 웹 계층에서 의도치 않은 지연 로딩 쿼리를 숨깁니다.
4. **운영 환경에서 `ddl-auto: update` 사용**
   - 탈락 사유: 운영 데이터베이스 스키마가 애플리케이션 기동 시 자동 변경되어 데이터 손실이나 테이블 잠금 장애를 유발할 수 있습니다.

## 4. 결정 근거 및 트레이드오프
- 자동화 테스트(`test`)는 H2 `MODE=MySQL`로 빠른 검증 속도를 유지하고, 로컬 실행(`local`)은 Docker MySQL `8.4`를 연결해 실제 MySQL 방언·제약조건·데이터 영속화를 즉시 확인할 수 있습니다.
- 로컬 호스트의 `3306`(로컬 `mysqld`) 및 `3307`(기존 `project-mysql` 컨테이너) 포트 충돌을 피하기 위해 `blog-mysql` 컨테이너는 `127.0.0.1:3308` 포트를 사용합니다.
- 트레이드오프: 로컬 실행 시 `docker compose up -d`로 MySQL 컨테이너가 기동되어 있어야 하며, 추후 운영 배포 전 단계에서 Testcontainers MySQL 통합 테스트를 추가할 수 있습니다 (**MAY**).

## 5. 개정 이력
- **2026-12-09 (초안)**: 로컬·테스트 H2(`MODE=MySQL`), 운영 `prod` MySQL(`ddl-auto: validate`), OSIV 비활성화 채택
- **2026-12-09 (보완)**: 사용자 승인에 따라 로컬 실행(`application-local.yml`)을 Docker MySQL `8.4`(`127.0.0.1:3308`, `ddl-auto: update`)로 전환하고, 자동화 테스트(`test`) H2 및 운영(`prod`) `validate` 전략은 유지
