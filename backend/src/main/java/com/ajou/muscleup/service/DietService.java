package com.ajou.muscleup.service;

import com.ajou.muscleup.entity.DietGoal;
import com.ajou.muscleup.entity.DietSource;
import com.ajou.muscleup.entity.MealEntry;
import com.ajou.muscleup.entity.MealType;
import com.ajou.muscleup.entity.User;
import com.ajou.muscleup.repository.DietGoalRepository;
import com.ajou.muscleup.repository.MealEntryRepository;
import com.ajou.muscleup.repository.UserBodyStatsRepository;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 식단 기록(직접 입력)과 하루 영양 목표. 사진 인식(PR B)도 결국 여기 add 로 저장한다.
 * 모든 기록은 본인만 읽고 쓴다 — 남의 기록 id 는 404.
 */
@Service
@RequiredArgsConstructor
public class DietService {
    static final int MAX_ENTRIES_PER_DAY = 60;
    static final int MAX_RANGE_DAYS = 31;
    static final LocalDate EARLIEST = LocalDate.of(2020, 1, 1);
    /** 목표가 없을 때 체중 × 1.6g 을 단백질 제안으로(근력 운동 일반 권장 1.6~2.2g/kg 의 아래쪽) */
    static final double PROTEIN_PER_KG = 1.6;

    private final MealEntryRepository entryRepository;
    private final DietGoalRepository goalRepository;
    private final UserBodyStatsRepository bodyStatsRepository;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    /** source: 빈칸이면 직접 입력(MANUAL), 사진 확인 화면에서 저장하면 PHOTO. 그 밖의 값은 받지 않는다 */
    @Schema(name = "DietEntryRequest")
    public record EntryRequest(
            @Schema(description = "먹은 날. YYYY-MM-DD. 새로 넣을 때 비우면 오늘(한국 시간)", example = "2026-12-28")
            LocalDate date,
            @Schema(description = "끼니. 새로 넣을 때는 필수", example = "LUNCH")
            MealType mealType,
            @Schema(description = "음식 이름. 필수, 60자까지", example = "닭가슴살")
            String name,
            @Schema(description = "먹은 양을 적은 글. 30자까지. 숫자로 계산하지 않는다", example = "1팩(100g)")
            String amount,
            @Schema(description = "칼로리(kcal). 0~5000", example = "165")
            Integer kcal,
            @Schema(description = "단백질(g). 0~500. 소수 첫째 자리로 반올림해 저장한다", example = "31.0")
            Double proteinG,
            @Schema(description = "탄수화물(g). 0~500. 소수 첫째 자리로 반올림해 저장한다", example = "0.0")
            Double carbG,
            @Schema(description = "지방(g). 0~500. 소수 첫째 자리로 반올림해 저장한다", example = "3.6")
            Double fatG,
            @Schema(description = "어디서 온 기록인가. 사진 확인 화면에서 저장할 때만 PHOTO, 그 밖에는 비운다", example = "MANUAL")
            DietSource source
    ) {}

    @Schema(name = "DietEntryView")
    public record EntryView(
            Long id,
            @Schema(description = "먹은 날", example = "2026-12-28")
            LocalDate date,
            MealType mealType,
            String name,
            @Schema(description = "먹은 양을 적은 글. 적지 않았으면 null", example = "1팩(100g)")
            String amount,
            @Schema(description = "칼로리(kcal). 적지 않았으면 null", example = "165")
            Integer kcal,
            @Schema(description = "단백질(g). 적지 않았으면 null", example = "31.0")
            Double proteinG,
            @Schema(description = "탄수화물(g). 적지 않았으면 null", example = "0.0")
            Double carbG,
            @Schema(description = "지방(g). 적지 않았으면 null", example = "3.6")
            Double fatG,
            @Schema(description = "MANUAL 직접 입력, PHOTO 사진 분석으로 넣은 기록", example = "MANUAL")
            DietSource source
    ) {
        static EntryView from(MealEntry e) {
            return new EntryView(e.getId(), e.getEatenOn(), e.getMealType(), e.getName(), e.getAmount(),
                    e.getKcal(), e.getProteinG(), e.getCarbG(), e.getFatG(), e.getSource());
        }
    }

