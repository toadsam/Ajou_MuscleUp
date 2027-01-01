// 인바디 숫자 칸의 이름 — 서버(AiService.INBODY_METRIC_KEYS · CORE_METRIC_KEYS)와 같은 값

/** 서버가 알려 주는 "얼마나 또렷하게 읽었나" */
export type ReadConfidence = "high" | "low" | "none";

/** 이 4칸이 다 있어야 상담을 시작할 수 있다 */
export const INBODY_CORE_KEYS = ["weight_kg", "skeletal_muscle_kg", "body_fat_percent", "visceral_fat_level"] as const;

export const INBODY_OTHER_KEYS = ["height_cm", "body_fat_kg", "bmi", "bmr_kcal", "inbody_score"] as const;
