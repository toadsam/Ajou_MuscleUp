# DB 데이터 이전 (Flyway)

`config/DataMigrationRunner.java` 가 **Hibernate(ddl-auto=update) 다음에** 실행한다.

- 새 테이블 · 칸 → 엔티티에 추가하고, **같은 PR 에 `postgresql/` 이전 파일도 쓴다**(아래 "옮기는 중").
- 그 칸을 채우거나 옮기는 일(예: 아주대 짐 만들기, 기존 글에 gym_id 넣기), Hibernate 가 못 하는 변경(칸 이름 바꾸기 · 지우기 · 제약 조건) → 여기 SQL 로.

## 옮기는 중 (#85)
표 모양을 Hibernate 가 아니라 이전 파일이 정하도록 옮기고 있다. 지금은 환경마다 다르다.

| 환경 | 표를 만드는 것 | Hibernate |
|---|---|---|
| 테스트 · 로컬 | Flyway 가 먼저 `V0`(기준선)부터 | `validate` — 검사만 |
| 운영 | Hibernate(`update`), 그다음 Flyway | 칸을 알아서 추가 |

- `postgresql/V0__baseline_schema.sql` 은 표 64개를 만드는 기준선이다. 빈 DB 에서만 실행되고, 이미 쓰던 DB 는 건너뛴다.
- 엔티티에 칸 · 표를 넣으면 `postgresql/` 에 새 번호로 SQL 을 쓴다. 안 쓰면 테스트가 `Schema-validation: missing column` 으로 실패한다.
- 그 SQL 은 `ADD COLUMN IF NOT EXISTS` · `CREATE TABLE IF NOT EXISTS` 로 쓴다. 운영은 아직 Hibernate 가 먼저 칸을 만들기 때문에, 그냥 `ADD COLUMN` 이면 "이미 있다"로 서버가 뜨지 않는다.
- 로컬도 PostgreSQL 이다(저장소 맨 위 `docker-compose.yml`). `mysql/` 에는 더 쓰지 않는다 — 폴더는 #85 를 마칠 때 지운다.
- 로컬 DB 를 처음부터 다시 만들려면 `docker compose down -v` 뒤 `docker compose up -d`. 서버를 켜면 `V0` 부터 다시 돈다.

## 규칙
- 파일 이름: `V{번호}__{설명}.sql`. 번호는 공통 · DB 별 폴더를 통틀어 겹치지 않게 1씩 올린다.
- 두 DB(로컬 MySQL, 운영 Postgres)에서 같은 SQL 이 돌면 `common/`, 아니면 같은 번호로 `mysql/` · `postgresql/` 에 각각.
- **한 번 배포한 파일은 고치지 않는다**(체크섬이 바뀌면 서버가 안 뜬다). 고칠 일이 있으면 새 번호로.
- 여러 번 돌아도 같은 결과가 나오게(`WHERE ... IS NULL`, `NOT EXISTS`) 쓴다.
- 운영 배포 전: Railway 에서 DB 스냅샷.
