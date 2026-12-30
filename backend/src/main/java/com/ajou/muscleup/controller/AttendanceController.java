package com.ajou.muscleup.controller;

import com.ajou.muscleup.dto.attendance.AttendanceLogResponse;
import com.ajou.muscleup.dto.attendance.AttendancePublicShareResponse;
import com.ajou.muscleup.dto.attendance.AttendanceRankingItemResponse;
import com.ajou.muscleup.dto.attendance.AttendanceShareResponse;
import com.ajou.muscleup.dto.attendance.AttendanceSummaryResponse;
import com.ajou.muscleup.dto.attendance.AttendanceUpsertRequest;
import com.ajou.muscleup.service.AttendanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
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

@Tag(name = "출석", description = "오늘 출석 · 달력 · 공유 카드 · 출석 랭킹")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/attendance")
public class AttendanceController {
    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM");

    private final AttendanceService attendanceService;

    @Operation(
            summary = "오늘 출석 저장",
            description = """
                    오늘(한국 시간) 출석을 남긴다. 오늘 기록이 이미 있으면 그 기록을 고친다.

                    - 응답의 `expEarned` · `characterChange` · `eventProgress` · `rewardBox` 등은 이번 요청으로 생긴 변화다. \
                    같은 내용을 다시 보내면 점수는 0 이다.
                    - 운동한 날의 점수: 기본 7 + 운동 종류 수(최대 3) + 사진 · 영상이 있으면 1 + 연속 출석 보너스. 강도 · 메모는 점수에 넣지 않는다.
                    - `didWorkout` 이 false 면 운동 종류 · 강도는 저장하지 않는다.
                    """,
            responses = {
                    @ApiResponse(responseCode = "200", description = "저장된 출석 기록과 이번 요청의 보상"),
                    @ApiResponse(responseCode = "400", description = "didWorkout 누락, 허용하지 않는 운동 종류 · 강도, 길이 초과", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "409", description = "같은 날 출석이 동시에 저장되는 중. 잠시 뒤 다시 보낸다", content = @Content)
            }
    )
    @PostMapping("/today")
    public ResponseEntity<AttendanceLogResponse> upsertToday(
            @AuthenticationPrincipal String email,
            @Valid @RequestBody AttendanceUpsertRequest request
    ) {
        return ResponseEntity.ok(attendanceService.upsertToday(email, request));
    }

