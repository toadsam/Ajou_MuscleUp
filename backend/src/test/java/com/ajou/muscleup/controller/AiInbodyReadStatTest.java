package com.ajou.muscleup.controller;

import com.ajou.muscleup.entity.InbodyReadStat;
import com.ajou.muscleup.entity.User;
import com.ajou.muscleup.repository.InbodyReadStatRepository;
import com.ajou.muscleup.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.Map;
import java.util.function.ToLongFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 인바디 숫자 읽기 집계(#101): 상담을 시작할 때 화면이 보낸 칸 이름으로 횟수만 올린다.
 * AI 는 정해 둔 상담 답을 돌려주는 가짜 서버. 테스트가 끝나면 DB 를 되돌린다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AiInbodyReadStatTest {

    private static final ObjectMapper OM = new ObjectMapper();
    private static final HttpServer FAKE_OPENAI;

    static {
        try {
            String content = OM.writeValueAsString(Map.of("metrics", Map.of(), "consultation", "상담 글"));
            byte[] body = OM.writeValueAsBytes(Map.of("choices", List.of(Map.of("message", Map.of("content", content)))));
            FAKE_OPENAI = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            FAKE_OPENAI.createContext("/v1/chat/completions", exchange -> {
                exchange.getRequestBody().readAllBytes();
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            FAKE_OPENAI.start();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("openai.api.base", () -> "http://localhost:" + FAKE_OPENAI.getAddress().getPort());
        registry.add("openai.api.key", () -> "test-key");
        registry.add("app.ai.rate.per-minute", () -> "100");
    }

    @AfterAll
    static void stop() {
        FAKE_OPENAI.stop(0);
    }

    @Autowired MockMvc mvc;
    @Autowired InbodyReadStatRepository stats;
    @Autowired UserRepository users;

    /** 상담은 대화 기록을 남기므로 실제 계정이 있어야 한다 */
    @BeforeEach
    void signUp() {
        users.save(User.builder().name("read-stat").email("read-stat@test.local").password("x").role("ROLE_USER").nickname("read-stat").build());
    }

    private static RequestPostProcessor me() {
        return authentication(new UsernamePasswordAuthenticationToken("read-stat@test.local", null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
    }

    private void consult(String readFeedbackJson) throws Exception {
        String feedback = readFeedbackJson == null ? "" : ",\"readFeedback\":" + readFeedbackJson;
        mvc.perform(post("/api/ai/inbody/review-consult").with(me()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"metrics\":{\"weight_kg\":\"72.4\",\"skeletal_muscle_kg\":\"33.1\","
                                + "\"body_fat_percent\":\"18.2\",\"visceral_fat_level\":\"6\"}" + feedback + "}"))
                .andExpect(status().isOk());
    }

    private long count(String key, ToLongFunction<InbodyReadStat> column) {
        return column.applyAsLong(stats.findById(key).orElseThrow());
    }

    private long total(ToLongFunction<InbodyReadStat> column) {
        return stats.findAll().stream().mapToLong(column).sum();
    }

    @Test
    void migrationSeedsNineRows() {
        assertEquals(9, stats.count());
        assertEquals(0, total(InbodyReadStat::getReadCount) + total(InbodyReadStat::getCorrectedCount) + total(InbodyReadStat::getFilledCount));
    }

    @Test
    void countsReadCorrectedAndFilled() throws Exception {
        consult("{\"readKeys\":[\"weight_kg\",\"skeletal_muscle_kg\",\"body_fat_percent\"],"
                + "\"correctedKeys\":[\"body_fat_percent\"],\"filledKeys\":[\"visceral_fat_level\"]}");

        assertEquals(1, count("weight_kg", InbodyReadStat::getReadCount));
        assertEquals(1, count("body_fat_percent", InbodyReadStat::getReadCount));
        assertEquals(0, count("visceral_fat_level", InbodyReadStat::getReadCount));
        assertEquals(1, count("body_fat_percent", InbodyReadStat::getCorrectedCount));
        assertEquals(0, count("weight_kg", InbodyReadStat::getCorrectedCount));
        assertEquals(1, count("visceral_fat_level", InbodyReadStat::getFilledCount));
        assertEquals(3, total(InbodyReadStat::getReadCount));
        assertEquals(1, total(InbodyReadStat::getCorrectedCount));
        assertEquals(1, total(InbodyReadStat::getFilledCount));

        // 한 번 더 오면 또 오른다(같은 사진을 두 번 세지 않는 것은 화면이 맡는다)
        consult("{\"readKeys\":[\"weight_kg\"]}");
        assertEquals(2, count("weight_kg", InbodyReadStat::getReadCount));
    }

    @Test
    void noFeedbackCountsNothing() throws Exception {
        consult(null);
        consult("{}");
        consult("{\"readKeys\":null,\"correctedKeys\":[]}");
        assertEquals(0, total(InbodyReadStat::getReadCount) + total(InbodyReadStat::getCorrectedCount) + total(InbodyReadStat::getFilledCount));
    }

    @Test
    void ignoresUnknownDuplicateAndInconsistentKeys() throws Exception {
        consult("{\"readKeys\":[\"weight_kg\",\"weight_kg\",\"hacked_key\",null],"
                // bmi 는 읽은 칸이 아니라 고친 칸으로 인정하지 않고, weight_kg 는 읽은 칸이라 채운 칸으로 인정하지 않는다
                + "\"correctedKeys\":[\"bmi\",\"weight_kg\",\"weight_kg\"],\"filledKeys\":[\"weight_kg\",\"nope\",\"bmr_kcal\"]}");

        assertEquals(9, stats.count());
        assertEquals(1, count("weight_kg", InbodyReadStat::getReadCount));
        assertEquals(1, total(InbodyReadStat::getReadCount));
        assertEquals(1, count("weight_kg", InbodyReadStat::getCorrectedCount));
        assertEquals(1, total(InbodyReadStat::getCorrectedCount));
        assertEquals(1, count("bmr_kcal", InbodyReadStat::getFilledCount));
        assertEquals(1, total(InbodyReadStat::getFilledCount));
    }

    @Test
    void tooManyKeysIsRejectedBeforeAi() throws Exception {
        String ten = "[\"a\",\"b\",\"c\",\"d\",\"e\",\"f\",\"g\",\"h\",\"i\",\"j\"]";
        mvc.perform(post("/api/ai/inbody/review-consult").with(me()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"metrics\":{\"weight_kg\":\"72.4\"},\"readFeedback\":{\"readKeys\":" + ten + "}}"))
                .andExpect(status().isBadRequest());
        assertEquals(0, total(InbodyReadStat::getReadCount));
    }
}
