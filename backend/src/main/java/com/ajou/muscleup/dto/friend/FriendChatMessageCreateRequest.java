package com.ajou.muscleup.dto.friend;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class FriendChatMessageCreateRequest {
    @Schema(description = "메시지 내용. 1000자까지. 앞뒤 공백은 지우고 저장한다", example = "오늘 같이 운동할래?")
    @NotBlank
    @Size(max = 1000)
    private String content;
}