    @Operation(
            summary = "월별 출석 기록",
            description = "그 달의 내 출석 기록을 날짜 오름차순으로 돌려준다. 기록이 없는 날은 목록에 없다. "
                    + "보상 관련 필드(`expEarned` 등)는 저장 응답에만 채워지고 여기서는 null 이다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "출석 기록 목록(없으면 빈 배열)"),
                    @ApiResponse(responseCode = "400", description = "month 형식이 YYYY-MM 이 아님", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping
    public ResponseEntity<List<AttendanceLogResponse>> getMonthlyLogs(
            @AuthenticationPrincipal String email,
            @Parameter(description = "조회할 달. YYYY-MM 형식", example = "2026-12")
            @RequestParam String month
    ) {
        YearMonth parsed = parseMonthOrThrow(month);
        return ResponseEntity.ok(attendanceService.getMonthlyLogs(email, parsed));
    }

    @Operation(
            summary = "월별 출석 요약",
            description = "그 달에 운동한 날 수와 연속 기록. `currentStreak` 은 조회한 달과 관계없이 오늘 기준이다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "요약"),
                    @ApiResponse(responseCode = "400", description = "month 형식이 YYYY-MM 이 아님", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping("/summary")
    public ResponseEntity<AttendanceSummaryResponse> getSummary(
            @AuthenticationPrincipal String email,
            @Parameter(description = "조회할 달. YYYY-MM 형식", example = "2026-12")
            @RequestParam String month
    ) {
        YearMonth parsed = parseMonthOrThrow(month);
        return ResponseEntity.ok(attendanceService.getSummary(email, parsed));
    }

    @Operation(
            summary = "날짜를 정해 출석 고치기",
            description = """
                    오늘과 어제 기록만 고칠 수 있다.

                    - 오늘: 기록이 없으면 `POST /today` 와 같게 새로 남긴다.
                    - 어제: 이미 있는 기록만 고친다. 없으면 404. 고쳐도 점수는 주지 않는다.
                    - 그보다 전이거나 미래 날짜는 400.
                    """,
            responses = {
                    @ApiResponse(responseCode = "200", description = "고친 출석 기록"),
                    @ApiResponse(responseCode = "400", description = "날짜 형식 오류, 미래 날짜, 어제보다 전 날짜, 본문 값 오류", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "404", description = "어제 날짜인데 기록이 없음", content = @Content),
                    @ApiResponse(responseCode = "409", description = "같은 날 출석이 동시에 저장되는 중", content = @Content)
            }
    )
    @PutMapping("/{date}")
    public ResponseEntity<AttendanceLogResponse> upsertByDate(
            @AuthenticationPrincipal String email,
            @Parameter(description = "날짜. YYYY-MM-DD 형식", example = "2026-12-28")
            @PathVariable String date,
            @Valid @RequestBody AttendanceUpsertRequest request
    ) {
        LocalDate parsed = parseDateOrThrow(date);
        return ResponseEntity.ok(attendanceService.upsertByDate(email, parsed, request));
    }

    @Operation(
            summary = "출석 공유하기",
            description = "그날 기록을 공개로 바꾸고 공유 주소(`shareSlug`)를 만든다. 이미 공유 중이면 같은 주소를 돌려준다. "
                    + "응답은 작성자용이라 메모 · 신고 수가 들어 있다(공개 화면용은 `GET /share/{slug}`).",
            responses = {
                    @ApiResponse(responseCode = "200", description = "공유된 기록"),
                    @ApiResponse(responseCode = "400", description = "날짜 형식이 YYYY-MM-DD 가 아님", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "404", description = "그 날짜에 내 출석 기록이 없음", content = @Content)
            }
    )
    @PostMapping("/{date}/share")
    public ResponseEntity<AttendanceShareResponse> shareByDate(
            @AuthenticationPrincipal String email,
            @Parameter(description = "날짜. YYYY-MM-DD 형식", example = "2026-12-28")
            @PathVariable String date
    ) {
        LocalDate parsed = parseDateOrThrow(date);
        return ResponseEntity.ok(attendanceService.shareByDate(email, parsed));
    }

    @Operation(
            summary = "출석 공유 끄기",
            description = "공유를 끄고 공유 주소를 지운다. 예전 주소는 404 가 되고, 다시 공유하면 새 주소가 만들어진다.",
            responses = {
                    @ApiResponse(responseCode = "204", description = "공유 꺼짐(본문 없음)"),
                    @ApiResponse(responseCode = "400", description = "날짜 형식이 YYYY-MM-DD 가 아님", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "404", description = "그 날짜에 내 출석 기록이 없음", content = @Content)
            }
    )
    @DeleteMapping("/{date}/share")
    public ResponseEntity<Void> unshareByDate(
            @AuthenticationPrincipal String email,
            @Parameter(description = "날짜. YYYY-MM-DD 형식", example = "2026-12-28")
            @PathVariable String date
    ) {
        LocalDate parsed = parseDateOrThrow(date);
        attendanceService.unshareByDate(email, parsed);
        return ResponseEntity.noContent().build();
    }

    // 공개 화면용 응답(메모·신고 수·내부 id 없음). 작성자용 전체 응답은 POST /{date}/share 가 준다.
    @Operation(
            summary = "공유된 출석 보기(로그인 불필요)",
            description = "공개 공유 카드용. 본인용 메모 · 신고 수 · 내부 번호는 응답에 없다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "공개용 출석 기록"),
                    @ApiResponse(responseCode = "404", description = "주소가 없거나, 공유를 껐거나, 관리자가 숨김", content = @Content)
            }
    )
    @SecurityRequirements
    @GetMapping("/share/{slug}")
    public ResponseEntity<AttendancePublicShareResponse> getSharedBySlug(
            @Parameter(description = "공유 주소의 끝부분. 공유하기 응답의 shareSlug", example = "3f2a9c0b7d1e4a5f8b6c2d1e0f9a8b7c")
            @PathVariable String slug
    ) {
        return ResponseEntity.ok(attendanceService.getSharedBySlug(slug));
    }

    // 로그인 없이도 누를 수 있다. 같은 사람(이메일 또는 IP)·같은 글은 10분에 한 번만 센다.
    @Operation(
            summary = "공유된 출석 응원하기(로그인 불필요)",
            description = "응원 수를 1 올린다. 같은 사람(로그인했으면 계정, 아니면 IP)이 같은 글을 10분 안에 다시 누르면 "
                    + "숫자를 올리지 않고 현재 상태만 돌려준다(그때도 200).",
            responses = {
                    @ApiResponse(responseCode = "200", description = "응원 수가 반영된 공개용 기록"),
                    @ApiResponse(responseCode = "404", description = "주소가 없거나, 공유를 껐거나, 관리자가 숨김", content = @Content)
            }
    )
    @SecurityRequirements
    @PostMapping("/share/{slug}/cheer")
    public ResponseEntity<AttendancePublicShareResponse> cheerBySlug(
            @AuthenticationPrincipal String email,
            @Parameter(description = "공유 주소의 끝부분. 공유하기 응답의 shareSlug", example = "3f2a9c0b7d1e4a5f8b6c2d1e0f9a8b7c")
            @PathVariable String slug,
            HttpServletRequest httpRequest
    ) {
        String viewerKey = isLoggedIn(email) ? "user:" + email : "ip:" + clientIp(httpRequest);
        return ResponseEntity.ok(attendanceService.addCheerBySlug(slug, viewerKey));
    }

    // 신고는 로그인 필수(경로 자체는 SecurityConfig 에서 permitAll 이라 여기서 401 을 낸다). 1인 1회.
    @Operation(
            summary = "공유된 출석 신고하기",
            description = "한 사람이 한 글에 한 번만 센다. 이미 신고한 글이면 숫자를 올리지 않고 현재 상태를 돌려준다(그때도 200). "
                    + "신고 수는 응답에 없다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "공개용 기록"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "404", description = "주소가 없거나, 공유를 껐거나, 관리자가 숨김", content = @Content)
            }
    )
    @PostMapping("/share/{slug}/report")
    public ResponseEntity<AttendancePublicShareResponse> reportBySlug(
            @AuthenticationPrincipal String email,
            @Parameter(description = "공유 주소의 끝부분. 공유하기 응답의 shareSlug", example = "3f2a9c0b7d1e4a5f8b6c2d1e0f9a8b7c")
            @PathVariable String slug
    ) {
        if (!isLoggedIn(email)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "신고는 로그인한 뒤에 할 수 있어요.");
        }
        return ResponseEntity.ok(attendanceService.reportBySlug(slug, email));
    }

    // permitAll 경로에서 로그인하지 않은 요청은 principal 이 null 이거나 "anonymousUser" 문자열이다.
    private boolean isLoggedIn(String email) {
        return email != null && !email.isBlank() && !"anonymousUser".equals(email);
    }

    @Operation(
            summary = "이번 주 연속 출석 랭킹",
            description = "`score` 는 이번 주(월요일~오늘) 안에서 오늘부터 거꾸로 이어진 운동 일수다. 오늘 운동하지 않은 사람은 목록에 없다. "
                    + "결과를 2분 동안 다시 쓰므로 그만큼 늦을 수 있다(누가 출석을 저장하면 바로 새로 계산).",
            responses = {
                    @ApiResponse(responseCode = "200", description = "점수 내림차순 목록"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping("/rankings/weekly-streak")
    public ResponseEntity<List<AttendanceRankingItemResponse>> weeklyStreakRanking(
            @Parameter(description = "몇 명까지. 1~50 으로 맞춘다(벗어나면 가까운 값)", example = "10")
            @RequestParam(value = "limit", defaultValue = "10") int limit
    ) {
        return ResponseEntity.ok(attendanceService.getWeeklyStreakRanking(limit));
    }

    @Operation(
            summary = "월별 사진 인증 랭킹",
            description = "`score` 는 그 달에 사진 · 영상을 붙인 출석 기록 수다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "점수 내림차순 목록"),
                    @ApiResponse(responseCode = "400", description = "month 형식이 YYYY-MM 이 아님", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping("/rankings/monthly-media")
    public ResponseEntity<List<AttendanceRankingItemResponse>> monthlyMediaRanking(
            @Parameter(description = "조회할 달. YYYY-MM 형식", example = "2026-12")
            @RequestParam String month,
            @Parameter(description = "몇 명까지. 1~50 으로 맞춘다(벗어나면 가까운 값)", example = "10")
            @RequestParam(value = "limit", defaultValue = "10") int limit
    ) {
        YearMonth parsed = parseMonthOrThrow(month);
        return ResponseEntity.ok(attendanceService.getMonthlyMediaRanking(parsed, limit));
    }

    /**
     * 응원 중복 방지용 IP. 배포 환경은 프록시 뒤라 remoteAddr 가 프록시 주소일 수 있어
     * X-Forwarded-For 의 첫 값을 먼저 본다(위조 가능 — 응원 수 정도의 가벼운 중복 방지에만 쓴다).
     */
    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String first = forwarded.split(",")[0].trim();
            if (!first.isEmpty()) {
                return first;
            }
        }
        return request.getRemoteAddr();
    }

    private YearMonth parseMonthOrThrow(String month) {
        if (month == null || month.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid month format. Expected YYYY-MM");
        }
        try {
            return YearMonth.parse(month, MONTH_FORMAT);
        } catch (DateTimeParseException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid month format. Expected YYYY-MM");
        }
    }

    private LocalDate parseDateOrThrow(String date) {
        if (date == null || date.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid date format. Expected YYYY-MM-DD");
        }
        try {
            return LocalDate.parse(date, DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (DateTimeParseException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid date format. Expected YYYY-MM-DD");
        }
    }
}
