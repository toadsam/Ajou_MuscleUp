package com.ajou.muscleup.service.inbody;

import java.util.List;
import java.util.Map;

/**
 * 인바디 판단 결과(#102). 같은 숫자면 항상 같은 결과가 나온다 — AI 는 이 결과를 글로 풀어 쓰기만 한다(#104).
 *
 * @param status         판단을 했는지(보류 · 미성년이면 bodyType 이 없다)
 * @param bands          칸별 구간. 키는 skeletal_muscle_kg · body_fat_percent · bmi · visceral_fat_level
 * @param bmiZone        BMI 가 낮은 쪽인지 높은 쪽인지(bands 의 "보통"만으로는 구분되지 않는다)
 * @param bodyType       몸 유형. 보류 · 미성년이면 null
 * @param priorities     먼저 할 일, 많아야 3개, 앞이 먼저
 * @param warnings       경고
 * @param fatLossAdvised 체지방을 줄이자고 말해도 되는가. 저체중 · 보류 · 미성년이면 항상 false
 */
public record InbodyAssessment(
        Status status,
        Map<String, Band> bands,
        BmiZone bmiZone,
        BodyType bodyType,
        List<Priority> priorities,
        List<Warning> warnings,
        boolean fatLossAdvised
) {

    public enum Status {
        /** 판단함 */
        ASSESSED,
        /** 빠진 숫자가 있어 있는 것으로만 판단함 */
        PARTIAL,
        /** 숫자가 서로 맞지 않거나 너무 적어 판단을 미룸 */
        HELD,
        /** 만 19세 미만 — 어른 기준으로 판단하지 않음 */
        MINOR
    }

    /** 화면의 칩과 같은 세 단계 */
    public enum Band {
        GOOD("좋음"), MID("보통"), WATCH("다음 목표"), UNKNOWN("미입력");

        public final String label;

        Band(String label) {
            this.label = label;
        }
    }

    public enum BmiZone {
        LOW, NORMAL, OVER, HIGH, UNKNOWN
    }

    public enum BodyType {
        UNDERWEIGHT("체중과 근육을 함께 늘려야 하는 유형"),
        FAT_LOSS("체지방 감량이 먼저인 유형"),
        SKINNY_FAT("체중은 정상이지만 근육이 적고 체지방이 많은 마른 비만 경향"),
        RECOMPOSITION("체지방을 조금 줄이면서 근육을 지키는 재구성 유형"),
        MUSCLE_FIRST("체지방은 괜찮고 근육을 늘려야 하는 유형"),
        BALANCED("균형이 잡힌 유형");

        public final String label;

        BodyType(String label) {
            this.label = label;
        }
    }

    public enum Priority {
        RECHECK_NUMBERS("빠지거나 맞지 않는 숫자 다시 확인"),
        EAT_MORE("식사량 늘리기"),
        STRENGTH_ROUTINE("근력운동 루틴 고정"),
        PROTEIN_AND_MEALS("단백질과 식사 리듬 챙기기"),
        TRACK_COMPOSITION("체중보다 체지방률 · 골격근량을 함께 보기"),
        BALANCE_CARDIO("유산소에만 기대지 않기"),
        EATING_PATTERN("과식 · 야식 · 음주 패턴 정리"),
        DAILY_ACTIVITY("걷기 등 평소 활동량 늘리기"),
        FAT_LOSS_KEEP_MUSCLE("근력을 지키며 체지방 줄이기"),
        SUSTAINABLE_ROUTINE("무리하지 않고 계속할 수 있는 생활 루틴"),
        GENTLE_FAT_LOSS("급하지 않게 체지방 줄이기"),
        PROGRESSIVE_STRENGTH("근력을 조금씩 올리기"),
        LIMIT_FAT_GAIN("체지방이 늘지 않게 관리"),
        RECOVERY("수면과 회복 챙기기");

        public final String label;

        Priority(String label) {
            this.label = label;
        }

        /** 체지방을 줄이자는 말인가 — 저체중에는 절대 나오면 안 된다 */
        public boolean isFatLoss() {
            return this == FAT_LOSS_KEEP_MUSCLE || this == GENTLE_FAT_LOSS;
        }
    }

    public enum Warning {
        UNDERWEIGHT_NO_LOSS("체중이 낮은 편이라 감량은 권하지 않아요."),
        VISCERAL_HIGH("내장지방이 높은 편이에요. 음주 · 야식 · 수면도 같이 살펴보세요."),
        MISSING_NUMBERS("빠진 숫자가 있어 있는 숫자로만 판단했어요."),
        NOT_ENOUGH_NUMBERS("판단에 쓸 숫자가 부족해요."),
        FAT_MISMATCH("체지방량과 체지방률이 서로 맞지 않아요. 숫자를 다시 확인해 주세요."),
        MUSCLE_OVER_WEIGHT("골격근량이 체중보다 커요. 숫자를 다시 확인해 주세요."),
        BMI_MISMATCH("BMI 가 키 · 체중과 맞지 않아요. 숫자를 다시 확인해 주세요."),
        MINOR_NO_ADULT_STANDARD("성장기에는 어른 기준으로 판단하지 않아요.");

        public final String message;

        Warning(String message) {
            this.message = message;
        }
    }
}
