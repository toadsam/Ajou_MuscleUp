package com.ajou.muscleup.service.inbody;

/**
 * 인바디 판단의 경계값("몇 % 부터 높은 편인가") 모음.
 *
 * <b>임시 값이다.</b> 화면(frontend/src/lib/inbodyVerdict.ts)이 쓰던 값을 그대로 옮겼고 출처가 없다.
 * 근거 있는 표가 나오면(#103) 이 파일만 바꾼다. 값을 바꾸면 InbodyAssessorTest 의 경계값 표도 같이 고친다.
 */
final class InbodyThresholds {

    private InbodyThresholds() {
    }

    /** 체지방률(%): good 이하면 좋음, caution 이하면 보통, 넘으면 다음 목표 */
    record BodyFat(double good, double caution) {
    }

    /** BMI: normalLow 미만 저체중, normalHigh 미만 정상, cautionHigh 미만 과체중, 그 이상 높음 */
    record Bmi(double normalLow, double normalHigh, double cautionHigh) {
    }

    /** 내장지방 레벨: stableMax 이하면 좋음, cautionMax 이하면 보통 */
    record Visceral(double stableMax, double cautionMax) {
    }

    /** 골격근지수(골격근량 ÷ 키²): low 미만이면 다음 목표, good 미만이면 보통 */
    record Muscle(double low, double good) {
    }

    /** 성별 · 나이를 모를 때 쓰는 체지방률 기준(미만 비교) */
    static final double GENERIC_FAT_GOOD_BELOW = 20;
    static final double GENERIC_FAT_MID_BELOW = 28;
    /** 성별 · 나이를 모를 때 쓰는 내장지방 기준 */
    static final Visceral GENERIC_VISCERAL = new Visceral(9, 12);
    /** 키를 모를 때는 골격근량(kg) 자체로 본다 */
    static final double MUSCLE_KG_WATCH_BELOW = 18;
    static final double MUSCLE_KG_MID_BELOW = 24;

    static BodyFat bodyFat(boolean female, int age) {
        double good = female ? 28 : 20;
        double caution = female ? 33 : 25;
        if (age >= 60) {
            good += 2;
            caution += 2;
        } else if (age >= 40) {
            good += 1;
            caution += 1;
        }
        return new BodyFat(good, caution);
    }

    static Bmi bmi(int age) {
        return age >= 60 ? new Bmi(18.5, 24, 26) : new Bmi(18.5, 23, 25);
    }

    static Visceral visceral(boolean female, int age) {
        double stableMax = female ? 8 : 9;
        double cautionMax = female ? 11 : 12;
        if (age >= 60) {
            stableMax += 1;
            cautionMax += 1;
        }
        return new Visceral(stableMax, cautionMax);
    }

    static Muscle muscle(boolean female, int age) {
        if (female) {
            return age >= 60 ? new Muscle(6.0, 7.1) : new Muscle(6.4, 7.6);
        }
        return age >= 60 ? new Muscle(7.3, 8.6) : new Muscle(7.8, 9.2);
    }
}
