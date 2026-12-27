# 2026-12-27 · API 주소를 같은 사이트로 옮기고 쿠키를 SameSite=Lax 로 — CSRF 방어 점검

액세스 토큰을 localStorage 에서 없애려다, 그 전에 풀어야 하는 문제를 찾아 먼저 처리한 기록이다.
코드 변경은 테스트 두 개와 주석 한 곳뿐이고, 나머지는 운영 설정 변경이다.

## 1. 왜 시작했나

화면이 액세스 토큰을 localStorage 에 두고 헤더로 보낸다(`Login.tsx` `storeSession`, `lib/api.ts`, `lib/installFetchAuth.ts`).
화면에 스크립트가 끼어들면 토큰을 읽어 갈 수 있다. 서버는 이미 httpOnly 쿠키 `accessToken` · `refreshToken` 도 내려 주고,
`JwtAuthenticationFilter.resolveToken` 은 헤더가 없으면 쿠키에서 토큰을 읽는다. 그래서 화면이 토큰을 들고 있을 이유가 없어 보였다.

## 2. 찾은 것

| 확인 | 결과 |
|---|---|
| 운영 빌드 파일(`/assets/index-HlxfRa52.js`)의 API 주소 | `https://ajoumuscleup-production.up.railway.app` |
| `frontend/.env.production` 의 `api.musclehub.co.kr` | DNS 에 없음(구글 DNS: Non-existent domain). Vercel 환경변수가 덮어쓰고 있었다 |
| Railway `APP_COOKIE_SAME_SITE` | `None` (사용자가 화면에서 확인) |
| 화면 코드 주석 | "Safari may fail cookie reads"(`Header.tsx`, `installFetchAuth.ts`) |

화면(`musclehub.co.kr`)과 API(`…up.railway.app`)가 서로 다른 사이트였다. `up.railway.app` 은 공용 접미사라 주소마다 다른 사이트다.
그래서 로그인 쿠키가 제3자 쿠키였고, 통하게 하려고 `SameSite=None` 을 쓰고 있었다. 사파리는 제3자 쿠키를 막으므로
localStorage 토큰이 사실상 유일한 로그인 수단이었다. 이 상태에서 토큰만 없애면 사파리 사용자는 새로고침마다 로그아웃된다.

`SameSite=None` + `csrf.disable()` + 쿠키 토큰 허용이 겹쳐, CSRF 방어의 첫 겹(브라우저가 쿠키를 안 붙임)이 없는 상태이기도 했다.

## 3. 한 일 (운영 설정, 사용자가 직접)

1. Railway 백엔드 서비스(`Ajou_MuscleUp`)에 커스텀 도메인 `api.musclehub.co.kr` 추가(포트 8080).
2. 가비아 DNS 에 CNAME `api` → Railway 가 준 값, TXT `_railway-verify.api` → 확인 값.
   - 도메인을 지웠다 다시 추가하면 CNAME 값이 바뀐다. 한 번 그렇게 돼서 가비아 값을 다시 맞췄다.
3. Vercel Production `VITE_API_BASE` 를 `https://api.musclehub.co.kr` 로 바꾸고 재배포. `VITE_REALTIME_URL` 은 그대로.
4. 로그인 유지 확인 뒤 Railway `APP_COOKIE_SAME_SITE` 를 `Lax` 로.

옛 주소(`ajoumuscleup-production.up.railway.app`)는 그대로 살아 있다. 쿠키가 옛 주소에 묶여 있어 사용자는 한 번 다시 로그인한다.

## 4. 확인한 것

| 확인 | 결과 |
|---|---|
| `https://api.musclehub.co.kr/ping` · `/api/gyms` | 200, 인증서 정상 |
| 재배포 뒤 운영 빌드 파일(`index-CCbVWMez.js`)의 API 주소 | `https://api.musclehub.co.kr` 6곳, 옛 주소 0곳 |
| 실시간 서버 주소(`realtime-DCFaWtDg.js`) | `adaptable-motivation-production-3c65.up.railway.app` 그대로 |
| 쿠키 없이 `POST /api/auth/logout` 의 `Set-Cookie` | 세 쿠키 모두 `Secure; HttpOnly; SameSite=Lax` |
| 로그인 → 새로고침 유지 | 사용자가 운영 화면에서 확인(`Lax` 로 바꾸기 전) |

## 5. 출처 검사 필터를 만들려다 그만둔 이유

쓰기 요청의 `Origin` 을 확인하는 필터를 계획했다. 만들기 전에 운영 서버에 요청을 보내 보니 이미 막고 있었다.

