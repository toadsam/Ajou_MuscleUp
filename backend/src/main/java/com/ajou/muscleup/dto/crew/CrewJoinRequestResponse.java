package com.ajou.muscleup.dto.crew;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class CrewJoinRequestResponse {
    @Schema(description = "신청 번호. 승인 · 거절 주소의 requestId", example = "5")
    private Long id;
    private Long userId;
    private String nickname;
    private String email;
    @Schema(description = "PENDING · APPROVED · REJECTED. 목록에는 PENDING 만 나온다", example = "PENDING")
    private String status;
    private LocalDateTime requestedAt;
}
