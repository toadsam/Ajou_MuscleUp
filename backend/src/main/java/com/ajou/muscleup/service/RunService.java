package com.ajou.muscleup.service;

import com.ajou.muscleup.dto.attendance.AttendanceLogResponse;
import com.ajou.muscleup.dto.attendance.AttendanceUpsertRequest;
import com.ajou.muscleup.dto.shadow.ShadowChargeResponse;
import com.ajou.muscleup.entity.RunSession;
import com.ajou.muscleup.entity.ShadowHit;
import com.ajou.muscleup.entity.User;
import com.ajou.muscleup.repository.AttendanceLogRepository;
import com.ajou.muscleup.repository.RunSessionRepository;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 러닝 기록(나이키 런클럽처럼). 화면이 GPS 로 거리 · 시간 · 1km 구간을 재고, 끝낼 때 결과만 한 번에 보낸다(경로는 휴대폰에만).
 * - 기록: 가장 긴 거리(1km 이상), 가장 빠른 1km · 5km · 10km(연속 구간 합, GPS 로 잰 것만). 깨면 활동 점수 +5, 하루 2개까지.
 * - 러닝머신 등 직접 입력(MANUAL)은 구간이 없어 속도 기록은 비교하지 않고 거리 기록만.
 * - 원하면 오늘 출석도 함께(아직 안 했을 때만, 유산소로).
 * - 차 · 자전거로 잰 기록을 막으려고 평균 페이스가 1km 2분 30초보다 빠르면 거절한다(세계 기록도 2분 40초대).
 * - 저장 끝에 주간 보스 "그림자" 던전의 힘(돌진 통)을 모은다(ShadowBossService.onRun, 기록을 깼으면 치명타 토큰) → 응답 shadowCharge. 지우면 모은 힘도 뺀다.
 */
@Service
@RequiredArgsConstructor
public class RunService {
    public static final int RECORD_POINTS = 5;
    static final int RECORD_POINTS_PER_DAY = 10;
    static final int MAX_RUNS_PER_DAY = 10;
    static final int MIN_DISTANCE_M = 100;
    static final int MAX_DISTANCE_M = 100_000;
    static final int MIN_PACE_SEC = 150; // 1km 2:30
    static final int MAX_SPLIT_SEC = 3600;
    static final Duration MIN_DURATION = Duration.ofMinutes(1);
    static final Duration MAX_DURATION = Duration.ofHours(12);
    static final Duration CLOCK_SKEW = Duration.ofMinutes(5);
    static final int DISTANCE_RECORD_MIN_M = 1000;

    public static final String GPS = "GPS";
    public static final String MANUAL = "MANUAL";

    private final RunSessionRepository runRepository;
    private final AttendanceLogRepository attendanceLogRepository;
    private final AttendanceService attendanceService;
    private final CharacterGrowthService characterGrowthService;
    private final ShadowBossService shadowBossService;
    private final Clock clock;

    /** startedAt · endedAt: 시간대가 붙은 시각. durationSec: 멈춘 시간을 뺀 달린 시간. splits: 1km 마다 걸린 초(GPS 만) */
    @Schema(name = "RunSaveRequest")
    public record SaveRequest(
            @Schema(description = "시작 시각. 시간대가 붙은 ISO 형식", example = "2026-12-28T10:00:00.000Z")
            OffsetDateTime startedAt,
            @Schema(description = "끝 시각. 시간대가 붙은 ISO 형식", example = "2026-12-28T10:30:00.000Z")
            OffsetDateTime endedAt,
            @Schema(description = "멈춘 시간을 뺀 달린 시간(초). 60~43200. 비우면 시작부터 끝까지의 시간", example = "1680")
            Integer durationSec,
            @Schema(description = "거리(m). 100~100000", example = "5210")
            Integer distanceM,
            @Schema(description = "1km 구간마다 걸린 초. 하나는 150~3600. 보낸다면 개수가 거리의 온 km 수와 같거나 하나 적어야 한다. 비워도 된다", example = "[330, 325, 322, 318, 320]")
            List<Integer> splits,
            @Schema(description = "GPS 또는 MANUAL(직접 입력). 비우거나 다른 값이면 GPS 로 본다", example = "GPS")
            String source,
            @Schema(description = "true 면 출석도 함께 남긴다(러닝 날짜가 오늘이고 오늘 출석이 아직 없을 때만)", example = "true")
            Boolean checkAttendance,
            @Schema(description = "메모. 200자를 넘으면 잘라서 저장한다", example = "한강 저녁 러닝")
            String note) {}

