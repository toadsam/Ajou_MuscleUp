package com.ajou.muscleup.dto.gym;

import com.ajou.muscleup.entity.WorkoutCrewMemberRole;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/** 짐 멤버. 이메일은 싣지 않는다. */
public record GymMemberResponse(Long userId, String nickname, WorkoutCrewMemberRole role, @Schema(description = "운영진 직함. 없으면 null", example = "총무") String title, LocalDateTime joinedAt) {}