| 보낸 요청(`POST /api/auth/logout`, 쿠키 없음) | 결과 |
|---|---|
| `Origin: https://evil.example` | 403 `Invalid CORS request` |
| `Origin: null` | 403 |
| `Origin` 없음 + `Sec-Fetch-Site: cross-site` | 200 |

Spring 의 `CorsFilter` 는 허용 목록에 없는 `Origin` 이 붙은 요청을 컨트롤러 전에 거부한다(사전 요청뿐 아니라 실제 요청도).
브라우저는 다른 사이트로 가는 POST 에 `Origin` 을 반드시 붙이므로, 셋째 경우는 브라우저에서 생기지 않는다.
새 필터는 같은 일을 두 번 하는 코드가 될 뿐이라 만들지 않았다.

다만 이 방어는 CORS 설정의 부수 효과라, 설정이 느슨해지면 조용히 사라진다. 그래서 테스트로 고정했다.

## 6. 코드 변경

- `backend/src/test/java/com/ajou/muscleup/config/CorsOriginGuardTest.java` (새 파일, DB 없이 돈다)
  - 다른 사이트의 POST · PUT · PATCH · DELETE 는 403 이고 다음 단계로 넘어가지 않는다.
  - 비슷한 주소(`musclehub.co.kr.evil.example`, `http://…`, 다른 포트, `null`)도 거부한다.
  - 허용 출처와 `Origin` 없는 호출은 통과한다. 허용 목록에 `*` 가 있으면 설정을 만들지 못한다.
- `backend/src/test/java/com/ajou/muscleup/controller/CrossOriginRequestTest.java` (새 파일, 전체 서버를 띄운다)
  - 실제 보안 설정에서 로그인한 사용자의 다른 출처 요청이 403 `Invalid CORS request` 인지.
- `backend/src/main/java/com/ajou/muscleup/config/CorsConfig.java`: 이 목록이 CSRF 방어를 겸한다는 주석.

```diff
     // 쿠키(credentials)를 함께 보내므로 패턴/와일드카드가 아닌 정확한 출처만 허용한다.
+    // 이 목록은 CSRF 방어도 겸한다: 목록에 없는 Origin 이 붙은 요청은 CorsFilter 가 컨트롤러 전에 403 으로 거부한다.
+    // (Spring CSRF 토큰은 꺼져 있다. 쿠키 SameSite=Lax 와 이 거부가 두 겹이다 — CorsOriginGuardTest)
```

## 7. 읽기 요청(GET) 점검

`SameSite=Lax` 는 링크 이동 GET 에 쿠키를 붙이고, CORS 거부도 `Origin` 없는 GET 에는 걸리지 않는다.
그래서 GET 이 상태를 바꾸면 구멍이 된다. 컨트롤러의 `@GetMapping` 98개를 스크립트로 훑었다.

- 컨트롤러가 직접 저장 · 삭제를 부르는 GET: 없음.
- 서비스 안에서 저장이 일어나는 것(없으면 기본값을 만드는 종류):
  `CharacterServiceImpl.getOrCreateProfile`, `CollectionService.view`(지갑), `DailyQuestService.today`,
  `FriendServiceImpl.listMessages`(채팅방), `ShadowBossService.status`(주차 · 잡몹).
- `LoungeServiceImpl.getProfile` 은 부를 때마다 방문 기록(`LoungeVisitLog`)을 한 줄 남긴다. 통계가 흐려지는 정도.

한계: 메서드 이름과 같은 클래스의 도우미 한 단계까지만 본 자동 점검이다.

## 8. 지금 방어 상태와 남은 것

| 겹 | 상태 |
|---|---|
| 쿠키 `SameSite=Lax` | 적용 |
| 다른 출처의 쓰기 요청 거부(CORS) | 동작 중, 테스트로 고정 |
| 상태를 바꾸는 GET 없음 | 7절 범위에서 확인 |
| Spring CSRF 토큰 | 꺼져 있음 |
| 화면의 액세스 토큰 | 아직 localStorage 에 있음 — 다음 작업 |

- `CrossOriginRequestTest` 와 백엔드 전체 테스트는 로컬에서 돌리지 못했다(Docker 꺼짐). CI 에서 돈다.
- 아이폰 사파리에서의 로그인 유지는 확인하지 못했다.
- `docs/roadmap.md` 0절의 "`api.musclehub.co.kr` DNS 연결" 은 실시간 서버용으로 적힌 문구다. 이제 이 주소는 백엔드를 가리킨다.
