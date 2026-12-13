# 2026-12-12 · 리프레시 토큰 — 같은 토큰으로 동시에 갱신하면 새 토큰이 여러 개 생기던 문제

요약은 [docs/fix-log.md](../fix-log.md) 2026-12-12 항목. 여기는 무엇을 보고, 어느 줄을 어떻게 바꿨고, 어떻게 확인했는지를 순서대로 적는다.

## 1. 왜 들여다봤나

README 에 "두 요청이 정말 동시에 들어오는 경우의 테스트는 아직 없다"고 적어 둔 채였다.
30초 유예를 확인하는 `RefreshTokenServiceTest` 는 가짜 저장소(Mockito)로 요청을 **차례로** 보낸다. 앞 요청이 끝난 뒤에 뒤 요청이 가므로 "조금 늦게 온 요청"만 확인한다.

## 2. 코드를 읽고 세운 예상

`RefreshTokenService.rotate()` 는 이렇게 움직인다.

1. 토큰 행을 찾아 읽는다.
2. `revokedAt != null`(이미 폐기됨)이고 30초 안이면 방금 만든 새 토큰을 그대로 돌려준다 — 유예.
3. 폐기되지 않았으면 새 토큰을 만들고 이전 행에 `revokedAt` 을 적는다.

1번과 3번 사이에 틈이 있다. 두 요청이 둘 다 1번을 먼저 지나가면 둘 다 "폐기 안 됨"으로 읽고 3번으로 간다. 읽을 때 잠그지 않고 `@Version` 도 없다.
**예상: 거절(401)은 없다. 대신 새 토큰이 요청 수만큼 생긴다.**

## 3. 재현 — 실제 DB 로 센다

`backend/src/test/java/com/ajou/muscleup/service/RefreshTokenConcurrencyDbTest.java` (새 파일)

- DB 는 Testcontainers 가 띄우는 PostgreSQL 17(운영과 같은 종류). 테스트에 `@Transactional` 을 붙이지 않는다 — 요청마다 서비스의 트랜잭션이 따로 돌아야 한다.
- 스레드를 `CountDownLatch ready` 로 출발선에 세우고 `go.countDown()` 한 번으로 동시에 출발시킨다.
- 한 판: 토큰 1개 발급 → 요청 N개가 같은 토큰으로 `rotate()` → 거절 수, 받은 새 토큰의 가짓수, 폐기 안 된 토큰 행 수를 센다.
- 세 경우를 50판씩: 0.2초 간격 2개(비교용) · 동시 2개 · 동시 5개. 센 값은 `build/rotation-concurrency.txt`.

### 고치기 전 (2026-12-12 18:16)

```text
$ ./gradlew test --tests "*RefreshTokenConcurrencyDbTest"
RefreshTokenConcurrencyDbTest > twoRequestsAtTheSameInstant() FAILED
    org.opentest4j.AssertionFailedError: rounds where requests got different new tokens ==> expected: <0> but was: <50>
RefreshTokenConcurrencyDbTest > fiveRequestsAtTheSameInstant() FAILED
    org.opentest4j.AssertionFailedError: rounds where requests got different new tokens ==> expected: <0> but was: <50>
3 tests completed, 2 failed
BUILD FAILED in 59s
```

| 경우 | 판 | 요청 | 거절 | 같은 새 토큰 | 서로 다른 새 토큰 | 살아 있는 토큰 |
|---|---:|---:|---:|---:|---:|---:|
| 0.2초 간격 2개 | 50 | 100 | 0 | 50판 | 0판 | 1개 |
| 동시 2개 | 50 | 100 | 0 | 0판 | **50판** | **2개** |
| 동시 5개 | 50 | 250 | 0 | 0판 | **50판** | **3개** |

- 예상대로다. 로그아웃(거절)은 없지만, 정말 동시에 오면 50판 모두 요청마다 다른 새 토큰을 받았다.
- 브라우저 쿠키에는 나중에 온 응답의 토큰만 남는다. 나머지는 아무도 쓰지 않는데 유효한 채로 DB 에 남고, 이전 행의 `replacedBy` 는 나중에 쓴 쪽만 가리킨다.
- 동시 5개에서 5개가 아니라 3개인 것은 테스트 설정의 DB 연결 수가 3이라서다(`application-test.properties` 의 `maximum-pool-size=3`). 세 요청만 동시에 읽었고, 나머지 둘은 연결을 기다렸다가 이미 폐기된 행을 보고 유예로 갔다.

## 4. 고친 방법 — 읽을 때 행을 잠근다(비관적 락)

