package com.ajou.muscleup.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 인바디 결과지에서 숫자만 읽는 API(#100). OpenAI 는 부르지 않는다 — 정해 둔 답을 돌려주는 가짜 서버를 상대로 본다.
 * 한도는 사람마다 세므로 테스트마다 다른 이메일을 쓴다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AiInbodyExtractTest {

    private static final ObjectMapper OM = new ObjectMapper();
    private static final HttpServer FAKE_OPENAI;
    /** 가짜 AI 가 다음에 돌려줄 답(content 안에 들어갈 JSON) */
    private static volatile String nextAnswer;
    /** 가짜 AI 가 마지막으로 받은 요청 본문 */
    private static volatile String lastRequest;

    static {
        try {
            FAKE_OPENAI = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            FAKE_OPENAI.createContext("/v1/chat/completions", exchange -> {
                lastRequest = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                byte[] body = OM.writeValueAsBytes(Map.of("choices", List.of(Map.of("message", Map.of("content", nextAnswer)))));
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
        registry.add("app.ai.rate.per-minute", () -> "3");
    }

    @AfterAll
    static void stop() {
        FAKE_OPENAI.stop(0);
    }

    @Autowired MockMvc mvc;

    @BeforeEach
    void reset() {
        lastRequest = null;
        nextAnswer = answer(Map.of(), Map.of());
    }

    private static RequestPostProcessor as(String email) {
        return authentication(new UsernamePasswordAuthenticationToken(email, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
    }

    private static MockMultipartFile photo() {
        return new MockMultipartFile("file", "inbody.jpg", "image/jpeg", new byte[]{1, 2, 3});
    }

    /** 9칸을 다 읽은 답에서 몇 칸만 바꿔 만든다 */
    private static String answer(Map<String, String> metricOverrides, Map<String, String> confidenceOverrides) {
        Map<String, String> metrics = new java.util.LinkedHashMap<>(Map.of(
                "height_cm", "175.0", "weight_kg", "72.4", "skeletal_muscle_kg", "33.1", "body_fat_kg", "13.2",
                "body_fat_percent", "18.2", "bmi", "23.6", "bmr_kcal", "1648", "visceral_fat_level", "6", "inbody_score", "78"));
        metrics.putAll(metricOverrides);
        Map<String, String> confidence = new java.util.LinkedHashMap<>();
        metrics.keySet().forEach(key -> confidence.put(key, "high"));
        confidence.putAll(confidenceOverrides);
        try {
            return OM.writeValueAsString(Map.of("metrics", metrics, "confidence", confidence));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void readsNineNumbersAndNoConsultation() throws Exception {
        mvc.perform(multipart("/api/ai/inbody/extract").file(photo()).with(as("extract-all@test.local")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.metrics.length()").value(9))
                .andExpect(jsonPath("$.metrics.weight_kg").value("72.4"))
                .andExpect(jsonPath("$.metrics.bmr_kcal").value("1648"))
                .andExpect(jsonPath("$.confidence.weight_kg").value("high"))
                .andExpect(jsonPath("$.missingCore", empty()))
                .andExpect(jsonPath("$.sourceType").value("image"))
                .andExpect(jsonPath("$.warnings", empty()))
                .andExpect(jsonPath("$.consultation").doesNotExist())
                .andExpect(jsonPath("$.targets").doesNotExist());
    }

    @Test
    void asksAiOnlyToRead() throws Exception {
        mvc.perform(multipart("/api/ai/inbody/extract").file(photo()).with(as("extract-prompt@test.local")))
                .andExpect(status().isOk());

        JsonNode sent = OM.readTree(lastRequest);
        assertEquals("inbody_extract_result", sent.path("response_format").path("json_schema").path("name").asText());
        JsonNode schemaProps = sent.path("response_format").path("json_schema").path("schema").path("properties");
        assertEquals(List.of("metrics", "confidence"), OM.convertValue(OM.valueToTree(schemaProps.fieldNames()), List.class));
        String prompts = sent.path("messages").toString();
        assertTrue(prompts.contains("Never estimate"), prompts);
        assertFalse(prompts.toLowerCase().contains("coach"), "읽기 요청에 코칭 지시가 섞였다");
        assertTrue(prompts.contains("data:image/jpeg;base64,AQID"), "그림이 실리지 않았다");
    }

    @Test
    void unreadCoreIsEmptyAndListed() throws Exception {
        nextAnswer = answer(Map.of("body_fat_percent", ""), Map.of("body_fat_percent", "none", "skeletal_muscle_kg", "low"));
        mvc.perform(multipart("/api/ai/inbody/extract").file(photo()).with(as("extract-missing@test.local")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.metrics.body_fat_percent").value(""))
                .andExpect(jsonPath("$.confidence.body_fat_percent").value("none"))
                .andExpect(jsonPath("$.confidence.skeletal_muscle_kg").value("low"))
                .andExpect(jsonPath("$.missingCore", contains("body_fat_percent")));
    }

    @Test
    void outOfRangeNumberIsDropped() throws Exception {
        nextAnswer = answer(Map.of("weight_kg", "720"), Map.of());
        mvc.perform(multipart("/api/ai/inbody/extract").file(photo()).with(as("extract-range@test.local")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.metrics.weight_kg").value(""))
                .andExpect(jsonPath("$.confidence.weight_kg").value("none"))
                .andExpect(jsonPath("$.missingCore", contains("weight_kg")))
                .andExpect(jsonPath("$.warnings", hasItem(containsString("weight_kg"))));
    }

    @Test
    void emptyValueIsNeverConfident() throws Exception {
        // AI 가 빈 칸에 high 라고 해도, 값이 있는데 none 이라고 해도 서버가 맞춘다
        nextAnswer = answer(Map.of("bmi", ""), Map.of("bmi", "high", "inbody_score", "none"));
        mvc.perform(multipart("/api/ai/inbody/extract").file(photo()).with(as("extract-conf@test.local")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confidence.bmi").value("none"))
                .andExpect(jsonPath("$.metrics.inbody_score").value("78"))
                .andExpect(jsonPath("$.confidence.inbody_score").value("low"));
    }

    @Test
    void doesNotFillByCalculation() throws Exception {
        // 체중 · 체지방률이 있어도 체지방량을 계산해 넣지 않는다 — 원본과 대조할 값이라서
        nextAnswer = answer(Map.of("body_fat_kg", "", "bmi", ""), Map.of());
        mvc.perform(multipart("/api/ai/inbody/extract").file(photo()).with(as("extract-derive@test.local")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.metrics.body_fat_kg").value(""))
                .andExpect(jsonPath("$.metrics.bmi").value(""))
                .andExpect(jsonPath("$.missingCore", empty()));
    }

    @Test
    void multiPagePdfReadsFirstPageWithNotice() throws Exception {
        byte[] pdf;
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.addPage(new PDPage());
            doc.addPage(new PDPage());
            doc.save(out);
            pdf = out.toByteArray();
        }
        mvc.perform(multipart("/api/ai/inbody/extract")
                        .file(new MockMultipartFile("file", "inbody.pdf", "application/pdf", pdf)).with(as("extract-pdf@test.local")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sourceType").value("pdf"))
                .andExpect(jsonPath("$.warnings", hasItem(containsString("첫 장만"))));
    }

    @Test
    void rejectedFilesDoNotUseQuota() throws Exception {
        String me = "extract-quota@test.local";
        MockMultipartFile emptyFile = new MockMultipartFile("file", "inbody.jpg", "image/jpeg", new byte[0]);
        MockMultipartFile textFile = new MockMultipartFile("file", "note.txt", "text/plain", new byte[]{1});
        for (int i = 0; i < 3; i++) {
            mvc.perform(multipart("/api/ai/inbody/extract").file(emptyFile).with(as(me))).andExpect(status().isBadRequest());
            mvc.perform(multipart("/api/ai/inbody/extract").file(textFile).with(as(me))).andExpect(status().isBadRequest());
            // 예전 API 도 같은 순서다
            mvc.perform(multipart("/api/ai/inbody/consult").file(emptyFile).with(as(me))).andExpect(status().isBadRequest());
        }
        assertNull(lastRequest, "거절된 파일로 AI 를 불렀다");

        // 1분 3회 한도가 그대로 남아 있다: 세 번 되고 네 번째에 막힌다
        for (int i = 0; i < 3; i++) {
            mvc.perform(multipart("/api/ai/inbody/extract").file(photo()).with(as(me))).andExpect(status().isOk());
        }
        mvc.perform(multipart("/api/ai/inbody/extract").file(photo()).with(as(me))).andExpect(status().isTooManyRequests());
    }

    @Test
    void needsLogin() throws Exception {
        mvc.perform(multipart("/api/ai/inbody/extract").file(photo())).andExpect(status().is4xxClientError());
        assertNull(lastRequest);
    }
}
