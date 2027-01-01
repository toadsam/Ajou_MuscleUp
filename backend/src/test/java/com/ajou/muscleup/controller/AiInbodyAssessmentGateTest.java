package com.ajou.muscleup.controller;

import com.ajou.muscleup.entity.User;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 상담 전에 서버 판단 규칙을 먼저 돌린다(#102): 응답에 판단이 실리고,
 * 미성년이거나 숫자가 서로 맞지 않으면 AI 를 부르지 않는다(하루 한도도 쓰지 않는다).
 * AI 는 불린 횟수를 세는 가짜 서버.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AiInbodyAssessmentGateTest {

    private static final ObjectMapper OM = new ObjectMapper();
    private static final AtomicInteger AI_CALLS = new AtomicInteger();
    private static final HttpServer FAKE_OPENAI;

    static {
        try {
            String content = OM.writeValueAsString(Map.of("metrics", Map.of(), "consultation", "상담 글"));
            byte[] body = OM.writeValueAsBytes(Map.of("choices", List.of(Map.of("message", Map.of("content", content)))));
            FAKE_OPENAI = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            FAKE_OPENAI.createContext("/v1/chat/completions", exchange -> {
                AI_CALLS.incrementAndGet();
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
        // 분당 2번 — 거절된 요청이 한도를 쓰지 않는 것을 보려고 작게 잡는다
        registry.add("app.ai.rate.per-minute", () -> "2");
    }

    @AfterAll
    static void stop() {
        FAKE_OPENAI.stop(0);
    }

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;

    private String email;

    @BeforeEach
    void signUp() {
        // 분당 한도가 이메일별이라 테스트마다 다른 계정을 쓴다
        email = "gate-" + System.nanoTime() + "@test.local";
        users.save(User.builder().name("gate").email(email).password("x").role("ROLE_USER").nickname("gate").build());
        AI_CALLS.set(0);
    }

    private RequestPostProcessor me() {
        return authentication(new UsernamePasswordAuthenticationToken(email, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
    }

    private ResultActions consult(String metricsJson, String rest) throws Exception {
        return mvc.perform(post("/api/ai/inbody/review-consult").with(me()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"metrics\":" + metricsJson + rest + "}"));
    }

    /** 샘플 1번(마른 비만형 남성)의 숫자 */
    private static final String SKINNY_FAT = "{\"weight_kg\":\"67.8\",\"skeletal_muscle_kg\":\"27.4\",\"body_fat_kg\":\"15.9\","
            + "\"body_fat_percent\":\"23.5\",\"bmi\":\"22.1\",\"visceral_fat_level\":\"8\"}";

    @Test
    void consultResponseCarriesAssessment() throws Exception {
        consult(SKINNY_FAT, ",\"gender\":\"MALE\",\"age\":25,\"heightCm\":175")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.consultation").value("상담 글"))
                .andExpect(jsonPath("$.assessment.status").value("ASSESSED"))
                .andExpect(jsonPath("$.assessment.bodyType.code").value("SKINNY_FAT"))
                .andExpect(jsonPath("$.assessment.bodyType.label").value(containsString("마른 비만")))
                .andExpect(jsonPath("$.assessment.bands.body_fat_percent").value("MID"))
                .andExpect(jsonPath("$.assessment.bands.skeletal_muscle_kg").value("MID"))
                .andExpect(jsonPath("$.assessment.bands.bmi").value("GOOD"))
                .andExpect(jsonPath("$.assessment.bands.visceral_fat_level").value("GOOD"))
                .andExpect(jsonPath("$.assessment.bmiZone").value("NORMAL"))
                .andExpect(jsonPath("$.assessment.priorities", hasSize(3)))
                .andExpect(jsonPath("$.assessment.priorities[0].code").value("STRENGTH_ROUTINE"))
                .andExpect(jsonPath("$.assessment.priorities[0].label").value("근력운동 루틴 고정"))
                .andExpect(jsonPath("$.assessment.warnings", hasSize(0)))
                .andExpect(jsonPath("$.assessment.fatLossAdvised").value(false));
        assertEquals(1, AI_CALLS.get());
    }

    @Test
    void underweightIsConsultedButNeverAdvisedToLoseFat() throws Exception {
        consult("{\"weight_kg\":\"59.4\",\"skeletal_muscle_kg\":\"26.1\",\"body_fat_percent\":\"10.9\",\"bmi\":\"18.1\",\"visceral_fat_level\":\"3\"}",
                ",\"gender\":\"MALE\",\"age\":21,\"heightCm\":181")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assessment.bodyType.code").value("UNDERWEIGHT"))
                .andExpect(jsonPath("$.assessment.fatLossAdvised").value(false))
                .andExpect(jsonPath("$.assessment.warnings[0].code").value("UNDERWEIGHT_NO_LOSS"));
    }

    @Test
    void inconsistentNumbersAreSentBackWithoutCallingAi() throws Exception {
        // 골격근량이 체중보다 크다 — 세 번 보내도 AI 는 불리지 않고, 분당 한도(2번)도 쓰지 않는다
        String wrong = "{\"weight_kg\":\"60\",\"skeletal_muscle_kg\":\"65\",\"body_fat_percent\":\"20\",\"visceral_fat_level\":\"5\"}";
        for (int i = 0; i < 3; i++) {
            consult(wrong, "")
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.message").value(containsString("골격근량이 체중보다 커요")));
        }
        assertEquals(0, AI_CALLS.get());

        // 고쳐서 보내면 상담이 된다
        consult(wrong.replace("65", "28"), "").andExpect(status().isOk());
        assertEquals(1, AI_CALLS.get());
    }

    @Test
    void mismatchMessagesFitWhatTheScreenShows() throws Exception {
        // 세 가지가 한꺼번에 어긋나도 화면이 그대로 보여 주는 길이(120자) 안이다
        String body = consult("{\"weight_kg\":\"60\",\"skeletal_muscle_kg\":\"65\",\"body_fat_kg\":\"30\",\"body_fat_percent\":\"20\",\"bmi\":\"35\"}",
                ",\"heightCm\":175")
                .andExpect(status().isUnprocessableEntity())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        String message = OM.readTree(body).path("message").asText();
        assertEquals(true, message.length() <= 120, message);
        assertEquals(true, message.contains("다시 확인"), message);
    }

    @Test
    void minorIsNotConsulted() throws Exception {
        for (int i = 0; i < 3; i++) {
            consult(SKINNY_FAT, ",\"gender\":\"MALE\",\"age\":17,\"heightCm\":175")
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.message").value(containsString("만 19세 미만")));
        }
        assertEquals(0, AI_CALLS.get());
        consult(SKINNY_FAT, ",\"gender\":\"MALE\",\"age\":19,\"heightCm\":175").andExpect(status().isOk());
    }

    @Test
    void fileConsultAlsoRefusesMinorsBeforeAi() throws Exception {
        mvc.perform(multipart("/api/ai/inbody/consult")
                        .file(new org.springframework.mock.web.MockMultipartFile("file", "a.png", "image/png", new byte[]{1, 2, 3}))
                        .param("age", "15").with(me()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(containsString("만 19세 미만")));
        assertEquals(0, AI_CALLS.get());
    }
}
