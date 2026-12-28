package com.ajou.muscleup.service;

import com.ajou.muscleup.entity.User;
import com.ajou.muscleup.repository.CharacterProfileRepository;
import com.ajou.muscleup.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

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
 * 캐릭터 프로필이 아직 없는 사용자의 요청이 동시에 여러 개 오는 경우(#73).
 *
 * 새 계정이 마이페이지에 처음 들어가면 GET /api/character/me 가 겹쳐서 나가고,
 * 둘 다 "프로필이 없다"고 보고 둘 다 만들려다 하나가 user_id 유일 제약에 걸려 409 가 났다.
 * 테스트에 @Transactional 을 붙이지 않는다 — 요청마다 서비스의 트랜잭션이 따로 돌아야 한다.
 */
@SpringBootTest
class CharacterProfileConcurrencyDbTest {

    private static final int ROUNDS = 10;
    private static final int REQUESTS = 6;

    @Autowired CharacterService characterService;
    @Autowired CharacterProfileRepository profiles;
    @Autowired UserRepository users;
    @Autowired EntityManager em;
    @Autowired TransactionTemplate tx;

    private final List<Long> createdUserIds = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        tx.executeWithoutResult(s -> {
            for (Long id : createdUserIds) {
                em.createQuery("delete from CharacterProfile p where p.user.id = :id").setParameter("id", id).executeUpdate();
            }
        });
        createdUserIds.forEach(users::deleteById);
    }

    private User newUser() {
        long n = System.nanoTime();
        User user = users.save(User.builder().name("cp-cc").email("cp-cc-" + n + "@test.local").password("x")
                .role("ROLE_USER").nickname("cpcc" + (n % 1_000_000)).createdAt(LocalDateTime.now()).build());
        createdUserIds.add(user.getId());
        return user;
    }

    private long profileCount(User user) {
        return em.createQuery("select count(p) from CharacterProfile p where p.user.id = :id", Long.class)
                .setParameter("id", user.getId())
                .getSingleResult();
    }

    @Test
    void 프로필이_없는_사용자의_동시_요청은_모두_성공하고_프로필은_하나만_생긴다() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(REQUESTS);
        int failed = 0;
        List<String> failures = new ArrayList<>();
        try {
            for (int round = 0; round < ROUNDS; round++) {
                User user = newUser();
                CountDownLatch ready = new CountDownLatch(REQUESTS);
                CountDownLatch go = new CountDownLatch(1);
                List<Future<String>> results = new ArrayList<>();
                for (int i = 0; i < REQUESTS; i++) {
                    Callable<String> request = () -> {
                        ready.countDown();
                        go.await();
                        return characterService.getOrCreateProfile(user.getEmail()).getAvatarSeed();
                    };
                    results.add(pool.submit(request));
                }
                ready.await(10, TimeUnit.SECONDS);
                go.countDown();
                Set<String> seeds = new HashSet<>();
                for (Future<String> result : results) {
                    try {
                        seeds.add(result.get(30, TimeUnit.SECONDS));
                    } catch (Exception e) {
                        failed++;
                        Throwable cause = e.getCause() == null ? e : e.getCause();
                        failures.add(cause.getClass().getSimpleName());
                    }
                }
                assertEquals(1, profileCount(user), "프로필은 사용자마다 하나");
                if (failures.isEmpty()) {
                    assertEquals(1, seeds.size(), "모든 요청이 같은 프로필을 돌려받는다: " + seeds);
                }
            }
        } finally {
            pool.shutdownNow();
        }
        assertEquals(0, failed, "동시에 온 요청 중 실패한 것: " + failures);
    }
}
