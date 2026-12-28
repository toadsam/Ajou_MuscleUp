package com.ajou.muscleup.dto.crew;

import com.ajou.muscleup.entity.CrewJoinPolicy;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CrewCreateRequest {
    @NotBlank
    @Size(max = 60)
    private String name;

    @Size(max = 300)
    private String description;

    @Schema(description = "가입 방식. AUTO_APPROVE(바로 가입) · LEADER_APPROVE(모임장 · 운영진이 승인한 뒤 가입). 비우면 AUTO_APPROVE", example = "AUTO_APPROVE")
    private CrewJoinPolicy joinPolicy;
}
