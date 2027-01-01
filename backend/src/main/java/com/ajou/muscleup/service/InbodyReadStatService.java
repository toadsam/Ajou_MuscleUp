package com.ajou.muscleup.service;

import com.ajou.muscleup.dto.ai.AiInbodyReviewRequest;
import com.ajou.muscleup.repository.InbodyReadStatRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 인바디 숫자 읽기 집계(#101): 사용자가 숫자를 확정했을 때, AI 가 읽은 칸 · 고친 칸 · 직접 채운 칸의 횟수를 1씩 올린다.
 * 화면이 보낸 이름 목록은 그대로 믿지 않고 거른다. 값 · 사용자는 받지도 남기지도 않는다.
 */
@Service
@RequiredArgsConstructor
public class InbodyReadStatService {

    private final InbodyReadStatRepository stats;

    @Transactional
    public void record(AiInbodyReviewRequest.ReadFeedback feedback) {
        if (feedback == null) {
            return;
        }
        Set<String> read = known(feedback.getReadKeys());
        // 고친 칸은 AI 가 읽은 칸 안에서만, 채운 칸은 AI 가 읽지 못한 칸 안에서만 인정한다
        Set<String> corrected = known(feedback.getCorrectedKeys());
        corrected.retainAll(read);
        Set<String> filled = known(feedback.getFilledKeys());
        filled.removeAll(read);

        if (!read.isEmpty()) {
            stats.addRead(read);
        }
        if (!corrected.isEmpty()) {
            stats.addCorrected(corrected);
        }
        if (!filled.isEmpty()) {
            stats.addFilled(filled);
        }
    }

    /** 아는 칸 이름 9개만, 겹치지 않게 */
    private static Set<String> known(List<String> keys) {
        Set<String> result = new LinkedHashSet<>();
        if (keys != null) {
            for (String key : keys) {
                if (key != null && AiService.INBODY_METRIC_KEYS.contains(key)) {
                    result.add(key);
                }
            }
        }
        return result;
    }
}
