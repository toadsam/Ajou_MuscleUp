package com.ajou.muscleup.service;

import com.ajou.muscleup.dto.attendance.AttendanceLogResponse;
import com.ajou.muscleup.dto.attendance.AttendanceUpsertRequest;
import com.ajou.muscleup.dto.shadow.ShadowChargeResponse;
import com.ajou.muscleup.entity.ShadowHit;
import com.ajou.muscleup.entity.User;
import com.ajou.muscleup.entity.WorkoutSession;
import com.ajou.muscleup.entity.WorkoutSet;
import com.ajou.muscleup.repository.AttendanceLogRepository;
import com.ajou.muscleup.repository.LiftEntryRepository;
import com.ajou.muscleup.repository.WorkoutSessionRepository;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 운동 세션(번핏처럼: 시작 → 종목 · 세트 체크 · 휴식 타이머 → 끝). 진행 중 상태는 화면이 들고 있고 끝낼 때 한 번에 저장한다.
 * - 끝낼 때 무게가 있는 종목마다 가장 좋은 세트(추정 1RM)로 운동 기록(LiftService.record)을 하나 만든다 → 개인 최고 · 3대 · 점수가 PR F 와 똑같이.
 * - 원하면 오늘 출석도 함께(아직 안 했을 때만, 웨이트로) — 출석 점수 · 주간 목표 · 오늘 할 일이 그대로 붙는다.
 * - 세션을 지우면 그 세션이 만든 운동 기록도 지운다(3대 기록은 내려가지 않음 — PR F 와 같음).
 * - 저장 끝에 주간 보스 "그림자" 던전의 힘을 모은다(ShadowBossService.onSession, PR 이 있으면 치명타 토큰) → 응답 shadowCharge. 지우면 모은 힘도 뺀다.
 */
@Service
@RequiredArgsConstructor
public class WorkoutSessionService {
    static final int MAX_EXERCISES = 20;
    static final int MAX_SETS_PER_EXERCISE = 30;
    static final int MAX_SESSIONS_PER_DAY = 10;
    static final Duration MIN_DURATION = Duration.ofMinutes(1);
    static final Duration MAX_DURATION = Duration.ofHours(6);
    /** 화면 시계와 서버 시계가 조금 달라도 받는다 */
    static final Duration CLOCK_SKEW = Duration.ofMinutes(5);

    private final WorkoutSessionRepository sessionRepository;
    private final LiftEntryRepository liftRepository;
    private final AttendanceLogRepository attendanceLogRepository;
    private final LiftService liftService;
    private final AttendanceService attendanceService;
    private final ExerciseCatalog catalog;
    private final ShadowBossService shadowBossService;
    private final Clock clock;

    public record SetRequest(
            @Schema(description = "무게(kg). 0.25kg 단위로 맞춘 뒤 0 초과 500 이하여야 한다. 맨몸 종목은 0 도 된다", example = "60")
            Double weightKg,
            @Schema(description = "횟수. 1~100", example = "8")
            Integer reps) {}

    public record ExerciseRequest(
            @Schema(description = "종목 코드. 기본 종목은 `GET /api/lifts/exercises` 의 code, 직접 추가한 종목은 C + 번호", example = "SQUAT")
            String exercise,
            @Schema(description = "끝낸 세트. 30개까지")
            List<SetRequest> sets) {}

    /** startedAt · endedAt: 시간대가 붙은 시각(화면의 toISOString). 저장은 한국 시간으로 바꿔서 */
    @Schema(name = "WorkoutSaveRequest")
    public record SaveRequest(
            @Schema(description = "시작 시각. 시간대가 붙은 ISO 형식", example = "2026-12-28T10:00:00.000Z")
            OffsetDateTime startedAt,
            @Schema(description = "끝 시각. 시간대가 붙은 ISO 형식", example = "2026-12-28T10:52:00.000Z")
            OffsetDateTime endedAt,
            @Schema(description = "한 순서대로 종목 목록. 20개까지")
            List<ExerciseRequest> exercises,
            @Schema(description = "true 면 출석도 함께 남긴다(세션 날짜가 오늘이고 오늘 출석이 아직 없을 때만)", example = "true")
            Boolean checkAttendance,
            @Schema(description = "메모. 200자를 넘으면 잘라서 저장한다", example = "하체 한 날")
            String note) {}

