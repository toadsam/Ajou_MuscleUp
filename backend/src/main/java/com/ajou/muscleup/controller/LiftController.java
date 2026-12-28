package com.ajou.muscleup.controller;

import com.ajou.muscleup.entity.User;
import com.ajou.muscleup.repository.UserRepository;
import com.ajou.muscleup.service.ExerciseCatalog;
import com.ajou.muscleup.service.LiftExercise;
import com.ajou.muscleup.service.LiftService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * 운동 기록(본인만).
 *   GET    /api/lifts/exercises          종목 목록
 *   GET    /api/lifts?date=              하루 기록(기본 오늘)
 *   GET    /api/lifts/bests              종목마다 최고 추정 1RM · 최고 무게
 *   GET    /api/lifts/history?exercise=  그래프: 최근 180일 날짜마다 최고 추정 1RM
 *   POST   /api/lifts                    기록 { date?, exercise, weightKg, reps, sets } → 개인 최고 · 3대 갱신 · 점수
 *   DELETE /api/lifts/{id}               지우기(3대 기록은 내려가지 않음)
 *   GET    /api/lifts/recent             최근 한 종목(새것부터 8개, 고르기 화면 "최근")
 *   GET    /api/lifts/custom             내가 직접 추가한 종목
 *   POST   /api/lifts/custom             직접 추가 { name, category, bodyweight }
 *   DELETE /api/lifts/custom/{code}      직접 추가한 종목 지우기(지난 기록 이름은 남음)
 */
@Tag(name = "리프트 기록", description = "종목 목록 · 하루 기록 · 개인 최고 · 직접 추가한 종목")
@RestController
@RequestMapping("/api/lifts")
@RequiredArgsConstructor
public class LiftController {
    private final LiftService liftService;
    private final ExerciseCatalog catalog;
    private final UserRepository userRepository;