    public record RunView(
            Long id,
            @Schema(description = "러닝 날짜. 시작 시각의 한국 날짜", example = "2026-12-28")
            LocalDate date,
            @Schema(description = "시작 시각(한국 시간, 시간대 표시 없음)", example = "2026-12-28T19:00:00")
            LocalDateTime startedAt,
            @Schema(description = "달린 시간(초)", example = "1680")
            int durationSec,
            @Schema(description = "거리(m)", example = "5210")
            int distanceM,
            @Schema(description = "평균 페이스. 1km 에 걸린 초", example = "322")
            Integer paceSec,
            @Schema(description = "1km 구간마다 걸린 초. 없으면 빈 배열", example = "[330, 325, 322, 318, 320]")
            List<Integer> splits,
            @Schema(description = "GPS 또는 MANUAL(직접 입력)", example = "GPS")
            String source,
            @Schema(description = "이 러닝에서 가장 빠른 1km 구간(초). 구간이 없으면 null", example = "318")
            Integer best1kSec,
            @Schema(description = "이 러닝에서 이어진 5개 구간 합이 가장 작은 값(초). 구간이 5개보다 적으면 null", example = "1615")
            Integer best5kSec,
            @Schema(description = "이 러닝에서 이어진 10개 구간 합이 가장 작은 값(초). 구간이 10개보다 적으면 null")
            Integer best10kSec,
            String note) {
        static RunView from(RunSession r) {
            return new RunView(r.getId(), r.getPerformedOn(), r.getStartedAt(), r.getDurationSec(), r.getDistanceM(),
                    pace(r.getDurationSec(), r.getDistanceM()), parseSplits(r.getSplits()), r.getSource(),
                    r.getBest1kSec(), r.getBest5kSec(), r.getBest10kSec(), r.getNote());
        }
    }

    /** type: DISTANCE(미터) · K1 · K5 · K10(초). previous 가 null 이면 첫 기록 */
    @Schema(name = "RunRecord")
    public record Record(
            @Schema(description = "DISTANCE(가장 긴 거리) · K1 · K5 · K10(가장 빠른 1km · 5km · 10km)", example = "K5")
            String type,
            @Schema(description = "화면에 보일 이름", example = "가장 빠른 5km")
            String label,
            @Schema(description = "이전 기록. DISTANCE 는 m, 나머지는 초. 첫 기록이면 null", example = "1650")
            Integer previous,
            @Schema(description = "새 기록. 단위는 previous 와 같다", example = "1615")
            int value) {}

    /** rewardBox: 이 출석으로 받은 보상 상자(WEEKLY_GOAL · LUCKY · null) */
    @Schema(name = "RunAttendanceResult")
    public record AttendanceResult(
            @Schema(description = "이번 저장으로 출석을 새로 남겼으면 true. false 면 나머지 값은 null")
            boolean created,
            @Schema(description = "그 출석으로 받은 점수", example = "10")
            Integer expEarned,
            @Schema(description = "그 출석으로 주간 목표를 처음 채웠을 때의 보너스(expEarned 에 이미 포함). 아니면 null")
            Integer weeklyGoalBonus,
            @Schema(description = "그 출석으로 받은 보상 상자. WEEKLY_GOAL · LUCKY, 없으면 null")
            String rewardBox) {}

    /** shadowCharge: 이 러닝으로 그림자 던전에 모인 힘(힘 1 미만이면 null) */
    @Schema(name = "RunSaveResult")
    public record SaveResult(
            RunView run,
            @Schema(description = "이 러닝으로 깬 기록(없으면 빈 배열)")
            List<Record> records,
            @Schema(description = "기록으로 받은 점수. 하나에 5점, 하루 10점까지. 출석 점수는 attendance 에 따로 있다", example = "5")
            int points,
            AttendanceResult attendance,
            @Schema(description = "이 러닝으로 그림자 던전에 모인 힘. 없으면 null")
            ShadowChargeResponse shadowCharge) {}

    public record Records(
            @Schema(description = "가장 긴 거리(m). 1km 이상 달린 적이 없으면 null", example = "10230")
            Integer longestM,
            @Schema(description = "가장 빠른 1km(초). 없으면 null", example = "298")
            Integer best1kSec,
            @Schema(description = "가장 빠른 5km(초). 없으면 null", example = "1615")
            Integer best5kSec,
            @Schema(description = "가장 빠른 10km(초). 없으면 null", example = "3390")
            Integer best10kSec,
            @Schema(description = "이번 주(월요일부터) 달린 거리(m)", example = "15400")
            int weekDistanceM,
            int weekRuns,
            @Schema(description = "이번 달 달린 거리(m)", example = "62300")
            int monthDistanceM,
            int monthRuns,
            @Schema(description = "지금까지 달린 거리 합(m)", example = "482000")
            int totalDistanceM) {}

