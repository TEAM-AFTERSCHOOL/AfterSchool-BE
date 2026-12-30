# AGENTS.md

AI 에이전트(Claude Code 등)가 이 저장소에서 작업할 때 따르는 규칙입니다.
모든 코드는 개발자 검토를 거쳐 머지됩니다. 에이전트는 초안 작성자이며, 결정권자가 아닙니다.

## 프로젝트

- Spring Boot 4.2 / Java 21 / Gradle
- JPA + PostgreSQL, Redis, Spring Security, springdoc-openapi
- 기본 패키지: `com.teamafterschool.afterschool`

### 명령어

| 목적 | 명령 |
|---|---|
| 컴파일 | `./gradlew compileJava` |
| 테스트 | `./gradlew test` |
| 전체 빌드 | `./gradlew build` |

`@SpringBootTest`, `@DataRedisTest`, `FlywayMigrationTest`는 PostgreSQL 또는 Redis가 필요합니다. `docker compose up -d`로 띄우고 실행합니다.
띄울 수 없으면 단위 테스트(`@WebMvcTest`, 순수 JUnit)로 검증하고, 통합 테스트는 CI 결과를 확인합니다.

### 패키지 구조

```
com.teamafterschool.afterschool
├── domain/{도메인명}/
│   ├── controller/
│   ├── service/
│   ├── repository/
│   ├── entity/
│   └── dto/
└── global/
    ├── common/      # ApiResponse, BaseEntity
    ├── config/
    ├── exception/   # BusinessException, ErrorCode, GlobalExceptionHandler
    └── security/    # handler/, jwt/ 포함
```

## 작업 범위

### 에이전트가 작성 가능 (개발자 리뷰 필수)

- DTO, Controller, Repository, 설정 클래스
- 테스트 코드
- Swagger/OpenAPI 문서, README 등 문서
- 리팩터링 중 동작이 바뀌지 않는 변경
- 버그 수정: 코드의 동작이 아래 근거에 적힌 동작과 달라서 근거대로 고치는 것. 재현 테스트를 함께 작성한다.
  - 근거: `확정` 상태의 `DECISIONS.md` 항목(대체된 부분 제외), API 명세, 기대 동작이 적혀 있고 사람이 확인한 이슈
  - 작업 보고에 어떤 근거를 따랐는지 적는다.
  - 근거가 없거나, 여러 뜻으로 읽히거나, 근거끼리 다르면 수정하지 말고 개발자에게 묻는다.
  - 수정하려면 "설계 합의 후 작성"의 다른 항목을 추가·변경해야 하는 경우에는 그 절차를 따른다.

### 설계 합의 후 작성 (먼저 제안하고 승인받기)
- `global/security/**` 인증/인가 (시크릿 값 제외)
- `**/service/**`의 비즈니스 규칙 추가/변경 (위 "버그 수정" 조건을 만족하면 제외)
- `@Transactional` 경계 추가/변경
- 엔티티 연관관계, 테이블 구조 변경
- Redis 캐시/락 전략, 동시성 처리
- 외부 API 연동

이 영역은 다음 순서를 따릅니다.

1. 요구사항, 엣지 케이스, 설계안을 제시하고 코드는 수정하지 않는다.
2. 개발자가 설계를 확정한다.
3. 확정된 시나리오를 테스트로 먼저 작성하고 개발자가 확인한다.
4. 테스트를 통과하도록 구현한다.
5. 되돌리기 어렵거나 팀 합의가 필요한 결정은 `DECISIONS.md`에 기록한다.

### 에이전트가 수정하지 않음 (제안만 가능)

- 시크릿, `application-prod*.yaml`, `.env*`
- `.github/workflows/**`, `.claude/settings.json`, `AGENTS.md`, `DECISIONS.md`의 기존 결정 내용
- CLAUDE.md
  (새 결정 추가 제안은 가능)
- 이미 머지된 `src/main/resources/db/migration/` 파일

## 코드 규칙

