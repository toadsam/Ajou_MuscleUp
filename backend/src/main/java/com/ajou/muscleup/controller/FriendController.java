package com.ajou.muscleup.controller;

import com.ajou.muscleup.dto.friend.*;
import com.ajou.muscleup.service.FriendService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Tag(name = "친구", description = "친구 찾기 · 요청 · 목록 · 1:1 대화")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/friends")
public class FriendController {
    private final FriendService friendService;

    @Operation(
            summary = "친구 요청 보내기",
            description = "`targetUserId`(닉네임 찾기 결과의 `userId`)나 `targetEmail` 중 하나로 상대를 정한다. 둘 다 보내면 `targetUserId` 를 쓴다. "
                    + "상대가 먼저 보낸 요청이 대기 중이면 새로 만들지 않고 400 을 준다(받은 요청을 수락하면 된다).",
            responses = {
                    @ApiResponse(responseCode = "200", description = "만든 요청(status 는 PENDING)"),
                    @ApiResponse(responseCode = "400", description = "상대를 정하지 않음, 자기 자신, 이미 친구, 내가 보낸 요청이 대기 중, 상대가 보낸 요청이 대기 중, 값 형식 오류", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "404", description = "상대가 없거나, 탈퇴했거나, 차단 관계", content = @Content)
            }
    )
    @PostMapping("/requests")
    public ResponseEntity<FriendRequestResponse> sendRequest(
            @AuthenticationPrincipal String email,
            @Valid @RequestBody FriendRequestCreateRequest request
    ) {
        return ResponseEntity.ok(friendService.sendRequest(email, request));
    }

