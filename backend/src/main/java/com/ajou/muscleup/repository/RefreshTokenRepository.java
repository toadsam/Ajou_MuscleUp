package com.ajou.muscleup.repository;

import com.ajou.muscleup.entity.RefreshToken;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
    Optional<RefreshToken> findByToken(String token);

    /**
     * 회전(rotate)할 때만 쓴다. 이 행을 잠그고 읽는다(SELECT ... FOR UPDATE).
     * 같은 토큰을 든 다른 갱신 요청은 앞 요청의 트랜잭션이 끝날 때까지 여기서 기다렸다가, 폐기된 뒤의 행을 읽는다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshToken> findWithLockByToken(String token);
    void deleteByUser_Id(Long userId);

    /** 만료됐거나, 폐기된 지 오래된 토큰을 지운다(정리 작업). */
    @Modifying
    @Query("delete from RefreshToken rt where rt.expiresAt < :now or (rt.revokedAt is not null and rt.revokedAt < :revokedBefore)")
    int deleteStale(@Param("now") LocalDateTime now, @Param("revokedBefore") LocalDateTime revokedBefore);
}

