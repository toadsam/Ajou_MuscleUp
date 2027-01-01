# CLAUDE.md — 득근득근(Ajou MuscleUp)

아주대 헬스 동아리 커뮤니티 서비스. 출석 → 캐릭터 성장 → 실시간 라운지가 핵심 루프.
이 문서는 Claude 와 함께 작업할 때의 **하네스**(작업 규칙 · 실행 방법 · 검증 절차 · 함정)다.

```text
frontend/  React 19 + Vite + Tailwind 3 (TypeScript)
backend/   Spring Boot 3.5 (Java 17) — 로컬 · 테스트 · 운영 모두 Postgres(로컬은 docker compose)
realtime/  Socket.IO 라운지 서버
docs/      fix-log.md(수정 요약) · fixes/(코드 단위 세부 기록) · screenshots · 설계 문서
scripts/   verify.sh(검증)
```

---

## 1. 작업 루프 (모든 수정에 적용)

1. **원인부터 증명한다.** 추측으로 고치지 않는다. 재현하거나 측정해서 근거를 잡는다
   (브라우저에서 측정, 콘솔 실험, 로그, 코드 위치). 근거는 기록에 그대로 쓴다.
2. **고친다.** 기능 · 라우트 · API · 데이터 구조는 요청이 없는 한 바꾸지 않는다.
3. **검증한다.** `bash scripts/verify.sh` (빠르게: `--quick`).
   - 타입 검사 0 오류
   - 린트는 "바꾸기 전보다 늘지 않았는가"로 본다(원래 있던 오류가 많음)
   - 빌드 통과
4. **화면으로 확인한다.** 바뀐 화면을 데스크톱 + 모바일(375px)에서 직접 띄워 본다.
5. **기록한다.** `docs/fix-log.md` 맨 위에 항목 추가: 불편 → 원인 → 고친 방법 → 확인한 방법 / 아직 못 한 것.
   - 여러 파일을 고치는 큰 작업은 `docs/fixes/` 에 코드 단위 세부 기록(diff 포함)을 따로 남기고 fix-log 에서 링크한다.
   - Stop 훅(`.claude/hooks/require-fix-log.sh`)이 코드가 기록보다 새것이면 작업 종료를 막는다.
6. **확인 못 한 건 숨기지 않는다.** 로그인 필요·실기기 필요 등으로 못 본 부분은 기록과 답변에 명시한다.

사용자 규칙: 답변은 한국어. 커밋 · push · 파일/브랜치 삭제 · reset 같은 되돌리기 어려운 작업은 먼저 묻는다.

---

## 2. 로컬 실행

미리보기 서버로 띄운다(`.claude/launch.json`): `frontend`(5173) · `backend`(8080) · `realtime`(4001).
세 개 모두 켜져 있어야 로그인 · 캐릭터 · 라운지가 동작한다. 데이터가 안 뜨면 먼저 서버 상태를 본다:

```bash
curl -s -o /dev/null -w "%{http_code}\n" http://localhost:8080/ping
```

- **백엔드 프로필 함정**: 이 PC 에 `SPRING_PROFILES_ACTIVE=mysql` 환경변수가 있어 그냥 `bootRun` 하면
  DataSource 오류가 난다. 반드시 `local` 로 덮어써서 실행한다(launch.json 에 반영됨).
- **로컬 DB 는 Docker 의 PostgreSQL**: 서버를 켜기 전에 저장소 맨 위에서 `docker compose up -d`. 표는 Flyway 가 만든다.
  이 PC 에는 `SPRING_DATASOURCE_USERNAME` · `PASSWORD`(예전 MySQL 용) 환경변수도 있어 설정 파일을 이긴다 — launch.json 이 개발용 값으로 덮어쓴다.
  새 DB 는 비어 있다: 아주대 짐은 `V2` 가 관리자 계정이 있을 때만 만들므로 로컬에는 없다. 조회는 `docker exec muscleup-local-db psql -U muscleup -d muscleup`.
- **로그인**: Google 로그인은 사용자가 직접 한다(Claude 가 계정 정보를 입력하지 않는다).
- **로그인 없이 볼 수 있는 확인용 화면**
  - `/dev/avatars` — 픽셀 아바타 모든 변형(개발 서버에서만 열림)
  - `/attendance/share/<slug>` — 공개 출석 공유 카드. slug 는 로컬 DB 에서 읽기 전용으로 조회:
    `SELECT share_slug FROM attendance_logs WHERE shared ORDER BY id DESC LIMIT 3;`

