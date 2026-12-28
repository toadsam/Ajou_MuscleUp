package com.ajou.muscleup.dto.character;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;

@Getter
public class CharacterPublicUpdateRequest {
    @Schema(description = "true 면 공개(랭킹에 나옴), false 면 비공개", example = "true")
    @NotNull
    @JsonProperty("isPublic")
    private Boolean isPublic;
}
