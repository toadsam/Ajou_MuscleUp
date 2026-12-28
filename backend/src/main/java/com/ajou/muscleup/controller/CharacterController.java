package com.ajou.muscleup.controller;

import com.ajou.muscleup.dto.character.CharacterProfileResponse;
import com.ajou.muscleup.dto.character.CharacterPublicUpdateRequest;
import com.ajou.muscleup.dto.character.CharacterRestUpdateRequest;
import com.ajou.muscleup.dto.character.StatsCharacterResponse;
import com.ajou.muscleup.entity.CharacterEvolutionTriggerType;
import com.ajou.muscleup.service.CharacterService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "캐릭터", description = "내 캐릭터 프로필 — 레벨 · 경험치 · 겉모습 · 공개 여부")
@RestController
@RequestMapping("/api/character")
@RequiredArgsConstructor
public class CharacterController {
    private final CharacterService characterService;

    // 문서 설명 예시(springdoc). 다른 API 에 달 때 이 모양을 따라 한다:
    // summary = 목록에 보이는 한 줄, description = 코드만 봐서는 모르는 동작, responses = 나올 수 있는 상태 코드.
    @Operation(
            summary = "내 캐릭터 조회",
            description = """
                    로그인한 사용자의 캐릭터 프로필을 돌려준다.

                    - 프로필이 아직 없으면(가입 직후) 기본 프로필을 만들어서 돌려준다. 그래서 404 는 나지 않는다.
                    - 체성분을 입력하지 않은 사용자는 레벨 계산이 돌지 않는다. 이때 `hasBodyStats` 는 false 이고 \
                    `exp` · `expToNextLevel` · `levelProgress` 는 null 이다.
                    - 누구의 캐릭터인지는 로그인 쿠키로 정한다. 요청에 사용자 번호나 이메일을 받지 않는다.
                    """,
            responses = {
                    @ApiResponse(responseCode = "200", description = "캐릭터 프로필"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요(쿠키가 없거나 만료)", content = @Content)
            }
    )
    @GetMapping("/me")
    public ResponseEntity<CharacterProfileResponse> getMe(@AuthenticationPrincipal String email) {
        return ResponseEntity.ok(characterService.getOrCreateProfile(email));
    }

    @Operation(
            summary = "캐릭터 다시 평가하기",
            description = "저장된 체성분과 출석 점수로 레벨 · 티어 · 진화 단계 · 칭호를 다시 계산해 프로필에 반영한다. "
                    + "응답의 `change` 는 이번 계산으로 달라진 내용이다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "체성분 · 캐릭터 · 평가 결과 · 변화"),
                    @ApiResponse(responseCode = "400", description = "체성분을 아직 입력하지 않음", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요(쿠키가 없거나 만료)", content = @Content)
            }
    )
    @PostMapping("/evaluate")
    public ResponseEntity<StatsCharacterResponse> evaluate(@AuthenticationPrincipal String email) {
        return ResponseEntity.ok(characterService.evaluate(email, CharacterEvolutionTriggerType.MANUAL_EVALUATE));
    }

    @Operation(
            summary = "캐릭터 공개 여부 바꾸기",
            description = """
                    공개로 두면 레벨 랭킹에 내 캐릭터가 나온다. 비공개면 랭킹에서 빠진다.

                    - 프로필이 아직 없으면 기본 프로필을 만든 뒤 값을 적용한다.
                    - 바꾼 뒤의 프로필 전체를 돌려준다. 화면은 다시 조회하지 않아도 된다.
                    """,
            responses = {
                    @ApiResponse(responseCode = "200", description = "바뀐 캐릭터 프로필"),
                    @ApiResponse(responseCode = "400", description = "isPublic 이 빠졌거나 true/false 가 아님", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요(쿠키가 없거나 만료)", content = @Content)
            }
    )
    @PutMapping("/me/public")
    public ResponseEntity<CharacterProfileResponse> updatePublic(
            @AuthenticationPrincipal String email,
            @Valid @RequestBody CharacterPublicUpdateRequest request
    ) {
        return ResponseEntity.ok(characterService.updatePublic(email, request));
    }

    @Operation(
            summary = "휴식 중 표시 바꾸기",
            description = "켜면 랭킹 · 운동 모임 멤버 목록 · 라운지에서 내 캐릭터가 휴식 중으로 보인다. 바꾼 뒤의 프로필 전체를 돌려준다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "바뀐 캐릭터 프로필"),
                    @ApiResponse(responseCode = "400", description = "isResting 이 빠졌거나 true/false 가 아님", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요(쿠키가 없거나 만료)", content = @Content)
            }
    )
    @PutMapping("/me/resting")
    public ResponseEntity<CharacterProfileResponse> updateResting(
            @AuthenticationPrincipal String email,
            @Valid @RequestBody CharacterRestUpdateRequest request
    ) {
        return ResponseEntity.ok(characterService.updateResting(email, request));
    }

    @Operation(
            summary = "캐릭터 겉모습 다시 굴리기",
            description = "겉모습을 정하는 값(`avatarSeed` · `stylePreset`)을 새로 뽑는다. 레벨 · 티어 · 경험치는 그대로다. "
                    + "부를 때마다 겉모습이 바뀌고 되돌릴 수 없다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "새 겉모습이 반영된 캐릭터 프로필"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요(쿠키가 없거나 만료)", content = @Content)
            }
    )
    @PostMapping("/reroll")
    public ResponseEntity<CharacterProfileResponse> reroll(@AuthenticationPrincipal String email) {
        return ResponseEntity.ok(characterService.reroll(email));
    }
}
