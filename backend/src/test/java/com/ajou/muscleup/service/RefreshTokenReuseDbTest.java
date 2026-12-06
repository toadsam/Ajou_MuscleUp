package com.ajou.muscleup.service;

import com.ajou.muscleup.entity.RefreshToken;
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
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 리프레시 토큰 "지우고 거절" 이 실제 DB 에 남는지 확인한다.
 *
 * RefreshTokenServiceTest 는 가짜 저장소(트랜잭션 없음)라 롤백을 볼 수 없다.
 * 여기서는 테스트에 @Transactional 을 붙이지 않는다 — 서비스의 트랜잭션이 진짜로 끝난 뒤
 * DB 에 무엇이 남았는지를 세야 하기 때문이다. 그래서 만든 행은 끝나고 직접 지운다.
 */
@SpringBootTest
class RefreshTokenReuseDbTest {

    @Autowired RefreshTokenService service;
    @Autowired RefreshTokenRepository tokens;
    @Autowired UserRepository users;
    @Autowired EntityManager em;
    @Autowired TransactionTemplate tx;

    private User user;

    @BeforeEach
    void setUp() {
        String email = "rt-db-" + System.nanoTime() + "@test.local";
        user = users.save(User.builder().name("rt-db").email(email).password("x").role("ROLE_USER")
                .nickname("rtdb" + (System.nanoTime() % 100000)).createdAt(LocalDateTime.now()).build());
    }

    @AfterEach
    void cleanUp() {
        tx.executeWithoutResult(s -> tokens.deleteByUser_Id(user.getId()));
        users.deleteById(user.getId());
    }

    private long tokenCount() {
        return em.createQuery("select count(rt) from RefreshToken rt where rt.user.id = :id", Long.class)
                .setParameter("id", user.getId())
                .getSingleResult();
    }

    /** 유예 시간이 지난 폐기 토큰이 다시 오면, 거절한 뒤에도 그 사용자의 토큰이 DB 에서 모두 사라져 있어야 한다. */
    @Test
    void reuseAfterGraceDeletesAllTokensInDatabase() {
        String first = service.issueFor(user);
        RefreshTokenService.Rotation r1 = service.rotate(first);
        assertEquals(2, tokenCount(), "폐기된 이전 토큰 + 새 토큰");

        // 이전 토큰이 유예 시간보다 오래전에 폐기된 것으로 만든다.
        tx.executeWithoutResult(s -> {
            for (RefreshToken rt : tokens.findAll()) {
                if (rt.getUser().getId().equals(user.getId()) && rt.getRevokedAt() != null) {
                    rt.setRevokedAt(LocalDateTime.now().minusMinutes(5));
                    tokens.save(rt);
                }
            }
        });

        assertThrows(ResponseStatusException.class, () -> service.rotate(first));

        assertEquals(0, tokenCount(), "재사용이 감지되면 새 토큰까지 DB 에서 지워져야 한다(롤백되면 2가 남는다)");
        assertThrows(ResponseStatusException.class, () -> service.rotate(r1.token()), "공격자가 가진 새 토큰도 더는 쓸 수 없어야 한다");
    }

    /** 만료된 토큰은 거절하면서 그 행도 지운다. */
    @Test
    void expiredTokenIsDeletedInDatabase() {
        String first = service.issueFor(user);
        tx.executeWithoutResult(s -> {
            for (RefreshToken rt : tokens.findAll()) {
                if (rt.getUser().getId().equals(user.getId())) {
                    rt.setExpiresAt(LocalDateTime.now().minusSeconds(1));
                    tokens.save(rt);
                }
            }
        });

        assertThrows(ResponseStatusException.class, () -> service.rotate(first));

        assertEquals(0, tokenCount(), "만료된 토큰 행이 남아 있으면 안 된다");
    }
}
