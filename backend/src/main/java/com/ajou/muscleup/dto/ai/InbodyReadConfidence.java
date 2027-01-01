package com.ajou.muscleup.dto.ai;

import com.fasterxml.jackson.annotation.JsonValue;

/** 인바디 숫자 한 칸을 얼마나 또렷하게 읽었는지. 응답에는 소문자(high · low · none)로 나간다. */
public enum InbodyReadConfidence {
    HIGH, LOW, NONE;

    @JsonValue
    public String json() {
        return name().toLowerCase();
    }
}
