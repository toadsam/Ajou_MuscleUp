package com.ajou.muscleup.dto.attendance;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class AttendanceSummaryResponse {
    @Schema(description = "그 달에 운동한 날 수", example = "14")
    private long monthWorkoutCount;
    @Schema(description = "오늘 기준 연속 운동 일수. 오늘 기록이 아직 없으면 어제부터 세고, 오늘을 쉬는 날로 남겼으면 0", example = "5")
    private int currentStreak;
    @Schema(description = "그 달 안에서 가장 길게 이어진 운동 일수", example = "7")
    private Integer bestStreakInMonth;
}
