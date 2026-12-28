package com.ajou.muscleup.dto.friend;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class FriendChatRoomResponse {
    private Long roomId;
    @Schema(description = "상대 사용자 번호. 메시지 조회 · 보내기 주소의 friendId", example = "42")
    private Long friendId;
    private String friendNickname;
}
