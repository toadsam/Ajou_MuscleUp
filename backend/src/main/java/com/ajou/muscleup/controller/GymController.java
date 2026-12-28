package com.ajou.muscleup.controller;

import com.ajou.muscleup.dto.gym.GymCreateRequest;
import com.ajou.muscleup.dto.gym.GymMemberResponse;
import com.ajou.muscleup.dto.gym.GymMemberRoleRequest;
import com.ajou.muscleup.dto.gym.GymSummaryResponse;
import com.ajou.muscleup.dto.gym.GymUpdateRequest;
import com.ajou.muscleup.entity.GymType;
import com.ajou.muscleup.service.GymService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * 짐(모임) API. 찾기 · 짐 정보 · 운영진 소개는 로그인 없이도(SecurityConfig), 나머지는 로그인 필요.
 * 설계: docs/design/stage0-gyms.md §6
 */
@Tag(name = "짐", description = "동아리 · 운동 모임 · 헬스장 · PT 를 묶어 부르는 이름. 찾기 · 정보 · 멤버 목록 · 만들기 · 설정 · 운영진 임명. "
        + "짐 안 역할은 OWNER(모임장) · STAFF(운영진) · MEMBER 다. 앱 운영자는 모든 짐에서 모임장만 할 수 있는 일을 할 수 있다.")
@RestController
@RequestMapping("/api/gyms")
@RequiredArgsConstructor
public class GymController {
    private final GymService gymService;

