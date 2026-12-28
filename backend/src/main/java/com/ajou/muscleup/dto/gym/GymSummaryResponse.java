package com.ajou.muscleup.dto.gym;

import com.ajou.muscleup.entity.CrewJoinPolicy;
import com.ajou.muscleup.entity.GymFeature;
import com.ajou.muscleup.entity.GymStatus;
import com.ajou.muscleup.entity.GymType;
import com.ajou.muscleup.entity.GymVisibility;
import com.ajou.muscleup.entity.WorkoutCrewMemberRole;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Set;
import lombok.Builder;

/** 짐 정보. inviteCode 는 멤버에게만 채운다. myRole 은 멤버가 아니면 null. */
@Builder
public record GymSummaryResponse(
        Long id,
        @Schema(description = "짐 주소 이름. 짐 API 주소의 {slug}", example = "ajou-muscleup")
        String slug,
        String name,
        String description,
        GymType type,
        @Schema(description = "PUBLIC(찾기에 보임) · UNLISTED(주소를 아는 사람만) · PRIVATE(멤버만)", example = "PUBLIC")
        GymVisibility visibility,
        @Schema(description = "PENDING(앱 운영자 승인 전) · ACTIVE(운영 중) · ARCHIVED(보관)", example = "ACTIVE")
        GymStatus status,
        String schoolDomain,
        String region,
        String logoUrl,
        String mapTheme,
        @Schema(description = "상위 짐의 주소 이름. 없으면 null")
        String parentSlug,
        CrewJoinPolicy joinPolicy,
        Set<GymFeature> features,
        long memberCount,
        @Schema(description = "내가 멤버인지")
        boolean joined,
        @Schema(description = "이 짐에서 내 역할. 멤버가 아니거나 로그인하지 않았으면 null", example = "MEMBER")
        WorkoutCrewMemberRole myRole,
        @Schema(description = "멤버에게만 채운다. 아니면 null")
        String inviteCode
) {}
