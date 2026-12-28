package com.ajou.muscleup.dto.attendance;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class AttendanceRankingItemResponse {
    private Long userId;
    private String nickname;
    @Schema(description = "랭킹 점수. 뜻은 랭킹마다 다르다(주간: 연속 일수, 월간: 사진 인증 수)", example = "5")
    private int score;
}
