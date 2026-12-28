package com.ajou.muscleup.dto.character;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CharacterRestUpdateRequest {
    @Schema(description = "true 면 휴식 중으로 표시", example = "false")
    @NotNull
    @JsonProperty("isResting")
    private Boolean isResting;
}
