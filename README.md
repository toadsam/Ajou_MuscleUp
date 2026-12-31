# 득근득근 MuscleUp

운동 기록이 캐릭터 성장과 랭킹, 실시간 라운지로 이어지는 피트니스 커뮤니티입니다. 혼자 기획하고 만들고 배포했고, 가입 회원은 55명입니다(2026-10-11 운영 API 기준).

![홈 로비. 오늘 출석 시작 버튼과 라운지 누적 입장, 오늘 출석, 3대 합계](docs/screenshots/home-lobby.webp)

| | |
|---|---|
| 기간 | 2025.09 ~ (첫 커밋 2025-09-03, 커밋 341개 · 2026-10-20 기준) |
| 인원 | 1명. 기획, UI, API, 인증, 배포, 운영 전부. 2026년 9월부터는 구현에 Claude Code 를 쓰고, 방향 · 설계 판단 · merge · 운영 확인은 직접 했습니다. AI 가 따를 작업 규칙과 자동 검증 장치를 어떻게 만들었는지는 [`docs/ai-workflow.md`](docs/ai-workflow.md)에 있습니다. |
| 배포 | https://musclehub.co.kr (프론트 Vercel, 백엔드 Railway, PostgreSQL) |
| 영상 | https://youtu.be/0X-BIADC1eQ |

## 주요 코드

1. [`RefreshTokenService.rotate()`](backend/src/main/java/com/ajou/muscleup/service/RefreshTokenService.java). Refresh 토큰 회전입니다. 동시 재발급으로 로그아웃이 나서 한 번 멈췄다가, 30초 유예와 재사용 감지를 붙여 다시 넣었습니다. 과정은 아래 "Refresh 토큰 회전을 멈췄다가 다시 넣은 과정"에 있습니다.
2. [`docs/BENCHMARKS.md`](docs/BENCHMARKS.md). 이 저장소가 주장하는 성능 수치 두 개를 직접 다시 잴 수 있는 스크립트와 실측표입니다. 목록 쿼리는 700배 빨라졌는데 한 페이지의 SQL 실행 시간 합은 2배에 그친 이유도 거기에 있습니다.
3. [`realtime/src/server.ts`](realtime/src/server.ts). REST와 분리한 Socket.IO 라운지 서버입니다. 백엔드가 서명한 입장권으로만 들어오고, 움직인 사람의 좌표만 100ms마다 방별로 보냅니다. 예전 구조(전원에게 전원 목록)가 100명에서 꺾이는 것을 측정한 기록이 아래에 있습니다.

## 주요 화면

| | |
|---|---|
| ![지금 해야 할 일, 캐릭터 미리보기, 라운지 미리보기](docs/screenshots/home-todo.webp) | ![실시간 라운지. 접속자, 핑, 미니맵](docs/screenshots/lounge.webp) |
| 첫 화면은 서비스 소개가 아니라 오늘의 할 일 목록입니다. 출석이 메인 액션이고 나머지 퀘스트가 그 아래에 있습니다. | 라운지입니다. 캐릭터가 같은 공간을 돌아다니고, 채팅과 이모트, 스티커, 파티 요청이 Socket.IO로 오갑니다. 왼쪽 위가 접속자 수와 핑입니다. |
| ![캐릭터. MASTER, Stage 8, Level 85](docs/screenshots/character.webp) | ![관리자 대시보드. 행동 추적, 검수, 출석 기록, 운영 자동화](docs/screenshots/admin.webp) |
| 운동 기록이 캐릭터로 표현됩니다. 티어, 단계, 점수는 `character_profiles` 컬럼 값 그대로입니다. 공개로 설정하면 랭킹에 오릅니다. | 관리자 화면은 조회용이 아니라 운영 콘솔입니다. 감사 로그, 신고 콘텐츠 검수, 프로그램 신청 상태, 이벤트 CMS, 예약 작업이 있습니다. |

이 밖에 이메일 인증과 Google 로그인, 월간 출석 로그와 연속 출석, 크루(초대코드, 가입 승인, 챌린지), 운동 자랑 게시판, 단백질 나눔, AI 인바디 분석(이미지와 PDF)과 운동 계획, 공유 링크, 로컬과 S3 이중 업로드가 있습니다. 2026년 10월에는 동아리 · 운동 모임 · 헬스장을 '짐' 한 구조로 묶고 식단 기록(음식 검색 · 바코드), 운동 기록, 러닝, 일일 퀘스트, 주간 보스를 더했습니다. 작업마다의 기록은 [`docs/fix-log.md`](docs/fix-log.md)에 있습니다.