    public record SetView(double weightKg, int reps) {}

    public record ExerciseView(
            @Schema(description = "종목 코드", example = "SQUAT")
            String exercise,
            @Schema(description = "종목 이름", example = "스쿼트")
            String label,
            boolean bodyweight,
            List<SetView> sets,
            @Schema(description = "이 종목 세트의 무게 × 횟수 합(kg)", example = "1920")
            double volume) {}

    @Schema(name = "WorkoutSummary")
    public record Summary(
            Long id,
            @Schema(description = "세션 날짜. 시작 시각의 한국 날짜", example = "2026-12-28")
            LocalDate date,
            @Schema(description = "시작 시각(한국 시간, 시간대 표시 없음)", example = "2026-12-28T19:00:00")
            LocalDateTime startedAt,
            @Schema(description = "시작부터 끝까지 걸린 초", example = "3120")
            int durationSec,
            @Schema(description = "모든 세트의 무게 × 횟수 합(kg). 맨몸 세트는 무게가 0 이면 0 으로 센다", example = "5480")
            double totalVolume,
            int totalSets,
            @Schema(description = "한 종목의 이름. 한 순서대로", example = "[\"스쿼트\", \"레그프레스\"]")
            List<String> exercises) {}

    public record Detail(Summary summary, List<ExerciseView> exercises, String note) {}

    /** 출석을 새로 했으면 그 결과(점수 · 주간 목표 보너스) */
    /** rewardBox: 이 출석으로 받은 보상 상자(WEEKLY_GOAL · LUCKY · null) */
    @Schema(name = "WorkoutAttendanceResult")
    public record AttendanceResult(
            @Schema(description = "이번 저장으로 출석을 새로 남겼으면 true. false 면 나머지 값은 null")
            boolean created,
            @Schema(description = "그 출석으로 받은 점수", example = "10")
            Integer expEarned,
            @Schema(description = "그 출석으로 주간 목표를 처음 채웠을 때의 보너스(expEarned 에 이미 포함). 아니면 null")
            Integer weeklyGoalBonus,
            @Schema(description = "그 출석으로 받은 보상 상자. WEEKLY_GOAL · LUCKY, 없으면 null")
            String rewardBox) {}

    /** shadowCharge: 이 세션으로 그림자 던전에 모인 힘(힘 1 미만이면 null) */
    @Schema(name = "WorkoutSaveResult")
    public record SaveResult(
            Detail session,
            @Schema(description = "이 세션으로 넘은 개인 최고(없으면 빈 배열)")
            List<LiftService.Pr> prs,
            @Schema(description = "이 세션으로 올라간 3대 기록(없으면 빈 배열)")
            List<LiftService.StatUpdate> statUpdates,
            @Schema(description = "개인 최고로 받은 점수 합. 출석 점수는 attendance 에 따로 있다", example = "5")
            int points,
            AttendanceResult attendance,
            @Schema(description = "이 세션으로 그림자 던전에 모인 힘. 없으면 null")
            ShadowChargeResponse shadowCharge) {}

    public record Previous(
            @Schema(description = "그 세션의 날짜", example = "2026-12-21")
            LocalDate date,
            @Schema(description = "그 세션에서 이 종목으로 한 세트. 한 순서대로")
            List<SetView> sets) {}

