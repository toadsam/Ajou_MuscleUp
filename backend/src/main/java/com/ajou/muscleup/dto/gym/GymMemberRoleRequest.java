package com.ajou.muscleup.dto.gym;

import com.ajou.muscleup.entity.WorkoutCrewMemberRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 운영진 임명(STAFF) · 해임(MEMBER) · 직함. 모임장(OWNER) 넘기기는 아직 없음. */
public record GymMemberRoleRequest(@Schema(description = "STAFF(운영진 임명) · MEMBER(해임). OWNER 는 받지 않는다(400)", example = "STAFF") @NotNull WorkoutCrewMemberRole role, @Schema(description = "운영진 직함. 20자까지. role 이 STAFF 일 때만 저장된다", example = "총무") @Size(max = 20) String title) {}
