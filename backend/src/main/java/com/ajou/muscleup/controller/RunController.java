package com.ajou.muscleup.controller;

import com.ajou.muscleup.entity.User;
import com.ajou.muscleup.repository.UserRepository;
import com.ajou.muscleup.service.RunService;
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
 * 러닝 기록(본인만). 경로(위치)는 받지 않는다 — 휴대폰에만.
 *   GET    /api/runs?month=YYYY-MM   그달 러닝 목록(최근 순)
 *   GET    /api/runs/records         내 기록(가장 긴 거리 · 가장 빠른 1km · 5km · 10km) + 이번 주 · 이번 달 거리
 *   GET    /api/runs/{id}            러닝 한 번(구간 포함)
 *   POST   /api/runs                 끝낸 러닝 저장 → 기록 · 점수 · 출석
 *   DELETE /api/runs/{id}            지우기
 */
@Tag(name = "러닝", description = "끝낸 러닝 저장 · 목록 · 내 기록")
@RestController
@RequestMapping("/api/runs")
@RequiredArgsConstructor
public class RunController {
    private final RunService runService;
    private final UserRepository userRepository;

    @Operation(
            summary = "월별 러닝 목록",
            description = "그 달의 내 러닝을 시작 시각이 늦은 것부터 돌려준다. `month` 를 비우면 이번 달(한국 시간)이다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "러닝 목록(없으면 빈 배열)"),
                    @ApiResponse(responseCode = "400", description = "month 형식이 YYYY-MM 이 아님", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping
    public List<RunService.RunView> list(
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
        return runService.list(me(email), m);
    }

    @Operation(
            summary = "내 러닝 기록",
            description = "가장 긴 거리 · 가장 빠른 1km · 5km · 10km 와 이번 주(월요일부터) · 이번 달 · 전체 거리를 돌려준다. "
                    + "아직 없는 기록은 null 이다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "기록과 거리 합계"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping("/records")
    public RunService.Records records(@AuthenticationPrincipal String email) {
        return runService.records(me(email));
    }

    @Operation(
            summary = "러닝 한 번 보기",
            description = "러닝 한 번의 거리 · 시간 · 1km 구간을 돌려준다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "러닝 기록"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "404", description = "없거나 내 러닝이 아님", content = @Content)
            }
    )
    @GetMapping("/{id}")
    public RunService.RunView get(@AuthenticationPrincipal String email, @PathVariable Long id) {
        return runService.get(me(email), id);
    }

    @Operation(
            summary = "끝낸 러닝 저장",
            description = """
                    화면이 잰 거리 · 시간 · 1km 구간을 끝낼 때 한 번에 보낸다. 경로(위치)는 받지 않는다. 러닝 날짜는 시작 시각의 한국 날짜다.

                    - 가장 긴 거리(1km 이상일 때만 비교), 가장 빠른 1km · 5km · 10km 를 깨면 `records` 에 담고 하나에 5점, 하루 10점까지 준다.
                    - `source` 가 MANUAL 이면 구간을 저장하지 않아 속도 기록은 비교하지 않는다.
                    - `checkAttendance` 가 true 이고 러닝 날짜가 오늘이며 오늘 출석이 아직 없으면 출석도 함께 남긴다.
                    - 시작 시각은 지금부터 24시간 전까지, 끝 시각은 지금보다 5분 뒤까지 받는다. 달린 시간은 1분~12시간, 거리는 100m~100km.
                    - 평균 페이스가 1km 2분 30초보다 빠르면 받지 않는다. 하루 10번까지 저장한다.
                    """,
            responses = {
                    @ApiResponse(responseCode = "201", description = "저장된 러닝과 깬 기록 · 점수 · 출석 결과"),
                    @ApiResponse(responseCode = "400", description = "시각 누락 · 범위 밖, 시간 · 거리 범위 밖, 너무 빠른 페이스, 구간이 거리 · 시간과 맞지 않음, 하루 한도 초과", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @PostMapping
    public ResponseEntity<RunService.SaveResult> save(@AuthenticationPrincipal String email, @RequestBody RunService.SaveRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(runService.save(me(email), email, req));
    }

    @Operation(
            summary = "러닝 지우기",
            description = "러닝 한 번을 지운다. 이 러닝으로 그림자 던전에 모은 힘도 같이 뺀다.",
            responses = {
                    @ApiResponse(responseCode = "204", description = "지워짐(본문 없음)"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "404", description = "없거나 내 러닝이 아님", content = @Content)
            }
    )
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal String email, @PathVariable Long id) {
        runService.delete(me(email), id);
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