    /** 닉네임 앞부분으로 회원 찾기(2자 이상, 최대 10명, 나 제외). 이메일은 돌려주지 않는다. */
    @Operation(
            summary = "닉네임으로 친구 찾기",
            description = "닉네임이 `q` 로 시작하는 사용자를 닉네임 순으로 10명까지 돌려준다(대소문자 구분 없음). "
                    + "나 자신 · 탈퇴한 회원 · 차단 관계인 사람은 나오지 않는다. `relation` 으로 이미 친구인지, 요청이 오가는 중인지 알 수 있다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "찾은 사용자(없으면 빈 배열)"),
                    @ApiResponse(responseCode = "400", description = "q 가 두 글자 미만", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping("/search")
    public ResponseEntity<List<FriendSearchResultResponse>> search(
            @AuthenticationPrincipal String email,
            @Parameter(description = "닉네임 앞부분. 앞뒤 공백을 뺀 두 글자 이상. 30자를 넘으면 앞 30자로 찾는다", example = "득근")
            @RequestParam(name = "q", defaultValue = "") String query
    ) {
        return ResponseEntity.ok(friendService.searchByNickname(email, query));
    }

    @Operation(
            summary = "받은 친구 요청",
            description = "내가 받았고 아직 처리하지 않은(PENDING) 요청을 최근 것부터 돌려준다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "요청 목록(없으면 빈 배열)"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping("/requests/incoming")
    public ResponseEntity<List<FriendRequestResponse>> incoming(@AuthenticationPrincipal String email) {
        return ResponseEntity.ok(friendService.listIncoming(email));
    }

    @Operation(
            summary = "보낸 친구 요청",
            description = "내가 보냈고 상대가 아직 처리하지 않은(PENDING) 요청을 최근 것부터 돌려준다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "요청 목록(없으면 빈 배열)"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping("/requests/outgoing")
    public ResponseEntity<List<FriendRequestResponse>> outgoing(@AuthenticationPrincipal String email) {
        return ResponseEntity.ok(friendService.listOutgoing(email));
    }

    @Operation(
            summary = "친구 요청 수락",
            description = "요청을 받은 사람만 할 수 있다. 수락하면 두 사람이 친구가 된다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "수락된 요청(status 는 ACCEPTED)"),
                    @ApiResponse(responseCode = "400", description = "이미 처리된 요청", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "403", description = "내가 받은 요청이 아님", content = @Content),
                    @ApiResponse(responseCode = "404", description = "요청이 없음", content = @Content)
            }
    )
    @PostMapping("/requests/{requestId}/accept")
    public ResponseEntity<FriendRequestResponse> accept(
            @AuthenticationPrincipal String email,
            @Parameter(description = "요청 번호. 받은 요청 목록의 id", example = "12")
            @PathVariable Long requestId
    ) {
        return ResponseEntity.ok(friendService.acceptRequest(email, requestId));
    }

    @Operation(
            summary = "친구 요청 거절",
            description = "요청을 받은 사람만 할 수 있다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "거절됨(본문 없음)"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "403", description = "내가 받은 요청이 아님", content = @Content),
                    @ApiResponse(responseCode = "404", description = "요청이 없음", content = @Content)
            }
    )
    @PostMapping("/requests/{requestId}/reject")
    public ResponseEntity<Void> reject(@AuthenticationPrincipal String email, @PathVariable Long requestId) {
        friendService.rejectRequest(email, requestId);
        return ResponseEntity.ok().build();
    }

    @Operation(
            summary = "내 친구 목록",
            description = "친구마다 캐릭터 겉모습을 같이 준다. 캐릭터를 아직 만들지 않은 친구는 `character` 가 null 이다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "친구 목록(없으면 빈 배열)"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping
    public ResponseEntity<List<FriendSummaryResponse>> list(@AuthenticationPrincipal String email) {
        return ResponseEntity.ok(friendService.listFriends(email));
    }

    @Operation(
            summary = "친구 끊기",
            description = "둘 중 누구든 끊을 수 있고, 끊으면 양쪽 모두에서 친구가 아니게 된다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "끊김(본문 없음)"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "404", description = "그 사용자가 없거나 친구가 아님", content = @Content)
            }
    )
    @DeleteMapping("/{friendId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal String email, @PathVariable Long friendId) {
        friendService.deleteFriend(email, friendId);
        return ResponseEntity.ok().build();
    }

    @Operation(
            summary = "1:1 대화방 목록",
            description = "내가 들어 있는 대화방과 상대 닉네임을 돌려준다. 메시지는 `friendId` 로 따로 조회한다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "대화방 목록(없으면 빈 배열)"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping("/chat/rooms")
    public ResponseEntity<List<FriendChatRoomResponse>> chatRooms(@AuthenticationPrincipal String email) {
        return ResponseEntity.ok(friendService.listChatRooms(email));
    }

    @Operation(
            summary = "대화 메시지 조회",
            description = "그 친구와 나눈 최근 메시지를 `size` 개까지, 오래된 것부터 돌려준다. 친구 사이일 때만 볼 수 있다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "메시지 목록(없으면 빈 배열)"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "403", description = "친구 사이가 아님", content = @Content),
                    @ApiResponse(responseCode = "404", description = "그 사용자가 없음", content = @Content)
            }
    )
    @GetMapping("/chat/rooms/{friendId}/messages")
    public ResponseEntity<List<FriendChatMessageResponse>> messages(
            @AuthenticationPrincipal String email,
            @Parameter(description = "상대 사용자 번호. 친구 목록의 userId", example = "42")
            @PathVariable Long friendId,
            @Parameter(description = "몇 개까지. 1~100 으로 맞춘다(벗어나면 가까운 값)", example = "50")
            @RequestParam(defaultValue = "50") int size
    ) {
        return ResponseEntity.ok(friendService.listMessages(email, friendId, size));
    }

    @Operation(
            summary = "대화 메시지 보내기",
            description = "친구에게만 보낼 수 있다. 내용은 앞뒤 공백을 지우고 저장한다. 그 친구와의 대화방이 없으면 이때 만들어진다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "저장된 메시지"),
                    @ApiResponse(responseCode = "400", description = "내용이 비었거나 1000자 초과", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "403", description = "친구 사이가 아님", content = @Content),
                    @ApiResponse(responseCode = "404", description = "그 사용자가 없음", content = @Content)
            }
    )
    @PostMapping("/chat/rooms/{friendId}/messages")
    public ResponseEntity<FriendChatMessageResponse> sendMessage(
            @AuthenticationPrincipal String email,
            @Parameter(description = "상대 사용자 번호. 친구 목록의 userId", example = "42")
            @PathVariable Long friendId,
            @Valid @RequestBody FriendChatMessageCreateRequest request
    ) {
        return ResponseEntity.ok(friendService.sendMessage(email, friendId, request.getContent()));
    }
}
