package com.ajou.muscleup.dto.crew;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class CrewJoinResultResponse {
    private Long crewId;
    private String crewName;
    @Schema(description = "모임 초대 코드. 승인 대기(PENDING)면 null")
    private String inviteCode;
    @Schema(description = "JOINED(바로 가입됨) · PENDING(가입 신청을 남김) · ALREADY_MEMBER(이미 멤버)", example = "JOINED")
    private String result;
    @Schema(description = "결과를 알리는 안내 문장")
    private String message;
}
