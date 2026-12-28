package com.ajou.muscleup.dto.friend;

import com.ajou.muscleup.entity.FriendRequest;
import com.ajou.muscleup.entity.FriendRequestStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class FriendRequestResponse {
    @Schema(description = "요청 번호. 수락 · 거절 주소의 requestId", example = "12")
    private Long id;
    @Schema(description = "요청을 보낸 사람의 사용자 번호", example = "7")
    private Long requesterId;
    private String requesterNickname;
    private FriendCharacterResponse requesterCharacter;
    @Schema(description = "요청을 받은 사람의 사용자 번호", example = "42")
    private Long receiverId;
    private String receiverNickname;
    private FriendCharacterResponse receiverCharacter;
    @Schema(description = "PENDING(대기) · ACCEPTED(수락) · REJECTED(거절)", example = "PENDING")
    private FriendRequestStatus status;

    public static FriendRequestResponse from(
            FriendRequest req,
            FriendCharacterResponse requesterCharacter,
            FriendCharacterResponse receiverCharacter
    ) {
        return FriendRequestResponse.builder()
                .id(req.getId())
                .requesterId(req.getRequester().getId())
                .requesterNickname(req.getRequester().getNickname())
                .requesterCharacter(requesterCharacter)
                .receiverId(req.getReceiver().getId())
                .receiverNickname(req.getReceiver().getNickname())
                .receiverCharacter(receiverCharacter)
                .status(req.getStatus())
                .build();
    }
}
