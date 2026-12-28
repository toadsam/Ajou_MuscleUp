package com.ajou.muscleup.dto.crew;

import com.ajou.muscleup.entity.CharacterTier;
import com.ajou.muscleup.entity.Gender;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class CrewChallengeMemberProgressResponse {
    private Long userId;
    private String nickname;
    @Schema(description = "챌린지 기간에 운동한 날 수", example = "9")
    private long workoutDays;
    private int targetWorkoutDays;
    @Schema(description = "workoutDays ÷ targetWorkoutDays × 100. 소수 첫째 자리까지, 100 을 넘을 수 있다", example = "75.0")
    private double completionRate;
    @Schema(description = "달성률 구간. STARTER(40 미만) · BRONZE(40 이상) · SILVER(70 이상) · GOLD(100 이상) · LEGEND(120 이상)", example = "SILVER")
    private String badge;
    private CharacterTier characterTier;
    private Integer characterStage;
    private Integer characterLevel;
    private String avatarSeed;
    private Gender gender;
    @JsonProperty("isResting")
    private boolean isResting;
    /** 도감에서 장착한 민소매 색(없으면 null) */
    private String tank;
    /** 운동 직후 펌핑 중 */
    @JsonProperty("isPumped")
    private boolean isPumped;
    /** 몸 단계 0~5(AvatarLookService) */
    private int bodyStage;
}
