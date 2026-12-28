package com.ajou.muscleup.dto.crew;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class CrewChallengeResponse {
    private Long id;
    private String title;
    private String description;
    private LocalDate startDate;
    private LocalDate endDate;
    @Schema(description = "오늘(한국 시간) 기준. UPCOMING(시작 전) · ONGOING(진행 중) · ENDED(끝남)", example = "ONGOING")
    private String status;
    private int targetWorkoutDays;
    @Schema(description = "멤버별 달성률. 높은 순")
    private List<CrewChallengeMemberProgressResponse> members;
}
