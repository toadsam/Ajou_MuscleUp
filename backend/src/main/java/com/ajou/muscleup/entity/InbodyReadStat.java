package com.ajou.muscleup.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 인바디 숫자 읽기 집계 — 칸마다 한 줄(9줄, V9 가 미리 넣는다).
 * 칸 이름과 횟수만 있다. 사용자를 가리키지 않으므로 탈퇴 때 지울 것이 없다.
 * 값은 InbodyReadStatRepository 의 "1 더하기" 쿼리로만 바꾼다.
 */
@Entity
@Table(name = "inbody_read_stats")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InbodyReadStat {
    @Id
    @Column(name = "metric_key", length = 40)
    private String metricKey;

    /** AI 가 이 칸에 값을 돌려준 횟수 */
    @Column(name = "read_count", nullable = false)
    private long readCount;

    /** 그 값을 사용자가 다른 숫자로 고친 횟수 */
    @Column(name = "corrected_count", nullable = false)
    private long correctedCount;

    /** AI 가 비워 둔 칸을 사용자가 직접 채운 횟수 */
    @Column(name = "filled_count", nullable = false)
    private long filledCount;
}
