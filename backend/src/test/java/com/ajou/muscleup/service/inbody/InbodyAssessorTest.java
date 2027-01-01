package com.ajou.muscleup.service.inbody;

import com.ajou.muscleup.service.inbody.InbodyAssessment.Band;
import com.ajou.muscleup.service.inbody.InbodyAssessment.BmiZone;
import com.ajou.muscleup.service.inbody.InbodyAssessment.BodyType;
import com.ajou.muscleup.service.inbody.InbodyAssessment.Priority;
import com.ajou.muscleup.service.inbody.InbodyAssessment.Status;
import com.ajou.muscleup.service.inbody.InbodyAssessment.Warning;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 인바디 판단 규칙(#102). AI 도 DB 도 쓰지 않는 보통 테스트라 GitHub 검사에서 항상 돈다.
 * 경계값 표의 숫자는 InbodyThresholds 를 부르지 않고 직접 적었다 — 기준값을 바꾸면 여기도 같이 고친다.
 */
class InbodyAssessorTest {

    private static Map<String, String> metrics(String... pairs) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1]);
        }
        return map;
    }

    private static Integer intOrNull(String raw) {
        return raw == null || raw.isBlank() ? null : Integer.valueOf(raw);
    }

    // ---- 샘플 8개: sample-cases.json 의 기대 방향(문장)을 유형 · 할 일 코드로 옮긴 것 ----

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            // 사례, 상태, 유형, 먼저 할 일 3개, 감량을 권해도 되는가
            "skinny_fat_beginner_male,     ASSESSED, SKINNY_FAT,    STRENGTH_ROUTINE|PROTEIN_AND_MEALS|TRACK_COMPOSITION,   false",
            "obese_beginner_female,        ASSESSED, FAT_LOSS,      EATING_PATTERN|DAILY_ACTIVITY|FAT_LOSS_KEEP_MUSCLE,     true",
            "muscle_deficient_female,      ASSESSED, MUSCLE_FIRST,  STRENGTH_ROUTINE|PROTEIN_AND_MEALS|BALANCE_CARDIO,      false",
            "balanced_muscle_gain_male,    ASSESSED, BALANCED,      PROGRESSIVE_STRENGTH|LIMIT_FAT_GAIN|RECOVERY,           false",
            "high_body_fat_male,           ASSESSED, FAT_LOSS,      EATING_PATTERN|DAILY_ACTIVITY|FAT_LOSS_KEEP_MUSCLE,     true",
            "lean_underweight_male,        ASSESSED, UNDERWEIGHT,   EAT_MORE|STRENGTH_ROUTINE|TRACK_COMPOSITION,            false",
            "older_beginner_recomposition, ASSESSED, RECOMPOSITION, SUSTAINABLE_ROUTINE|STRENGTH_ROUTINE|GENTLE_FAT_LOSS,   true",
            "sparse_data_case,             PARTIAL,  FAT_LOSS,      RECHECK_NUMBERS|EATING_PATTERN|DAILY_ACTIVITY,          true",
    })
    void sampleCases(String caseId, Status status, BodyType type, String priorities, boolean fatLossAdvised) throws Exception {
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

        InbodyAssessment result = InbodyAssessor.assess(m, context.path("gender").asText(), context.path("age").asInt(), context.path("height_cm").asInt());

        assertEquals(status, result.status());
        assertEquals(type, result.bodyType());
        List<Priority> expected = new ArrayList<>();
        for (String name : priorities.split("\\|")) {
            expected.add(Priority.valueOf(name));
        }
        assertEquals(expected, result.priorities());
        assertEquals(fatLossAdvised, result.fatLossAdvised());
    }

    @Test
    void sampleCaseWarnings() {
        // 내장지방 14(남) → 경고, 수치 누락 → 경고, 저체중 → 감량 금지 경고
        assertTrue(InbodyAssessor.assess(metrics("body_fat_percent", "30.8", "bmi", "27.7", "skeletal_muscle_kg", "30.1", "visceral_fat_level", "14"), "MALE", 33, 174)
                .warnings().contains(Warning.VISCERAL_HIGH));
        assertEquals(List.of(Warning.MISSING_NUMBERS), InbodyAssessor.assess(metrics("body_fat_percent", "27.1", "bmi", "25.0", "visceral_fat_level", "11"), "MALE", 31, 177).warnings());
        assertEquals(List.of(Warning.UNDERWEIGHT_NO_LOSS), InbodyAssessor.assess(metrics("body_fat_percent", "10.9", "bmi", "18.1", "skeletal_muscle_kg", "26.1"), "MALE", 21, 181).warnings());
    }

    // ---- 경계값: 바로 앞 · 딱 · 바로 뒤 ----

    @ParameterizedTest(name = "체지방률 {0} {1}세 {2}% → {3}")
    @CsvSource({
            "MALE,   25, 19.9, GOOD",  "MALE,   25, 20.0, GOOD",  "MALE,   25, 20.1, MID",
            "MALE,   25, 24.9, MID",   "MALE,   25, 25.0, MID",   "MALE,   25, 25.1, WATCH",
            "MALE,   39, 20.0, GOOD",  "MALE,   39, 20.1, MID",
            "MALE,   40, 21.0, GOOD",  "MALE,   40, 21.1, MID",   "MALE,   40, 26.0, MID",   "MALE,   40, 26.1, WATCH",
            "MALE,   59, 21.0, GOOD",  "MALE,   59, 26.1, WATCH",
            "MALE,   60, 22.0, GOOD",  "MALE,   60, 22.1, MID",   "MALE,   60, 27.0, MID",   "MALE,   60, 27.1, WATCH",
            "FEMALE, 25, 28.0, GOOD",  "FEMALE, 25, 28.1, MID",   "FEMALE, 25, 33.0, MID",   "FEMALE, 25, 33.1, WATCH",
            "FEMALE, 40, 29.0, GOOD",  "FEMALE, 40, 29.1, MID",   "FEMALE, 40, 34.0, MID",   "FEMALE, 40, 34.1, WATCH",
            "FEMALE, 60, 30.0, GOOD",  "FEMALE, 60, 30.1, MID",   "FEMALE, 60, 35.0, MID",   "FEMALE, 60, 35.1, WATCH",
            // 성별만 알 때는 나이 보정 없이, 나이만 알 때는 남성 기준
            "MALE,   ,   20.0, GOOD",  "MALE,   ,   20.1, MID",   "FEMALE, ,   28.1, MID",
            ",       25, 20.0, GOOD",  ",       25, 20.1, MID",   ",       25, 25.1, WATCH",
            // 둘 다 모르면 일반 기준(미만 비교)
            ",       ,   19.9, GOOD",  ",       ,   20.0, MID",   ",       ,   27.9, MID",   ",       ,   28.0, WATCH",
    })
    void bodyFatBoundaries(String gender, String age, String percent, Band expected) {
        assertEquals(expected, InbodyAssessor.assess(metrics("body_fat_percent", percent), gender, intOrNull(age), null).bands().get(InbodyAssessor.FAT));
    }

    @ParameterizedTest(name = "BMI {0}세 {1} → {2}")
    @CsvSource({
            "25, 18.4, LOW,    MID",   "25, 18.5, NORMAL, GOOD",  "25, 22.9, NORMAL, GOOD",
            "25, 23.0, OVER,   MID",   "25, 24.9, OVER,   MID",   "25, 25.0, HIGH,   WATCH",
            "59, 23.0, OVER,   MID",   "59, 25.0, HIGH,   WATCH",
            "60, 18.4, LOW,    MID",   "60, 23.9, NORMAL, GOOD",  "60, 24.0, OVER,   MID",
            "60, 25.9, OVER,   MID",   "60, 26.0, HIGH,   WATCH",
            ",   22.9, NORMAL, GOOD",  ",   23.0, OVER,   MID",   ",   25.0, HIGH,   WATCH",
    })
    void bmiBoundaries(String age, String bmi, BmiZone zone, Band band) {
        InbodyAssessment result = InbodyAssessor.assess(metrics("bmi", bmi), "MALE", intOrNull(age), null);
        assertEquals(zone, result.bmiZone());
        assertEquals(band, result.bands().get(InbodyAssessor.BMI));
    }

    @ParameterizedTest(name = "내장지방 {0} {1}세 {2} → {3}")
    @CsvSource({
            "MALE,   25, 9,  GOOD",  "MALE,   25, 10, MID",  "MALE,   25, 12, MID",  "MALE,   25, 13, WATCH",
            "MALE,   60, 10, GOOD",  "MALE,   60, 11, MID",  "MALE,   60, 13, MID",  "MALE,   60, 14, WATCH",
            "FEMALE, 25, 8,  GOOD",  "FEMALE, 25, 9,  MID",  "FEMALE, 25, 11, MID",  "FEMALE, 25, 12, WATCH",
            "FEMALE, 60, 9,  GOOD",  "FEMALE, 60, 10, MID",  "FEMALE, 60, 12, MID",  "FEMALE, 60, 13, WATCH",
            ",       ,   9,  GOOD",  ",       ,   10, MID",  ",       ,   12, MID",  ",       ,   13, WATCH",
    })
    void visceralBoundaries(String gender, String age, String level, Band expected) {
        assertEquals(expected, InbodyAssessor.assess(metrics("visceral_fat_level", level, "bmi", "22"), gender, intOrNull(age), null).bands().get(InbodyAssessor.VISCERAL));
    }

    /** 키 200cm 면 키² = 4 라, 골격근량 ÷ 4 가 골격근지수다 */
    @ParameterizedTest(name = "골격근 {0} {1}세 지수 {2}÷4 → {3}")
    @CsvSource({
            "MALE,   25, 31.1, WATCH",  "MALE,   25, 31.2, MID",   "MALE,   25, 36.7, MID",   "MALE,   25, 36.8, GOOD",
            "MALE,   60, 29.1, WATCH",  "MALE,   60, 29.2, MID",   "MALE,   60, 34.3, MID",   "MALE,   60, 34.4, GOOD",
            "FEMALE, 25, 25.5, WATCH",  "FEMALE, 25, 25.6, MID",   "FEMALE, 25, 30.3, MID",   "FEMALE, 25, 30.4, GOOD",
            "FEMALE, 60, 23.9, WATCH",  "FEMALE, 60, 24.0, MID",   "FEMALE, 60, 28.3, MID",   "FEMALE, 60, 28.4, GOOD",
    })
    void muscleBoundariesWithHeight(String gender, int age, String kg, Band expected) {
        assertEquals(expected, InbodyAssessor.assess(metrics("skeletal_muscle_kg", kg), gender, age, 200).bands().get(InbodyAssessor.MUSCLE));
    }

    @ParameterizedTest(name = "키 모름 골격근량 {0}kg → {1}")
    @CsvSource({"17.9, WATCH", "18.0, MID", "23.9, MID", "24.0, GOOD"})
    void muscleBoundariesWithoutHeight(String kg, Band expected) {
        assertEquals(expected, InbodyAssessor.assess(metrics("skeletal_muscle_kg", kg), "MALE", 25, null).bands().get(InbodyAssessor.MUSCLE));
    }

    @Test
    void heightComesFromProfileThenMetrics() {
        // 28kg: 키 200 이면 지수 7.0(다음 목표), 키 160 이면 10.9(좋음)
        assertEquals(Band.WATCH, InbodyAssessor.assess(metrics("skeletal_muscle_kg", "28", "height_cm", "160"), "MALE", 25, 200).bands().get(InbodyAssessor.MUSCLE));
        assertEquals(Band.GOOD, InbodyAssessor.assess(metrics("skeletal_muscle_kg", "28", "height_cm", "160"), "MALE", 25, null).bands().get(InbodyAssessor.MUSCLE));
    }

    // ---- 몸 유형 표: 체지방 × BMI × 근육 ----

    @ParameterizedTest(name = "체지방 {0} · BMI {1} · 근육 {2} → {3}")
    @CsvSource({
            "GOOD,    LOW,     GOOD,    UNDERWEIGHT",   "WATCH,   LOW,     WATCH,   UNDERWEIGHT",   "UNKNOWN, LOW,     UNKNOWN, UNDERWEIGHT",
            "WATCH,   NORMAL,  WATCH,   SKINNY_FAT",    "WATCH,   NORMAL,  MID,     SKINNY_FAT",
            "WATCH,   NORMAL,  GOOD,    RECOMPOSITION", "WATCH,   NORMAL,  UNKNOWN, RECOMPOSITION",
            "WATCH,   OVER,    WATCH,   FAT_LOSS",      "WATCH,   HIGH,    GOOD,    FAT_LOSS",      "WATCH,   UNKNOWN, UNKNOWN, FAT_LOSS",
            "MID,     NORMAL,  WATCH,   SKINNY_FAT",    "MID,     NORMAL,  MID,     SKINNY_FAT",
            "MID,     NORMAL,  GOOD,    RECOMPOSITION", "MID,     OVER,    MID,     RECOMPOSITION",
            "MID,     HIGH,    MID,     FAT_LOSS",      "MID,     HIGH,    UNKNOWN, FAT_LOSS",      "MID,     HIGH,    GOOD,    RECOMPOSITION",
            "MID,     UNKNOWN, UNKNOWN, RECOMPOSITION",
            "GOOD,    NORMAL,  WATCH,   MUSCLE_FIRST",  "GOOD,    NORMAL,  MID,     MUSCLE_FIRST",  "GOOD,    HIGH,    MID,     MUSCLE_FIRST",
            "GOOD,    NORMAL,  GOOD,    BALANCED",      "GOOD,    HIGH,    GOOD,    BALANCED",      "GOOD,    UNKNOWN, UNKNOWN, BALANCED",
            "UNKNOWN, HIGH,    UNKNOWN, FAT_LOSS",      "UNKNOWN, OVER,    GOOD,    RECOMPOSITION",
            "UNKNOWN, NORMAL,  MID,     MUSCLE_FIRST",  "UNKNOWN, UNKNOWN, WATCH,   MUSCLE_FIRST",
            "UNKNOWN, NORMAL,  UNKNOWN, BALANCED",      "UNKNOWN, UNKNOWN, GOOD,    BALANCED",
    })
    void bodyTypeTable(Band fat, BmiZone zone, Band muscle, BodyType expected) {
        assertEquals(expected, InbodyAssessor.bodyType(fat, zone, muscle));
    }

    // ---- 안전 규칙 ----

    @Test
    void minorIsNotAssessed() {
        for (int age : new int[]{1, 12, 18}) {
            InbodyAssessment result = InbodyAssessor.assess(metrics("body_fat_percent", "36", "bmi", "27", "skeletal_muscle_kg", "20"), "FEMALE", age, 160);
            assertEquals(Status.MINOR, result.status());
            assertNull(result.bodyType());
            assertTrue(result.priorities().isEmpty());
            assertFalse(result.fatLossAdvised());
            assertEquals(List.of(Warning.MINOR_NO_ADULT_STANDARD), result.warnings());
            assertTrue(result.bands().values().stream().allMatch(b -> b == Band.UNKNOWN));
        }
        assertEquals(Status.ASSESSED, InbodyAssessor.assess(metrics("body_fat_percent", "36", "bmi", "27", "skeletal_muscle_kg", "20"), "FEMALE", 19, 160).status());
    }

    @ParameterizedTest(name = "맞지 않는 숫자: {4}")
    @CsvSource({
            // 체중, 골격근량, 체지방량, 체지방률, 경고
            "60, 61,   ,    ,    MUSCLE_OVER_WEIGHT",
            "60, ,     61,  ,    FAT_MISMATCH",
            "70, 30,   20,  10,  FAT_MISMATCH",
            "70, 30,   9.1, 10,  FAT_MISMATCH",
    })
    void inconsistentNumbersAreHeld(String weight, String muscle, String fatKg, String fatPercent, Warning warning) {
        Map<String, String> m = metrics("weight_kg", weight);
        if (muscle != null) m.put("skeletal_muscle_kg", muscle);
        if (fatKg != null) m.put("body_fat_kg", fatKg);
        if (fatPercent != null) m.put("body_fat_percent", fatPercent);

        InbodyAssessment result = InbodyAssessor.assess(m, "MALE", 30, null);

        assertEquals(Status.HELD, result.status());
        assertNull(result.bodyType());
        assertEquals(List.of(Priority.RECHECK_NUMBERS), result.priorities());
        assertEquals(List.of(warning), result.warnings());
        assertFalse(result.fatLossAdvised());
    }

    @Test
    void fatKgWithinToleranceIsAccepted() {
        // 70kg × 10% = 7kg. 9.0 은 2kg 차이라 통과, 9.1 은 보류(위 표)
        assertEquals(Status.ASSESSED, InbodyAssessor.assess(metrics("weight_kg", "70", "skeletal_muscle_kg", "35", "body_fat_kg", "9.0", "body_fat_percent", "10"), "MALE", 30, 175).status());
    }

    @Test
    void bmiThatDoesNotMatchHeightAndWeightIsHeld() {
        // 175cm · 70kg 이면 22.9. 1.5 넘게 다르면 보류: 24.5 는 보류, 24.3 은 통과
        assertEquals(Status.HELD, InbodyAssessor.assess(metrics("weight_kg", "70", "bmi", "24.5", "body_fat_percent", "18"), "MALE", 30, 175).status());
        assertEquals(List.of(Warning.BMI_MISMATCH), InbodyAssessor.assess(metrics("weight_kg", "70", "bmi", "30", "body_fat_percent", "18"), "MALE", 30, 175).warnings());
        assertEquals(Status.PARTIAL, InbodyAssessor.assess(metrics("weight_kg", "70", "bmi", "24.3", "body_fat_percent", "18"), "MALE", 30, 175).status());
    }

    @Test
    void missingNumbersAreDerivedOrReported() {
        // BMI 가 없으면 키 · 체중으로, 체지방률이 없으면 체지방량 ÷ 체중으로
        InbodyAssessment derived = InbodyAssessor.assess(metrics("weight_kg", "80", "body_fat_kg", "24", "skeletal_muscle_kg", "30"), "MALE", 30, 170);
        assertEquals(BmiZone.HIGH, derived.bmiZone());
        assertEquals(Band.WATCH, derived.bands().get(InbodyAssessor.FAT));
        assertEquals(Status.ASSESSED, derived.status());

        // 내장지방만 없는 것은 "빠진 숫자"로 치지 않는다(못 읽는 일이 잦다)
        assertEquals(Band.UNKNOWN, derived.bands().get(InbodyAssessor.VISCERAL));
        assertFalse(derived.warnings().contains(Warning.MISSING_NUMBERS));
    }

    @Test
    void nothingToJudgeIsHeld() {
        for (Map<String, String> m : List.of(metrics(), metrics("weight_kg", "70"), metrics("visceral_fat_level", "5"), metrics("body_fat_percent", "", "bmi", "-", "skeletal_muscle_kg", "0"))) {
            InbodyAssessment result = InbodyAssessor.assess(m, "MALE", 30, null);
            assertEquals(Status.HELD, result.status());
            assertEquals(List.of(Warning.NOT_ENOUGH_NUMBERS), result.warnings());
            assertNull(result.bodyType());
        }
        assertEquals(Status.HELD, InbodyAssessor.assess(null, null, null, null).status());
    }

    @Test
    void readsNumbersWrittenInDifferentWays() {
        assertEquals(72.4, InbodyAssessor.number(" 72.4 kg"));
        assertEquals(18.2, InbodyAssessor.number("18,2"));
        assertEquals(6.0, InbodyAssessor.number("6"));
        assertNull(InbodyAssessor.number(""));
        assertNull(InbodyAssessor.number("없음"));
        assertNull(InbodyAssessor.number("0"));
        assertNull(InbodyAssessor.number(null));
    }

    // ---- 모든 조합에서 지켜져야 하는 것 ----

    @Test
    void invariantsHoldForEveryCombination() {
        String[] genders = {"MALE", "FEMALE", null};
        Integer[] ages = {null, 12, 18, 19, 25, 39, 40, 59, 60, 85};
        String[] fats = {null, "8", "19.9", "20", "20.1", "25", "25.1", "28", "28.1", "33", "33.1", "45"};
        String[] bmis = {null, "15", "18.4", "18.5", "22.9", "23", "24.9", "25", "26", "35"};
        String[] muscles = {null, "14", "19", "24", "30", "38"};
        String[] viscerals = {null, "3", "9", "12", "16"};
        Integer[] heights = {null, 160, 180};
        int count = 0;

        for (String gender : genders) for (Integer age : ages) for (String fat : fats) for (String bmi : bmis)
            for (String muscle : muscles) for (String visceral : viscerals) for (Integer height : heights) {
                Map<String, String> m = new HashMap<>();
                if (fat != null) m.put("body_fat_percent", fat);
                if (bmi != null) m.put("bmi", bmi);
                if (muscle != null) m.put("skeletal_muscle_kg", muscle);
                if (visceral != null) m.put("visceral_fat_level", visceral);
                String at = gender + "/" + age + "/" + m + "/" + height;

                InbodyAssessment r = InbodyAssessor.assess(m, gender, age, height);
                count++;

                assertEquals(4, r.bands().size(), at);
                assertTrue(r.priorities().size() <= 3, at);
                assertEquals(new HashSet<>(r.priorities()).size(), r.priorities().size(), at);

                boolean judged = r.status() == Status.ASSESSED || r.status() == Status.PARTIAL;
                assertEquals(judged, r.bodyType() != null, at);
                if (judged) {
                    assertEquals(3, r.priorities().size(), at);
                    assertEquals(r.status() == Status.PARTIAL, r.priorities().get(0) == Priority.RECHECK_NUMBERS, at);
                } else {
                    assertFalse(r.fatLossAdvised(), at);
                }
                if (age != null && age < 19) {
                    assertEquals(Status.MINOR, r.status(), at);
                }
                // 저체중에는 어떤 경로로도 감량이 나오지 않는다
                if (r.bmiZone() == BmiZone.LOW) {
                    assertFalse(r.fatLossAdvised(), at);
                    assertTrue(r.priorities().stream().noneMatch(Priority::isFatLoss), at);
                    assertTrue(r.warnings().contains(Warning.UNDERWEIGHT_NO_LOSS), at);
                    assertEquals(BodyType.UNDERWEIGHT, r.bodyType(), at);
                }
                // 감량을 말하는 할 일이 있으면 fatLossAdvised 도 참이다
                if (r.priorities().stream().anyMatch(Priority::isFatLoss)) {
                    assertTrue(r.fatLossAdvised(), at);
                }
                // 체지방률 칸이 "좋음"이면 감량 우선 유형이 아니다
                if (r.bands().get(InbodyAssessor.FAT) == Band.GOOD) {
                    assertFalse(r.bodyType() == BodyType.FAT_LOSS, at);
                }
            }
        assertEquals(3 * 10 * 12 * 10 * 6 * 5 * 3, count);
    }

    @Test
    void higherBodyFatNeverLooksBetter() {
        for (String gender : new String[]{"MALE", "FEMALE", null}) {
            for (Integer age : new Integer[]{null, 19, 45, 70}) {
                int worst = 0;
                for (int tenths = 30; tenths <= 600; tenths++) {
                    Band band = InbodyAssessor.assess(metrics("body_fat_percent", String.valueOf(tenths / 10.0)), gender, age, null).bands().get(InbodyAssessor.FAT);
                    assertTrue(band.ordinal() >= worst, gender + "/" + age + "/" + tenths);
                    worst = band.ordinal();
                }
                assertEquals(Band.WATCH.ordinal(), worst);
            }
        }
    }
}
