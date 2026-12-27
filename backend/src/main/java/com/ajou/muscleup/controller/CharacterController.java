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

    @PostMapping("/evaluate")
    public ResponseEntity<StatsCharacterResponse> evaluate(@AuthenticationPrincipal String email) {
        return ResponseEntity.ok(characterService.evaluate(email, CharacterEvolutionTriggerType.MANUAL_EVALUATE));
    }

    @PutMapping("/me/public")
    public ResponseEntity<CharacterProfileResponse> updatePublic(
            @AuthenticationPrincipal String email,
            @Valid @RequestBody CharacterPublicUpdateRequest request
    ) {
        return ResponseEntity.ok(characterService.updatePublic(email, request));
    }

    @PutMapping("/me/resting")
    public ResponseEntity<CharacterProfileResponse> updateResting(
            @AuthenticationPrincipal String email,
            @Valid @RequestBody CharacterRestUpdateRequest request
    ) {
        return ResponseEntity.ok(characterService.updateResting(email, request));
    }

    @PostMapping("/reroll")
    public ResponseEntity<CharacterProfileResponse> reroll(@AuthenticationPrincipal String email) {
        return ResponseEntity.ok(characterService.reroll(email));
    }
}
