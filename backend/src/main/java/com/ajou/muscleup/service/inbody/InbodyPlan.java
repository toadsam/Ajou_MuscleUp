package com.ajou.muscleup.service.inbody;

import java.util.List;

/**
 * 서버가 계산한 하루 열량 · 영양 · 4주 체중(#102). 같은 숫자면 항상 같다. 계수와 출처는 InbodyPlanRules.
 *
 * @param available             계산했는가. 판단을 미뤘거나(보류 · 미성년) 체중 · 기초대사량을 알 수 없으면 false 이고 숫자는 모두 null
 * @param bmrKcal               기초대사량
 * @param bmrEstimated          결과지에 없어 공식으로 추정했는가
 * @param maintenanceKcal       하루 쓰는 열량(기초대사량 × 활동 계수)
 * @param targetKcal            하루 먹을 열량. 하한(기초대사량 · 성별 하한) 아래로 내려가지 않는다
 * @param deficitKcal           실제로 줄인 열량(0 이상). 저체중 · 감량을 권하지 않는 유형이면 0
 * @param proteinG              단백질(g)
 * @param fatG                  지방(g)
 * @param carbG                 탄수화물(g)
 * @param proteinPercent        열량 대비 비율(%) — 세 값의 합은 100
 * @param weeklyWeightChangeKg  한 주 체중 변화(0 이하). 줄이지 않으면 0
 * @param targetWeightKg        4주 뒤 체중
 * @param weeklyWeightsKg       1~4주차 체중
 * @param targetBodyFatKg       4주 뒤 체지방량 — 줄어든 체중이 모두 체지방이라고 본 값. 체지방량을 모르면 null
 * @param targetBodyFatPercent  4주 뒤 체지방률. 모르면 null
 * @param targetSkeletalMuscleKg 골격근량 목표 — 지금 값을 유지. 모르면 null
 * @param notes                 계산에 붙는 안내
 */
public record InbodyPlan(
        boolean available,
        Integer bmrKcal,
        boolean bmrEstimated,
        Integer maintenanceKcal,
        Integer targetKcal,
        Integer deficitKcal,
        Integer proteinG,
        Integer fatG,
        Integer carbG,
        Integer proteinPercent,
        Integer fatPercent,
        Integer carbPercent,
        Double weeklyWeightChangeKg,
        Double targetWeightKg,
        List<Double> weeklyWeightsKg,
        Double targetBodyFatKg,
        Double targetBodyFatPercent,
        Double targetSkeletalMuscleKg,
        List<Note> notes
) {

    public enum Note {
        ACTIVITY_ASSUMED("가볍게 활동하는 사람 기준이에요. 활동량에 따라 달라질 수 있어요."),
        BMR_ESTIMATED("기초대사량이 없어 키 · 체중 · 나이로 추정했어요."),
        FLOOR_APPLIED("너무 적게 먹지 않도록 하루 열량의 하한을 적용했어요."),
        NO_DEFICIT("지금은 열량을 줄이지 않는 쪽이 맞아요."),
        EAT_ENOUGH("체중이 낮은 편이라 줄이지 않아요. 식사량을 조금씩 늘려 보세요."),
        HEALTHY_ADULT_ONLY("건강한 성인 기준이에요. 신장 질환 · 당뇨 등 질환이 있으면 의사와 상의하세요."),
        NOT_ENOUGH_NUMBERS("체중이나 기초대사량을 알 수 없어 계산하지 않았어요.");

        public final String message;

        Note(String message) {
            this.message = message;
        }
    }

    static InbodyPlan unavailable(List<Note> notes) {
        return new InbodyPlan(false, null, false, null, null, null, null, null, null, null, null, null,
                null, null, List.of(), null, null, null, List.copyOf(notes));
    }
}
