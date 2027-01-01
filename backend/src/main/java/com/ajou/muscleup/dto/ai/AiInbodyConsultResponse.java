package com.ajou.muscleup.dto.ai;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;
import java.util.Map;

@Getter
@AllArgsConstructor
public class AiInbodyConsultResponse {
    private String consultation;
    private Map<String, String> metrics;
    private Map<String, String> targets;
    private Map<String, String> dailyNutrition;
    private Map<String, String> structuredReport;
    private List<Map<String, String>> weeklyCheckpoints;
    private String goalSource;
    private int confidence;
    private boolean reviewRequired;
    private List<String> warnings;
    private String sourceType;
    /** 서버가 숫자로 내린 판단(#102). 화면의 칸별 구간 · 몸 유형 · 먼저 할 일은 여기서 온다 */
    private InbodyAssessmentResponse assessment;
}