    @Operation(
            summary = "짐 찾기(로그인 불필요)",
            description = "운영 중(ACTIVE)이고 공개(PUBLIC)인 짐을 멤버가 많은 순으로 돌려준다. "
                    + "로그인한 상태면 내가 멤버인 짐에 `joined` · `myRole` · `inviteCode` 가 채워진다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "찾은 짐(없으면 빈 배열)"),
                    @ApiResponse(responseCode = "400", description = "type 이 허용값이 아님", content = @Content)
            }
    )
    @SecurityRequirements
    @GetMapping
    public List<GymSummaryResponse> search(
            @AuthenticationPrincipal String email,
            @Parameter(description = "짐 종류. CLUB(동아리) · CREW(운동 모임) · GYM(헬스장) · PT(트레이너). 비우면 전체", example = "CLUB")
            @RequestParam(required = false) GymType type,
            @Parameter(description = "이름에 들어 있는 글자(대소문자 구분 없음). 비우면 전체", example = "득근")
            @RequestParam(required = false) String q,
            @Parameter(description = "학교 도메인이 같은 짐만(대소문자 구분 없음). 비우면 전체", example = "ajou.ac.kr")
            @RequestParam(required = false) String school
    ) {
        return gymService.search(email, type, q, school);
    }

    @Operation(
            summary = "내가 속한 짐",
            description = "종류와 관계없이 내가 멤버인 짐 전부를 돌려준다. 승인 대기 중이거나 보관된 짐도 들어 있다(`status` 로 구분).",
            responses = {
                    @ApiResponse(responseCode = "200", description = "내 짐 목록(없으면 빈 배열)"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping("/mine")
    public List<GymSummaryResponse> mine(@AuthenticationPrincipal String email) {
        return gymService.mine(email);
    }

    @Operation(
            summary = "짐 정보(로그인 불필요)",
            description = """
                    - 운영 중(ACTIVE)이고 비공개(PRIVATE)가 아닌 짐은 누구나 볼 수 있다.
                    - 비공개 · 승인 대기(PENDING) · 보관(ARCHIVED)된 짐은 멤버와 앱 운영자에게만 보인다. 그 밖에는 없는 짐처럼 404 를 준다.
                    - 맞는 초대 코드를 `code` 로 보내면 보관되지 않은 짐은 멤버가 아니어도 볼 수 있다.
                    - `inviteCode` 는 멤버에게만 채워진다.
                    """,
            responses = {
                    @ApiResponse(responseCode = "200", description = "짐 정보"),
                    @ApiResponse(responseCode = "404", description = "짐이 없거나 볼 수 없는 짐", content = @Content)
            }
    )
    @SecurityRequirements
    @GetMapping("/{slug}")
    public GymSummaryResponse get(
            @AuthenticationPrincipal String email,
            @Parameter(description = "짐 주소 이름", example = "ajou-muscleup")
            @PathVariable String slug,
            // 초대 링크로 들어온 경우: 비공개 · 승인 대기 짐도 보이게
            @Parameter(description = "초대 코드. 초대 링크로 들어왔을 때만 보낸다", example = "K7M2QX9A")
            @RequestParam(required = false) String code
    ) {
        return gymService.get(email, slug, code);
    }

    /** ?role=STAFF 면 모임장 · 운영진만(누구나), 아니면 전체 멤버(멤버만) */
    @Operation(
            summary = "짐 멤버 목록",
            description = """
                    - `role=STAFF`: 모임장 · 운영진만 돌려준다. 그 짐을 볼 수 있는 사람이면 로그인 없이도 볼 수 있다(운영진 소개용).
                    - 그 밖(`role` 을 비우거나 다른 값): 전체 멤버를 돌려준다. 로그인해야 하고, 멤버나 앱 운영자가 아니면 403 이다.
                    - 순서는 모임장 → 운영진 → 멤버, 같은 역할 안에서는 먼저 가입한 순이다.
                    - 볼 수 없는 짐은 `GET /api/gyms/{slug}` 와 같은 규칙으로 404 다.
                    """,
            responses = {
                    @ApiResponse(responseCode = "200", description = "멤버 목록"),
                    @ApiResponse(responseCode = "401", description = "전체 멤버를 로그인 없이 요청", content = @Content),
                    @ApiResponse(responseCode = "403", description = "전체 멤버를 그 짐 멤버가 아닌 사람이 요청", content = @Content),
                    @ApiResponse(responseCode = "404", description = "짐이 없거나 볼 수 없는 짐", content = @Content)
            }
    )
    @SecurityRequirements
    @GetMapping("/{slug}/members")
    public List<GymMemberResponse> members(
            @AuthenticationPrincipal String email,
            @Parameter(description = "짐 주소 이름", example = "ajou-muscleup")
            @PathVariable String slug,
            @Parameter(description = "STAFF 면 모임장 · 운영진만(대소문자 구분 없음). 비우거나 다른 값이면 전체 멤버", example = "STAFF")
            @RequestParam(required = false) String role,
            @Parameter(description = "초대 코드. 초대 링크로 들어왔을 때만 보낸다", example = "K7M2QX9A")
            @RequestParam(required = false) String code
    ) {
        return gymService.members(email, slug, "STAFF".equalsIgnoreCase(role), code);
    }

    @Operation(
            summary = "짐 만들기",
            description = "로그인한 누구나 만들 수 있고 만든 사람이 모임장(OWNER)이 된다. 앱 운영자가 만들면 바로 운영 중(ACTIVE), "
                    + "그 밖에는 승인 대기(PENDING)로 만들어지고 ACTIVE 가 되기 전에는 찾기에 나오지 않는다. "
                    + "`visibility` 를 비우면 PUBLIC, `joinPolicy` 를 비우면 LEADER_APPROVE 다.",
            responses = {
                    @ApiResponse(responseCode = "201", description = "만든 짐"),
                    @ApiResponse(responseCode = "400", description = "name · slug · type 누락, slug 형식 오류, 길이 초과, 허용값이 아닌 type · visibility · joinPolicy, 쓸 수 없는(예약된) 주소", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "409", description = "이미 쓰는 주소", content = @Content)
            }
    )
    @PostMapping
    public ResponseEntity<GymSummaryResponse> create(@AuthenticationPrincipal String email, @Valid @RequestBody GymCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(gymService.create(email, request));
    }

    @Operation(
            summary = "짐 설정 고치기",
            description = "모임장만 할 수 있다. 보낸 값만 바꾸고 뺀 값은 그대로 둔다. "
                    + "`description` · `region` · `logoUrl` 은 빈 문자열을 보내면 지워진다. `features` 는 보낸 목록으로 통째로 바꾼다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "고친 짐 정보"),
                    @ApiResponse(responseCode = "400", description = "길이 초과, 빈 name, 허용값이 아닌 visibility · joinPolicy · features · mapTheme", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "403", description = "모임장이 아님", content = @Content),
                    @ApiResponse(responseCode = "404", description = "짐이 없음", content = @Content)
            }
    )
    @PatchMapping("/{slug}")
    public GymSummaryResponse update(
            @AuthenticationPrincipal String email,
            @Parameter(description = "짐 주소 이름", example = "ajou-muscleup")
            @PathVariable String slug,
            @Valid @RequestBody GymUpdateRequest request
    ) {
        return gymService.update(email, slug, request);
    }

    @Operation(
            summary = "운영진 임명 · 해임",
            description = "모임장만 할 수 있다. `role` 을 STAFF 로 보내면 운영진으로 임명하고 MEMBER 로 보내면 해임한다. "
                    + "`title`(직함)은 STAFF 일 때만 저장되고 MEMBER 로 바꾸면 지워진다. 모임장 넘기기(OWNER)는 지원하지 않는다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "바뀐 멤버 정보"),
                    @ApiResponse(responseCode = "400", description = "role 누락 · 허용값이 아님 · OWNER, 대상이 모임장, title 20자 초과", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "403", description = "모임장이 아님", content = @Content),
                    @ApiResponse(responseCode = "404", description = "짐 또는 사용자가 없거나, 이 짐 멤버가 아님", content = @Content)
            }
    )
    @PatchMapping("/{slug}/members/{userId}")
    public GymMemberResponse setMemberRole(
            @AuthenticationPrincipal String email,
            @Parameter(description = "짐 주소 이름", example = "ajou-muscleup")
            @PathVariable String slug,
            @Parameter(description = "대상 멤버의 사용자 번호. 멤버 목록의 userId", example = "42")
            @PathVariable Long userId,
            @Valid @RequestBody GymMemberRoleRequest request
    ) {
        return gymService.setMemberRole(email, slug, userId, request);
    }
}
