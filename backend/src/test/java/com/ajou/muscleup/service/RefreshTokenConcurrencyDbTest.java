package com.ajou.muscleup.service;

import com.ajou.muscleup.entity.User;
import com.ajou.muscleup.repository.RefreshTokenRepository;
import com.ajou.muscleup.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 같은 리프레시 토큰으로 갱신 요청이 "정말 같은 순간"에 여러 개 오면 어떻게 되는지 실제 DB 로 센다.
 *
 * RefreshTokenServiceTest 의 유예 테스트는 요청을 차례로 보낸다(앞 요청이 끝난 뒤 뒤 요청).
 * 여기서는 스레드를 동시에 출발시켜, 서로의 커밋을 보지 못한 채 같은 행을 읽는 경우를 만든다.
 * 테스트에 @Transactional 을 붙이지 않는다 — 요청마다 서비스의 트랜잭션이 따로 돌아야 한다.
 *
 * 센 결과는 build/rotation-concurrency.txt 에 적는다(docs/fixes/2026-12-12-refresh-token-concurrent-rotation.md).
 * 잠금 없이는 동시 요청마다 새 토큰이 따로 생겼다(살아 있는 토큰 2개) — 그래서 "같은 토큰 · 1개"까지 확인한다.
 */
@SpringBootTest
class RefreshTokenConcurrencyDbTest {

    private static final int ROUNDS = 50;
    private static final Path REPORT = Path.of("build", "rotation-concurrency.txt");

    @Autowired RefreshTokenService service;
    @Autowired RefreshTokenRepository tokens;
    @Autowired UserRepository users;
    @Autowired EntityManager em;
    @Autowired TransactionTemplate tx;

    private User user;

    @BeforeEach
    void setUp() {
        String email = "rt-cc-" + System.nanoTime() + "@test.local";
        user = users.save(User.builder().name("rt-cc").email(email).password("x").role("ROLE_USER")
                .nickname("rtcc" + (System.nanoTime() % 100000)).createdAt(LocalDateTime.now()).build());
    }

    @AfterEach
    void cleanUp() {
        clearTokens();
        users.deleteById(user.getId());
    }

    private void clearTokens() {
        tx.executeWithoutResult(s -> tokens.deleteByUser_Id(user.getId()));
    }

    /** 아직 쓸 수 있는(폐기되지 않은) 토큰 수. */
    private long liveTokens() {
        return em.createQuery("select count(rt) from RefreshToken rt where rt.user.id = :id and rt.revokedAt is null", Long.class)
                .setParameter("id", user.getId())
                .getSingleResult();
    }

    private record Tally(int rounds, int requests, int rejected, int sameToken, int differentTokens, long maxLive, List<Long> liveHistogram) {}

    /** 한 판: 토큰 하나를 발급하고 threads 개의 요청이 gapMs 간격으로 같은 토큰을 들고 갱신한다. */
    private Tally run(int threads, long gapMs) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        int rejected = 0, same = 0, different = 0;
        long maxLive = 0;
        long[] hist = new long[threads + 2];
        try {
            for (int round = 0; round < ROUNDS; round++) {
                clearTokens();
                String first = service.issueFor(user);
                CountDownLatch ready = new CountDownLatch(threads);
                CountDownLatch go = new CountDownLatch(1);
                List<Future<String>> futures = new ArrayList<>();
                for (int t = 0; t < threads; t++) {
                    final long delay = gapMs * t;
                    Callable<String> call = () -> {
                        ready.countDown();
                        go.await();
                        if (delay > 0) Thread.sleep(delay);
                        try {
                            return service.rotate(first).token();
                        } catch (RuntimeException e) {
                            return null; // 거절(401 등)
                        }
                    };
                    futures.add(pool.submit(call));
                }
                ready.await();
                go.countDown();
                Set<String> got = new HashSet<>();
                for (Future<String> f : futures) {
                    String token = f.get(30, TimeUnit.SECONDS);
                    if (token == null) rejected++; else got.add(token);
                }
                if (got.size() == 1) same++; else if (got.size() > 1) different++;
                long live = liveTokens();
                maxLive = Math.max(maxLive, live);
                hist[(int) Math.min(live, hist.length - 1)]++;
            }
        } finally {
            pool.shutdownNow();
        }
        List<Long> h = new ArrayList<>();
        for (long v : hist) h.add(v);
        return new Tally(ROUNDS, ROUNDS * threads, rejected, same, different, maxLive, h);
    }

    private void report(String title, Tally t) throws Exception {
        String line = String.format("%-34s 판 %d · 요청 %d · 거절 %d · 같은 새 토큰 %d판 · 서로 다른 새 토큰 %d판 · 살아 있는 토큰 최대 %d개 (0개부터 개수별 판: %s)%n",
                title, t.rounds(), t.requests(), t.rejected(), t.sameToken(), t.differentTokens(), t.maxLive(), t.liveHistogram());
        Files.createDirectories(REPORT.getParent());
        Files.writeString(REPORT, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        System.out.print(line);
    }

    /** 차례로(0.2초 간격): 뒤 요청은 앞 요청이 폐기한 것을 보고 유예로 처리된다. */
    @Test
    void twoRequestsSlightlyApart() throws Exception {
        Tally t = run(2, 200);
        report("0.2초 간격 2개", t);
        assertEquals(0, t.rejected(), "no request may be rejected (a rejection is a logout)");
    }

    /** 정말 동시에 2개. */
    @Test
    void twoRequestsAtTheSameInstant() throws Exception {
        Tally t = run(2, 0);
        report("동시 2개", t);
        assertEquals(0, t.rejected(), "no request may be rejected (a rejection is a logout)");
        assertEquals(0, t.differentTokens(), "rounds where requests got different new tokens");
        assertEquals(1, t.maxLive(), "live (not revoked) tokens after the round");
    }

    /** 정말 동시에 5개(탭 여러 개 + 앱 시작). */
    @Test
    void fiveRequestsAtTheSameInstant() throws Exception {
        Tally t = run(5, 0);
        report("동시 5개", t);
        assertEquals(0, t.rejected(), "no request may be rejected (a rejection is a logout)");
        assertEquals(0, t.differentTokens(), "rounds where requests got different new tokens");
        assertEquals(1, t.maxLive(), "live (not revoked) tokens after the round");
    }
}
