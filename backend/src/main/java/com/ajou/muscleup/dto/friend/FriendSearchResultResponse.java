package com.ajou.muscleup.dto.friend;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

/** 닉네임 검색 결과. 이메일은 넣지 않는다. relation: FRIEND | OUTGOING | INCOMING | NONE */
@Getter
@Builder
public class FriendSearchResultResponse {
    private Long userId;
    private String nickname;
    @Schema(description = "캐릭터 겉모습. 캐릭터를 만들지 않은 사용자는 null")
    private FriendCharacterResponse character;
    @Schema(description = "나와의 관계. FRIEND(이미 친구) · OUTGOING(내가 보낸 요청 대기 중) · INCOMING(상대가 보낸 요청 대기 중) · NONE", example = "NONE")
    private String relation;
}