---

## 3. 디자인 시스템 "짐 플로어(v2)"

헬스장 소재(고무 매트 · 볼트 철판 · 화이트보드 · 메이플 플랫폼 · 국제 규격 원판 색)로 만든 게임형 UI.
시안: claude.ai 아티팩트 "득근득근 게임 UI 시안"의 v2 줄.

- **색**: `tailwind.config.js` 에서 색 계열 자체를 재정의했다. 새 코드는 의미 이름을 쓴다:
  `steel-*`(바탕·글자), `plate-red`(주요 행동·25kg), `plate-yellow`(강조·티어·보상), `plate-green`(성공),
  `plate-blue`(정보·라운지), `chalk`, `board-*`(화이트보드). 원판 색은 의미가 있을 때만.
- **서체**: `font-display`(Black Han Sans, 한글 제목) · `font-num`(Big Shoulders, 숫자·영문 라벨) ·
  본문 IBM Plex Sans KR · `font-pen`(Nanum Pen Script, 화이트보드 제목에만).
- **부품**(`src/index.css`): `.dg-steel` `.dg-well` `.dg-rubber` `.dg-whiteboard` `.dg-platform`
  `.dg-btn` + `.dg-btn-primary|-steel` `.dg-chip` · 인터랙션 `.dg-rise` `.dg-pop` `.dg-lift`
  `.dg-plate-in` `.dg-loading-plates` · 초크 가루는 `.dg-btn-primary`/`.dg-chalk-burst` 클릭 시 자동.
- **공용 컴포넌트**: `components/gym/Barbell.tsx`(+ `plates.ts`), `components/gym/CountUp.tsx`,
  `hooks/useInView.ts`(callback ref), `hooks/useCountUp.ts`.
- **금지**: 반투명 유리 카드 · 블러 · 네온 글로우 · 장식 그라데이션 · 이모지 UI 아이콘 ·
  한글에 넓은 자간 · 카드 안 카드(한 단계까지) · 개발자용 문구 노출(`/api/...`, `ROLE_*`).
- **움직임**: 짧게(≤600ms), 의미 있는 순간에. `prefers-reduced-motion` 은 전역에서 꺼진다.
- **아바타**: `components/avatar/pixelAvatar.ts` 가 24×32 픽셀 리프터를 그린다. 데이터→그림 규칙은
  파일 머리 주석과 fix-log 참고. 바꾸면 `/dev/avatars` 로 확인.
  운동 세션의 동작(스쿼트 · 벤치 등 2프레임)과 실제 무게 원판은 `spec.action` · `lib/liftMotion.ts` — `/dev/avatars` "운동 동작" 줄.
  기구 · 옆모습 동작은 `pixelPoses.ts` 관절 좌표 데이터, 종목 그림은 `lifts/ExerciseIcon` · 팁은 `lib/exerciseGuide.ts` — "종목 그림" 줄.
- **홈 헬스장 꾸미기**: 물품 목록 · 얻는 조건은 백엔드 `GymDecorItem.java`, 슬롯 위치 · 픽셀 그림은 `components/gymMap/decor.ts` — 같은 코드로 둘 다 고친다.
  기본 시설과 걷는 길은 슬롯으로 쓰지 않는다. 얻었는지는 기록에서 계산한다(따로 저장 안 함).

---

## 4. 알려진 함정

- **백엔드 테스트는 Docker 를 켜고 돌린다**: `backend\gradlew.bat -p backend test`. 테스트 DB 는 Testcontainers 가 띄우는 PostgreSQL(운영과 같은 종류)이고,
  `build.gradle` 이 테스트 JVM 의 프로필을 `test` 로 고정해서 이 PC 의 `SPRING_PROFILES_ACTIVE`(mysql/local)에 영향받지 않는다. 같은 테스트가 GitHub Actions(`.github/workflows/backend-test.yml`)에서도 돈다.
  Docker Desktop 이 `AppData\Local\Docker\run` 의 `.sock` 파일을 못 지운다며 멈추면, 끄고 `run` 폴더 이름을 바꾼 뒤 다시 켠다(공장 초기화는 누르지 않는다).
