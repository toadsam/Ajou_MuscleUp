package com.ajou.muscleup.dto.gym;

import com.ajou.muscleup.entity.CrewJoinPolicy;
import com.ajou.muscleup.entity.GymType;
import com.ajou.muscleup.entity.GymVisibility;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record GymCreateRequest(
        @NotBlank @Size(max = 60) String name,
        @Schema(description = "짐 주소 이름. 영문 소문자 · 숫자 · 하이픈 3~40자, 처음과 끝은 영문 소문자나 숫자. admin · api · new · mine 같은 예약된 이름과 이미 쓰는 이름은 안 된다", example = "ajou-muscleup")
        @NotBlank @Pattern(regexp = GymCreateRequest.SLUG_PATTERN, message = "주소는 영문 소문자 · 숫자 · 하이픈 3~40자로 적어 주세요.") String slug,
        @Schema(description = "짐 종류. CLUB(동아리) · CREW(운동 모임) · GYM(헬스장) · PT(트레이너)", example = "CLUB")
        @NotNull GymType type,
        @Schema(description = "PUBLIC(찾기에 보임) · UNLISTED(주소를 아는 사람만) · PRIVATE(멤버만). 비우면 PUBLIC", example = "PUBLIC")
        GymVisibility visibility,
        @Schema(description = "가입 방식. AUTO_APPROVE(바로 가입) · LEADER_APPROVE(승인한 뒤 가입). 비우면 LEADER_APPROVE", example = "LEADER_APPROVE")
        CrewJoinPolicy joinPolicy,
        @Size(max = 300) String description,
        @Schema(description = "학교 도메인. 짐 찾기의 school 로 거를 때 쓰는 값", example = "ajou.ac.kr")
        @Size(max = 60) String schoolDomain,
        @Size(max = 40) String region
) {
    public static final String SLUG_PATTERN = "^[a-z0-9][a-z0-9-]{1,38}[a-z0-9]$";
}