    public record Totals(
            @Schema(description = "칼로리 합(kcal). 값을 적지 않은 기록은 0 으로 센다", example = "1850")
            int kcal,
            @Schema(description = "단백질 합(g). 소수 첫째 자리까지", example = "112.5")
            double proteinG,
            @Schema(description = "탄수화물 합(g). 소수 첫째 자리까지", example = "210.0")
            double carbG,
            @Schema(description = "지방 합(g). 소수 첫째 자리까지", example = "52.3")
            double fatG,
            @Schema(description = "기록 수", example = "7")
            int count
    ) {
        static Totals of(List<MealEntry> entries) {
            int kcal = 0;
            double p = 0, c = 0, f = 0;
            for (MealEntry e : entries) {
                if (e.getKcal() != null) kcal += e.getKcal();
                if (e.getProteinG() != null) p += e.getProteinG();
                if (e.getCarbG() != null) c += e.getCarbG();
                if (e.getFatG() != null) f += e.getFatG();
            }
            return new Totals(kcal, round1(p), round1(c), round1(f), entries.size());
        }
    }

    public record GoalRequest(
            @Schema(description = "하루 칼로리 목표(kcal). 0~10000", example = "2200")
            Integer kcal,
            @Schema(description = "하루 단백질 목표(g). 0~1000", example = "120")
            Integer proteinG,
            @Schema(description = "하루 탄수화물 목표(g). 0~1500", example = "280")
            Integer carbG,
            @Schema(description = "하루 지방 목표(g). 0~1000", example = "60")
            Integer fatG,
            @Schema(description = "인바디 분석 결과로 정한 목표면 INBODY, 직접 정했으면 MANUAL 이거나 비운다", example = "MANUAL")
            DietSource source
    ) {}

    /** saved=false 면 저장된 목표가 없고 체중으로 만든 제안(단백질만) */
    public record GoalView(
            @Schema(description = "하루 칼로리 목표(kcal). 정하지 않았으면 null", example = "2200")
            Integer kcal,
            @Schema(description = "하루 단백질 목표(g). 정하지 않았으면 null", example = "120")
            Integer proteinG,
            @Schema(description = "하루 탄수화물 목표(g). 정하지 않았으면 null", example = "280")
            Integer carbG,
            @Schema(description = "하루 지방 목표(g). 정하지 않았으면 null", example = "60")
            Integer fatG,
            @Schema(description = "MANUAL · INBODY 는 저장한 목표, BODY_STATS 는 체중으로 만든 제안", example = "MANUAL")
            String source,
            @Schema(description = "저장한 목표면 true, 제안이면 false", example = "true")
            boolean saved
    ) {}

    @Schema(name = "DietDayView")
    public record DayView(
            @Schema(description = "조회한 날", example = "2026-12-28")
            LocalDate date,
            @Schema(description = "서버가 보는 오늘(한국 시간)", example = "2026-12-28")
            LocalDate today,
            @Schema(description = "그날 기록. 끼니 순서(아침 · 점심 · 저녁 · 간식), 같은 끼니 안에서는 적은 순서")
            List<EntryView> entries,
            Totals totals,
            @Schema(description = "저장한 목표나 제안. 둘 다 없으면 null")
            GoalView goal
    ) {}

    public record DaySummary(LocalDate date, Totals totals) {}

