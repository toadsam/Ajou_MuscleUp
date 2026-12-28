package com.ajou.muscleup.dto.crew;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class CrewCompetitionEntryResponse {
    @Schema(description = "점수 순위. 1부터", example = "1")
    private int rank;
    private Long userId;
    private String nickname;
    @Schema(description = "합계 점수. attendanceScore + challengeScore + recentScore + bonusScore", example = "71.2")
    private double score;
    @Schema(description = "그 달 출석률 × 0.4", example = "25.7")
    private double attendanceScore;
    @Schema(description = "챌린지 평균 달성률(130 까지만 인정) × 0.4", example = "30.0")
    private double challengeScore;
    @Schema(description = "이번 주 운동 일수 × 2.5", example = "7.5")
    private double recentScore;
    @Schema(description = "그 달 출석률이 100 이상이면 10, 아니면 0", example = "0.0")
    private double bonusScore;
    @Schema(description = "그 달 출석률(%)", example = "64.3")
    private double attendanceRate;
    @Schema(description = "이번 주(월요일~오늘) 운동 일수", example = "3")
    private long recentWorkoutDays;
    @Schema(description = "이 모임 모든 챌린지의 달성률 평균(%). 챌린지가 없으면 0", example = "75.0")
    private double challengeAverageCompletion;
}
