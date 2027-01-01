package com.ajou.muscleup.service.inbody;

/**
 * 하루 열량 · 영양 · 4주 체중 계산에 쓰는 계수(#102). 값마다 출처를 적는다 — 출처 없이 바꾸지 않는다.
 * 모두 건강한 성인 기준이다. 조사 기록: docs/fixes/2027-01-02-inbody-plan-sources.md
 */
final class InbodyPlanRules {

    private InbodyPlanRules() {
    }

    /**
     * 활동 계수(하루 쓰는 열량 = 기초대사량 × 이 값). 화면이 활동량을 묻지 않아 "가벼운 활동"으로 고정한다.
     * - 2020 한국인 에너지필요추정량(J Nutr Health 2021;54(6):573-583) 표 3: 이중표식수법으로 잰 한국 성인(20~49세) 남 1.55 · 여 1.46,
     *   "대부분 1.40~1.60 사이의 저활동적". 국가 기준도 저활동적을 기본으로 적용한다.
     * - FAO/WHO/UNU Human Energy Requirements(2001) 표 5.3: 앉아서 생활하거나 가벼운 활동 1.40~1.69(예시 1.53).
     */
    static final double ACTIVITY_FACTOR = 1.5;

    /**
     * 감량할 때 하루에 줄이는 열량.
     * - NHLBI Managing Overweight and Obesity in Adults(2013) ES1: "500 kcal/day or 750 kcal/day" 줄이기.
     * - 대한비만학회 2020 진료지침(을 인용한 Arch Obes Metab 2023;2(1):11-16): 500~1,000kcal 줄이면 주 0.5~1.0kg.
     * 근거 범위의 가장 아래(500)를 쓴다. "공격적" 강도를 골라도 더 줄이지 않는다.
     */
    static final int DEFICIT_KCAL = 500;
    /** 보수적 강도 · 재구성 유형에 쓰는 더 작은 값. 근거 범위(500~)보다 아래로 잡은 것은 판단이다(더 천천히) */
    static final int GENTLE_DEFICIT_KCAL = 300;

    /**
     * 먹는 열량의 하한. 이 아래로는 권하지 않는다(기초대사량 아래로도 권하지 않는다 — InbodyPlanner).
     * - NHLBI(2013) ES1: 보통 여 1,200~1,500 · 남 1,500~1,800kcal 를 처방. 800kcal 미만은 의학적 감시가 필요한 초저열량식.
     * 성별을 모르면 높은 쪽(1,500)을 쓴다.
     */
    static final int MIN_KCAL_FEMALE = 1200;
    static final int MIN_KCAL_MALE = 1500;

    /** 위 지침의 비율: 하루 500kcal 줄이면 주 0.5kg → 하루 1,000kcal 당 주 1kg */
    static final double KCAL_DEFICIT_PER_WEEKLY_KG = 1000.0;

    /**
     * 단백질(체중 1kg 당 g).
     * - ISSN Position Stand: protein and exercise(J Int Soc Sports Nutr 2017;14:20): 운동하는 사람 대부분 1.4~2.0g/kg.
     * - Morton 등(Br J Sports Med 2018;52(6):376-384) 메타분석: 약 1.6g/kg 을 넘으면 근육 증가에 더 보탬이 되지 않는다.
     */
    static final double PROTEIN_G_PER_KG = 1.6;
    /** 단백질 하한: 2020 한국인 영양소 섭취기준 권장섭취량 0.91g/kg(J Nutr Health 2022;55(1):10-20) */
    static final double PROTEIN_MIN_G_PER_KG = 0.91;
    /**
     * 단백질 상한(열량 대비 %). 한국인 영양소 섭취기준의 일반인 범위는 7~20% 지만, 운동하는 사람 기준(1.6g/kg)과
     * 감량 중 근육 유지를 위해 25% 까지 허용한다 — 판단이다(사용자 결정 2027-01-02).
     * 근거: 위 국내 종설이 고단백식을 25~30% 로 정의, NHLBI(2013)가 25% 단백질 식사를 감량 연구에서 다룬다.
     */
    static final double PROTEIN_MAX_ENERGY_PERCENT = 25;

    /** 지방: 2020 한국인 영양소 섭취기준 15~30%. 25% 를 쓰되 탄수화물이 55% 아래로 내려가면 20% 까지 줄인다 */
    static final double FAT_ENERGY_PERCENT = 25;
    static final double FAT_MIN_ENERGY_PERCENT = 20;
    /** 탄수화물: 같은 기준 55~65%(J Nutr Health 2021;54(6):584-593). 남은 열량을 탄수화물로 둔다 */
    static final double CARB_MIN_ENERGY_PERCENT = 55;

    static final int KCAL_PER_G_PROTEIN = 4;
    static final int KCAL_PER_G_CARB = 4;
    static final int KCAL_PER_G_FAT = 9;

    /** 결과지의 기초대사량을 믿는 범위. 벗어나면 읽기 오류로 보고 추정한다 */
    static final double BMR_MIN_KCAL = 700;
    static final double BMR_MAX_KCAL = 3500;

    /**
     * 기초대사량이 결과지에 없을 때의 추정: Mifflin-St Jeor 공식(위 국내 종설에 실린 식).
     * 남 10×체중 + 6.25×키 − 5×나이 + 5, 여 … − 161. 체중 · 키 · 나이 · 성별이 모두 있어야 쓴다.
     */
    static double mifflinStJeor(double weightKg, double heightCm, int age, boolean female) {
        return 10 * weightKg + 6.25 * heightCm - 5 * age + (female ? -161 : 5);
    }

    // 넣지 않은 것(근거 없음):
    // - 증량할 때 더 먹을 열량: Slater 등(Front Nutr 2019;6:131) "필요한 구체적인 잉여 열량은 알려져 있지 않다". 줄이지 않는 것까지만 보장한다.
    // - 근육량 목표: 유지로만 둔다.
}