    @Transactional
    public SaveResult save(User me, String email, SaveRequest req) {
        if (req == null || req.startedAt() == null || req.endedAt() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "운동 시작 · 끝 시각이 필요해요.");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime startedAt = req.startedAt().atZoneSameInstant(clock.getZone()).toLocalDateTime();
        LocalDateTime endedAt = req.endedAt().atZoneSameInstant(clock.getZone()).toLocalDateTime();
        Duration duration = Duration.between(startedAt, endedAt);
        if (endedAt.isAfter(now.plus(CLOCK_SKEW)) || startedAt.isBefore(now.minusDays(1))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "운동 시각이 맞지 않아요. 휴대폰 시계를 확인해 주세요.");
        }
        if (duration.compareTo(MIN_DURATION) < 0 || duration.compareTo(MAX_DURATION) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "운동 시간은 1분 ~ 6시간 사이만 저장할 수 있어요.");
        }
        List<ExerciseRequest> exercises = req.exercises() == null ? List.of() : req.exercises();
        if (exercises.size() > MAX_EXERCISES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "한 번에 " + MAX_EXERCISES + "종목까지 저장할 수 있어요.");
        }
        LocalDate date = startedAt.toLocalDate();
        if (sessionRepository.countByUser_IdAndPerformedOn(me.getId(), date) >= MAX_SESSIONS_PER_DAY) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "하루에 " + MAX_SESSIONS_PER_DAY + "번까지 저장할 수 있어요.");
        }

        WorkoutSession session = WorkoutSession.builder().user(me).performedOn(date).startedAt(startedAt).endedAt(endedAt)
                .durationSec((int) duration.getSeconds()).note(trimNote(req.note())).build();
        double totalVolume = 0;
        int totalSets = 0;
        // 종목마다 가장 좋은 세트(추정 1RM) — 운동 기록 · 개인 최고용
        Map<ExerciseCatalog.ExerciseDef, double[]> best = new LinkedHashMap<>(); // [무게, 횟수, 세트 수]
        for (int i = 0; i < exercises.size(); i++) {
            ExerciseRequest er = exercises.get(i);
            ExerciseCatalog.ExerciseDef ex = er == null ? null : catalog.resolve(me, er.exercise(), false);
            if (ex == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "종목을 알 수 없어요.");
            }
            List<SetRequest> sets = er.sets() == null ? List.of() : er.sets();
            if (sets.size() > MAX_SETS_PER_EXERCISE) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "한 종목에 " + MAX_SETS_PER_EXERCISE + "세트까지 저장할 수 있어요.");
            }
            for (int j = 0; j < sets.size(); j++) {
                SetRequest sr = sets.get(j);
                double w = sr == null || sr.weightKg() == null ? 0 : LiftService.roundToStep(sr.weightKg());
                int r = sr == null || sr.reps() == null ? 0 : sr.reps();
                if (w < 0 || w > 500 || (!ex.bodyweight() && w <= 0)) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.label() + " 무게를 확인해 주세요(0.25~500kg).");
                }
                if (r < 1 || r > 100) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.label() + " 횟수를 확인해 주세요(1~100회).");
                }
                session.getSets().add(WorkoutSet.builder().session(session).exercise(ex.code()).exerciseOrder(i).setOrder(j)
                        .weightKg(w).reps(r).build());
                totalVolume += w * r;
                totalSets++;
                if (!ex.bodyweight() && r <= 30) {
                    double[] b = best.get(ex);
                    if (b == null) {
                        best.put(ex, new double[] {w, r, 1});
                    } else {
                        b[2]++;
                        if (LiftService.estimate1rm(w, r) > LiftService.estimate1rm(b[0], (int) b[1])) {
                            b[0] = w;
                            b[1] = r;
                        }
                    }
                }
            }
        }
        if (totalSets == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "끝낸 세트가 하나도 없어요.");
        }
        session.setTotalVolume(Math.round(totalVolume * 10) / 10.0);
        session.setTotalSets(totalSets);
        WorkoutSession saved = sessionRepository.save(session);

        List<LiftService.Pr> prs = new ArrayList<>();
        List<LiftService.StatUpdate> statUpdates = new ArrayList<>();
        int points = 0;
        for (Map.Entry<ExerciseCatalog.ExerciseDef, double[]> e : best.entrySet()) {
            double[] b = e.getValue();
            LiftService.SaveResult r = liftService.record(me, e.getKey(), date, b[0], (int) b[1], (int) b[2], saved.getId());
            if (r.pr() != null) prs.add(r.pr());
            if (r.statUpdate() != null) statUpdates.add(r.statUpdate());
            points += r.points();
        }

        AttendanceResult attendance = new AttendanceResult(false, null, null, null);
        if (Boolean.TRUE.equals(req.checkAttendance()) && date.equals(LocalDate.now(clock))
                && attendanceLogRepository.findByUserAndDate(me, date).isEmpty()) {
            AttendanceLogResponse a = attendanceService.upsertToday(email,
                    AttendanceUpsertRequest.workout(List.of("weight"), sessionMemo(saved)));
            attendance = new AttendanceResult(true, a.getExpEarned(), a.getWeeklyGoalBonus(), a.getRewardBox());
        }
        ShadowChargeResponse shadowCharge = shadowBossService.onSession(me, saved, !prs.isEmpty());
        return new SaveResult(detail(saved), prs, statUpdates, points, attendance, shadowCharge);
    }

    @Transactional(readOnly = true)
    public List<Summary> list(User me, YearMonth month) {
        YearMonth m = month == null ? YearMonth.now(clock) : month;
        return sessionRepository.findAllByUser_IdAndPerformedOnBetweenOrderByStartedAtDesc(me.getId(), m.atDay(1), m.atEndOfMonth())
                .stream().map(this::summary).toList();
    }

    @Transactional(readOnly = true)
    public Detail get(User me, Long id) {
        return detail(mine(me, id));
    }

    @Transactional
    public void delete(User me, Long id) {
        WorkoutSession s = mine(me, id);
        liftRepository.deleteBySessionId(s.getId());
        shadowBossService.onDeleted(ShadowHit.SESSION, s.getId());
        sessionRepository.delete(s);
    }

    /** 이 종목을 한 가장 최근 세션의 세트들(없으면 null) — 화면이 "지난번" 값으로 미리 채운다 */
    @Transactional(readOnly = true)
    public Previous previous(User me, String exercise) {
        ExerciseCatalog.ExerciseDef ex = catalog.resolve(me, exercise, true);
        if (ex == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "종목을 알 수 없어요.");
        }
        List<WorkoutSession> recent = sessionRepository.findRecentWithExercise(me.getId(), ex.code(), PageRequest.of(0, 1));
        if (recent.isEmpty()) {
            return null;
        }
        WorkoutSession s = recent.get(0);
        List<SetView> sets = s.getSets().stream().filter(x -> x.getExercise().equals(ex.code()))
                .map(x -> new SetView(x.getWeightKg(), x.getReps())).toList();
        return new Previous(s.getPerformedOn(), sets);
    }

    private WorkoutSession mine(User me, Long id) {
        return sessionRepository.findByIdAndUser_Id(id, me.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "운동 기록을 찾을 수 없어요."));
    }

    private Summary summary(WorkoutSession s) {
        Map<String, ExerciseCatalog.ExerciseDef> defs = catalog.describe(s.getSets().stream().map(WorkoutSet::getExercise).distinct().toList());
        Set<String> labels = new LinkedHashSet<>();
        for (WorkoutSet x : s.getSets()) {
            labels.add(ExerciseCatalog.label(defs, x.getExercise()));
        }
        return new Summary(s.getId(), s.getPerformedOn(), s.getStartedAt(), s.getDurationSec(), s.getTotalVolume(), s.getTotalSets(),
                List.copyOf(labels));
    }

    private Detail detail(WorkoutSession s) {
        Map<String, List<SetView>> byExercise = new LinkedHashMap<>();
        for (WorkoutSet x : s.getSets()) {
            byExercise.computeIfAbsent(x.getExercise(), k -> new ArrayList<>()).add(new SetView(x.getWeightKg(), x.getReps()));
        }
        List<ExerciseView> views = new ArrayList<>();
        for (Map.Entry<String, List<SetView>> e : byExercise.entrySet()) {
            ExerciseCatalog.ExerciseDef ex = catalog.describe(List.of(e.getKey())).get(e.getKey());
            double volume = e.getValue().stream().mapToDouble(v -> v.weightKg() * v.reps()).sum();
            views.add(new ExerciseView(e.getKey(), ex == null ? e.getKey() : ex.label(), ex != null && ex.bodyweight(), e.getValue(),
                    Math.round(volume * 10) / 10.0));
        }
        return new Detail(summary(s), views, s.getNote());
    }

    /** 출석 메모(200자): "운동 52분 · 스쿼트, 벤치프레스 외 2" */
    private String sessionMemo(WorkoutSession s) {
        List<String> labels = summary(s).exercises();
        String names = labels.size() <= 2 ? String.join(", ", labels)
                : String.join(", ", labels.subList(0, 2)) + " 외 " + (labels.size() - 2);
        String memo = "운동 " + Math.max(1, s.getDurationSec() / 60) + "분 · " + names;
        return memo.length() > 200 ? memo.substring(0, 200) : memo;
    }

    private static String trimNote(String note) {
        if (note == null || note.isBlank()) return null;
        String t = note.strip();
        return t.length() > 200 ? t.substring(0, 200) : t;
    }
}
