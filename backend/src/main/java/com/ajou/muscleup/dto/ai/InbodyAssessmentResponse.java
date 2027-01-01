package com.ajou.muscleup.dto.ai;

import com.ajou.muscleup.service.inbody.InbodyAssessment;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 서버가 숫자로 내린 판단(#102). 화면은 이걸 그리기만 한다 — 경계값은 서버에만 있다.
 */
@Schema(description = "인바디 숫자로 서버가 내린 판단. 같은 숫자면 항상 같다")
public record InbodyAssessmentResponse(
        @Schema(description = "ASSESSED 판단함 · PARTIAL 빠진 숫자가 있어 있는 것으로만 · HELD 숫자가 맞지 않거나 부족해 미룸", example = "ASSESSED")
        String status,
        @Schema(description = "칸별 구간(GOOD 좋음 · MID 보통 · WATCH 다음 목표 · UNKNOWN 모름). "
                + "키는 skeletal_muscle_kg · body_fat_percent · bmi · visceral_fat_level",
                example = "{\"skeletal_muscle_kg\":\"MID\",\"body_fat_percent\":\"MID\",\"bmi\":\"GOOD\",\"visceral_fat_level\":\"GOOD\"}")
        Map<String, String> bands,
        @Schema(description = "BMI 가 어느 쪽인가: LOW · NORMAL · OVER · HIGH · UNKNOWN", example = "NORMAL")
        String bmiZone,
        @Schema(description = "몸 유형. 판단을 미뤘으면 null")
        Labeled bodyType,
        @Schema(description = "먼저 할 일, 많아야 3개, 앞이 먼저")
        List<Labeled> priorities,
        @Schema(description = "경고")
        List<Labeled> warnings,
        @Schema(description = "체지방을 줄이자고 말해도 되는가. 저체중이면 항상 false")
        boolean fatLossAdvised
) {

    @Schema(description = "코드와 화면에 보여 줄 한국어 문장")
    public record Labeled(
            @Schema(example = "SKINNY_FAT") String code,
            @Schema(example = "체중은 정상이지만 근육이 적고 체지방이 많은 마른 비만 경향") String label
    ) {
    }

    public static InbodyAssessmentResponse from(InbodyAssessment a) {
        Map<String, String> bands = new LinkedHashMap<>();
        a.bands().forEach((key, band) -> bands.put(key, band.name()));
        return new InbodyAssessmentResponse(
                a.status().name(),
                bands,
                a.bmiZone().name(),
                a.bodyType() == null ? null : new Labeled(a.bodyType().name(), a.bodyType().label),
                a.priorities().stream().map(p -> new Labeled(p.name(), p.label)).toList(),
                a.warnings().stream().map(x -> new Labeled(x.name(), x.message)).toList(),
                a.fatLossAdvised()
        );
    }
}