![AI 인바디 분석. 현재와 목표 비교, 탄단지 비율, 하루 권장 섭취량](docs/screenshots/inbody.webp)

## 1.0 사용자 피드백과 2.0에서 반영한 것

1.0은 기능을 소개하고 분위기를 전달하는 랜딩 페이지였습니다. 그때는 그게 맞다고 생각했습니다. 써 본 사람들이 남긴 말이 네 가지 있었고, 그 말을 바탕으로 2.0을 만들었습니다.

| 사용자가 한 말 (1.0 발표자료 p.24) | 2.0에서 한 것 |
|---|---|
| "처음 사용할 때 어디서 뭘 해야 할지 몰랐어요" | 홈을 로비로 바꿨습니다. "오늘 출석 시작"이 첫 화면의 메인 액션이 됐습니다. |
| "다른 사람들과 더 많이 소통하고 싶어요" | 게시판으로는 같이 있다는 느낌이 안 났습니다. 실시간 라운지와 크루를 만들었습니다. |
| "내 운동 데이터를 더 자세히 보고 싶어요" | 숫자를 더 보여 주는 대신 기록이 자라는 것이 보이게 했습니다. 캐릭터 레벨, 티어, 진화, 공개 랭킹입니다. |
| "AI 답변이 나올 때까지 기다리는 게 길어요" | 아직 못 했습니다. 2.0에서 AI는 인바디 OCR이 추가되어 오히려 무거워졌습니다. 스트리밍 응답과 캐싱이 다음 과제입니다. |

네 가지 중 세 가지를 반영했습니다. 못 한 하나도 그대로 적어 두었습니다.

## 구조

```mermaid
flowchart LR
  User[브라우저] --> FE[React 19 + Vite PWA]
  FE -->|REST, 쿠키/Bearer| BE[Spring Boot 3.5]
  FE -->|Socket.IO| RT[Node Realtime]
  BE --> DB[(PostgreSQL / 로컬 MySQL)]
  BE --> S3[(로컬 업로드 / S3)]
  BE --> Mail[SMTP]
  BE --> Google[Google OAuth]
  BE --> OpenAI[OpenAI]
  RT --> Room[라운지 room state]
```

REST와 실시간을 다른 프로세스로 둔 이유가 있습니다. 라운지는 플레이어 위치, 채팅, 이모트처럼 초당 여러 번 바뀌는 상태이고, 나머지는 하루에 몇 번 바뀌는 상태입니다. 한 서버에 두면 위치 브로드캐스트가 인증, 출석, 게시판 요청과 같은 스레드 풀을 두고 경쟁합니다. 그래서 라운지 서버는 DB를 모릅니다. 백엔드가 서명한 입장권(`POST /api/realtime/ticket`)을 확인해 닉네임 · 레벨 · 방을 정하고, 방 상태를 메모리에 들고 있다가 `/status`로 접속자 수만 돌려줍니다. 클라이언트가 보낸 이름이나 레벨은 믿지 않습니다.

| 백엔드 | 프론트 | 실시간 |
|---|---|---|
| Java 17, Spring Boot 3.5, Spring Security, JPA, JWT, PDFBox, AWS SDK S3 | React 19, TypeScript, Vite, TanStack Query, Tailwind, Recharts, Socket.IO client, Vite PWA | Node, TypeScript, Socket.IO 4 |
| 컨트롤러 45개, 엔티티 62개, 테스트 117개 (2026-10-20 기준) | 페이지 53개 | 입장권 인증, 방별 전송 |

## Refresh 토큰 회전을 멈췄다가 다시 넣은 과정

