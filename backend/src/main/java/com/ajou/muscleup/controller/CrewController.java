package com.ajou.muscleup.controller;

import com.ajou.muscleup.dto.crew.CrewCreateRequest;
import com.ajou.muscleup.dto.crew.CrewDetailResponse;
import com.ajou.muscleup.dto.crew.CrewListItemResponse;
import com.ajou.muscleup.dto.crew.CrewUpdateRequest;
import com.ajou.muscleup.dto.crew.CrewChallengeCreateRequest;
import com.ajou.muscleup.dto.crew.CrewChallengeResponse;
import com.ajou.muscleup.dto.crew.CrewJoinRequestResponse;
import com.ajou.muscleup.dto.crew.CrewJoinResultResponse;
import com.ajou.muscleup.service.CrewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Clock;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Tag(name = "운동 모임", description = "모임 만들기 · 가입 · 가입 신청 처리 · 월별 출석 현황 · 챌린지. "
        + "모임 안 역할은 OWNER(모임장) · STAFF(운영진) · MEMBER 다. 앱 운영자는 모든 모임에서 모임장 · 운영진만 할 수 있는 일을 할 수 있다.")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/crew")
public class CrewController {
    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM");
    private final CrewService crewService;
    private final Clock clock; // 한국 시간 기준(config/TimeConfig)