    public record RecentFood(
            String name,
            @Schema(description = "먹은 양을 적은 글. 적지 않았으면 null", example = "1팩(100g)")
            String amount,
            @Schema(description = "칼로리(kcal). 적지 않았으면 null", example = "165")
            Integer kcal,
            @Schema(description = "단백질(g). 적지 않았으면 null", example = "31.0")
            Double proteinG,
            @Schema(description = "탄수화물(g). 적지 않았으면 null", example = "0.0")
            Double carbG,
            @Schema(description = "지방(g). 적지 않았으면 null", example = "3.6")
            Double fatG
    ) {}

    @Transactional(readOnly = true)
    public DayView day(User me, LocalDate date) {
        LocalDate day = date != null ? date : today();
        List<MealEntry> entries = new ArrayList<>(entryRepository.findAllByUser_IdAndEatenOnOrderByCreatedAtAsc(me.getId(), day));
        entries.sort(Comparator.comparing(MealEntry::getMealType)); // 안정 정렬이라 끼니 안에서는 입력 순서 유지
        return new DayView(day, today(), entries.stream().map(EntryView::from).toList(), Totals.of(entries), goal(me));
    }

    @Transactional(readOnly = true)
    public List<DaySummary> summary(User me, LocalDate from, LocalDate to) {
        LocalDate end = to != null ? to : today();
        LocalDate start = from != null ? from : end.minusDays(6);
        if (start.isAfter(end) || ChronoUnit.DAYS.between(start, end) >= MAX_RANGE_DAYS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "기간은 " + MAX_RANGE_DAYS + "일까지 볼 수 있어요.");
        }
        Map<LocalDate, List<MealEntry>> byDay = new HashMap<>();
        for (MealEntry e : entryRepository.findAllByUser_IdAndEatenOnBetween(me.getId(), start, end)) {
            byDay.computeIfAbsent(e.getEatenOn(), d -> new ArrayList<>()).add(e);
        }
        List<DaySummary> out = new ArrayList<>();
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            out.add(new DaySummary(d, Totals.of(byDay.getOrDefault(d, List.of()))));
        }
        return out;
    }

    @Transactional
    public EntryView add(User me, EntryRequest req) {
        return add(me, req, req != null && req.source() == DietSource.PHOTO ? DietSource.PHOTO : DietSource.MANUAL);
    }

    @Transactional
    public EntryView add(User me, EntryRequest req, DietSource source) {
        LocalDate day = checkedDate(req == null ? null : req.date());
        if (entryRepository.countByUser_IdAndEatenOn(me.getId(), day) >= MAX_ENTRIES_PER_DAY) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "하루에 " + MAX_ENTRIES_PER_DAY + "개까지 기록할 수 있어요.");
        }
        MealEntry e = MealEntry.builder().user(me).eatenOn(day).source(source).build();
        apply(e, req);
        EntryView saved = EntryView.from(entryRepository.save(e));
        events.publishEvent(new ActivityEvent(me.getId(), ActivityEvent.Kind.MEAL, day)); // 오늘 할 일 · 단백질 목표
        return saved;
    }

    @Transactional
    public EntryView update(User me, Long id, EntryRequest req) {
        MealEntry e = mine(me, id);
        if (req != null && req.date() != null) e.setEatenOn(checkedDate(req.date()));
        apply(e, req);
        events.publishEvent(new ActivityEvent(me.getId(), ActivityEvent.Kind.MEAL, e.getEatenOn()));
        return EntryView.from(e);
    }

    @Transactional
    public void delete(User me, Long id) {
        entryRepository.delete(mine(me, id));
    }

    /** 최근에 적은 음식(이름이 같은 것은 가장 최근 한 번만) — 다시 넣기 버튼용 */
    @Transactional(readOnly = true)
    public List<RecentFood> recentFoods(User me) {
        Set<String> seen = new HashSet<>();
        List<RecentFood> out = new ArrayList<>();
        for (MealEntry e : entryRepository.findAllByUser_IdOrderByCreatedAtDesc(me.getId(), PageRequest.of(0, 200))) {
            if (!seen.add(e.getName().toLowerCase())) continue;
            out.add(new RecentFood(e.getName(), e.getAmount(), e.getKcal(), e.getProteinG(), e.getCarbG(), e.getFatG()));
            if (out.size() >= 20) break;
        }
        return out;
    }

    @Transactional(readOnly = true)
    public GoalView goal(User me) {
        DietGoal g = goalRepository.findByUser_Id(me.getId()).orElse(null);
        if (g != null) {
            return new GoalView(g.getKcal(), g.getProteinG(), g.getCarbG(), g.getFatG(), g.getSource().name(), true);
        }
        return bodyStatsRepository.findByUser(me)
                .filter(s -> s.getWeightKg() != null && s.getWeightKg() > 0)
                .map(s -> new GoalView(null, (int) Math.round(s.getWeightKg() * PROTEIN_PER_KG), null, null, "BODY_STATS", false))
                .orElse(null);
    }

    @Transactional
    public GoalView saveGoal(User me, GoalRequest req) {
        if (req == null || (req.kcal() == null && req.proteinG() == null && req.carbG() == null && req.fatG() == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "목표를 하나 이상 적어 주세요.");
        }
        DietGoal g = goalRepository.findByUser_Id(me.getId()).orElseGet(() -> DietGoal.builder().user(me).build());
        g.setKcal(range(req.kcal(), 0, 10000, "칼로리"));
        g.setProteinG(range(req.proteinG(), 0, 1000, "단백질"));
        g.setCarbG(range(req.carbG(), 0, 1500, "탄수화물"));
        g.setFatG(range(req.fatG(), 0, 1000, "지방"));
        g.setSource(req.source() == DietSource.INBODY ? DietSource.INBODY : DietSource.MANUAL);
        goalRepository.save(g);
        return goal(me);
    }

    @Transactional
    public void deleteGoal(User me) {
        goalRepository.findByUser_Id(me.getId()).ifPresent(goalRepository::delete);
    }

    // ---- 내부 ----

    private MealEntry mine(User me, Long id) {
        return entryRepository.findByIdAndUser_Id(id, me.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "기록을 찾을 수 없어요."));
    }

    private void apply(MealEntry e, EntryRequest req) {
        if (req == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "음식 이름을 적어 주세요.");
        if (req.mealType() == null && e.getMealType() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "끼니를 골라 주세요.");
        }
        if (req.mealType() != null) e.setMealType(req.mealType());
        String name = req.name() == null ? "" : req.name().strip();
        if (name.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "음식 이름을 적어 주세요.");
        if (name.length() > 60) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "음식 이름은 60자까지예요.");
        e.setName(name);
        String amount = req.amount() == null ? null : req.amount().strip();
        if (amount != null && amount.length() > 30) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "양은 30자까지예요.");
        e.setAmount(amount == null || amount.isEmpty() ? null : amount);
        e.setKcal(range(req.kcal(), 0, 5000, "칼로리"));
        e.setProteinG(grams(req.proteinG(), "단백질"));
        e.setCarbG(grams(req.carbG(), "탄수화물"));
        e.setFatG(grams(req.fatG(), "지방"));
    }

    private LocalDate checkedDate(LocalDate date) {
        LocalDate today = today();
        LocalDate day = date != null ? date : today;
        if (day.isAfter(today)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "앞으로의 날짜에는 기록할 수 없어요.");
        if (day.isBefore(EARLIEST)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "날짜를 확인해 주세요.");
        return day;
    }

    /** MyFoodService 도 같은 범위로 검사한다 */
    static Integer range(Integer v, int min, int max, String label) {
        if (v == null) return null;
        if (v < min || v > max) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + " 값을 확인해 주세요.");
        return v;
    }

    static Double grams(Double v, String label) {
        if (v == null) return null;
        if (v.isNaN() || v < 0 || v > 500) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + " 값을 확인해 주세요.");
        return round1(v);
    }

    private static double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }
}