Access 토큰은 짧게, Refresh 토큰은 HttpOnly 쿠키로 길게 두는 것까지는 교과서대로입니다. 여기에 Refresh 토큰을 쓸 때마다 새 토큰으로 갈아끼우는 회전을 처음부터 넣었습니다(2025-10-13, [`5857656`](https://github.com/toadsam/Ajou_MuscleUp/commit/5857656)). 훔친 Refresh 토큰이 두 번째 사용부터 401이 되니 보안 문서에 쓰기 좋은 기법입니다.

운영에서는 장애가 됐습니다. 같은 토큰을 든 재발급 요청 두 개가 거의 동시에 오면, 먼저 온 쪽이 토큰을 갈아끼우고 늦은 쪽은 방금 폐기된 토큰을 들고 와 401이 됩니다. 사용자 입장에서는 아무 이유 없이 로그아웃되는 것입니다. 클라이언트에는 재발급을 한 번으로 묶는 장치가 이미 있었지만(fetch 래퍼의 `refreshPromise`, axios의 `refreshing` 플래그) 둘은 서로 다른 변수였고, 앱 시작 때의 재발급과 홈 화면의 직접 재발급은 그 장치를 거치지 않았습니다. 탭이 여러 개면 탭마다 따로입니다. 실제 로그아웃이 이 중 어느 경로였는지는 기록을 남기지 못했습니다.

2026-04-01에 서버가 회전을 멈추고 같은 토큰을 돌려주게 했습니다([`bacef85`](https://github.com/toadsam/Ajou_MuscleUp/commit/bacef85)). 로그아웃은 멎었지만 재사용 감지를 잃었습니다. 다음 날에는 Refresh 토큰을 응답 본문과 localStorage로도 주고받는 예비 경로까지 넣어([`2e4fa65`](https://github.com/toadsam/Ajou_MuscleUp/commit/2e4fa65)) 보안으로는 뒷걸음이었고, 이 상태가 여섯 달 갔습니다.

2026-10-11에 다시 넣었습니다([`64e41f2`](https://github.com/toadsam/Ajou_MuscleUp/commit/64e41f2)). 토큰은 무작위 256비트 값이고 DB에는 SHA-256 해시만 저장하며 HttpOnly 쿠키로만 오갑니다. 쓸 때마다 새 토큰을 주되, 폐기 직후 30초 동안은 같은 이전 토큰으로 다시 와도 방금 만든 새 토큰을 돌려줍니다. 30초가 지난 뒤 폐기된 토큰이 오면 재사용으로 보고 그 사용자의 토큰을 모두 지웁니다.

남은 것도 적어 둡니다. '모두 지우기'는 지운 직후 같은 트랜잭션에서 401 예외를 던져 삭제가 롤백되는 결함이 있었고, 2026-12-06에 실제 DB 테스트로 재현해 고쳤습니다([#64](https://github.com/toadsam/Ajou_MuscleUp/pull/64)). 두 요청이 정말 동시에 들어오는 경우는 2026-12-12에 실제 DB로 재 봤습니다. 로그아웃은 없었지만 요청마다 새 토큰이 따로 생겨(동시 2개면 유효한 토큰 2개) 토큰 행을 잠그고 읽도록 고쳤습니다([기록](docs/fixes/2026-12-12-refresh-token-concurrent-rotation.md)). 30초라는 값은 측정으로 정한 것이 아닙니다. Access 토큰은 아직 localStorage에도 저장됩니다.

동시성을 먼저 확인하고 나서 보안 기법을 골라야 한다는 것을 배웠습니다.

## 성능 측정

재현 절차와 주의할 점, 원본 수치는 전부 [`docs/BENCHMARKS.md`](docs/BENCHMARKS.md)에 있습니다. 여기에는 결론만 적습니다.

### 목록 4개에 인덱스 추가. 쿼리는 700배, 한 페이지의 SQL 시간은 2배

자랑방, 공개 랭킹, 공유 인증 관리, 프로그램 신청 목록은 전부 `Pageable`인데 정렬 컬럼에 인덱스가 없었습니다. 회원이 50명이라 아무 화면도 느리지 않았지만, 문제가 생기기 전에 확인하려고 표당 20만 행을 넣고 측정했습니다.

| 쿼리 | 인덱스 없음 | 인덱스 + VACUUM |
|---|---:|---:|
| 자랑방 목록 | 60.21ms | 0.084ms |
| 공개 캐릭터 랭킹 | 58.56ms | 0.045ms |
| 프로그램 신청 | 56.87ms | 0.023ms |
| `count(*)` | 57.21ms | 57.45ms |

(PostgreSQL 17.4, 표당 20만 행, 7회 중앙값, 2026-09-02)

목록 쿼리는 700~2500배 빨라졌는데 `Page<T>`가 같이 실행하는 `count`는 그대로입니다. 그래서 한 페이지에 드는 SQL 실행 시간 합은 117ms에서 57ms로 2배 빨라지는 데 그쳤습니다. HTTP 응답이나 화면에서 잰 값이 아니라 `EXPLAIN ANALYZE`의 실행 시간입니다. 이제 그 시간의 대부분이 count 쪽이고 다음 병목은 정렬이 아니라 카운트입니다. 다만 count 계획에는 병렬 워커를 띄우는 시간이 섞였을 수 있어, 정확한 비율은 병렬을 끄고 다시 재야 합니다. 자랑방 목록은 2026년 10월에 조건이 많은 피드 쿼리로 바뀌었으므로 이 표는 9월의 단순 목록 쿼리 기준입니다. 인덱스 4개가 차지하는 디스크 21MB(표 239MB)도 같이 적었습니다. 한 번은 인덱스를 넣었더니 count가 2.6배 느려진 적이 있는데, `VACUUM`을 빼먹어서 visibility map이 없었고 `Index Only Scan`이 힙을 다시 읽은 것이었습니다. 이 경우도 문서에 있습니다.

### 라운지 동시접속. 9월 구조는 100명에서 꺾였고, 고친 뒤 다시 잼

앱이 이미 가진 `ping:check` 왕복으로 25명부터 300명까지 올리며 측정했습니다.

| 접속 | p95 | 서버 송신 | 1인당 바이트 | CPU |
|---:|---:|---:|---:|---:|
| 50 | 9ms | 12.2MB/s | 795 | 4.7% |
| 100 | 85ms | 63.3MB/s | 795 | 12.2% |
| 200 | 1115ms | 216.8MB/s | 796 | 13.5% |
| 300 | 55818ms | 376.1MB/s | 797 | 18.9% |

(서버 한 대, 루프백, 16초 × 3회 중앙값, 2026-09-02)

당시 설계 주기가 60ms라서 p95가 그 근처를 넘으면 체감이 깨집니다. 50명까지는 여유가 있고, 100명에서 이미 넘고, 300명에서는 사실상 동작하지 않았습니다. 1인당 바이트는 795로 고정인데 서버 송신량만 140배 뛴 것이 핵심입니다. 바뀐 것이 있을 때마다 전원에게 전원 목록을 보내니 전송량이 N²으로 커졌습니다. 무너질 때 서버 CPU는 코어 하나를 100%로 본 기준으로 18.9%였습니다. 다만 부하를 만드는 클라이언트가 같은 컴퓨터에서 돌았고 이벤트 루프 지연은 재지 않아서, 어느 자원이 먼저 막혔는지는 단정하지 않습니다.

고칠 곳은 페이로드였습니다. 2026-10-11에 움직인 사람의 좌표만 100ms마다 보내게 하고([`89bd39c`](https://github.com/toadsam/Ajou_MuscleUp/commit/89bd39c)) 방별로 나눠 보내게 했습니다([`52e4ca5`](https://github.com/toadsam/Ajou_MuscleUp/commit/52e4ca5)). 전체 목록은 입장 · 퇴장 · 프로필 변경 때만 보냅니다. 위 표는 고치기 전 수치입니다.

고친 뒤 값은 2026-12-12에 다시 쟀습니다. 원래 스크립트는 접속한 순간부터 받은 바이트를 세어서 입장 때 쏟아지는 전체 목록이 초당 송신량에 섞입니다. 그래서 입장이 끝난 뒤의 움직임과 입장 자체를 따로 세는 스크립트([`lounge-ramp-split.mjs`](realtime/bench/lounge-ramp-split.mjs))를 하나 더 만들었습니다.

| 접속 | p95 (9월 → 12월) | 움직임 송신 | 움직임 1인당 바이트 | 한꺼번에 입장하는 데 걸린 시간 |
|---:|---:|---:|---:|---:|
| 50 | 9ms → 6ms | 0.6MB/s | 55.6 | 0.4초 |
| 100 | 85ms → 16ms | 2.5MB/s | 55.5 | 2.2초 |
| 200 | 1115ms → 50ms | 10.0MB/s | 55.4 | 15.8초 |
| 300 | 55818ms → 측정 안 됨 | 측정 안 됨 | 측정 안 됨 | 119.5초 |

(서버 한 대, 루프백, 16초 × 3회 중앙값, 2026-12-12. 12월 값은 전원 입장이 끝난 뒤의 16초)

p95가 60ms를 넘는 지점이 100명에서 200명 밖으로 밀렸습니다. 다만 200명은 세 번 돌려 24ms · 27ms · 50ms가 나와서 여유가 크지 않습니다. 움직임 한 사람분은 795바이트에서 55바이트로 줄었습니다. 전원이 계속 움직이는 경우에는 지금도 N²이라, 100명 2.5MB/s가 200명에서 10.0MB/s가 됩니다.

다시 재면서 새로 찾은 약점은 입장입니다. 한 명이 들어올 때마다 방 전체에 전체 목록을 다시 보내기 때문에, N명이 한꺼번에 들어오면 전송량이 N³으로 커집니다(100명 370MB, 200명 2,948MB로 8배. 맨 먼저 접속한 한 명이 받은 양에 접속 수를 곱한 값이라 실제보다 크게 잡혔습니다). 200명이 모두 들어오는 데 15.8초, 300명은 약 2분이 걸렸고, 300명에서는 그 뒤 ping 표본이 하나도 잡히지 않았습니다. 원인은 확인하지 못했고, 300명은 여전히 된다고 말할 수 없습니다. 평소에는 드문 상황이지만 서버를 재시작하면 접속해 있던 전원이 동시에 다시 붙습니다. 이 부분은 아직 고치지 않았습니다.

9월 측정 때의 PC 상태 기록이 없고 예전 코드를 같은 날 다시 재지는 않았으므로 엄밀한 전후 비교는 아닙니다. 9월의 서버 송신에는 입장 목록이 섞여 있어 12월의 움직임 송신과 배수로 비교하지 않았습니다. 측정 과정과 전체 표는 [docs/BENCHMARKS.md](docs/BENCHMARKS.md)에 있습니다.

## 배포 중 겪은 문제

1.0은 Route 53, ACM, CloudFront, S3 정적 배포에 RDS를 붙였고, 지금은 Vercel과 Railway입니다. 그 사이에 세 번 막혔습니다.

- 인증서를 발급했는데 CloudFront가 못 고르는 문제. CloudFront는 us-east-1 인증서만 봅니다. 다른 리전에서 발급하면 잘못됐다는 표시 없이 그냥 목록에 안 나옵니다.
- 배포했는데 옛 화면이 나오고, 사람마다 다르게 보이는 문제. 엣지마다 캐시가 달랐습니다. Invalidation(`/*`)을 배포 절차에 넣었습니다.
- 키 하나가 없어서 서버가 아예 안 뜨는 문제. 로컬과 운영 설정이 한 파일에 섞여 있었습니다. prod 프로파일을 분리하고 값을 `${ENV_VAR}`로 받게 했습니다(JWT 비밀값에는 아직 기본값이 남아 있습니다. 남은 과제 참고). CORS 허용 목록도 같은 이유로 코드에서 빼서 `cors.allowed-origins` 설정으로 옮겼습니다. 프론트와 API 도메인이 갈리면 `setAllowCredentials(true)`와 정확한 출처 목록이 함께 있어야 쿠키가 실립니다.

## 남은 과제

- 피드백 네 번째 항목인 AI 응답 속도. 스트리밍과 캐싱을 아직 안 했습니다.
- 페이지네이션의 count. 커서 방식이나 근사 카운트로 바꿔야 합니다.
- 라운지 전송을 변경분만 보내게 바꾼 뒤의 부하 측정을 아직 안 했습니다. 모두가 움직이면 같은 방 안에서는 여전히 N²입니다.
- 백엔드 테스트는 117개(2026-10-20 기준)가 있지만 배포 빌드가 테스트를 건너뛰고 CI가 없습니다. 테스트 DB는 로컬 MySQL이고 운영은 PostgreSQL이라 종류도 다릅니다. 프론트와 실시간 서버에는 테스트가 없습니다. AI 인바디 품질은 [`docs/inbody-quality-playbook.md`](docs/inbody-quality-playbook.md)의 8개 케이스로 봅니다.
- 점수 · 주간 보스처럼 읽고 더해 저장하는 곳에 잠금이나 버전 칼럼이 없습니다. 동시 요청을 보는 테스트도 없습니다.
- 운영 DB 구조를 `ddl-auto=update`가 바꿉니다. Flyway는 데이터 이전에만 씁니다.
- 운영 설정의 JWT 비밀값에 기본값이 남아 있습니다. 환경변수가 없으면 서버가 뜨지 않게 해야 합니다. Access 토큰을 localStorage에서 빼는 일도 남았습니다.
- 초기 커밋 메시지가 성의 없습니다. 혼자 빠르게 개발하던 시기의 흔적이고, 2026년 8월부터는 무엇을 왜 바꿨는지 적고 있습니다.

## 실행하기

<details>
<summary>세 프로세스를 띄웁니다. 백엔드 8080, 실시간 4001, 프론트 5173</summary>

필요한 것: Java 17, Node 20 이상, Docker(로컬 PostgreSQL 용 — 저장소 맨 위에서 `docker compose up -d`). 이메일 인증, Google 로그인, AI, S3는 키가 있을 때만 켜집니다.

**백엔드.** `backend/src/main/resources/application-local.example.properties`를 `application-local.properties`로 복사해 값을 채웁니다(Git에서 제외되어 있습니다).

```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/muscleup
spring.datasource.username=muscleup
spring.datasource.password=muscleup
spring.jpa.hibernate.ddl-auto=validate
spring.flyway.enabled=true
spring.flyway.locations=classpath:db/migration/common,classpath:db/migration/postgresql
app.data-migrations.enabled=false
jwt.secret=충분히_긴_랜덤_문자열
cors.allowed-origins=http://localhost:5173
app.frontend-base-url=http://localhost:5173
app.cookie.secure=false
app.cookie.same-site=Lax
# 선택: spring.mail.* / openai.api.key / google.client-id, google.client-secret / app.s3.*
```

```bash
cd backend && ./gradlew bootRun        # Windows: .\gradlew.bat bootRun
```

**실시간 서버.** `PORT`(기본 4001), `ORIGIN`(기본 http://localhost:5173), `REALTIME_TICKET_SECRET`(백엔드와 같은 값, 32자 이상)을 봅니다. 로컬은 개발용 값으로 자동 동작합니다.

```bash
cd realtime && npm install && npm run dev
```

**프론트.** `VITE_API_BASE`, `VITE_REALTIME_URL`이 비어 있으면 위 기본 주소를 씁니다. Google 로그인은 `VITE_GOOGLE_CLIENT_ID`가 필요합니다.

```bash
cd frontend && npm install && npm run dev
```

운영 프로파일(`application-prod.properties`)은 DB, 메일, OpenAI, Google, S3 값을 환경변수로만 받습니다. JWT 비밀값은 환경변수가 없으면 저장소에 적힌 기본값으로 떨어지므로 운영에서는 반드시 `JWT_SECRET`을 넣어야 합니다. 벤치마크는 [`docs/BENCHMARKS.md`](docs/BENCHMARKS.md) 절차대로 하되, 운영 DB에서는 돌리지 않습니다.

</details>

<details>
<summary>폴더</summary>

```text
backend/   Spring Boot. config(Security, JWT, CORS), controller, service, entity, repository, sql(수동 SQL, bench), resources/db/migration(Flyway 데이터 이전)
frontend/  React. pages(53), components, lib(api.ts, installFetchAuth.ts), services, layouts
realtime/  Socket.IO. server.ts(이벤트, 100ms 위치 전송), auth.ts(입장권 확인), rooms.ts(room state), bench(부하 스크립트)
docs/      fix-log.md(수정 기록), fixes/(작업별 세부 기록), BENCHMARKS.md, ai-workflow.md, inbody-quality-playbook.md, 홈페이지 마스터 문서, screenshots
```

</details>

## 만든 사람

정재훈, 아주대학교. 다른 작업은 [포트폴리오](https://jaehun.co.kr)와 [GitHub](https://github.com/toadsam)에 있습니다.

코드와 화면은 포트폴리오 공개 목적이며, 별도 표기 전까지 무단 사용, 복제, 배포를 허용하지 않습니다.
