package com.ajou.muscleup.dto.ai;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;

import java.util.List;
import java.util.Map;

@Getter
public class AiInbodyReviewRequest {
    @Size(max = 60)
    private Map<String, String> metrics;
    @Size(max = 500)
    private String goal;
    @Size(max = 1000)
    private String notes;
    @Size(max = 30)
    private String goalIntensity;
    @Size(max = 20)
    private String gender;
    @Min(1) @Max(120)
    private Integer age;
    @Min(50) @Max(250)
    private Integer heightCm;

    @Valid
    @Schema(description = "파일에서 읽은 숫자를 확인한 뒤의 상담일 때만 보낸다(직접 입력이면 없다). "
            + "읽기가 얼마나 틀리는지 세는 데만 쓰고, 칸 이름만 받는다 — 값은 받지 않는다")
    private ReadFeedback readFeedback;

    @Getter
    public static class ReadFeedback {
        @Size(max = 9)
        @Schema(description = "AI 가 값을 돌려준 칸", example = "[\"weight_kg\",\"body_fat_percent\"]")
        private List<@Size(max = 40) String> readKeys;
        @Size(max = 9)
        @Schema(description = "그중 사용자가 다른 숫자로 고친 칸", example = "[\"body_fat_percent\"]")
        private List<@Size(max = 40) String> correctedKeys;
        @Size(max = 9)
        @Schema(description = "AI 가 비워 뒀는데 사용자가 직접 채운 칸", example = "[\"visceral_fat_level\"]")
        private List<@Size(max = 40) String> filledKeys;
    }
}