    @Transactional
    public SaveResult save(User me, String email, SaveRequest req) {
        if (req == null || req.startedAt() == null || req.endedAt() == null) {
            throw bad("러닝 시작 · 끝 시각이 필요해요.");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime startedAt = req.startedAt().atZoneSameInstant(clock.getZone()).toLocalDateTime();
        LocalDateTime endedAt = req.endedAt().atZoneSameInstant(clock.getZone()).toLocalDateTime();
        if (endedAt.isAfter(now.plus(CLOCK_SKEW)) || startedAt.isBefore(now.minusDays(1)) || endedAt.isBefore(startedAt)) {
            throw bad("러닝 시각이 맞지 않아요. 휴대폰 시계를 확인해 주세요.");
        }
        long elapsed = Duration.between(startedAt, endedAt).getSeconds();
        int duration = req.durationSec() == null ? (int) elapsed : req.durationSec();
        if (duration < MIN_DURATION.getSeconds() || duration > MAX_DURATION.getSeconds()) {
            throw bad("러닝 시간은 1분 ~ 12시간 사이만 저장할 수 있어요.");
        }
        if (duration > elapsed + 5) {
            throw bad("달린 시간이 시작 ~ 끝 시간보다 길어요.");
        }
        int distance = req.distanceM() == null ? 0 : req.distanceM();
        if (distance < MIN_DISTANCE_M || distance > MAX_DISTANCE_M) {
            throw bad("거리는 0.1km ~ 100km 사이만 저장할 수 있어요.");
        }
        if ((long) duration * 1000 / distance < MIN_PACE_SEC) {
            throw bad("너무 빨라요. 차나 자전거로 움직인 기록은 저장할 수 없어요.");
        }
        String source = MANUAL.equalsIgnoreCase(req.source()) ? MANUAL : GPS;
        List<Integer> splits = req.splits() == null ? List.of() : req.splits();
        if (MANUAL.equals(source)) {
            splits = List.of();
        } else {
            // 구간이 없으면(GPS 가 흔들려 화면이 버린 경우) 속도 기록만 빼고 받는다
            int fullKm = distance / 1000;
            if (!splits.isEmpty() && (splits.size() > fullKm || splits.size() < fullKm - 1)) {
                throw bad("구간 기록이 거리와 맞지 않아요.");
            }
            int sum = 0;
            for (Integer s : splits) {
                if (s == null || s < MIN_PACE_SEC || s > MAX_SPLIT_SEC) {
                    throw bad("구간 기록이 맞지 않아요(1km 2분 30초 ~ 1시간).");
                }
                sum += s;
            }
            if (sum > duration + 5) {
                throw bad("구간 기록이 달린 시간보다 길어요.");
            }
        }
        LocalDate date = startedAt.toLocalDate();
        if (runRepository.countByUser_IdAndPerformedOn(me.getId(), date) >= MAX_RUNS_PER_DAY) {
            throw bad("하루에 " + MAX_RUNS_PER_DAY + "번까지 저장할 수 있어요.");
        }

        RunSession run = runRepository.save(RunSession.builder().user(me).performedOn(date).startedAt(startedAt).endedAt(endedAt)
                .durationSec(duration).distanceM(distance).source(source)
                .splits(splits.isEmpty() ? null : splits.stream().map(String::valueOf).collect(Collectors.joining(",")))
                .best1kSec(bestWindow(splits, 1)).best5kSec(bestWindow(splits, 5)).best10kSec(bestWindow(splits, 10))
                .note(trimNote(req.note())).build());

        // 기록 비교(이번 러닝 빼고)
        List<RunSession> others = runRepository.findAllByUserExcept(me.getId(), run.getId());
        List<Record> records = new ArrayList<>();
        if (distance >= DISTANCE_RECORD_MIN_M) {
            Integer prev = others.stream().map(RunSession::getDistanceM).max(Integer::compare).orElse(null);
            if (prev == null || distance > prev) records.add(new Record("DISTANCE", "가장 긴 거리", prev, distance));
        }
        addPaceRecord(records, "K1", "가장 빠른 1km", run.getBest1kSec(), others.stream().map(RunSession::getBest1kSec));
        addPaceRecord(records, "K5", "가장 빠른 5km", run.getBest5kSec(), others.stream().map(RunSession::getBest5kSec));
        addPaceRecord(records, "K10", "가장 빠른 10km", run.getBest10kSec(), others.stream().map(RunSession::getBest10kSec));

        int earnedToday = others.stream().filter(r -> r.getPerformedOn().equals(date)).mapToInt(RunSession::getRecordPoints).sum();
        int points = Math.max(0, Math.min(records.size() * RECORD_POINTS, RECORD_POINTS_PER_DAY - earnedToday));
        if (points > 0) {
            run.setRecordPoints(points);
            characterGrowthService.applyAttendance(me, points);
        }

        AttendanceResult attendance = new AttendanceResult(false, null, null, null);
        if (Boolean.TRUE.equals(req.checkAttendance()) && date.equals(LocalDate.now(clock))
                && attendanceLogRepository.findByUserAndDate(me, date).isEmpty()) {
            AttendanceLogResponse a = attendanceService.upsertToday(email,
                    AttendanceUpsertRequest.workout(List.of("cardio"), runMemo(run)));
            attendance = new AttendanceResult(true, a.getExpEarned(), a.getWeeklyGoalBonus(), a.getRewardBox());
        }
        ShadowChargeResponse shadowCharge = shadowBossService.onRun(me, run, !records.isEmpty());
        return new SaveResult(RunView.from(run), records, points, attendance, shadowCharge);
    }

    @Transactional(readOnly = true)
    public List<RunView> list(User me, YearMonth month) {
        YearMonth m = month == null ? YearMonth.now(clock) : month;
        return runRepository.findAllByUser_IdAndPerformedOnBetweenOrderByStartedAtDesc(me.getId(), m.atDay(1), m.atEndOfMonth())
                .stream().map(RunView::from).toList();
    }

    @Transactional(readOnly = true)
    public RunView get(User me, Long id) {
        return RunView.from(mine(me, id));
    }

    @Transactional
    public void delete(User me, Long id) {
        RunSession run = mine(me, id);
        shadowBossService.onDeleted(ShadowHit.RUN, run.getId());
        runRepository.delete(run);
    }

    @Transactional(readOnly = true)
    public Records records(User me) {
        List<RunSession> all = runRepository.findAllByUser_Id(me.getId());
        LocalDate today = LocalDate.now(clock);
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        YearMonth month = YearMonth.from(today);
        int weekM = 0, weekRuns = 0, monthM = 0, monthRuns = 0, total = 0;
        for (RunSession r : all) {
            total += r.getDistanceM();
            if (!r.getPerformedOn().isBefore(weekStart)) {
                weekM += r.getDistanceM();
                weekRuns++;
            }
            if (YearMonth.from(r.getPerformedOn()).equals(month)) {
                monthM += r.getDistanceM();
                monthRuns++;
            }
        }
        Integer longest = all.stream().map(RunSession::getDistanceM).filter(d -> d >= DISTANCE_RECORD_MIN_M)
                .max(Integer::compare).orElse(null);
        return new Records(longest,
                all.stream().map(RunSession::getBest1kSec).filter(Objects::nonNull).min(Integer::compare).orElse(null),
                all.stream().map(RunSession::getBest5kSec).filter(Objects::nonNull).min(Integer::compare).orElse(null),
                all.stream().map(RunSession::getBest10kSec).filter(Objects::nonNull).min(Integer::compare).orElse(null),
                weekM, weekRuns, monthM, monthRuns, total);
    }

    /** 연속한 n 개 구간 합의 최솟값(구간이 모자라면 null) */
    static Integer bestWindow(List<Integer> splits, int n) {
        if (splits.size() < n) return null;
        int sum = 0;
        for (int i = 0; i < n; i++) sum += splits.get(i);
        int best = sum;
        for (int i = n; i < splits.size(); i++) {
            sum += splits.get(i) - splits.get(i - n);
            best = Math.min(best, sum);
        }
        return best;
    }

    private static void addPaceRecord(List<Record> out, String type, String label, Integer value,
                                      java.util.stream.Stream<Integer> others) {
        if (value == null) return;
        Integer prev = others.filter(Objects::nonNull).min(Integer::compare).orElse(null);
        if (prev == null || value < prev) out.add(new Record(type, label, prev, value));
    }

    static Integer pace(int durationSec, int distanceM) {
        return distanceM <= 0 ? null : (int) Math.round(durationSec * 1000.0 / distanceM);
    }

    static List<Integer> parseSplits(String s) {
        if (s == null || s.isBlank()) return List.of();
        return Arrays.stream(s.split(",")).map(String::trim).filter(x -> !x.isEmpty()).map(Integer::valueOf).toList();
    }

    /** 출석 메모: "러닝 5.21km · 28분 · 1km 5'24\"" */
    private static String runMemo(RunSession r) {
        String km = String.format("%.2f", r.getDistanceM() / 1000.0);
        Integer p = pace(r.getDurationSec(), r.getDistanceM());
        String memo = "러닝 " + km + "km · " + Math.max(1, r.getDurationSec() / 60) + "분";
        if (p != null) memo += " · 1km " + (p / 60) + "'" + String.format("%02d", p % 60) + "\"";
        return memo;
    }

    private RunSession mine(User me, Long id) {
        return runRepository.findByIdAndUser_Id(id, me.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "러닝 기록을 찾을 수 없어요."));
    }

    private static String trimNote(String note) {
        if (note == null || note.isBlank()) return null;
        String t = note.strip();
        return t.length() > 200 ? t.substring(0, 200) : t;
    }

    private static ResponseStatusException bad(String msg) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, msg);
    }
}
