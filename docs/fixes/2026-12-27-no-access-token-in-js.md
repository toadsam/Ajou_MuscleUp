# 2026-12-27 · 화면이 액세스 토큰을 다루지 않게 — localStorage 저장과 Authorization 헤더 제거

앞 단계: [API 주소를 같은 사이트로 옮기고 쿠키를 SameSite=Lax 로](2026-12-27-same-site-api-and-csrf.md).
그 작업으로 쿠키가 어느 브라우저에서나 통하게 됐고, 이 문서는 그 위에서 화면의 토큰을 없앤 기록이다.

## 1. 무엇이 문제였나

화면은 로그인 응답 본문의 액세스 토큰을 localStorage `user.accessToken` 에 저장하고, API 를 부를 때마다 `Authorization: Bearer …` 로 보냈다.
localStorage 는 그 페이지의 자바스크립트면 누구나 읽는다. 화면에 스크립트가 끼어들면(XSS · 오염된 패키지) 토큰을 밖으로 가져갈 수 있다.

서버는 같은 토큰을 httpOnly 쿠키 `accessToken` 으로도 내려 주고, `JwtAuthenticationFilter.resolveToken` 은 헤더가 없으면 쿠키에서 읽는다.
즉 화면이 토큰을 들고 있을 필요가 없었다. 필요했던 이유(사파리가 다른 사이트 쿠키를 막음)는 앞 단계에서 없앴다.

## 2. 바꾼 것 (화면 6개 파일, 서버는 그대로)

| 파일 | 바꾼 것 |
|---|---|
| `frontend/src/lib/installFetchAuth.ts` | `getAccessToken` · `setAccessToken` · `applyAuthHeader` 삭제. 갱신 응답 본문을 읽지 않는다. `scrubStoredRefreshToken` → `scrubStoredTokens`(예전에 저장된 `accessToken` 도 지움) |
| `frontend/src/lib/api.ts` | 토큰을 읽고 저장하던 함수와 요청 인터셉터 삭제. 401 → 갱신 → 다시 요청은 그대로 |
| `frontend/src/pages/Login.tsx` | `storeSession` 이 `accessToken` 을 저장하지 않는다. `LoginResponse` 타입에서 `token` · `refreshToken` 제거 |
| `frontend/src/components/ProtectedRoute.tsx` | `/api/auth/me` 에 헤더를 붙이지 않는다. "로그인한 적 있는 기기인가"는 `email` 로 본다 |
| `frontend/src/layouts/Header.tsx` | `buildAuthHeaders` 삭제, `UserState.accessToken` 제거 |
| `frontend/src/pages/About.tsx` | 로그인 여부 판단에서 `accessToken` 제거 |

요청을 보내는 부분은 이렇게 됐다(`installFetchAuth.ts`).

```diff
-    const effectiveInitHeaders = applyAuthHeader(url, toHeadersObject(init?.headers));
-    const effectiveInit: RequestInit = isApiRequest(url)
-      ? { ...init, credentials: init?.credentials ?? "include", headers: effectiveInitHeaders }
-      : { ...init, headers: effectiveInitHeaders };
+    // 로그인은 쿠키로 확인한다. API 요청에는 쿠키가 함께 가도록만 해 둔다(따로 정한 값이 있으면 그대로).
+    const effectiveInit: RequestInit | undefined = isApiRequest(url)
+      ? { ...init, credentials: init?.credentials ?? "include" }
+      : init;
```

localStorage `user` 에는 `email` · `nickname` · `role` 만 남는다(화면 표시용).

## 3. 일부러 안 바꾼 것

- **서버**: 응답 본문의 토큰과 헤더 토큰 허용을 그대로 뒀다. 배포 직후에는 예전 화면을 저장해 둔 기기(홈 화면 설치)가 아직 헤더를 보낸다.
- **401 이어도 로그인 상태를 유지하는 사파리용 우회**(`ProtectedRoute` · `Header`): 한 번에 두 가지를 바꾸지 않으려고 남겼다. 사파리에서 확인한 뒤 따로 정리한다.

## 4. 확인한 것

`bash scripts/verify.sh`: 타입 검사 통과, 린트는 여섯 파일 모두 문제 수가 늘지 않음(Header 1 → 1, Login 4 → 4, 나머지 0 → 0), 빌드 통과.
빌드 결과물(`dist/assets`)에 `Bearer ` 문자열이 든 파일 0개. `accessToken` 은 예전 값을 지우는 코드 한 곳에만 남는다.

로컬 브라우저(프론트 5173 · 백엔드 8080 · 로컬 MySQL, 로컬 전용 시험 계정 — 끝나고 지움):

| 확인 | 결과 |
|---|---|
| 예전 형태(`accessToken` · `refreshToken` 이 든 `user`)로 시작해 새로고침 | 저장값이 `email` · `nickname` · `role` 만 남음 |
| `/mypage` 진입 | 로그인 유지, 헤더에 닉네임, `/api/auth/me` · `/api/character/me` 등 200 |
| `document.cookie` 에 토큰이 보이는가 | 안 보임(httpOnly) |
| 로드 뒤 972초(액세스 쿠키 수명 900초)에 fetch 와 axios 요청을 동시에 | 두 요청 401 → `/api/auth/refresh` 200 두 번 → 두 요청 다시 보내 200 |
| 갱신 뒤 저장값 | 그대로 `email` · `nickname` · `role` (토큰을 옮겨 적지 않음) |
| 새로고침 | 로그인 유지 |
| 헤더의 로그아웃 | 홈으로 이동, `user` 삭제, 이후 `/api/auth/me` 401, `/mypage` 는 `/login` 으로 |
| 화면 | 데스크톱 · 모바일(375px) 마이페이지가 평소대로 |

로그인은 화면에 이메일 로그인 칸이 없어(구글 · 카카오만) 브라우저 안에서 `/api/auth/login` 을 직접 불러서 했다.
그래서 `Login.tsx` 의 `storeSession`(구글 · 카카오 로그인 직후 저장)은 실행해 보지 못했다. 타입 검사와 코드로만 확인했다.

## 5. 하다가 본 것 (고치지 않음)

- 새로 만든 계정으로 마이페이지에 처음 들어가면 `GET /api/character/me` 가 한 번 409 를 내고 "이미 처리되었거나 중복된 요청이에요." 가 뜬다.
  같은 요청이 동시에 두 번 가서(개발 모드는 효과를 두 번 실행) 기본 프로필을 둘 다 만들려다 생긴다(`CharacterServiceImpl.getOrCreateProfile`).
  새로고침하면 사라진다. 이번 변경과 무관하고, 운영에서는 두 번 실행이 없어 드물 것으로 보이지만 확인하지는 않았다.

## 6. 남은 것

- 운영 배포 뒤 실제 로그인(구글 · 카카오) → 새로고침 → 출석 · 라운지, 아이폰 사파리 확인.
- 서버 정리: 응답 본문의 토큰 제거(화면이 다 바뀐 뒤).
- 사파리용 우회 코드 정리.
- 화면 쪽 CSP 헤더(`vercel.json`). 토큰이 새는 길은 닫았지만, 끼어든 스크립트가 그 자리에서 요청을 보내는 것은 여전히 가능하다.
