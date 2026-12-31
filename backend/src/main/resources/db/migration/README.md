# DB 데이터 이전 (Flyway)

표 모양(테이블 · 칸 · 제약 · 인덱스)은 **이 폴더의 SQL 파일이 정한다.** 서버가 켜질 때 Flyway 가 먼저 새 파일을 적용하고,
그다음 Hibernate 가 엔티티와 DB 가 맞는지 검사만 한다(`ddl-auto=validate`). 테스트 · 로컬 · 운영이 모두 같다(#85).

- 새 테이블 · 칸 → 엔티티에 넣고 **같은 PR 에 `postgresql/` 에 새 번호로 SQL 을 쓴다.** 안 쓰면 `Schema-validation: missing column` 으로 테스트도 서버도 뜨지 않는다.
- 칸 지우기 · 이름 바꾸기 · 제약 · 인덱스 · 데이터 채우기도 전부 여기 SQL 로.
- 검사는 표 · 칸 · 타입까지만 본다. 제약 · 인덱스가 엔티티와 다른 것은 잡지 못하니 SQL 을 쓸 때 직접 맞춘다.

## 기준선
- `postgresql/V0__baseline_schema.sql` 은 표 64개를 만드는 기준선이다. 빈 DB(테스트 · 새 로컬)에서만 실행된다.
- 이미 쓰던 DB(운영)는 기록(`flyway_schema_history`)에 "버전 0 까지 됨"이 있어 건너뛴다. 운영 구조가 `V0`~`V7` 결과와 같은 것은 2026-12-31 에 비교했다(docs/fix-log.md).
- 로컬 DB 는 저장소 맨 위 `docker-compose.yml`. 처음부터 다시 만들려면 `docker compose down -v` 뒤 `docker compose up -d` — 서버를 켜면 `V0` 부터 다시 돈다.
- 설정은 `application.properties` 한 곳에 있다(테스트만 `application-test.properties` 에 같은 줄이 따로 — 테스트는 공통 파일을 읽지 않는다).
- 예전에는 Hibernate 가 표를 만들고(`ddl-auto=update`) 그다음에 `DataMigrationRunner` 가 Flyway 를 돌렸다. MySQL 용 `mysql/` 폴더와 함께 2026-12-31 에 지웠다(#85).

## 규칙
- 파일 이름: `V{번호}__{설명}.sql`. 번호는 공통 · DB 별 폴더를 통틀어 겹치지 않게 1씩 올린다.
- 새 파일은 `postgresql/` 에 쓴다. `common/` 의 `V1` · `V3` 은 MySQL 과 같이 쓰던 때의 파일이고, 운영 기록에 있어서 옮기거나 지우지 않는다.
- **한 번 배포한 파일은 고치지 않는다**(체크섬이 바뀌면 서버가 안 뜬다). 고칠 일이 있으면 새 번호로.
- 여러 번 돌아도 같은 결과가 나오게(`WHERE ... IS NULL`, `NOT EXISTS`) 쓴다.
- 운영 배포 전: Railway 에서 DB 스냅샷.

## 칸을 지울 때 (PR 두 번)
1. **코드부터**: 엔티티 · 요청 · 응답 · 화면에서 그 칸을 뺀다. 칸은 DB 에 남긴다(`validate` 는 DB 에 남는 칸을 문제 삼지 않는다). 배포하고 문제없는지 본다. 여기까지는 되돌릴 수 있다.
2. **그다음 SQL**: 새 번호로 `ALTER TABLE ... DROP COLUMN IF EXISTS ...`. 그 칸의 값은 되돌릴 수 없다.

순서를 바꾸거나 한 번에 하면, 배포 중에 예전 서버가 사라진 칸을 읽다가 오류가 난다. 첫 사례: `V8`(출석의 강도 · 자랑 멘트, PR #126 → `V8`).
