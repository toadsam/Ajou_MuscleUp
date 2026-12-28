package com.ajou.muscleup.dto.friend;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** targetUserId(닉네임 검색 결과의 id) 또는 targetEmail 중 하나로 보낸다. 둘 다 있으면 id 를 쓴다. */
@Getter
@Setter
public class FriendRequestCreateRequest {
    @Schema(description = "상대 사용자 번호(닉네임 찾기 결과의 userId). targetEmail 과 같이 보내면 이 값을 쓴다", example = "42")
    @Positive
    private Long targetUserId;

    @Schema(description = "상대 이메일. targetUserId 를 보내지 않았을 때 쓴다", example = "friend@example.com")
    @Email
    @Size(max = 150)
    private String targetEmail;
}
