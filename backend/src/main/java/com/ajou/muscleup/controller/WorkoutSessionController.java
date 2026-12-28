package com.ajou.muscleup.controller;

import com.ajou.muscleup.entity.User;
import com.ajou.muscleup.repository.UserRepository;
import com.ajou.muscleup.service.WorkoutSessionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * 운동 세션(본인만).
 *   GET    /api/workouts?month=YYYY-MM          그달 세션 목록(최근 순)
 *   GET    /api/workouts/{id}                   세션 자세히(종목 · 세트)
 *   GET    /api/workouts/previous?exercise=     이 종목을 한 가장 최근 세션의 세트(없으면 빈 응답)
 *   POST   /api/workouts                        끝낸 세션 저장 → 개인 최고 · 3대 · 출석
 *   DELETE /api/workouts/{id}                   지우기(그 세션이 만든 운동 기록도)
 */
@Tag(name = "운동 세션", description = "끝낸 운동 세션 저장 · 목록 · 지난번 세트")
@RestController
@RequestMapping("/api/workouts")
@RequiredArgsConstructor
public class WorkoutSessionController {
    private final WorkoutSessionService sessionService;
    private final UserRepository userRepository;

    @Operation(
            summary = "월별 운동 세션 목록",
            description = "그 달의 내 세션을 시작 시각이 늦은 것부터 돌려준다. `month` 를 비우면 이번 달(한국 시간)이다. "
                    + "`exercises` 는 종목 이름만 담고, 세트는 `GET /{id}` 에서 본다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "세션 목록(없으면 빈 배열)"),
                    @ApiResponse(responseCode = "400", description = "month 형식이 YYYY-MM 이 아님", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping
    public List<WorkoutSessionService.Summary> list(
            @AuthenticationPrincipal String email,
            @Parameter(description = "조회할 달. YYYY-MM 형식. 비우면 이번 달", example = "2026-12")
            @RequestParam(required = false) String month
    ) {
        YearMonth m = null;
        if (month != null && !month.isBlank()) {
            try {
                m = YearMonth.parse(month);
            } catch (DateTimeParseException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "month 는 2026-10 처럼 보내 주세요.");
            }
        }
        return sessionService.list(me(email), m);
    }

    @Operation(
            summary = "이 종목의 지난번 세트",
            description = "이 종목을 한 가장 최근 세션에서 그 종목의 세트만 돌려준다. 화면이 지난번 값으로 미리 채울 때 쓴다. "
                    + "지운 내 종목의 코드로도 조회된다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "가장 최근 세션의 날짜와 세트"),
                    @ApiResponse(responseCode = "204", description = "이 종목을 한 세션이 없음(본문 없음)", content = @Content),
                    @ApiResponse(responseCode = "400", description = "exercise 누락, 모르는 종목", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping("/previous")
    public ResponseEntity<WorkoutSessionService.Previous> previous(
            @AuthenticationPrincipal String email,
            @Parameter(description = "종목 코드. 기본 종목은 `GET /api/lifts/exercises` 의 code, 직접 추가한 종목은 C + 번호", example = "SQUAT")
            @RequestParam String exercise
    ) {
        WorkoutSessionService.Previous p = sessionService.previous(me(email), exercise);
        return p == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(p);
    }

    @Operation(
            summary = "세션 자세히",
            description = "종목마다 세트와 볼륨을 돌려준다. 종목 · 세트 순서는 저장할 때 보낸 순서다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "세션 요약 · 종목별 세트 · 메모"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "404", description = "없거나 내 세션이 아님", content = @Content)
            }
    )
    @GetMapping("/{id}")
    public WorkoutSessionService.Detail get(@AuthenticationPrincipal String email, @PathVariable Long id) {
        return sessionService.get(me(email), id);
    }

    @Operation(
            summary = "끝낸 운동 세션 저장",
            description = """
                    진행 중 상태는 화면이 들고 있다가 끝낼 때 한 번에 보낸다. 세션 날짜는 시작 시각의 한국 날짜다.

                    - 무게가 있는 종목마다 추정 1RM 이 가장 큰 세트 하나를 리프트 기록으로도 남긴다(30회 이하 세트만 본다). 응답의 `prs` · `statUpdates` · `points` 가 그 결과다. 맨몸 종목은 세션에만 남는다.
                    - `checkAttendance` 가 true 이고 세션 날짜가 오늘이며 오늘 출석이 아직 없으면 출석도 함께 남긴다.
                    - 시작 시각은 지금부터 24시간 전까지, 끝 시각은 지금보다 5분 뒤까지 받는다. 길이는 1분~6시간.
                    - 한 번에 20종목, 종목마다 30세트, 하루 10번까지 저장한다.
                    """,
            responses = {
                    @ApiResponse(responseCode = "201", description = "저장된 세션과 개인 최고 · 3대 기록 · 점수 · 출석 결과"),
                    @ApiResponse(responseCode = "400", description = "시각 누락 · 범위 밖, 모르는 종목, 무게 · 횟수 범위 밖, 개수 한도 초과, 세트가 하나도 없음", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @PostMapping
    public ResponseEntity<WorkoutSessionService.SaveResult> save(@AuthenticationPrincipal String email,
                                                                 @RequestBody WorkoutSessionService.SaveRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(sessionService.save(me(email), email, req));
    }

    @Operation(
            summary = "세션 지우기",
            description = "이 세션이 만든 리프트 기록과 그림자 던전에 모은 힘도 같이 지운다. 이미 올라간 3대 기록은 내려가지 않는다.",
            responses = {
                    @ApiResponse(responseCode = "204", description = "지워짐(본문 없음)"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "404", description = "없거나 내 세션이 아님", content = @Content)
            }
    )
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal String email, @PathVariable Long id) {
        sessionService.delete(me(email), id);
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
