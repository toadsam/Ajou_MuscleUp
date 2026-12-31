package com.ajou.muscleup.dto.ai;

import java.util.List;
import java.util.Map;

/** AiService 가 결과지에서 읽어 온 것: 숫자 9개 · 칸마다 확신 정도 · 범위를 벗어나 비운 칸의 경고. */
public record InbodyExtraction(
        Map<String, String> metrics,
        Map<String, InbodyReadConfidence> confidence,
        List<String> warnings
) {}
