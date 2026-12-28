package com.ajou.muscleup.dto.crew;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CrewChallengeCreateRequest {
    @NotBlank
    @Size(max = 80)
    private String title;

    @Size(max = 300)
    private String description;

    @NotNull
    private LocalDate startDate;

    @NotNull
    @Schema(description = "종료일. 시작일과 같거나 뒤여야 한다", example = "2026-12-31")
    private LocalDate endDate;

    @Schema(description = "기간 안에 채울 운동 일수. 1~31", example = "12")
    @Min(1)
    @Max(31)
    private int targetWorkoutDays;
}