    @Operation(
            summary = "운동 모임 만들기",
            description = "로그인한 누구나 만들 수 있고 만든 사람이 모임장(OWNER)이 된다. `joinPolicy` 를 비우면 AUTO_APPROVE(바로 가입)다. "
                    + "응답은 이번 달 기준 모임 상세다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "만든 모임의 상세"),
                    @ApiResponse(responseCode = "400", description = "name 누락, 길이 초과(이름 60자 · 설명 300자), joinPolicy 가 허용값이 아님", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @PostMapping("/groups")
    public ResponseEntity<CrewDetailResponse> create(
            @AuthenticationPrincipal String email,
            @Valid @RequestBody CrewCreateRequest request
    ) {
        return ResponseEntity.ok(crewService.create(email, request));
    }

    @Operation(
            summary = "운동 모임 목록",
            description = "운영 중인 운동 모임을 최근에 만든 것부터 돌려준다. 동아리 · 헬스장 같은 다른 종류의 짐은 `GET /api/gyms` 로 찾는다. "
                    + "`inviteCode` 는 내가 멤버인 모임에만 채워진다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "모임 목록(없으면 빈 배열)"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping("/groups")
    public ResponseEntity<List<CrewListItemResponse>> list(
            @AuthenticationPrincipal String email
    ) {
        return ResponseEntity.ok(crewService.list(email));
    }

    @Operation(
            summary = "운동 모임 상세(월별 출석 현황)",
            description = """
                    모임 정보와 그 달의 출석 현황을 돌려준다.

                    - 멤버가 아니어도 볼 수 있지만 인원 수 · 운동 일수 합계 · 평균 출석률만 채워진다. 이때 `memberDetailVisible` 이 false 이고
                      `members` · `kingTitles` · `competitionBoard` · 챌린지의 `members` 는 빈 배열, `inviteCode` 는 null 이다.
                    - 이번 달을 조회하면 1일부터 오늘(한국 시간)까지를 기준 일수(`targetDays`)로 삼는다. 다른 달은 그 달 전체다.
                    """,
            responses = {
                    @ApiResponse(responseCode = "200", description = "모임 상세"),
                    @ApiResponse(responseCode = "400", description = "month 형식이 YYYY-MM 이 아님", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "404", description = "모임이 없음", content = @Content)
            }
    )
    @GetMapping("/groups/{crewId}")
    public ResponseEntity<CrewDetailResponse> detail(
            @AuthenticationPrincipal String email,
            @Parameter(description = "모임 번호. 목록의 id", example = "3")
            @PathVariable Long crewId,
            @Parameter(description = "조회할 달. YYYY-MM 형식. 비우면 이번 달(한국 시간)", example = "2026-12")
            @RequestParam(required = false) String month
    ) {
        YearMonth parsed = parseMonthOrDefault(month);
        return ResponseEntity.ok(crewService.getDetail(email, crewId, parsed));
    }

    @Operation(
            summary = "운동 모임 가입(모임 번호로)",
            description = """
                    모임의 가입 방식에 따라 결과가 달라진다. 세 경우 모두 200 이고 `result` 로 구분한다.

                    - AUTO_APPROVE 모임: 바로 멤버가 된다(JOINED).
                    - LEADER_APPROVE 모임: 가입 신청만 남는다(PENDING). 거절된 뒤 다시 보내면 신청이 대기 상태로 돌아간다.
                    - 이미 멤버: 아무것도 바꾸지 않는다(ALREADY_MEMBER).

                    운영 중이 아니거나 비공개인 모임은 이 주소로 가입할 수 없고(403) 초대 코드로 가입한다.
                    """,
            responses = {
                    @ApiResponse(responseCode = "200", description = "가입 결과(result 로 구분)"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "403", description = "운영 중이 아니거나 비공개인 모임", content = @Content),
                    @ApiResponse(responseCode = "404", description = "모임이 없음", content = @Content)
            }
    )
    @PostMapping("/groups/{crewId}/join")
    public ResponseEntity<CrewJoinResultResponse> join(
            @AuthenticationPrincipal String email,
            @Parameter(description = "모임 번호. 목록의 id", example = "3")
            @PathVariable Long crewId
    ) {
        return ResponseEntity.ok(crewService.join(email, crewId));
    }

    @Operation(
            summary = "운동 모임 나가기",
            description = "멤버가 스스로 나간다. 모임장은 나갈 수 없다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "나감(본문 없음)"),
                    @ApiResponse(responseCode = "400", description = "이 모임 멤버가 아님, 또는 모임장", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "404", description = "모임이 없음", content = @Content)
            }
    )
    @DeleteMapping("/groups/{crewId}/leave")
    public ResponseEntity<Void> leave(
            @AuthenticationPrincipal String email,
            @Parameter(description = "모임 번호. 목록의 id", example = "3")
            @PathVariable Long crewId
    ) {
        crewService.leave(email, crewId);
        return ResponseEntity.ok().build();
    }

    @Operation(
            summary = "초대 코드로 가입",
            description = "비공개이거나 승인 대기 중인 모임도 초대 코드로는 가입할 수 있다. "
                    + "가입 방식에 따른 결과(JOINED · PENDING · ALREADY_MEMBER)는 모임 번호로 가입할 때와 같다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "가입 결과(result 로 구분)"),
                    @ApiResponse(responseCode = "400", description = "운영을 마친(보관된) 모임", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "404", description = "그 초대 코드의 모임이 없음", content = @Content)
            }
    )
    @PostMapping("/groups/join-by-code/{inviteCode}")
    public ResponseEntity<CrewJoinResultResponse> joinByCode(
            @AuthenticationPrincipal String email,
            @Parameter(description = "모임 초대 코드", example = "K7M2QX9A")
            @PathVariable String inviteCode
    ) {
        return ResponseEntity.ok(crewService.joinByInviteCode(email, inviteCode));
    }

    @Operation(
            summary = "가입 신청 목록",
            description = "모임장 · 운영진만 볼 수 있다. 아직 처리하지 않은 신청만, 먼저 신청한 것부터 돌려준다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "신청 목록(없으면 빈 배열)"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "403", description = "모임장 · 운영진이 아님", content = @Content),
                    @ApiResponse(responseCode = "404", description = "모임이 없음", content = @Content)
            }
    )
    @GetMapping("/groups/{crewId}/join-requests")
    public ResponseEntity<List<CrewJoinRequestResponse>> listJoinRequests(
            @AuthenticationPrincipal String email,
            @Parameter(description = "모임 번호. 목록의 id", example = "3")
            @PathVariable Long crewId
    ) {
        return ResponseEntity.ok(crewService.listJoinRequests(email, crewId));
    }