- 엔티티에 `@Setter` 금지. 생성은 정적 팩토리 메서드 또는 빌더, 상태 변경은 의도가 드러나는 메서드로.
- 엔티티 기본 생성자는 `@NoArgsConstructor(access = AccessLevel.PROTECTED)`.
- 연관관계는 기본 `FetchType.LAZY`.
- Controller는 Service만 호출하며 비즈니스 로직을 두지 않는다.
- Controller에서 엔티티를 직접 반환하지 않고 DTO로 변환한다.
- 예외는 `global/exception`의 공통 예외와 ErrorCode를 사용한다.
- 서비스 클래스는 `@Transactional(readOnly = true)` 기본, 쓰기 메서드에만 `@Transactional`.
- 비즈니스 로직을 추가하거나 바꾸면 해당 단위 테스트를 함께 작성한다.

### DB 마이그레이션 (Flyway)
- 엔티티의 필드, 컬럼, 제약조건, 연관관계, 테이블을 추가·변경·삭제하면 같은 작업에서 Flyway 마이그레이션 파일을 함께 작성한다.
  엔티티만 바꾸고 마이그레이션을 빼먹지 않는다.
- 위치: `src/main/resources/db/migration/`
- 파일명: `V{번호}__{설명}.sql` (예: `V3__add_course_table.sql`). 번호는 기존 최댓값 + 1, 설명은 snake_case 영어.
- 이미 머지된 마이그레이션 파일은 수정하거나 삭제하지 않는다. 고칠 내용이 있으면 새 버전 파일을 추가한다.
- 데이터가 있는 테이블에 `NOT NULL` 컬럼을 추가하면 기본값 또는 기존 데이터 채우기 SQL을 같은 파일에 넣는다.
- 컬럼·테이블 삭제, 이름 변경, 타입 변경처럼 데이터가 사라질 수 있는 변경은 먼저 제안하고 승인받는다.
- 테이블 구조는 `ddl-auto`가 아니라 마이그레이션으로만 바꾼다. `ddl-auto`를 `update`나 `create`로 바꿔서 해결하지 않는다.
- 작업 보고에 어떤 엔티티 변경에 어떤 마이그레이션 파일을 붙였는지 적는다.

## Git

- 이슈를 먼저 만들고(한 기능당 하나), 그 이슈 번호로 `develop`에서 브랜치를 만든다.
- 브랜치: `feature/{이슈번호}_{설명}`. 버그 수정과 설정 작업은 `fix/`, `chore/`를 같은 형식으로 쓴다.
- 커밋 메시지: `타입:: 제목` (예: `fix:: 헤더가 안 보이는 버그 수정`). 콜론은 두 개다.
  - 타입: `feat`(기능), `fix`(버그 수정), `refactor`(리팩터링), `test`(테스트), `docs`(문서), `chore`(프로젝트 세팅), `rename`(파일 생성·구조 변경), `remove`(기능 삭제), `release`(버전 릴리즈), `merge`(머지)
  - 제목은 한국어로 50자 이내, "~수정", "~추가"처럼 끝맺는다. `어떻게`보다 `무엇을`, `왜`를 적는다.
  - 대상을 밝힐 때는 제목 앞에 `[대상]`을 붙인다. (예: `fix:: [PeriodService] 종료 시각 검증 수정`)
- PR 제목과 머지 커밋은 이슈 번호를 넣어 `타입:: (#이슈번호) 제목`으로 쓴다. (예: `feat:: (#48) 수강 신청·설문 기간 API 추가`) 일반 커밋에는 이슈 번호를 넣지 않는다.
- 커밋과 푸시는 개발자가 요청할 때만 한다.
- 작업 시작 전 `git fetch` 후 브랜치가 최신 `origin/develop` 기준인지 확인하고, 뒤처져 있으면 개발자에게 알린다.
- `develop`을 머지한 뒤에는 `AGENTS.md`, `DECISIONS.md`의 변경을 확인하고, 브랜치의 기존 작업이 새 규칙을 지키는지 다시 점검한다.
- `main`, `develop`에 직접 푸시하지 않는다. 항상 PR로 머지한다.
- PR 본문에 에이전트가 작성한 부분과 사람이 설계한 부분을 구분해 적는다.

## 결정 기록

설계상 되돌리기 어렵거나 팀 합의가 필요한 결정은 `DECISIONS.md`를 먼저 확인하고,
기존 결정과 충돌하는 구현은 하지 않는다. 충돌이 필요하면 개발자에게 먼저 알린다.
