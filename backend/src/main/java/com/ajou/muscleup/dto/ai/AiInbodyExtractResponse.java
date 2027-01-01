package com.ajou.muscleup.dto.ai;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;
import java.util.Map;

@Getter
@AllArgsConstructor
public class AiInbodyExtractResponse {
    @Schema(description = "읽은 숫자. 항상 9칸(height_cm · weight_kg · skeletal_muscle_kg · body_fat_kg · body_fat_percent · bmi · "
            + "bmr_kcal · visceral_fat_level · inbody_score)이 다 있고, 못 읽은 칸은 빈 글자다",
            example = "{\"weight_kg\":\"72.4\",\"skeletal_muscle_kg\":\"33.1\",\"body_fat_percent\":\"\"}")
    private Map<String, String> metrics;

    @Schema(description = "칸마다 확신 정도. high(또렷함) · low(읽었지만 애매함) · none(못 읽음 — 값이 빈 칸이면 항상 none)",
            example = "{\"weight_kg\":\"high\",\"skeletal_muscle_kg\":\"low\",\"body_fat_percent\":\"none\"}")
    private Map<String, InbodyReadConfidence> confidence;

    @Schema(description = "핵심 4개(weight_kg · skeletal_muscle_kg · body_fat_percent · visceral_fat_level) 중 비어 있는 칸. "
            + "비어 있지 않으면 상담 전에 사용자가 직접 채워야 한다", example = "[\"body_fat_percent\"]")
    private List<String> missingCore;

    @Schema(description = "image · pdf", example = "image")
    private String sourceType;

    @Schema(description = "사용자에게 보여 줄 안내(범위를 벗어나 비운 칸, PDF 가 여러 장 등)")
    private List<String> warnings;
}