- **목록 API 를 새로 만들면 `ListQueryCountTest` 에 한 줄 넣는다**: 3줄일 때와 9줄일 때 SQL 횟수가 같아야 한다(N+1, #125). LAZY 연관은 `default_batch_fetch_size=100` 이 묶어 읽지만, 반복문 안에서 저장소를 부르는 코드는 못 줄인다 — 번호를 모아 한 번에 조회한다. 이 값은 운영 · 테스트 설정 파일 양쪽에 있다.
- **API 문서는 springdoc 이 컨트롤러에서 만든다**(`/swagger-ui/index.html`, `/v3/api-docs`). 기본은 꺼짐이고 `local` 프로필에서만 켜진다(`application.properties`) — 운영에서 켜지 않는다. 공통 머리말은 `config/OpenApiConfig`.
- **테스트는 운영용 `application.properties` 를 읽지 않는다**: `src/test/resources/application.properties` 가 같은 이름이라 가린다. 그 파일에 넣은 기본값을 테스트로 확인하려면 `ApiDocsToggleTest` 처럼 `spring.config.location=file:src/main/resources/` 를 준다.
- **소셜 로그인은 `SocialLoginService` 로만 사용자를 찾는다**(공급자 · 회원 번호 → 인증된 이메일 → 새 가입). 이메일 없는 가입은 `…@users.musclehub.invalid`(`emailPlaceholder`) — 메일을 보내지 말고 화면엔 `lib/displayEmail.ts` 로. 카카오는 `KAKAO_*`(서버) · `VITE_KAKAO_REST_KEY`(화면)가 있어야 켜진다.
- **로그인 토큰(액세스 · 리프레시)은 httpOnly 쿠키로만** 오간다. 프론트에서 `accessToken` · `refreshToken` 을 저장하거나 `Authorization` 헤더로 보내지 않는다. localStorage `user` 에는 이메일 · 닉네임 · 역할만(화면 표시용).
  쿠키가 통하려면 화면과 API 가 같은 사이트여야 한다(운영 API 는 `api.musclehub.co.kr`, 쿠키 `SameSite=Lax`). CSRF 는 SameSite 와 CORS 의 다른 출처 거부(`CorsOriginGuardTest`)로 막는다 — GET 으로 상태를 바꾸는 API 를 만들지 않는다.
- **실시간 서버는 입장권으로만 들어간다**: 백엔드 `POST /api/realtime/ticket` → 실시간 서버가 서명 확인.
  두 서버에 같은 `REALTIME_TICKET_SECRET`(32자 이상)이 필요하다. 로컬은 개발용 값으로 자동 동작.
  클라이언트가 보낸 닉네임 · 레벨 · 이메일은 믿지 않는다. 브로드캐스트에 이메일을 싣지 않는다.
  라운지 방(광장 `square` · 모임 `gym:{id}`)도 입장권의 `room` 으로만 정한다(백엔드가 멤버 확인). 방을 나누는 코드를 바꾸면
  `realtime/bench/room-isolation.mjs`(`npm run check:rooms`, 개발 모드 서버)로 섞이지 않는지 본다.
- **로컬 타입 검사가 통과해도 Vercel 에서 실패할 수 있었다**: 이 PC 상위 폴더(`C:/Users/jk636/node_modules/@types`)를 TypeScript 가 끌어왔다. 지금은 `@types/node` 를 프로젝트에 넣고 tsconfig `"types"` 를 고정했다. 새 전역 타입이 필요하면 tsconfig `types` 에 명시한다.
- **배포 빌드는 `VITE_API_BASE` · `VITE_REALTIME_URL` 이 없으면 멈춘다**(`vite.config.ts`). 급할 땐 `SKIP_API_ENV_CHECK=1`.
- **DB 데이터 이전은 `backend/src/main/resources/db/migration`**(Flyway 가 먼저 적용하고 Hibernate 는 `validate` 로 검사만 — 테스트 · 로컬 · 운영 모두). 표 모양은 이전 파일이 정한다: 새 칸은 엔티티에 넣고 **같은 PR 에 `postgresql/` 이전 파일도** — 빠뜨리면 테스트도 서버도 뜨지 않는다. 칸 지우기 · 채우기 · 옮기기도 SQL 로. 배포한 SQL 파일은 고치지 않는다(규칙: 그 폴더 README).
- **enum 칸에 새 값을 넣을 땐 DB 제약부터**: enum 칸에는 `CHECK (role IN (...))` 제약이 걸려 있다(기준선 `V0` 에 들어 있다). 새 값만 코드에 넣으면 저장할 때 실패한다 → 같은 PR 에 제약을 푸는 이전 SQL(예: `V2__gyms_and_ajou_club.sql` 1번)을 넣는다.
- **"짐(Gym)" = `WorkoutCrew`**: 동아리 · 운동 모임 · 헬스장 · PT 가 같은 테이블(`type`). 권한은 `GymPermissionService` 한 곳에서(역할 OWNER · STAFF · MEMBER). 운동 모임 화면(`/api/crew`)은 CREW 만, 짐 API 는 `/api/gyms`.
- **서비스 워커(PWA) 시험은 Chrome 에서**: 앱 안 미리보기 브라우저는 새로고침마다 Cache Storage 를 비워 결과가 거짓으로 좋게 나온다. 빌드본은 `frontend-built`(4173)로 띄우고 Chrome 에서 `localhost:4173` 으로 본다. 화면 HTML 은 NetworkFirst(`vite.config.ts`) — `navigateFallback` 을 되살리지 않는다.
- **사용자를 가리키는 새 테이블을 만들면 탈퇴에도 넣는다**: `AccountDeletionService` 가 개인 데이터를 일괄 삭제한다(사용자 행은 "탈퇴한 회원"으로 남김). 빠뜨리면 탈퇴 뒤에도 개인정보가 남거나 FK 때문에 탈퇴가 실패한다. `AccountSafetyTest` 에 확인을 추가한다.
- **운영 DB 볼륨은 작다(Railway Postgres, 5GB — 2026-10-12 전에는 500MB)**: 바뀌지 않는 큰 참고 데이터는 DB 에 넣지 않는다. 32만 줄을 한 트랜잭션으로 넣다가 WAL 로 볼륨이 가득 차 DB 가 1시간 30분 멈췄다(docs/fixes/2026-10-12-food-search-incident.md). 대량 쓰기가 꼭 필요하면 작은 트랜잭션으로 나누고, 넣기 전에 볼륨 남은 공간을 사용자에게 확인한다. 로컬 DB 에는 한도가 없어 테스트로는 드러나지 않는다.
- **음식 검색은 서버 메모리(`FoodCatalogService`)**: `resources/food/foods.tsv.gz` 는 손으로 고치지 않고 `scripts/food/build_food_catalog.py` 로 다시 만든다(scripts/food/README.md). 화면에 출처(`FOOD_DATA_CREDIT`)를 빼지 않는다(K-FIND · 공공누리 조건). `food_items` 표 · `FoodItem` 은 이미 배포한 V5 때문에 빈 채로 남긴 것 — 쓰지 않는다. 테스트는 `food.catalog.load-on-startup=false`.
- **식단 바코드는 식약처 식품안전나라 C005(이름 · 회사만) → 음식 검색 DB 로 영양값**(`BarcodeService`). 키 `FOODSAFETY_API_KEY`(Railway · 로컬은 `application-local.properties`)는 주소 경로에 들어가므로 서버에서만 부르고 주소 · 예외 메시지를 로그에 남기지 않는다. 키가 없으면 503 으로 꺼진다. 테스트는 `BarcodeProductSource` 를 가짜로.
- **창 안 부품에 `<form>` 을 겹치지 않는다**: 음식 추가 창처럼 `DialogFrame` 안이 이미 form 이면 안쪽 입력은 `onKeyDown` 으로 Enter 를 받는다(겹친 form 은 바깥 저장을 건드려 창이 닫혔다).
- **다른 사용자에게 가는 응답에 이메일을 싣지 않는다**: "내 것인가"는 서버가 `mine` 으로, 신고 · 차단 대상은 `authorId` 로(예전 자랑방 `authorEmail` 을 바꿨다). 처리방침에 "이메일은 보여 주지 않아요"라고 썼다.
- **운영 사이트(musclehub.co.kr)를 짧은 간격으로 반복 조회하지 않는다**: 배포를 기다리며 10초마다 조회했더니 Vercel 보안 확인(봇 판정)에 걸려 같은 PC 의 브라우저까지 막혔다. 배포 확인은 백엔드 · 실시간 서버 주소로, 화면은 한두 번만.
- **웹 푸시는 `push/PushService` 한 곳에서만 보낸다**(하루 2개 · 종류별 끄기 · 밤 10시~아침 8시 금지 규칙이 거기 있다). 운영 키는 Railway `PUSH_VAPID_PUBLIC_KEY` · `PUSH_VAPID_PRIVATE_KEY`(없으면 꺼짐, 바꾸면 모든 구독이 무효). 알림 받는 서비스 워커는 `public/push-sw.js`(vite `workbox.importScripts`). 새 알림은 요청 중에 직접 보내지 말고 `PushService.PushEvent` 를 남긴다.
- **다른 사람에게 보이는 캐릭터 겉모습은 `AvatarLookService` 한 곳에서**(장착 민소매 · 칭호, 운동 직후 1시간 펌핑). 친구 · 모임 · 라운지 입장권 · `/api/character/me` 가 같이 쓴다. 새 화면에 다른 사람 캐릭터를 그리면 여기서 `tank` · `pumped` 를 받아 `AvatarRenderer` 에 넘긴다.
- **"지금 운동 · 러닝 중"(`/api/live`)은 서버 메모리에만 있다**(3분, `LiveActivityService`). 백엔드를 여러 대로 늘리면 공유 저장소로 옮겨야 한다. 응답에 이메일 · 사용자 번호 · 무게를 싣지 않는다.
- **"오늘"은 한국 시간(KST)**: 백엔드는 `TimeConfig` 의 `Clock` 을 쓴다. `LocalDate.now()` 를 새로 쓰지 않는다.
- **오류 문구와 알림**: `alert()` 대신 `lib/toast.ts`, 오류는 `lib/httpError.ts`(`httpError`/`friendlyError`)로 한국어 문장만 보여 준다.
- **이름**: 운동 모임 · 공동구매 · 응원 으로 통일(코드 식별자는 그대로 둬도 됨).

- **공유 카드(러닝 · 출석)는 캔버스에 직접 그린다**(`lib/photoCard.ts` + `components/share/PhotoShareEditor.tsx`).
  html2canvas 는 CSS `filter` 등을 못 그려 저장본이 달라졌다 — 공유 이미지에 다시 쓰지 않는다.
  사진 위 워터마크(왼쪽 위)는 하나만, 꾸밈 상자 · 스티커 없이(사용자 결정). 다른 주소 사진은 캔버스를 막으므로
  내려받아 `blob:` 주소로 그린다(출석 사진은 `/api/files/proxy`). 캔버스용 글꼴은 `loadCardFonts()` 로 먼저 받는다.
- **Web Share(`navigator.share`)는 사용자가 방금 누른 직후에만 열린다.** 버튼 핸들러에서 공유 전에
  `await` 를 하지 않는다. 필요한 파일은 미리 만들어 둔다. 페이지 로드 시 자동 공유는 항상 실패한다.
- **`AttendanceShareView.tsx` 의 `ShareData` 는 출석 공유 데이터 타입**이라 DOM 의 Web Share 타입과
  이름이 겹친다. Web Share 쪽은 별도 타입을 쓴다.
- **줄바꿈이 파일마다 다르다(CRLF/LF/섞임, 일부 BOM).** 편집할 때 원래 줄바꿈과 BOM 을 유지한다.
  통째로 다시 쓰는 스크립트는 diff 를 폭발시킨다.
- **이모지가 `??` 로 깨진 소스가 있다**(커밋 `2de4f34`). 그 문자열을 다른 로직이 쓰고 있을 수 있으니
  고칠 때 영향 범위를 먼저 본다.

---

## 5. 남은 일

백로그는 GitHub 이슈다(`gh issue list`). 급한 순서는 라벨 `P1`(이번 주) · `P2`(이번 달) · `P3`(언젠가).

- 고치다가 새로 찾은 문제는 재현한 뒤 이슈로 올린다. fix-log 의 "아직 못 한 것"에만 적어 두지 않는다 — 적을 땐 이슈 번호를 같이 쓴다.
- 확인만 하면 되는 일(실제 기기 · 운영 확인)은 체크리스트 이슈 하나로 묶는다.
- 이슈를 올리는 것은 공개 저장소에 글을 쓰는 일이라 먼저 묻는다. 악용 방법은 적지 않는다.
- fix-log 는 한 일의 기록만 남긴다(예전 "남은 문제" 표는 2026-12-28 에 이슈 #82~#92 로 옮겼다).
