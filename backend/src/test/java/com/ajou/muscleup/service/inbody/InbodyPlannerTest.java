package com.ajou.muscleup.service.inbody;

import com.ajou.muscleup.service.inbody.InbodyAssessment.BmiZone;
import com.ajou.muscleup.service.inbody.InbodyAssessment.Status;
import com.ajou.muscleup.service.inbody.InbodyPlan.Note;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 하루 열량 · 영양 · 4주 체중 계산(#102). AI 도 DB 도 쓰지 않는 보통 테스트.
 * 기대값은 계수 파일을 부르지 않고 손으로 계산해 적었다 — 계수를 바꾸면 여기도 같이 고친다.
 */
class InbodyPlannerTest {

    private static Map<String, String> metrics(String... pairs) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1]);
        }
        return map;
    }

    private static InbodyPlan plan(Map<String, String> m, String gender, Integer age, Integer heightCm, String intensity) {
        return InbodyPlanner.plan(m, gender, age, heightCm, intensity, InbodyAssessor.assess(m, gender, age, heightCm));
    }

    // ---- 샘플 8개: 열량(쓰는 · 먹을 · 줄인), 단백질 · 지방 · 탄수화물, 4주 뒤 체중 ----

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            // 사례,                        쓰는,  먹을, 줄인, 단백질, 지방, 탄수, 4주 뒤 체중
            "skinny_fat_beginner_male,     2250, 2250, 0,   108, 63, 313, 67.8",
            "obese_beginner_female,        1990, 1690, 300, 106, 38, 231, 67.0",
            "muscle_deficient_female,      1790, 1790, 0,   87,  50, 248, 54.2",
            "balanced_muscle_gain_male,    2570, 2570, 0,   115, 71, 368, 72.1",
            "high_body_fat_male,           2480, 1980, 500, 124, 44, 272, 81.7",
            "lean_underweight_male,        2190, 2190, 0,   95,  61, 315, 59.4",
            "older_beginner_recomposition, 1850, 1550, 300, 95,  35, 214, 58.4",
            "sparse_data_case,             2610, 2110, 500, 125, 50, 290, 76.2",
    })
    void sampleCases(String caseId, int maintenance, int target, int deficit, int protein, int fat, int carb, double weightIn4Weeks) throws Exception {
        JsonNode found = null;
        for (JsonNode node : new ObjectMapper().readTree(Files.readString(Path.of("src", "test", "resources", "inbody", "sample-cases.json")))) {
            if (caseId.equals(node.path("case_id").asText())) {
                found = node;
            }
        }
        assertNotNull(found, caseId);
        Map<String, String> m = new HashMap<>();
        found.path("metrics").fields().forEachRemaining(e -> m.put(e.getKey(), e.getValue().asText()));
        JsonNode context = found.path("context");

        InbodyPlan p = plan(m, context.path("gender").asText(), context.path("age").asInt(), context.path("height_cm").asInt(),
                context.path("goal_intensity").asText());

        assertTrue(p.available());
        assertEquals(maintenance, p.maintenanceKcal());
        assertEquals(target, p.targetKcal());
        assertEquals(deficit, p.deficitKcal());
        assertEquals(protein, p.proteinG());
        assertEquals(fat, p.fatG());
        assertEquals(carb, p.carbG());
        assertEquals(weightIn4Weeks, p.targetWeightKg());
    }

    @Test
    void skinnyFatWorkedExample() {
        // 기초대사량 1498 × 1.5 = 2247 → 2250. 줄이지 않는다. 단백질 67.8 × 1.6 = 108g(19%), 지방 25% = 63g, 나머지 탄수화물
        InbodyPlan p = plan(metrics("weight_kg", "67.8", "skeletal_muscle_kg", "27.4", "body_fat_kg", "15.9", "body_fat_percent", "23.5",
                "bmi", "22.1", "bmr_kcal", "1498", "visceral_fat_level", "8"), "MALE", 25, 175, "standard");

        assertEquals(1498, p.bmrKcal());
        assertFalse(p.bmrEstimated());
        assertEquals(List.of(19, 25, 56), List.of(p.proteinPercent(), p.fatPercent(), p.carbPercent()));
        assertEquals(0.0, p.weeklyWeightChangeKg());
        assertEquals(List.of(67.8, 67.8, 67.8, 67.8), p.weeklyWeightsKg());
        assertEquals(15.9, p.targetBodyFatKg());
        assertEquals(23.5, p.targetBodyFatPercent());
        assertEquals(27.4, p.targetSkeletalMuscleKg());
        assertEquals(List.of(Note.ACTIVITY_ASSUMED, Note.NO_DEFICIT, Note.HEALTHY_ADULT_ONLY), p.notes());
    }

    @Test
    void fatLossWorkedExample() {
        // 1652 × 1.5 = 2478 → 2480, 500 줄여 1980. 주 0.5kg → 4주 2kg 이 모두 체지방: 25.8 → 23.8kg, 23.8 ÷ 81.7 = 29.1%
        InbodyPlan p = plan(metrics("weight_kg", "83.7", "skeletal_muscle_kg", "30.1", "body_fat_kg", "25.8", "body_fat_percent", "30.8",
                "bmi", "27.7", "bmr_kcal", "1652", "visceral_fat_level", "14"), "MALE", 33, 174, "standard");

        assertEquals(-0.5, p.weeklyWeightChangeKg());
        assertEquals(List.of(83.2, 82.7, 82.2, 81.7), p.weeklyWeightsKg());
        assertEquals(23.8, p.targetBodyFatKg());
        assertEquals(29.1, p.targetBodyFatPercent());
        assertEquals(30.1, p.targetSkeletalMuscleKg());
        // 단백질은 1.6g/kg(134g)이 아니라 열량의 25%(124g)에서 잘리고, 탄수화물 55% 를 지키려고 지방은 20% 로
        assertEquals(List.of(25, 20, 55), List.of(p.proteinPercent(), p.fatPercent(), p.carbPercent()));
    }

    // ---- 강도와 유형 ----

    @ParameterizedTest(name = "강도 {0} → {1}kcal 줄임")
    @CsvSource({"conservative, 300", "standard, 500", "aggressive, 500", ", 500", "CONSERVATIVE, 300", "이상한값, 500"})
    void deficitByIntensityNeverExceeds500(String intensity, int deficit) {
        InbodyPlan p = plan(metrics("weight_kg", "83.7", "skeletal_muscle_kg", "30.1", "body_fat_percent", "30.8", "bmi", "27.7", "bmr_kcal", "1652"),
                "MALE", 33, 174, intensity);
        assertEquals(deficit, p.deficitKcal());
    }

    @Test
    void recompositionIsAlwaysGentle() {
        // 재구성 유형은 강도를 "공격적"으로 골라도 300 만 줄인다
        InbodyPlan p = plan(metrics("weight_kg", "59.6", "skeletal_muscle_kg", "20.4", "body_fat_percent", "31.5", "bmi", "23.3", "bmr_kcal", "1234"),
                "FEMALE", 38, 160, "aggressive");
        assertEquals(300, p.deficitKcal());
        assertEquals(-0.3, p.weeklyWeightChangeKg());
    }

    // ---- 안전 규칙 ----

    @Test
    void underweightIsNeverCut() {
        for (String intensity : new String[]{"conservative", "standard", "aggressive"}) {
            // 저체중인데 체지방률은 높게 적힌 경우까지
            InbodyPlan p = plan(metrics("weight_kg", "48", "skeletal_muscle_kg", "17", "body_fat_percent", "36", "bmi", "17.5", "bmr_kcal", "1150"),
                    "FEMALE", 24, 165, intensity);
            assertEquals(0, p.deficitKcal());
            assertEquals(p.maintenanceKcal(), p.targetKcal());
            assertEquals(0.0, p.weeklyWeightChangeKg());
            assertTrue(p.notes().contains(Note.EAT_ENOUGH));
        }
    }

    @Test
    void neverBelowBasalMetabolicRateOrSexFloor() {
        // 기초대사량 1650 × 1.5 = 2475 → 2480. 500 줄이면 1980 — 기초대사량(1650)보다 높아 그대로
        assertEquals(1980, plan(metrics("weight_kg", "90", "body_fat_percent", "32", "bmi", "29", "bmr_kcal", "1650"), "MALE", 30, 176, "standard").targetKcal());

        // 작은 여성: 1050 × 1.5 = 1575 → 1580. 500 줄이면 1080 이지만 여성 하한 1,200 에서 멈춘다
        InbodyPlan small = plan(metrics("weight_kg", "62", "body_fat_percent", "38", "bmi", "27", "bmr_kcal", "1050"), "FEMALE", 45, 151, "standard");
        assertEquals(1200, small.targetKcal());
        assertEquals(380, small.deficitKcal());
        assertEquals(-0.38, small.weeklyWeightChangeKg());
        assertTrue(small.notes().contains(Note.FLOOR_APPLIED));

        // 작은 남성: 980 × 1.5 = 1470. 남성 하한(1,500)이 쓰는 열량보다 높다 → 줄이지 않고 쓰는 열량 그대로
        InbodyPlan tiny = plan(metrics("weight_kg", "62", "body_fat_percent", "30", "bmi", "27", "bmr_kcal", "980"), "MALE", 70, 151, "standard");
        assertEquals(1470, tiny.targetKcal());
        assertEquals(0, tiny.deficitKcal());
        assertTrue(tiny.notes().contains(Note.FLOOR_APPLIED));

        // 성별을 모르면 높은 쪽 하한(1,500)
        assertEquals(1500, plan(metrics("weight_kg", "70", "body_fat_percent", "30", "bmi", "27", "bmr_kcal", "1200"), null, 30, 160, "standard").targetKcal());
    }

    @Test
    void heldOrMinorAssessmentGivesNoNumbers() {
        Map<String, String> wrong = metrics("weight_kg", "60", "skeletal_muscle_kg", "65", "body_fat_percent", "20", "bmr_kcal", "1400");
        InbodyPlan held = plan(wrong, "MALE", 30, 170, "standard");
        assertFalse(held.available());
        assertNull(held.targetKcal());
        assertNull(held.proteinG());
        assertTrue(held.weeklyWeightsKg().isEmpty());

        Map<String, String> fine = metrics("weight_kg", "60", "skeletal_muscle_kg", "25", "body_fat_percent", "20", "bmr_kcal", "1400");
        assertFalse(plan(fine, "MALE", 17, 170, "standard").available());
        assertFalse(InbodyPlanner.plan(fine, "MALE", 30, 170, "standard", null).available());
    }

    // ---- 기초대사량 ----

    @Test
    void bmrIsEstimatedWhenMissing() {
        // Mifflin-St Jeor: 남 10×78.2 + 6.25×177 − 5×31 + 5 = 1738.25, 여 … − 161 = 1572.25
        InbodyPlan male = plan(metrics("weight_kg", "78.2", "body_fat_percent", "27.1", "bmi", "25.0"), "MALE", 31, 177, "standard");
        assertEquals(1738, male.bmrKcal());
        assertTrue(male.bmrEstimated());
        assertEquals(Note.BMR_ESTIMATED, male.notes().get(0));
        assertEquals(1572, plan(metrics("weight_kg", "78.2", "body_fat_percent", "27.1", "bmi", "25.0"), "FEMALE", 31, 177, "standard").bmrKcal());

        // 결과지 값이 말이 안 되면(읽기 오류) 추정으로 바꾼다
        assertEquals(1738, plan(metrics("weight_kg", "78.2", "body_fat_percent", "27.1", "bmi", "25.0", "bmr_kcal", "149"), "MALE", 31, 177, "standard").bmrKcal());
        // 키는 프로필에 없으면 결과지의 키를 쓴다
        assertEquals(1738, plan(metrics("weight_kg", "78.2", "height_cm", "177", "body_fat_percent", "27.1", "bmi", "25.0"), "MALE", 31, null, "standard").bmrKcal());
    }

    @Test
    void noPlanWhenBmrCannotBeKnown() {
        // 기초대사량도 없고 추정에 필요한 나이 · 성별 · 키 중 하나가 없다
        for (InbodyPlan p : List.of(
                plan(metrics("weight_kg", "78.2", "body_fat_percent", "27.1", "bmi", "25.0"), "MALE", null, 177, "standard"),
                plan(metrics("weight_kg", "78.2", "body_fat_percent", "27.1", "bmi", "25.0"), null, 31, 177, "standard"),
                plan(metrics("weight_kg", "78.2", "body_fat_percent", "27.1", "bmi", "25.0"), "MALE", 31, null, "standard"),
                // 체중이 없다
                plan(metrics("body_fat_percent", "27.1", "bmi", "25.0", "bmr_kcal", "1600"), "MALE", 31, 177, "standard"))) {
            assertFalse(p.available());
            assertEquals(List.of(Note.NOT_ENOUGH_NUMBERS), p.notes());
            assertNull(p.targetKcal());
        }
    }

    @Test
    void targetsAreNullWhenBodyFatIsUnknown() {
        InbodyPlan p = plan(metrics("weight_kg", "90", "bmi", "29", "bmr_kcal", "1650"), "MALE", 30, 176, "standard");
        assertTrue(p.available());
        assertEquals(88.0, p.targetWeightKg());
        assertNull(p.targetBodyFatKg());
        assertNull(p.targetBodyFatPercent());
        assertNull(p.targetSkeletalMuscleKg());
    }

    // ---- 모든 조합에서 지켜져야 하는 것 ----

    @Test
    void invariantsHoldForEveryCombination() {
        String[] genders = {"MALE", "FEMALE", null};
        Integer[] ages = {null, 19, 30, 60, 85};
        String[] weights = {"38", "48", "60", "75", "95", "140"};
        String[] bmrs = {null, "750", "1000", "1300", "1700", "2400"};
        String[] fats = {null, "10", "22", "30", "42"};
        String[] bmis = {null, "16", "18.4", "21", "24", "27", "38"};
        String[] muscles = {null, "16", "26", "36"};
        String[] intensities = {"conservative", "standard", "aggressive", null};
        int planned = 0;

        for (String gender : genders) for (Integer age : ages) for (String weight : weights) for (String bmr : bmrs)
            for (String fat : fats) for (String bmi : bmis) for (String muscle : muscles) for (String intensity : intensities) {
                Map<String, String> m = new HashMap<>();
                m.put("weight_kg", weight);
                if (bmr != null) m.put("bmr_kcal", bmr);
                if (fat != null) m.put("body_fat_percent", fat);
                if (bmi != null) m.put("bmi", bmi);
                if (muscle != null) m.put("skeletal_muscle_kg", muscle);
                String at = gender + "/" + age + "/" + m + "/" + intensity;

                InbodyAssessment a = InbodyAssessor.assess(m, gender, age, 168);
                InbodyPlan p = InbodyPlanner.plan(m, gender, age, 168, intensity, a);

                if (a.status() == Status.HELD || a.status() == Status.MINOR) {
                    assertFalse(p.available(), at);
                }
                if (!p.available()) {
                    assertNull(p.targetKcal(), at);
                    continue;
                }
                planned++;
                double w = Double.parseDouble(weight);
                int floor = "FEMALE".equals(gender) ? 1200 : 1500;

                // 열량: 기초대사량 아래로, 성별 하한 아래로(쓰는 열량이 그보다 낮은 경우는 쓰는 열량 그대로) 내려가지 않는다
                assertTrue(p.targetKcal() >= p.bmrKcal(), at);
                assertTrue(p.targetKcal() >= Math.min(floor, p.maintenanceKcal()), at);
                assertTrue(p.targetKcal() <= p.maintenanceKcal(), at);
                assertEquals(p.maintenanceKcal() - p.targetKcal(), p.deficitKcal(), at);
                assertTrue(p.deficitKcal() >= 0 && p.deficitKcal() <= 500, at);

                // 감량을 권하지 않는 판단이면 줄이지 않는다. 저체중은 언제나
                if (!a.fatLossAdvised() || a.bmiZone() == BmiZone.LOW) {
                    assertEquals(0, p.deficitKcal(), at);
                }
                // 한 주에 0.5kg 넘게 빠지지 않는다
                assertTrue(p.weeklyWeightChangeKg() <= 0 && p.weeklyWeightChangeKg() >= -0.5, at);
                assertEquals(4, p.weeklyWeightsKg().size(), at);
                assertTrue(p.targetWeightKg() >= w - 2.0 - 1e-9, at);

                // 단백질: 하한(0.91g/kg) 이상, 1.6g/kg 이하. 하한에 걸린 경우가 아니면 열량의 25% 이하
                assertTrue(p.proteinG() >= Math.floor(w * 0.91), at);
                assertTrue(p.proteinG() <= Math.round(w * 1.6), at);
                if (p.proteinG() > Math.round(w * 0.91)) {
                    assertTrue(p.proteinG() * 4 <= p.targetKcal() * 0.25 + 2, at);
                }
                // 지방 20~25%, 세 비율의 합 100, 그램으로 다시 더하면 열량과 맞는다
                assertTrue(p.fatG() * 9 >= p.targetKcal() * 0.20 - 5 && p.fatG() * 9 <= p.targetKcal() * 0.25 + 5, at);
                assertEquals(100, p.proteinPercent() + p.fatPercent() + p.carbPercent(), at);
                assertTrue(p.carbG() >= 0, at);
                if (p.carbG() > 0) {
                    assertTrue(Math.abs(p.proteinG() * 4 + p.fatG() * 9 + p.carbG() * 4 - p.targetKcal()) <= 2, at);
                }
                assertTrue(p.notes().contains(Note.HEALTHY_ADULT_ONLY) && p.notes().contains(Note.ACTIVITY_ASSUMED), at);
            }
        assertTrue(planned > 50_000, "planned " + planned);
    }
}