    @Operation(
            summary = "가입 신청 승인",
            description = "모임장 · 운영진만 할 수 있다. 승인하면 신청한 사람이 멤버(MEMBER)가 된다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "승인됨(본문 없음)"),
                    @ApiResponse(responseCode = "400", description = "이미 처리된 신청", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "403", description = "모임장 · 운영진이 아님", content = @Content),
                    @ApiResponse(responseCode = "404", description = "모임이 없거나, 이 모임의 신청이 아님", content = @Content)
            }
    )
    @PostMapping("/groups/{crewId}/join-requests/{requestId}/approve")
    public ResponseEntity<Void> approveJoinRequest(
            @AuthenticationPrincipal String email,
            @Parameter(description = "모임 번호. 목록의 id", example = "3")
            @PathVariable Long crewId,
            @Parameter(description = "신청 번호. 가입 신청 목록의 id", example = "5")
            @PathVariable Long requestId
    ) {
        crewService.approveJoinRequest(email, crewId, requestId);
        return ResponseEntity.ok().build();
    }

    @Operation(
            summary = "가입 신청 거절",
            description = "모임장 · 운영진만 할 수 있다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "거절됨(본문 없음)"),
                    @ApiResponse(responseCode = "400", description = "이미 처리된 신청", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "403", description = "모임장 · 운영진이 아님", content = @Content),
                    @ApiResponse(responseCode = "404", description = "모임이 없거나, 이 모임의 신청이 아님", content = @Content)
            }
    )
    @PostMapping("/groups/{crewId}/join-requests/{requestId}/reject")
    public ResponseEntity<Void> rejectJoinRequest(
            @AuthenticationPrincipal String email,
            @Parameter(description = "모임 번호. 목록의 id", example = "3")
            @PathVariable Long crewId,
            @Parameter(description = "신청 번호. 가입 신청 목록의 id", example = "5")
            @PathVariable Long requestId
    ) {
        crewService.rejectJoinRequest(email, crewId, requestId);
        return ResponseEntity.ok().build();
    }

    @Operation(
            summary = "운동 모임 정보 고치기",
            description = "모임장만 할 수 있다. 이름과 설명은 보낸 값으로 통째로 바꾼다 — `description` 을 빼거나 비우면 설명이 지워진다. "
                    + "`joinPolicy` 는 빼면 그대로 둔다. 응답은 이번 달 기준 모임 상세다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "고친 모임의 상세"),
                    @ApiResponse(responseCode = "400", description = "name 누락, 길이 초과(이름 60자 · 설명 300자), joinPolicy 가 허용값이 아님", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "403", description = "모임장이 아님", content = @Content),
                    @ApiResponse(responseCode = "404", description = "모임이 없음", content = @Content)
            }
    )
    @PutMapping("/groups/{crewId}")
    public ResponseEntity<CrewDetailResponse> update(
            @AuthenticationPrincipal String email,
            @Parameter(description = "모임 번호. 목록의 id", example = "3")
            @PathVariable Long crewId,
            @Valid @RequestBody CrewUpdateRequest request
    ) {
        return ResponseEntity.ok(crewService.update(email, crewId, request));
    }

    @Operation(
            summary = "운동 모임 삭제",
            description = "모임장만 할 수 있다. 챌린지 · 가입 신청 · 멤버 정보가 함께 지워진다. 종류가 운동 모임(CREW)인 것만 지울 수 있다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "삭제됨(본문 없음)"),
                    @ApiResponse(responseCode = "400", description = "운동 모임이 아닌 짐(동아리 · 헬스장 등)", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "403", description = "모임장이 아님", content = @Content),
                    @ApiResponse(responseCode = "404", description = "모임이 없음", content = @Content)
            }
    )
    @DeleteMapping("/groups/{crewId}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal String email,
            @Parameter(description = "모임 번호. 목록의 id", example = "3")
            @PathVariable Long crewId
    ) {
        crewService.delete(email, crewId);
        return ResponseEntity.ok().build();
    }

    @Operation(
            summary = "멤버 내보내기",
            description = "모임장 · 운영진이 할 수 있다. 운영진(STAFF)은 모임장만 내보낼 수 있고, 모임장은 내보낼 수 없다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "내보냄(본문 없음)"),
                    @ApiResponse(responseCode = "400", description = "대상이 모임장", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "403", description = "모임장 · 운영진이 아님, 또는 운영진이 운영진을 내보내려 함", content = @Content),
                    @ApiResponse(responseCode = "404", description = "모임 또는 사용자가 없거나, 이 모임 멤버가 아님", content = @Content)
            }
    )
    @DeleteMapping("/groups/{crewId}/members/{memberUserId}")
    public ResponseEntity<Void> kickMember(
            @AuthenticationPrincipal String email,
            @Parameter(description = "모임 번호. 목록의 id", example = "3")
            @PathVariable Long crewId,
            @Parameter(description = "내보낼 멤버의 사용자 번호. 모임 상세 members 의 userId", example = "42")
            @PathVariable Long memberUserId
    ) {
        crewService.kickMember(email, crewId, memberUserId);
        return ResponseEntity.ok().build();
    }

    @Operation(
            summary = "챌린지 만들기",
            description = "모임장 · 운영진만 할 수 있다. 기간 안에 운동한 날 수가 `targetWorkoutDays` 에 얼마나 찼는지로 멤버별 달성률을 계산한다. "
                    + "응답에 지금 멤버들의 달성률이 들어 있다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "만든 챌린지"),
                    @ApiResponse(responseCode = "400", description = "제목 누락 · 80자 초과, 설명 300자 초과, 날짜 누락, 종료일이 시작일보다 앞섬, targetWorkoutDays 가 1~31 밖", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "403", description = "모임장 · 운영진이 아님", content = @Content),
                    @ApiResponse(responseCode = "404", description = "모임이 없음", content = @Content)
            }
    )
    @PostMapping("/groups/{crewId}/challenges")
    public ResponseEntity<CrewChallengeResponse> createChallenge(
            @AuthenticationPrincipal String email,
            @Parameter(description = "모임 번호. 목록의 id", example = "3")
            @PathVariable Long crewId,
            @Valid @RequestBody CrewChallengeCreateRequest request
    ) {
        return ResponseEntity.ok(crewService.createChallenge(email, crewId, request));
    }

    @Operation(
            summary = "챌린지 고치기",
            description = "모임장 · 운영진만 할 수 있다. 본문은 만들 때와 같고, 모든 값을 보낸 것으로 바꾼다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "고친 챌린지"),
                    @ApiResponse(responseCode = "400", description = "본문 값 오류(만들 때와 같음), 또는 이 모임의 챌린지가 아님", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "403", description = "모임장 · 운영진이 아님", content = @Content),
                    @ApiResponse(responseCode = "404", description = "모임 또는 챌린지가 없음", content = @Content)
            }
    )
    @PutMapping("/groups/{crewId}/challenges/{challengeId}")
    public ResponseEntity<CrewChallengeResponse> updateChallenge(
            @AuthenticationPrincipal String email,
            @Parameter(description = "모임 번호. 목록의 id", example = "3")
            @PathVariable Long crewId,
            @PathVariable Long challengeId,
            @Valid @RequestBody CrewChallengeCreateRequest request
    ) {
        return ResponseEntity.ok(crewService.updateChallenge(email, crewId, challengeId, request));
    }

    @Operation(
            summary = "챌린지 삭제",
            description = "모임장 · 운영진만 할 수 있다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "삭제됨(본문 없음)"),
                    @ApiResponse(responseCode = "400", description = "이 모임의 챌린지가 아님", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "403", description = "모임장 · 운영진이 아님", content = @Content),
                    @ApiResponse(responseCode = "404", description = "모임 또는 챌린지가 없음", content = @Content)
            }
    )
    @DeleteMapping("/groups/{crewId}/challenges/{challengeId}")
    public ResponseEntity<Void> deleteChallenge(
            @AuthenticationPrincipal String email,
            @Parameter(description = "모임 번호. 목록의 id", example = "3")
            @PathVariable Long crewId,
            @PathVariable Long challengeId
    ) {
        crewService.deleteChallenge(email, crewId, challengeId);
        return ResponseEntity.ok().build();
    }

    private YearMonth parseMonthOrDefault(String month) {
        if (month == null || month.isBlank()) return YearMonth.now(clock);
        try {
            return YearMonth.parse(month, MONTH_FORMAT);
        } catch (DateTimeParseException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid month format. Expected YYYY-MM");
        }
    }
}
