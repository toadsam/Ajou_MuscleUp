package com.ajou.muscleup.dto.crew;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class CrewKingTitleResponse {
    @Schema(description = "성실왕(그 달 출석률 1위) · 연승왕(이번 주 운동 일수 1위) · 도전왕(챌린지 평균 달성률 1위)", example = "성실왕")
    private String title;
    private Long userId;
    private String nickname;
    @Schema(description = "뽑힌 근거가 되는 수치", example = "92.9%")
    private String metric;
}
