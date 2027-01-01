package com.ajou.muscleup.repository;

import com.ajou.muscleup.entity.InbodyReadStat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;

/** 꺼내서 더해 저장하지 않고 DB 에 "1 더해"를 시킨다 — 동시에 눌러도 하나가 사라지지 않는다. */
public interface InbodyReadStatRepository extends JpaRepository<InbodyReadStat, String> {

    @Modifying(clearAutomatically = true)
    @Query("update InbodyReadStat s set s.readCount = s.readCount + 1 where s.metricKey in :keys")
    int addRead(@Param("keys") Collection<String> keys);

    @Modifying(clearAutomatically = true)
    @Query("update InbodyReadStat s set s.correctedCount = s.correctedCount + 1 where s.metricKey in :keys")
    int addCorrected(@Param("keys") Collection<String> keys);

    @Modifying(clearAutomatically = true)
    @Query("update InbodyReadStat s set s.filledCount = s.filledCount + 1 where s.metricKey in :keys")
    int addFilled(@Param("keys") Collection<String> keys);
}