낙관적 락(`@Version`)은 쓰지 않았다. 충돌하면 뒤 요청이 예외로 실패하는데, 다시 시도하는 코드를 따로 넣지 않으면 그게 401 이고 4월의 로그아웃으로 돌아간다. 테이블에 새 칸도 필요하다.
비관적 락은 뒤 요청이 **기다렸다가** 폐기된 행을 읽으므로 이미 있는 유예 갈래를 그대로 탄다.

| 파일 | 바꾼 것 |
|---|---|
| `repository/RefreshTokenRepository.java` | `@Lock(LockModeType.PESSIMISTIC_WRITE) findWithLockByToken(String)` 추가. DB 에는 `SELECT … FOR UPDATE` 로 나간다 |
| `service/RefreshTokenService.java` | `rotate()` 가 토큰을 찾을 때 `findByRaw` 대신 새 `findByRawForUpdate` 를 쓴다(한 줄). 로그아웃(`revokeByToken`)은 그대로 잠금 없이 읽는다 |
| `test/.../RefreshTokenServiceTest.java` | 가짜 저장소에 `findWithLockByToken` 을 같은 동작으로 추가(안 넣으면 기존 5개가 깨진다) |
| `test/.../RefreshTokenConcurrencyDbTest.java` | 동시 2개 · 5개에 "서로 다른 토큰을 받은 판 0" · "살아 있는 토큰 1개" 조건 추가 |

고친 뒤 두 요청이 동시에 오면:

1. 요청 A 가 행을 잠그고 읽는다 → 폐기 안 됨 → 새 토큰 발급, `revokedAt` 기록, 유예 캐시에 넣음 → 커밋(잠금 풀림)
2. 요청 B 는 그동안 `SELECT … FOR UPDATE` 에서 기다린다
3. A 가 끝나면 B 가 읽는다 → 이번에는 `revokedAt` 이 있다 → 유예 → A 가 만든 새 토큰을 그대로 받는다

```diff
diff --git a/backend/src/main/java/com/ajou/muscleup/repository/RefreshTokenRepository.java b/backend/src/main/java/com/ajou/muscleup/repository/RefreshTokenRepository.java
index 934c1ef3..84df70f0 100644
--- a/backend/src/main/java/com/ajou/muscleup/repository/RefreshTokenRepository.java
+++ b/backend/src/main/java/com/ajou/muscleup/repository/RefreshTokenRepository.java
@@ -2,5 +2,7 @@ package com.ajou.muscleup.repository;
 
 import com.ajou.muscleup.entity.RefreshToken;
+import jakarta.persistence.LockModeType;
 import org.springframework.data.jpa.repository.JpaRepository;
+import org.springframework.data.jpa.repository.Lock;
 import org.springframework.data.jpa.repository.Modifying;
 import org.springframework.data.jpa.repository.Query;
@@ -12,4 +14,11 @@ import java.util.Optional;
 public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
     Optional<RefreshToken> findByToken(String token);
+
+    /**
+     * 회전(rotate)할 때만 쓴다. 이 행을 잠그고 읽는다(SELECT ... FOR UPDATE).
+     * 같은 토큰을 든 다른 갱신 요청은 앞 요청의 트랜잭션이 끝날 때까지 여기서 기다렸다가, 폐기된 뒤의 행을 읽는다.
+     */
+    @Lock(LockModeType.PESSIMISTIC_WRITE)
+    Optional<RefreshToken> findWithLockByToken(String token);
     void deleteByUser_Id(Long userId);
 
diff --git a/backend/src/main/java/com/ajou/muscleup/service/RefreshTokenService.java b/backend/src/main/java/com/ajou/muscleup/service/RefreshTokenService.java
index 59bf53ba..abc1e617 100644
--- a/backend/src/main/java/com/ajou/muscleup/service/RefreshTokenService.java
+++ b/backend/src/main/java/com/ajou/muscleup/service/RefreshTokenService.java
@@ -34,4 +34,6 @@ import java.util.concurrent.ConcurrentHashMap;
  *   다시 오면 방금 만든 새 토큰을 그대로 돌려준다.
  * - 유예 시간이 지난 뒤 폐기된 토큰이 다시 오면 탈취로 보고 그 사용자의 토큰을 모두 지운다.
+ * - 회전할 때는 토큰 행을 잠그고 읽는다. 잠그지 않으면 정말 같은 순간에 온 요청들이 모두 "아직 폐기 안 됨"으로
+ *   읽고 새 토큰을 하나씩 따로 만든다(RefreshTokenConcurrencyDbTest 로 확인: 동시 2개 → 살아 있는 토큰 2개).
  */
 @Slf4j
@@ -82,5 +84,6 @@ public class RefreshTokenService {
         }
         String hash = hash(rawToken);
-        RefreshToken current = findByRaw(rawToken, hash).orElseThrow(this::unauthorized);
+        // 잠그고 읽는다: 같은 토큰의 다른 요청은 이 줄에서 기다렸다가 아래 "이미 폐기됨" 갈래(유예)로 간다.
+        RefreshToken current = findByRawForUpdate(rawToken, hash).orElseThrow(this::unauthorized);
         LocalDateTime now = LocalDateTime.now();
 
@@ -164,4 +167,14 @@ public class RefreshTokenService {
     }
 
+    /** findByRaw 와 같지만 찾은 행을 잠근다(rotate 전용). */
+    private Optional<RefreshToken> findByRawForUpdate(String raw, String hash) {
+        Optional<RefreshToken> found = refreshTokenRepository.findWithLockByToken(hash);
+        if (found.isPresent()) return found;
+        if (raw.length() <= 512) {
+            return refreshTokenRepository.findWithLockByToken(raw);
+        }
+        return Optional.empty();
+    }
+
     private String save(User user, String raw) {
         String hash = hash(raw);
diff --git a/backend/src/test/java/com/ajou/muscleup/service/RefreshTokenServiceTest.java b/backend/src/test/java/com/ajou/muscleup/service/RefreshTokenServiceTest.java
index 8bb1ef09..33f742e0 100644
--- a/backend/src/test/java/com/ajou/muscleup/service/RefreshTokenServiceTest.java
+++ b/backend/src/test/java/com/ajou/muscleup/service/RefreshTokenServiceTest.java
@@ -37,4 +37,7 @@ class RefreshTokenServiceTest {
         when(repo.findByToken(anyString())).thenAnswer(inv ->
                 rows.stream().filter(r -> r.getToken().equals(inv.getArgument(0))).findFirst());
+        // rotate 는 잠그고 읽는 메서드를 쓴다(가짜 저장소에서는 잠금 없이 같은 동작).
+        when(repo.findWithLockByToken(anyString())).thenAnswer(inv ->
+                rows.stream().filter(r -> r.getToken().equals(inv.getArgument(0))).findFirst());
         doAnswer(inv -> { rows.removeIf(r -> r.getUser().getId().equals(inv.getArgument(0))); return null; })
                 .when(repo).deleteByUser_Id(anyLong());
```