    @Operation(
            summary = "기본 종목 목록",
            description = "기본 종목을 정해진 순서로 돌려준다. 직접 추가한 종목은 `GET /custom` 에 있다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "종목 목록"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping("/exercises")
    public List<LiftExercise.View> exercises() {
        return LiftExercise.all();
    }

    @Operation(
            summary = "하루 기록",
            description = "그날 내 기록을 적은 순서로 돌려준다. `date` 를 비우면 오늘(한국 시간)이다. "
                    + "운동 세션을 저장하며 생긴 기록도 들어 있다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "그날 기록(없으면 entries 가 빈 배열)"),
                    @ApiResponse(responseCode = "400", description = "date 형식이 YYYY-MM-DD 가 아님", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping
    public LiftService.DayView day(@AuthenticationPrincipal String email,
                                   @Parameter(description = "날짜. YYYY-MM-DD 형식. 비우면 오늘", example = "2026-12-28")
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return liftService.day(me(email), date);
    }

    @Operation(
            summary = "종목별 개인 최고",
            description = "기록이 있는 종목만 돌려준다. 기본 종목이 종목 목록 순서로 먼저, 직접 추가한 종목이 그 뒤다. "
                    + "추정 1RM 은 무게 × (1 + 횟수 / 30) 이고 1회면 무게 그대로다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "종목마다 가장 큰 추정 1RM 과 가장 무거운 무게"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping("/bests")
    public List<LiftService.Best> bests(@AuthenticationPrincipal String email) {
        return liftService.bests(me(email));
    }

    @Operation(
            summary = "종목 그래프",
            description = "최근 180일 동안 날짜마다 가장 큰 추정 1RM 을 날짜 오름차순으로 돌려준다. 기록이 없는 날은 목록에 없다. "
                    + "지운 내 종목의 코드로도 조회된다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "날짜별 값(없으면 빈 배열)"),
                    @ApiResponse(responseCode = "400", description = "exercise 누락, 모르는 종목", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping("/history")
    public List<LiftService.Point> history(
            @AuthenticationPrincipal String email,
            @Parameter(description = "종목 코드. 기본 종목은 `GET /api/lifts/exercises` 의 code, 직접 추가한 종목은 C + 번호", example = "SQUAT")
            @RequestParam String exercise
    ) {
        return liftService.history(me(email), exercise);
    }

    @Operation(
            summary = "기록 한 줄 추가",
            description = """
                    종목 · 무게 · 횟수 · 세트 수를 한 줄로 남긴다.

                    - 날짜는 오늘부터 7일 전까지 받는다. 비우면 오늘이다.
                    - 그 종목의 가장 큰 추정 1RM 을 넘으면 `pr` 을 채우고 5점을 준다. 점수는 종목마다 하루 한 번, 하루 3종목까지다.
                    - 스쿼트 · 벤치프레스 · 데드리프트를 5회 이하로 든 기록의 추정 1RM 이 3대 기록보다 크면 3대 기록을 올린다(`statUpdate`). 체성분을 입력한 사용자만 해당한다.
                    - 맨몸 종목은 받지 않는다(운동 세션으로 기록한다). 하루 60개까지 적는다.
                    """,
            responses = {
                    @ApiResponse(responseCode = "201", description = "저장된 기록과 개인 최고 · 3대 기록 · 점수"),
                    @ApiResponse(responseCode = "400", description = "모르는 종목, 맨몸 종목, 날짜 · 무게 · 횟수 · 세트 범위 밖, 하루 한도 초과", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @PostMapping
    public ResponseEntity<LiftService.SaveResult> add(@AuthenticationPrincipal String email, @RequestBody LiftService.EntryRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(liftService.add(me(email), req));
    }

    @Operation(
            summary = "최근 한 종목",
            description = "운동 세션과 리프트 기록에서 최근에 한 종목을 새것부터 8개까지 돌려준다. 지운 내 종목은 빠진다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "종목 목록(없으면 빈 배열)"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping("/recent")
    public List<ExerciseCatalog.ExerciseDef> recent(@AuthenticationPrincipal String email) {
        return catalog.recent(me(email));
    }

    @Operation(
            summary = "직접 추가한 종목 목록",
            description = "지우지 않은 내 종목을 추가한 순서로 돌려준다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "종목 목록(없으면 빈 배열)"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping("/custom")
    public List<ExerciseCatalog.ExerciseDef> customs(@AuthenticationPrincipal String email) {
        return catalog.customs(me(email));
    }

    @Operation(
            summary = "종목 직접 추가",
            description = "코드는 C + 번호로 만들어지고, 이 코드를 리프트 기록 · 운동 세션의 `exercise` 에 그대로 쓴다. "
                    + "이름은 공백 · 대소문자를 빼고 비교해 기본 종목이나 내 종목과 겹치면 안 된다. 50개까지 둘 수 있다.",
            responses = {
                    @ApiResponse(responseCode = "201", description = "추가된 종목"),
                    @ApiResponse(responseCode = "400", description = "이름이 비었거나 30자 초과, 모르는 부위, 50개 초과", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "409", description = "같은 이름의 종목이 이미 있음", content = @Content)
            }
    )
    @PostMapping("/custom")
    public ResponseEntity<ExerciseCatalog.ExerciseDef> addCustom(@AuthenticationPrincipal String email,
                                                                 @RequestBody ExerciseCatalog.CustomRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalog.create(me(email), req));
    }

    @Operation(
            summary = "직접 추가한 종목 고치기",
            description = "이름과 부위를 고친다. `name` 은 항상 보내고, `category` 를 비우면 그대로 둔다. `bodyweight` 는 보내도 바뀌지 않는다. "
                    + "코드는 그대로라 지난 기록도 새 이름으로 보인다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "고친 종목"),
                    @ApiResponse(responseCode = "400", description = "이름이 비었거나 30자 초과, 모르는 부위", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "404", description = "없거나, 내 종목이 아니거나, 이미 지움", content = @Content),
                    @ApiResponse(responseCode = "409", description = "같은 이름의 종목이 이미 있음", content = @Content)
            }
    )
    @PatchMapping("/custom/{code}")
    public ExerciseCatalog.ExerciseDef updateCustom(@AuthenticationPrincipal String email,
                                                    @Parameter(description = "직접 추가한 종목의 코드", example = "C12")
                                                    @PathVariable String code,
                                                    @RequestBody ExerciseCatalog.CustomRequest req) {
        return catalog.update(me(email), code, req);
    }

    @Operation(
            summary = "직접 추가한 종목 지우기",
            description = "목록과 최근 종목에서 빠지고 새 기록에 쓸 수 없다. 지난 기록에는 이름이 그대로 보인다.",
            responses = {
                    @ApiResponse(responseCode = "204", description = "지워짐(본문 없음)"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "404", description = "없거나, 내 종목이 아니거나, 이미 지움", content = @Content)
            }
    )
    @DeleteMapping("/custom/{code}")
    public ResponseEntity<Void> deleteCustom(
            @AuthenticationPrincipal String email,
            @Parameter(description = "직접 추가한 종목의 코드", example = "C12")
            @PathVariable String code
    ) {
        catalog.delete(me(email), code);
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "기록 지우기",
            description = "기록 한 줄을 지운다. 이미 올라간 3대 기록은 내려가지 않는다.",
            responses = {
                    @ApiResponse(responseCode = "204", description = "지워짐(본문 없음)"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "404", description = "없거나 내 기록이 아님", content = @Content)
            }
    )
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal String email, @PathVariable Long id) {
        liftService.delete(me(email), id);
        return ResponseEntity.noContent().build();
    }

    private User me(String email) {
        if (email == null || email.isBlank() || "anonymousUser".equals(email)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요해요.");
        }
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요해요."));
    }
}
