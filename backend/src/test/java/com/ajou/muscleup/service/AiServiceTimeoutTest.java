package com.ajou.muscleup.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.net.ServerSocket;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/** OpenAI 가 답하지 않을 때 정해진 시간 뒤에 끊는지(#99). 연결만 받고 답하지 않는 가짜 서버를 상대로 본다. */
class AiServiceTimeoutTest {

    @Test
    @Timeout(20)
    void givesUpWhenServerNeverAnswers() throws Exception {
        try (ServerSocket silent = new ServerSocket(0)) {
            AiService ai = new AiService(new ObjectMapper());
            ReflectionTestUtils.setField(ai, "openAiKeyProp", "test-key");
            ReflectionTestUtils.setField(ai, "openAiBase", "http://localhost:" + silent.getLocalPort());
            ReflectionTestUtils.setField(ai, "textModel", "test");
            ReflectionTestUtils.setField(ai, "textTimeout", Duration.ofSeconds(1));

            long start = System.nanoTime();
            ResponseStatusException e = assertThrows(ResponseStatusException.class,
                    () -> ai.requestCompletion("s", "u"));
            long ms = (System.nanoTime() - start) / 1_000_000;

            assertEquals(HttpStatus.GATEWAY_TIMEOUT, e.getStatusCode());
            assertTrue(ms >= 900 && ms < 5000, "1초 제한인데 " + ms + "ms 걸렸다");
            assertTrue(e.getReason().contains("늦어지고"), e.getReason());
        }
    }
}