## 5. 확인

### 고친 뒤 (2026-12-12 18:19)

```text
$ ./gradlew test --tests "*RefreshTokenConcurrencyDbTest"
BUILD SUCCESSFUL in 48s
```

| 경우 | 판 | 요청 | 거절 | 같은 새 토큰 | 서로 다른 새 토큰 | 살아 있는 토큰 |
|---|---:|---:|---:|---:|---:|---:|
| 0.2초 간격 2개 | 50 | 100 | 0 | 50판 | 0판 | 1개 |
| 동시 2개 | 50 | 100 | 0 | **50판** | 0판 | **1개** |
| 동시 5개 | 50 | 250 | 0 | **50판** | 0판 | **1개** |

### 전체 테스트 (18:20 ~ 18:23)

```text
$ ./gradlew test
BUILD SUCCESSFUL in 2m 56s
```

테스트 클래스 35개 · 테스트 122개 · 실패 0(전에는 119개, 새로 넣은 3개가 더해졌다).

환경: Testcontainers PostgreSQL 17 · Docker 27.3.1 · OpenJDK 17.0.18 · Windows 11.

## 6. 대가와 남은 것

- 같은 토큰을 든 뒤 요청은 앞 요청의 트랜잭션이 끝날 때까지 기다린다. 다른 사용자 · 다른 토큰은 기다리지 않는다. 한 행만 잠그므로 서로 물고 기다리는 일(교착)은 생기지 않는다. **기다린 시간은 재지 않았다.**
- **서버가 여러 대면 부족하다.** 방금 만든 새 토큰을 기억하는 유예 캐시가 서버 메모리에 있어서, 뒤 요청이 다른 서버로 가면 새 토큰을 하나 더 만든다(`rotate` 의 "캐시가 없으면" 갈래). 지금은 한 대라 해당 없다.
- 서비스 메서드를 직접 불러 확인했다. 브라우저 → HTTP → 쿠키까지 거친 동시 요청은 재지 않았다.
- 로컬 개발 DB(MySQL)에서는 이 테스트를 돌리지 않았다. 테스트는 항상 PostgreSQL 로 돈다.
- 실제 사용에서 "정말 동시"가 얼마나 자주 일어나는지는 모른다. 4월에 어느 경로로 로그아웃됐는지도 여전히 기록이 없다.
- 30초라는 값은 아직 측정으로 정한 것이 아니다.
- 운영에는 아직 배포하지 않았다.
