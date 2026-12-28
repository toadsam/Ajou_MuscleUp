package com.ajou.muscleup.dto.crew;

import com.ajou.muscleup.entity.CrewJoinPolicy;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class CrewListItemResponse {
    private Long id;
    private String name;
    private String description;
    private String ownerNickname;
    private long memberCount;
    @Schema(description = "내가 멤버인지")
    private boolean joined;
    @Schema(description = "내가 멤버인 모임에만 채운다. 아니면 null")
    private String inviteCode;
    private CrewJoinPolicy joinPolicy;
}
