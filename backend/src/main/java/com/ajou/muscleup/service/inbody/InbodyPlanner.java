package com.ajou.muscleup.service.inbody;

import com.ajou.muscleup.service.inbody.InbodyAssessment.BmiZone;
import com.ajou.muscleup.service.inbody.InbodyAssessment.BodyType;
import com.ajou.muscleup.service.inbody.InbodyAssessment.Status;
import com.ajou.muscleup.service.inbody.InbodyPlan.Note;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 하루 열량 · 영양 · 4주 체중을 공식으로 계산한다(#102). AI 를 부르지 않고, 같은 입력이면 항상 같은 결과를 낸다.
 *
 * 방향(줄일지 말지)은 서버 판단(InbodyAssessment)만 따른다 — 사용자가 적은 목표 글은 읽지 않는다.
 * 순서: 기초대사량 → 하루 쓰는 열량 → 줄일 양 → 하한 적용 → 단백질 · 지방 · 탄수화물 → 4주 체중.
 * 계수와 출처는 InbodyPlanRules.
 */
public final class InbodyPlanner {

    private InbodyPlanner() {
    }

    /**
     * @param assessment    같은 숫자로 낸 서버 판단
     * @param goalIntensity "conservative" · "standard" · "aggressive"(화면의 강도). 모르면 null(표준)
     */
    public static InbodyPlan plan(Map<String, String> metrics, String gender, Integer age, Integer heightCm,
                                  String goalIntensity, InbodyAssessment assessment) {
        // 판단을 미룬 경우(숫자가 맞지 않음 · 미성년)에는 숫자도 내지 않는다
        if (assessment == null || (assessment.status() != Status.ASSESSED && assessment.status() != Status.PARTIAL)) {
            return InbodyPlan.unavailable(List.of());
        }
        Map<String, String> m = metrics == null ? Map.of() : metrics;
        boolean female = "FEMALE".equalsIgnoreCase(gender);
        boolean genderKnown = female || "MALE".equalsIgnoreCase(gender);

        Double weight = InbodyAssessor.number(m.get("weight_kg"));
        Double height = heightCm != null && heightCm > 0 ? Double.valueOf(heightCm) : InbodyAssessor.number(m.get("height_cm"));

        // 1. 기초대사량: 결과지 값 → 없으면 공식으로 추정
        List<Note> notes = new ArrayList<>();
        Double bmr = InbodyAssessor.number(m.get("bmr_kcal"));
        boolean estimated = false;
        if (bmr == null || bmr < InbodyPlanRules.BMR_MIN_KCAL || bmr > InbodyPlanRules.BMR_MAX_KCAL) {
            bmr = weight != null && height != null && age != null && genderKnown
                    ? InbodyPlanRules.mifflinStJeor(weight, height, age, female) : null;
            estimated = true;
            if (bmr != null && (bmr < InbodyPlanRules.BMR_MIN_KCAL || bmr > InbodyPlanRules.BMR_MAX_KCAL)) {
                bmr = null;
            }
        }
        if (weight == null || bmr == null) {
            return InbodyPlan.unavailable(List.of(Note.NOT_ENOUGH_NUMBERS));
        }
        if (estimated) {
            notes.add(Note.BMR_ESTIMATED);
        }
        notes.add(Note.ACTIVITY_ASSUMED);

        // 2. 하루 쓰는 열량
        double maintenance = bmr * InbodyPlanRules.ACTIVITY_FACTOR;

        // 3. 줄일 양 — 서버 판단이 감량을 권할 때만. 저체중은 여기서 한 번 더 막는다
        int wanted = 0;
        if (assessment.fatLossAdvised() && assessment.bmiZone() != BmiZone.LOW) {
            boolean gentle = assessment.bodyType() == BodyType.RECOMPOSITION || "conservative".equalsIgnoreCase(goalIntensity);
            wanted = gentle ? InbodyPlanRules.GENTLE_DEFICIT_KCAL : InbodyPlanRules.DEFICIT_KCAL;
        }

        // 4. 하한: 기초대사량과 성별 하한 중 큰 값 아래로 내려가지 않는다. 쓰는 열량이 하한보다 낮으면 쓰는 열량 그대로
        double floor = Math.max(bmr, female ? InbodyPlanRules.MIN_KCAL_FEMALE : InbodyPlanRules.MIN_KCAL_MALE);
        double target = Math.min(maintenance, Math.max(maintenance - wanted, floor));
        int maintenanceKcal = roundTo10(maintenance);
        int targetKcal = Math.min(maintenanceKcal, Math.max(roundTo10(target), (int) Math.ceil(bmr)));
        int deficit = maintenanceKcal - targetKcal;

        if (wanted > 0 && deficit < wanted) {
            notes.add(Note.FLOOR_APPLIED);
        }
        if (assessment.bmiZone() == BmiZone.LOW) {
            notes.add(Note.EAT_ENOUGH);
        } else if (wanted == 0) {
            notes.add(Note.NO_DEFICIT);
        }
        notes.add(Note.HEALTHY_ADULT_ONLY);

        // 5. 단백질 → 지방 → 탄수화물(남은 열량)
        double proteinCap = targetKcal * InbodyPlanRules.PROTEIN_MAX_ENERGY_PERCENT / 100 / InbodyPlanRules.KCAL_PER_G_PROTEIN;
        double proteinFloor = weight * InbodyPlanRules.PROTEIN_MIN_G_PER_KG;
        int proteinG = (int) Math.round(Math.max(proteinFloor, Math.min(weight * InbodyPlanRules.PROTEIN_G_PER_KG, proteinCap)));
        double proteinShare = proteinG * InbodyPlanRules.KCAL_PER_G_PROTEIN * 100.0 / targetKcal;

        // 지방은 25%. 탄수화물이 55% 아래로 내려가면 20% 까지 줄인다
        double fatShare = Math.min(InbodyPlanRules.FAT_ENERGY_PERCENT,
                Math.max(InbodyPlanRules.FAT_MIN_ENERGY_PERCENT, 100 - InbodyPlanRules.CARB_MIN_ENERGY_PERCENT - proteinShare));
        int fatG = (int) Math.round(targetKcal * fatShare / 100 / InbodyPlanRules.KCAL_PER_G_FAT);
        int carbKcal = targetKcal - proteinG * InbodyPlanRules.KCAL_PER_G_PROTEIN - fatG * InbodyPlanRules.KCAL_PER_G_FAT;
        int carbG = Math.max(0, Math.round((float) carbKcal / InbodyPlanRules.KCAL_PER_G_CARB));

        int proteinPercent = (int) Math.round(proteinG * InbodyPlanRules.KCAL_PER_G_PROTEIN * 100.0 / targetKcal);
        int fatPercent = (int) Math.round(fatG * InbodyPlanRules.KCAL_PER_G_FAT * 100.0 / targetKcal);
        int carbPercent = 100 - proteinPercent - fatPercent;

        // 6. 4주 체중: 하루 1,000kcal 당 주 1kg. 줄어든 체중은 모두 체지방으로 본다(근육은 유지가 목표)
        double weeklyLoss = deficit / InbodyPlanRules.KCAL_DEFICIT_PER_WEEKLY_KG;
        List<Double> weekly = new ArrayList<>();
        for (int week = 1; week <= 4; week++) {
            weekly.add(round1(weight - weeklyLoss * week));
        }
        double targetWeight = weekly.get(3);

        Double fatKg = InbodyAssessor.number(m.get("body_fat_kg"));
        Double fatPercentNow = InbodyAssessor.number(m.get("body_fat_percent"));
        if (fatKg == null && fatPercentNow != null) {
            fatKg = weight * fatPercentNow / 100.0;
        }
        Double targetFatKg = null;
        Double targetFatPercent = null;
        if (fatKg != null && fatKg < weight) {
            targetFatKg = round1(Math.max(0, fatKg - (weight - targetWeight)));
            targetFatPercent = round1(targetFatKg / targetWeight * 100.0);
        }
        Double muscle = InbodyAssessor.number(m.get(InbodyAssessor.MUSCLE));

        return new InbodyPlan(true, (int) Math.round(bmr), estimated, maintenanceKcal, targetKcal, deficit,
                proteinG, fatG, carbG, proteinPercent, fatPercent, carbPercent,
                deficit == 0 ? 0.0 : -round2(weeklyLoss), targetWeight, List.copyOf(weekly),
                targetFatKg, targetFatPercent, muscle == null ? null : round1(muscle), List.copyOf(notes));
    }

    private static int roundTo10(double value) {
        return (int) (Math.round(value / 10.0) * 10);
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
