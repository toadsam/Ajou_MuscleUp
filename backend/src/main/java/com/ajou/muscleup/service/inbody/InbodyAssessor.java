package com.ajou.muscleup.service.inbody;

import com.ajou.muscleup.service.inbody.InbodyAssessment.Band;
import com.ajou.muscleup.service.inbody.InbodyAssessment.BmiZone;
import com.ajou.muscleup.service.inbody.InbodyAssessment.BodyType;
import com.ajou.muscleup.service.inbody.InbodyAssessment.Priority;
import com.ajou.muscleup.service.inbody.InbodyAssessment.Status;
import com.ajou.muscleup.service.inbody.InbodyAssessment.Warning;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 인바디 숫자로 몸 상태를 판단하는 규칙(#102). AI 를 부르지 않고, 같은 입력이면 항상 같은 결과를 낸다.
 *
 * 순서: 미성년인가 → 숫자가 서로 맞는가 → 칸별 구간 → 몸 유형 → 먼저 할 일.
 * 경계값은 InbodyThresholds(임시 값). 목표 수치 · 하루 영양 목표는 아직 여기서 정하지 않는다.
 */
public final class InbodyAssessor {

    public static final String MUSCLE = "skeletal_muscle_kg";
    public static final String FAT = "body_fat_percent";
    public static final String BMI = "bmi";
    public static final String VISCERAL = "visceral_fat_level";

    /** 이 나이 미만은 어른 기준으로 판단하지 않는다 */
    public static final int ADULT_AGE = 19;
    /** 체지방량(kg)이 체중 × 체지방률과 이만큼 넘게 다르면 맞지 않는 숫자로 본다 */
    static final double FAT_KG_TOLERANCE = 2.0;
    /** 적힌 BMI 가 키 · 체중으로 계산한 값과 이만큼 넘게 다르면 맞지 않는 숫자로 본다 */
    static final double BMI_TOLERANCE = 1.5;

    private static final Pattern NUMBER = Pattern.compile("\\d+(?:[.,]\\d+)?");

    private InbodyAssessor() {
    }

    /**
     * @param metrics  확정된 숫자(칸 이름 → 글자). 빈 칸 · 없는 칸은 모르는 값으로 본다
     * @param gender   "MALE" · "FEMALE", 모르면 null
     * @param age      모르면 null
     * @param heightCm 프로필의 키. 모르면 null(그러면 metrics 의 height_cm 을 쓴다)
     */
    public static InbodyAssessment assess(Map<String, String> metrics, String gender, Integer age, Integer heightCm) {
        Map<String, String> m = metrics == null ? Map.of() : metrics;

        if (age != null && age < ADULT_AGE) {
            return held(Status.MINOR, List.of(Warning.MINOR_NO_ADULT_STANDARD), List.of());
        }

        Double height = heightCm != null && heightCm > 0 ? Double.valueOf(heightCm) : number(m.get("height_cm"));
        Double weight = number(m.get("weight_kg"));
        Double muscleKg = number(m.get(MUSCLE));
        Double fatKg = number(m.get("body_fat_kg"));
        Double fatPercent = number(m.get(FAT));
        Double bmi = number(m.get(BMI));
        Double visceral = number(m.get(VISCERAL));

        Double bmiFromBody = height != null && weight != null ? weight / Math.pow(height / 100.0, 2) : null;

        // 1. 숫자가 서로 맞지 않으면 판단하지 않는다
        List<Warning> mismatch = new ArrayList<>();
        if (weight != null && muscleKg != null && muscleKg > weight) {
            mismatch.add(Warning.MUSCLE_OVER_WEIGHT);
        }
        if (weight != null && fatKg != null
                && (fatKg > weight || (fatPercent != null && Math.abs(weight * fatPercent / 100.0 - fatKg) > FAT_KG_TOLERANCE))) {
            mismatch.add(Warning.FAT_MISMATCH);
        }
        if (bmi != null && bmiFromBody != null && Math.abs(bmi - bmiFromBody) > BMI_TOLERANCE) {
            mismatch.add(Warning.BMI_MISMATCH);
        }
        if (!mismatch.isEmpty()) {
            return held(Status.HELD, mismatch, List.of(Priority.RECHECK_NUMBERS));
        }

        // 2. 빈 칸 중 계산으로 알 수 있는 것
        if (bmi == null) {
            bmi = bmiFromBody;
        }
        if (fatPercent == null && fatKg != null && weight != null) {
            fatPercent = fatKg / weight * 100.0;
        }

        // 3. 칸별 구간
        boolean female = "FEMALE".equalsIgnoreCase(gender);
        boolean genderKnown = female || "MALE".equalsIgnoreCase(gender);
        int years = age == null ? 0 : age;
        boolean personal = genderKnown || years > 0;

        Band muscleBand = muscleBand(muscleKg, height, female, years);
        Band fatBand = fatBand(fatPercent, personal, female, years);
        BmiZone zone = bmiZone(bmi, years);
        Band visceralBand = visceralBand(visceral, personal, female, years);

        Map<String, Band> bands = new LinkedHashMap<>();
        bands.put(MUSCLE, muscleBand);
        bands.put(FAT, fatBand);
        bands.put(BMI, bmiBand(zone));
        bands.put(VISCERAL, visceralBand);

        // 4. 몸 유형
        BodyType type = bodyType(fatBand, zone, muscleBand);
        if (type == null) {
            return new InbodyAssessment(Status.HELD, Map.copyOf(bands), zone, null,
                    List.of(Priority.RECHECK_NUMBERS), List.of(Warning.NOT_ENOUGH_NUMBERS), false);
        }

        boolean partial = muscleBand == Band.UNKNOWN || fatBand == Band.UNKNOWN || zone == BmiZone.UNKNOWN;

        List<Warning> warnings = new ArrayList<>();
        if (partial) {
            warnings.add(Warning.MISSING_NUMBERS);
        }
        if (zone == BmiZone.LOW) {
            warnings.add(Warning.UNDERWEIGHT_NO_LOSS);
        }
        if (visceralBand == Band.WATCH) {
            warnings.add(Warning.VISCERAL_HIGH);
        }

        // 5. 먼저 할 일 — 빠진 숫자가 있으면 다시 확인이 맨 앞
        List<Priority> priorities = new ArrayList<>(prioritiesOf(type));
        if (partial) {
            priorities.add(0, Priority.RECHECK_NUMBERS);
            priorities = priorities.subList(0, 3);
        }

        boolean fatLossAdvised = zone != BmiZone.LOW && (type == BodyType.FAT_LOSS || type == BodyType.RECOMPOSITION);

        return new InbodyAssessment(partial ? Status.PARTIAL : Status.ASSESSED, Map.copyOf(bands), zone, type,
                List.copyOf(priorities), List.copyOf(warnings), fatLossAdvised);
    }

    private static InbodyAssessment held(Status status, List<Warning> warnings, List<Priority> priorities) {
        Map<String, Band> unknown = new LinkedHashMap<>();
        for (String key : List.of(MUSCLE, FAT, BMI, VISCERAL)) {
            unknown.put(key, Band.UNKNOWN);
        }
        return new InbodyAssessment(status, Map.copyOf(unknown), BmiZone.UNKNOWN, null,
                List.copyOf(priorities), List.copyOf(warnings), false);
    }

    // ---- 칸별 구간 ----

    static Band muscleBand(Double kg, Double heightCm, boolean female, int age) {
        if (kg == null) {
            return Band.UNKNOWN;
        }
        if (heightCm == null) {
            return kg < InbodyThresholds.MUSCLE_KG_WATCH_BELOW ? Band.WATCH
                    : kg < InbodyThresholds.MUSCLE_KG_MID_BELOW ? Band.MID : Band.GOOD;
        }
        double smi = kg / Math.pow(heightCm / 100.0, 2);
        InbodyThresholds.Muscle t = InbodyThresholds.muscle(female, age);
        return smi < t.low() ? Band.WATCH : smi < t.good() ? Band.MID : Band.GOOD;
    }

    static Band fatBand(Double percent, boolean personal, boolean female, int age) {
        if (percent == null) {
            return Band.UNKNOWN;
        }
        if (!personal) {
            return percent < InbodyThresholds.GENERIC_FAT_GOOD_BELOW ? Band.GOOD
                    : percent < InbodyThresholds.GENERIC_FAT_MID_BELOW ? Band.MID : Band.WATCH;
        }
        InbodyThresholds.BodyFat t = InbodyThresholds.bodyFat(female, age);
        return percent <= t.good() ? Band.GOOD : percent <= t.caution() ? Band.MID : Band.WATCH;
    }

    static BmiZone bmiZone(Double bmi, int age) {
        if (bmi == null) {
            return BmiZone.UNKNOWN;
        }
        InbodyThresholds.Bmi t = InbodyThresholds.bmi(age);
        if (bmi < t.normalLow()) {
            return BmiZone.LOW;
        }
        if (bmi < t.normalHigh()) {
            return BmiZone.NORMAL;
        }
        return bmi < t.cautionHigh() ? BmiZone.OVER : BmiZone.HIGH;
    }

    static Band bmiBand(BmiZone zone) {
        return switch (zone) {
            case NORMAL -> Band.GOOD;
            case LOW, OVER -> Band.MID;
            case HIGH -> Band.WATCH;
            case UNKNOWN -> Band.UNKNOWN;
        };
    }

    static Band visceralBand(Double level, boolean personal, boolean female, int age) {
        if (level == null) {
            return Band.UNKNOWN;
        }
        InbodyThresholds.Visceral t = personal ? InbodyThresholds.visceral(female, age) : InbodyThresholds.GENERIC_VISCERAL;
        return level <= t.stableMax() ? Band.GOOD : level <= t.cautionMax() ? Band.MID : Band.WATCH;
    }

    // ---- 몸 유형 ----

    /** 판단할 숫자가 하나도 없으면 null */
    static BodyType bodyType(Band fat, BmiZone zone, Band muscle) {
        // 저체중이 가장 먼저 — 다른 칸이 어떻든 감량 쪽으로 가지 않는다
        if (zone == BmiZone.LOW) {
            return BodyType.UNDERWEIGHT;
        }
        boolean muscleShort = muscle == Band.WATCH || muscle == Band.MID;
        switch (fat) {
            case WATCH:
                if (zone == BmiZone.NORMAL) {
                    return muscleShort ? BodyType.SKINNY_FAT : BodyType.RECOMPOSITION;
                }
                return BodyType.FAT_LOSS;
            case MID:
                if (zone == BmiZone.HIGH && muscle != Band.GOOD) {
                    return BodyType.FAT_LOSS;
                }
                if (zone == BmiZone.NORMAL && muscleShort) {
                    return BodyType.SKINNY_FAT;
                }
                return BodyType.RECOMPOSITION;
            case GOOD:
                return muscleShort ? BodyType.MUSCLE_FIRST : BodyType.BALANCED;
            default:
                // 체지방률을 모를 때: BMI 와 근육만으로
                if (zone == BmiZone.HIGH) {
                    return BodyType.FAT_LOSS;
                }
                if (zone == BmiZone.OVER) {
                    return BodyType.RECOMPOSITION;
                }
                if (muscleShort) {
                    return BodyType.MUSCLE_FIRST;
                }
                return muscle == Band.GOOD || zone == BmiZone.NORMAL ? BodyType.BALANCED : null;
        }
    }

    static List<Priority> prioritiesOf(BodyType type) {
        return switch (type) {
            case UNDERWEIGHT -> List.of(Priority.EAT_MORE, Priority.STRENGTH_ROUTINE, Priority.TRACK_COMPOSITION);
            case FAT_LOSS -> List.of(Priority.EATING_PATTERN, Priority.DAILY_ACTIVITY, Priority.FAT_LOSS_KEEP_MUSCLE);
            case SKINNY_FAT -> List.of(Priority.STRENGTH_ROUTINE, Priority.PROTEIN_AND_MEALS, Priority.TRACK_COMPOSITION);
            case RECOMPOSITION -> List.of(Priority.SUSTAINABLE_ROUTINE, Priority.STRENGTH_ROUTINE, Priority.GENTLE_FAT_LOSS);
            case MUSCLE_FIRST -> List.of(Priority.STRENGTH_ROUTINE, Priority.PROTEIN_AND_MEALS, Priority.BALANCE_CARDIO);
            case BALANCED -> List.of(Priority.PROGRESSIVE_STRENGTH, Priority.LIMIT_FAT_GAIN, Priority.RECOVERY);
        };
    }

    /** 글자에서 첫 숫자를 읽는다. 없거나 0 이하면 모르는 값(null) */
    static Double number(String raw) {
        if (raw == null) {
            return null;
        }
        Matcher matcher = NUMBER.matcher(raw);
        if (!matcher.find()) {
            return null;
        }
        double value = Double.parseDouble(matcher.group().replace(',', '.'));
        return value > 0 ? value : null;
    }
}
