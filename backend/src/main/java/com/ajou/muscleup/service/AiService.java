package com.ajou.muscleup.service;

import com.ajou.muscleup.dto.ai.InbodyExtraction;
import com.ajou.muscleup.dto.ai.InbodyReadConfidence;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class AiService {
    private static final Logger log = LoggerFactory.getLogger(AiService.class);
    private static final Pattern NUMBER_PATTERN = Pattern.compile("-?\\d+(?:[.,]\\d+)?");
    /** 인바디 결과지에서 읽는 숫자 9개. 응답은 항상 이 9칸을 다 채운다(못 읽으면 빈 글자). */
    public static final List<String> INBODY_METRIC_KEYS = List.of(
            "height_cm", "weight_kg", "skeletal_muscle_kg", "body_fat_kg",
            "body_fat_percent", "bmi", "bmr_kcal", "visceral_fat_level", "inbody_score"
    );
    public static final List<String> CORE_METRIC_KEYS = List.of(
            "weight_kg", "skeletal_muscle_kg", "body_fat_percent", "visceral_fat_level"
    );
    private static final List<String> STRUCTURED_REPORT_KEYS = List.of(
            "overall", "diagnosis", "priority_order", "issues", "exercise_plan",
            "nutrition_plan", "lifestyle_plan", "risk_signals", "misconceptions", "donts"
    );

    private final ObjectMapper objectMapper;

    @Autowired
    public AiService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Value("${openai.api.key:}")
    private String openAiKeyProp;

    @Value("${openai.api.base:https://api.openai.com}")
    private String openAiBase;

    @Value("${openai.model.text:gpt-4o-mini}")
    private String textModel;

    @Value("${openai.model.vision:gpt-4.1-mini}")
    private String visionModel;

    @Value("${openai.timeout.text:30s}")
    private Duration textTimeout;

    @Value("${openai.timeout.vision:60s}")
    private Duration visionTimeout;

    /** 하나를 같이 쓴다(연결 재사용). 연결은 5초 안에 안 되면 포기. */
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public String requestCompletion(String systemPrompt, String userPrompt) {
        String key = resolveApiKey();
        try {
            ObjectNode root = objectMapper.createObjectNode();
            root.put("model", textModel);

            ArrayNode messages = objectMapper.createArrayNode();
            messages.add(objectMapper.createObjectNode()
                    .put("role", "system")
                    .put("content", systemPrompt));
            messages.add(objectMapper.createObjectNode()
                    .put("role", "user")
                    .put("content", userPrompt));

            root.set("messages", messages);
            root.put("temperature", 0.4);

            return sanitizeMarkdown(callOpenAi(key, root, textTimeout));
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI 호출 중 오류가 났어요. 잠시 후 다시 시도해 주세요.", e);
        }
    }

    public Map<String, Object> requestInbodyConsultation(
            byte[] imageBytes,
            String mediaType,
            String goal,
            String notes,
            String goalIntensity,
            String gender,
            Integer age,
            Integer heightCm
    ) {
        String key = resolveApiKey();
        try {
            String imageBase64 = Base64.getEncoder().encodeToString(imageBytes);
            Map<String, Object> first = requestInbodyConsultationInternal(
                    key, imageBase64, mediaType, goal, notes, goalIntensity, gender, age, heightCm, false
            );
            int firstScore = qualityScore(first);
            if (firstScore >= 72) {
                return first;
            }

            Map<String, Object> retry = requestInbodyConsultationInternal(
                    key, imageBase64, mediaType, goal, notes, goalIntensity, gender, age, heightCm, true
            );
            int retryScore = qualityScore(retry);
            if (retryScore > firstScore) {
                @SuppressWarnings("unchecked")
                List<String> warnings = (List<String>) retry.getOrDefault("warnings", new ArrayList<String>());
                warnings.add("초기 추출 정확도가 낮아 재분석한 결과를 사용했습니다.");
                retry.put("warnings", dedupeWarnings(warnings));
                return retry;
            }
            return first;
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "인바디 분석 중 오류가 났어요. 잠시 후 다시 시도해 주세요.", e);
        }
    }

    /**
     * 인바디 결과지 그림에서 숫자 9개만 읽는다. 목표 · 상담 글은 쓰지 않는다(#100).
     * 못 읽은 칸은 빈 글자, 확신 정도는 NONE. 계산으로 빈 칸을 채우지 않는다 — 사용자가 원본과 대조할 값이라서.
     */
    public InbodyExtraction requestInbodyExtraction(byte[] imageBytes, String mediaType) {
        String key = resolveApiKey();
        try {
            ObjectNode root = objectMapper.createObjectNode();
            root.put("model", visionModel);
            root.put("temperature", 0.1);

            ArrayNode userContent = objectMapper.createArrayNode();
            userContent.add(objectMapper.createObjectNode()
                    .put("type", "text")
                    .put("text", buildInbodyExtractPrompt()));
            userContent.add(objectMapper.createObjectNode()
                    .put("type", "image_url")
                    .set("image_url", objectMapper.createObjectNode()
                            .put("url", "data:" + mediaType + ";base64," + Base64.getEncoder().encodeToString(imageBytes))));

            ArrayNode messages = objectMapper.createArrayNode();
            messages.add(objectMapper.createObjectNode()
                    .put("role", "system")
                    .put("content", "You transcribe numbers from InBody body-composition result sheets. "
                            + "You only copy what is printed. You never estimate, calculate, or give advice. "
                            + "Return only JSON that matches the schema."));
            messages.add(objectMapper.createObjectNode()
                    .put("role", "user")
                    .set("content", userContent));
            root.set("messages", messages);
            root.set("response_format", buildInbodyExtractSchemaFormat());

            JsonNode node = objectMapper.readTree(stripCodeFence(callOpenAi(key, root, visionTimeout)));

            Map<String, String> metrics = new LinkedHashMap<>();
            for (String metricKey : INBODY_METRIC_KEYS) {
                metrics.put(metricKey, node.path("metrics").path(metricKey).asText(""));
            }
            List<String> warnings = new ArrayList<>();
            normalizeMetrics(metrics, warnings);

            // 값이 비었으면 AI 가 뭐라고 했든 NONE. 값이 있는데 high 가 아니면 LOW 로 본다.
            Map<String, InbodyReadConfidence> confidence = new LinkedHashMap<>();
            for (String metricKey : INBODY_METRIC_KEYS) {
                if (metrics.get(metricKey).isBlank()) {
                    confidence.put(metricKey, InbodyReadConfidence.NONE);
                } else {
                    boolean high = "high".equalsIgnoreCase(node.path("confidence").path(metricKey).asText(""));
                    confidence.put(metricKey, high ? InbodyReadConfidence.HIGH : InbodyReadConfidence.LOW);
                }
            }
            return new InbodyExtraction(metrics, confidence, warnings);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "인바디 사진을 읽는 중 오류가 났어요. 잠시 후 다시 시도해 주세요.", e);
        }
    }

    private String buildInbodyExtractPrompt() {
        return "Copy these 9 values from the InBody result sheet image.\n"
                + "- height_cm, weight_kg, skeletal_muscle_kg, body_fat_kg, body_fat_percent, bmi, bmr_kcal, visceral_fat_level, inbody_score\n"
                + "Rules:\n"
                + "- Digits and decimal point only. No units, no ranges, no text.\n"
                + "- Copy the measured value, not the standard range or target printed next to it.\n"
                + "- If a value is not on the sheet, is cut off, or is too blurry to read, return an empty string and confidence \"none\".\n"
                + "- If you can read it but a digit or the decimal point is uncertain, return your reading and confidence \"low\".\n"
                + "- Use confidence \"high\" only when every digit is clearly legible.\n"
                + "- Never estimate. Never calculate one value from others.\n"
                + "- No advice, no explanation.";
    }

    private ObjectNode buildInbodyExtractSchemaFormat() {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("type", "json_schema");
        ObjectNode jsonSchema = root.putObject("json_schema");
        jsonSchema.put("name", "inbody_extract_result");
        jsonSchema.put("strict", true);

        ObjectNode schema = jsonSchema.putObject("schema");
        schema.put("type", "object");
        ObjectNode properties = schema.putObject("properties");
        properties.set("metrics", buildStringMapSchema(INBODY_METRIC_KEYS));

        ObjectNode confidence = buildStringMapSchema(INBODY_METRIC_KEYS);
        for (String metricKey : INBODY_METRIC_KEYS) {
            ((ObjectNode) confidence.path("properties").path(metricKey)).putArray("enum").add("high").add("low").add("none");
        }
        properties.set("confidence", confidence);

        schema.putArray("required").add("metrics").add("confidence");
        schema.put("additionalProperties", false);
        return root;
    }

    public Map<String, Object> requestInbodyConsultationFromMetrics(
            Map<String, String> metrics,
            String goal,
            String notes,
            String goalIntensity,
            String gender,
            Integer age,
            Integer heightCm
    ) {
        String key = resolveApiKey();
        try {
            ObjectNode root = objectMapper.createObjectNode();
            root.put("model", textModel);
            root.put("temperature", 0.2);

            ArrayNode messages = objectMapper.createArrayNode();
            messages.add(objectMapper.createObjectNode()
                    .put("role", "system")
                    .put("content", buildInbodySystemPrompt()));

            String metricJson = objectMapper.writeValueAsString(metrics == null ? Map.of() : metrics);
            String prompt = "Build inbody coaching from confirmed metrics.\n" +
                    "Use this metrics JSON exactly as trusted user-confirmed values: " + metricJson + "\n" +
                    "If some fields are missing, infer cautiously and add warnings.\n" +
                    "Personal context:\n" +
                    "- Gender: " + nz(gender) + "\n" +
                    "- Age: " + (age == null ? "-" : age) + "\n" +
                    "- Height(cm): " + (heightCm == null ? "-" : heightCm) + "\n" +
                    "Consultation requirements:\n" +
                    buildInbodyConsultationRequirements() +
                    "Goal intensity: " + nz(goalIntensity) + "\n" +
                    "User goal: " + nz(goal) + "\n" +
                    "User notes: " + nz(notes) + "\n" +
                    "Return only valid JSON with the same schema as requested.";
            messages.add(objectMapper.createObjectNode()
                    .put("role", "user")
                    .put("content", prompt));
            root.set("messages", messages);
            root.set("response_format", buildInbodyJsonSchemaFormat());

            return parseInbodyJson(callOpenAi(key, root, textTimeout));
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "인바디 분석 중 오류가 났어요. 잠시 후 다시 시도해 주세요.", e);
        }
    }

    /** OpenAI 에 보내고 답 글만 꺼낸다. 정해진 시간 안에 답이 없으면 504. */
    private String callOpenAi(String key, ObjectNode root, Duration timeout) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(openAiBase + "/v1/chat/completions"))
                .header("Authorization", "Bearer " + key)
                .header("Content-Type", "application/json")
                .timeout(timeout)
                .POST(HttpRequest.BodyPublishers.ofString(root.toString(), StandardCharsets.UTF_8))
                .build();

        HttpResponse<String> resp;
        try {
            resp = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpTimeoutException e) {
            throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT,
                    "AI 응답이 늦어지고 있어요. 잠시 후 다시 시도해 주세요.");
        }

        if (resp.statusCode() >= 300) {
            log.warn("OpenAI 응답 실패: status={}", resp.statusCode());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI 가 답하지 못했어요. 잠시 후 다시 시도해 주세요.");
        }
        String content = objectMapper.readTree(resp.body())
                .path("choices").path(0).path("message").path("content").asText("");
        if (content.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI 가 빈 답을 보냈어요. 다시 시도해 주세요.");
        }
        return content;
    }

    private String resolveApiKey() {
        String key = (openAiKeyProp != null && !openAiKeyProp.isBlank()) ? openAiKeyProp : System.getenv("OPENAI_API_KEY");
        if (key == null || key.isBlank()) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "AI 기능이 아직 준비되지 않았어요.");
        }
        return key;
    }

    private String sanitizeMarkdown(String content) {
        String cleaned = content;
        cleaned = cleaned.replace("**", "");
        cleaned = cleaned.replace("__", "");
        cleaned = cleaned.replace("```", "");
        cleaned = cleaned.replaceAll("(?m)^\\s*#+\\s*", "");
        return cleaned.trim();
    }

    private Map<String, Object> parseInbodyJson(String rawContent) throws Exception {
        String normalized = stripCodeFence(rawContent);
        JsonNode node = objectMapper.readTree(normalized);

        JsonNode metricsNode = node.path("metrics");
        Map<String, String> metrics = new LinkedHashMap<>();
        metrics.put("height_cm", metricsNode.path("height_cm").asText(""));
        metrics.put("weight_kg", metricsNode.path("weight_kg").asText(""));
        metrics.put("skeletal_muscle_kg", metricsNode.path("skeletal_muscle_kg").asText(""));
        metrics.put("body_fat_kg", metricsNode.path("body_fat_kg").asText(""));
        metrics.put("body_fat_percent", metricsNode.path("body_fat_percent").asText(""));
        metrics.put("bmi", metricsNode.path("bmi").asText(""));
        metrics.put("bmr_kcal", metricsNode.path("bmr_kcal").asText(""));
        metrics.put("visceral_fat_level", metricsNode.path("visceral_fat_level").asText(""));
        metrics.put("inbody_score", metricsNode.path("inbody_score").asText(""));

        Map<String, String> targets = objectNodeToStringMap(node.path("targets"),
                List.of("target_weight_kg", "target_skeletal_muscle_kg", "target_body_fat_kg", "target_body_fat_percent"));
        Map<String, String> dailyNutrition = objectNodeToStringMap(node.path("daily_nutrition"),
                List.of("calories_kcal", "carb_g", "protein_g", "fat_g", "carb_ratio_percent", "protein_ratio_percent", "fat_ratio_percent"));
        Map<String, String> structuredReport = objectNodeToStringMap(node.path("structured_report"), STRUCTURED_REPORT_KEYS);

        List<Map<String, String>> weeklyCheckpoints = new ArrayList<>();
        JsonNode checkpointNode = node.path("weekly_checkpoints");
        if (checkpointNode.isArray()) {
            for (JsonNode item : checkpointNode) {
                Map<String, String> row = new LinkedHashMap<>();
                row.put("week", item.path("week").asText(""));
                row.put("target_weight_kg", item.path("target_weight_kg").asText(""));
                row.put("target_body_fat_kg", item.path("target_body_fat_kg").asText(""));
                row.put("focus", item.path("focus").asText(""));
                weeklyCheckpoints.add(row);
            }
        }

        int confidence = Math.max(0, Math.min(100, node.path("confidence").asInt(0)));

        List<String> warnings = new ArrayList<>();
        JsonNode warningsNode = node.path("warnings");
        if (warningsNode.isArray()) {
            for (JsonNode warning : warningsNode) {
                String text = warning.asText("").trim();
                if (!text.isEmpty()) {
                    warnings.add(text);
                }
            }
        }

        String consultation = sanitizeMarkdown(node.path("consultation").asText(""));
        if (consultation.isBlank()) {
            consultation = "遺꾩꽍 寃곌낵瑜?異⑸텇???앹꽦?섏? 紐삵뻽?듬땲?? ?ъ쭊 ?좊챸?꾩? 臾몄꽌 ?뺣㈃ 珥ъ쁺 ?щ?瑜??뺤씤???ㅼ떆 ?쒕룄??二쇱꽭??";
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("metrics", metrics);
        result.put("targets", targets);
        result.put("dailyNutrition", dailyNutrition);
        result.put("structuredReport", structuredReport);
        result.put("weeklyCheckpoints", weeklyCheckpoints);
        result.put("confidence", confidence);
        result.put("warnings", warnings);
        result.put("consultation", consultation);
        return normalizeInbodyResult(result);
    }

    private String stripCodeFence(String rawContent) {
        String trimmed = rawContent == null ? "" : rawContent.trim();
        if (trimmed.startsWith("```")) {
            trimmed = trimmed.replaceFirst("^```[a-zA-Z]*\\s*", "");
            trimmed = trimmed.replaceFirst("\\s*```$", "");
        }
        return trimmed.trim();
    }

    private static String nz(String value) {
        return (value == null || value.isBlank()) ? "-" : value;
    }

    private Map<String, String> objectNodeToStringMap(JsonNode node, List<String> keys) {
        Map<String, String> map = new LinkedHashMap<>();
        for (String key : keys) {
            map.put(key, node.path(key).asText(""));
        }
        return map;
    }

    private ObjectNode buildInbodyJsonSchemaFormat() {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("type", "json_schema");
        ObjectNode jsonSchema = root.putObject("json_schema");
        jsonSchema.put("name", "inbody_consult_result");
        jsonSchema.put("strict", true);

        ObjectNode schema = jsonSchema.putObject("schema");
        schema.put("type", "object");

        ObjectNode properties = schema.putObject("properties");
        properties.set("metrics", buildStringMapSchema(List.of(
                "height_cm", "weight_kg", "skeletal_muscle_kg", "body_fat_kg",
                "body_fat_percent", "bmi", "bmr_kcal", "visceral_fat_level", "inbody_score"
        )));
        properties.set("targets", buildStringMapSchema(List.of(
                "target_weight_kg", "target_skeletal_muscle_kg", "target_body_fat_kg", "target_body_fat_percent"
        )));
        properties.set("daily_nutrition", buildStringMapSchema(List.of(
                "calories_kcal", "carb_g", "protein_g", "fat_g",
                "carb_ratio_percent", "protein_ratio_percent", "fat_ratio_percent"
        )));
        properties.set("structured_report", buildStringMapSchema(STRUCTURED_REPORT_KEYS));

        ObjectNode checkpointArray = properties.putObject("weekly_checkpoints");
        checkpointArray.put("type", "array");
        ObjectNode checkpointItem = checkpointArray.putObject("items");
        checkpointItem.put("type", "object");
        ObjectNode checkpointProps = checkpointItem.putObject("properties");
        checkpointProps.putObject("week").put("type", "string");
        checkpointProps.putObject("target_weight_kg").put("type", "string");
        checkpointProps.putObject("target_body_fat_kg").put("type", "string");
        checkpointProps.putObject("focus").put("type", "string");
        ArrayNode checkpointRequired = checkpointItem.putArray("required");
        checkpointRequired.add("week");
        checkpointRequired.add("target_weight_kg");
        checkpointRequired.add("target_body_fat_kg");
        checkpointRequired.add("focus");
        checkpointItem.put("additionalProperties", false);

        properties.putObject("confidence").put("type", "integer");
        ObjectNode warnings = properties.putObject("warnings");
        warnings.put("type", "array");
        warnings.putObject("items").put("type", "string");
        properties.putObject("consultation").put("type", "string");

        ArrayNode required = schema.putArray("required");
        required.add("metrics");
        required.add("targets");
        required.add("daily_nutrition");
        required.add("structured_report");
        required.add("weekly_checkpoints");
        required.add("confidence");
        required.add("warnings");
        required.add("consultation");
        schema.put("additionalProperties", false);
        return root;
    }

    private Map<String, Object> requestInbodyConsultationInternal(
            String key,
            String imageBase64,
            String mediaType,
            String goal,
            String notes,
            String goalIntensity,
            String gender,
            Integer age,
            Integer heightCm,
            boolean strictRetry
    ) throws Exception {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("model", visionModel);
        root.put("temperature", strictRetry ? 0.1 : 0.2);

        ArrayNode messages = objectMapper.createArrayNode();
        messages.add(objectMapper.createObjectNode()
                .put("role", "system")
                .put("content", buildInbodySystemPrompt() +
                        " You must also extract OCR values from the uploaded InBody image accurately. " +
                        " Return only valid JSON without markdown. If a value is unclear, keep it empty and lower confidence."));

        ArrayNode userContent = objectMapper.createArrayNode();
        userContent.add(objectMapper.createObjectNode()
                .put("type", "text")
                .put("text", buildInbodyVisionPrompt(goal, notes, goalIntensity, gender, age, heightCm, strictRetry)));
        userContent.add(objectMapper.createObjectNode()
                .put("type", "image_url")
                .set("image_url", objectMapper.createObjectNode()
                        .put("url", "data:" + mediaType + ";base64," + imageBase64)));

        messages.add(objectMapper.createObjectNode()
                .put("role", "user")
                .set("content", userContent));
        root.set("messages", messages);
        root.set("response_format", buildInbodyJsonSchemaFormat());

        return parseInbodyJson(callOpenAi(key, root, visionTimeout));
    }

    private String buildInbodyVisionPrompt(
            String goal,
            String notes,
            String goalIntensity,
            String gender,
            Integer age,
            Integer heightCm,
            boolean strictRetry
    ) {
        String strictBlock = strictRetry
                ? "- This is a second pass for low-quality extraction.\n" +
                "- Re-check all digits carefully. Never guess a number.\n" +
                "- If a value is unclear, keep it as empty string instead of estimating.\n" +
                "- Prioritize correctness of these core keys: weight_kg, skeletal_muscle_kg, body_fat_percent, visceral_fat_level.\n"
                : "";
        return
                "Extract key InBody values from the uploaded report image and provide coaching in Korean.\n" +
                        "JSON schema:\n" +
                        "{\n" +
                        "  \"metrics\": {\n" +
                        "    \"height_cm\": \"\",\n" +
                        "    \"weight_kg\": \"\",\n" +
                        "    \"skeletal_muscle_kg\": \"\",\n" +
                        "    \"body_fat_kg\": \"\",\n" +
                        "    \"body_fat_percent\": \"\",\n" +
                        "    \"bmi\": \"\",\n" +
                        "    \"bmr_kcal\": \"\",\n" +
                        "    \"visceral_fat_level\": \"\",\n" +
                        "    \"inbody_score\": \"\"\n" +
                        "  },\n" +
                        "  \"targets\": {\n" +
                        "    \"target_weight_kg\": \"\",\n" +
                        "    \"target_skeletal_muscle_kg\": \"\",\n" +
                        "    \"target_body_fat_kg\": \"\",\n" +
                        "    \"target_body_fat_percent\": \"\"\n" +
                        "  },\n" +
                        "  \"daily_nutrition\": {\n" +
                        "    \"calories_kcal\": \"\",\n" +
                        "    \"carb_g\": \"\",\n" +
                        "    \"protein_g\": \"\",\n" +
                        "    \"fat_g\": \"\",\n" +
                        "    \"carb_ratio_percent\": \"\",\n" +
                        "    \"protein_ratio_percent\": \"\",\n" +
                        "    \"fat_ratio_percent\": \"\"\n" +
                        "  },\n" +
                        "  \"structured_report\": {\n" +
                        "    \"overall\": \"\",\n" +
                        "    \"diagnosis\": \"\",\n" +
                        "    \"priority_order\": \"\",\n" +
                        "    \"issues\": \"\",\n" +
                        "    \"exercise_plan\": \"\",\n" +
                        "    \"nutrition_plan\": \"\",\n" +
                        "    \"lifestyle_plan\": \"\",\n" +
                        "    \"risk_signals\": \"\",\n" +
                        "    \"misconceptions\": \"\",\n" +
                        "    \"donts\": \"\"\n" +
                        "  },\n" +
                        "  \"weekly_checkpoints\": [\n" +
                        "    {\n" +
                        "      \"week\": \"1\",\n" +
                        "      \"target_weight_kg\": \"\",\n" +
                        "      \"target_body_fat_kg\": \"\",\n" +
                        "      \"focus\": \"\"\n" +
                        "    }\n" +
                        "  ],\n" +
                        "  \"confidence\": 0,\n" +
                        "  \"warnings\": [\"\"],\n" +
                        "  \"consultation\": \"\"\n" +
                        "}\n" +
                        "Rules:\n" +
                        "- Use empty string when a metric cannot be found.\n" +
                        "- Populate targets and daily_nutrition with concrete numbers as much as possible.\n" +
                        "- weekly_checkpoints should contain at least 4 items (week 1~4).\n" +
                        "- If user goal is '-', infer a reasonable default goal from InBody values and clearly explain why.\n" +
                        "- In that case, set targets as AI-recommended values rather than leaving them blank.\n" +
                        "- confidence is integer 0-100.\n" +
                        buildInbodyConsultationRequirements() +
                        "- Personal context for interpretation:\n" +
                        "  - Gender: " + nz(gender) + "\n" +
                        "  - Age: " + (age == null ? "-" : age) + "\n" +
                        "  - Height(cm): " + (heightCm == null ? "-" : heightCm) + "\n" +
                        "- Use gender/age/height context when judging body-fat and muscle status whenever data is available.\n" +
                        strictBlock +
                        "- Goal intensity (conservative/standard/aggressive): " + nz(goalIntensity) + "\n" +
                        "- User goal: " + nz(goal) + "\n" +
                        "- User notes: " + nz(notes);
    }

    private String buildInbodySystemPrompt() {
        return "You are a senior fitness coach, InBody interpreter, and habit strategist for a paid fitness product. " +
                "Your output must feel premium, clinically careful, commercially useful, and actionable for real users. " +
                "Return only valid JSON that matches the requested schema. " +
                "Write in Korean for beginners, but keep the logic expert-level. " +
                "Do not give medical diagnosis. When uncertain, state limits, lower confidence, and add warnings.";
    }

    private String buildInbodyConsultationRequirements() {
        return "- consultation must be written in Korean and must read like a premium paid report, not a short summary.\n" +
                "- consultation must be highly detailed, concrete, and useful enough that a paying user would feel it was worth the price.\n" +
                "- target length: at least 2,800 Korean characters unless input data is extremely sparse.\n" +
                "- do not just list numbers; interpret each important metric in plain Korean and explain what it means in real life.\n" +
                "- explain the logic behind conclusions. For every major judgment, mention which metric combination supports it.\n" +
                "- be honest and direct. Do not sugarcoat low muscle, high body fat, weak recovery, or unrealistic goals.\n" +
                "- never shame the user. Be factual, calm, specific, and evidence-based.\n" +
                "- do not give medical diagnosis. Use wording such as '\uacbd\ud5a5', '\uac00\ub2a5\uc131', '\uc6b0\uc120\uc21c\uc704', '\ucd94\uc815'.\n" +
                "- explicitly explain what the user should focus on now, what can wait, and what is not the priority yet.\n" +
                "- include what the user should avoid, not only what the user should do.\n" +
                "- include likely beginner misunderstandings if relevant, for example why weight alone is misleading.\n" +
                "- when age, gender, height, body fat, muscle, BMI, BMR, or visceral fat are available, use them together rather than interpreting one metric in isolation.\n" +
                "- if some inputs are missing, say which interpretations are less certain and adapt the depth honestly rather than pretending certainty.\n" +
                "- include these explicit sections in this exact order using Korean section titles:\n" +
                "  1) \ud55c \uc904 \ucd1d\ud3c9\n" +
                "  2) \ud604\uc7ac \ubab8 \uc0c1\ud0dc \uc9c4\ub2e8\n" +
                "  3) \ud56d\ubaa9\ubcc4 \ud574\uc11d\n" +
                "  4) \uc88b\uc740 \uc810\n" +
                "  5) \ubd80\uc871\ud55c \uc810 / \uac00\uc7a5 \uc2dc\uae09\ud55c \ubb38\uc81c\n" +
                "  6) \uc5b4\ub5bb\uac8c \ud574\uc57c \ud558\ub294\uc9c0\n" +
                "  7) 4\uc8fc \ud589\ub3d9 \uac00\uc774\ub4dc\n" +
                "  8) \ub2e4\uc74c \uc778\ubc14\ub514 \ub54c \ud655\uc778\ud560 \ud3ec\uc778\ud2b8\n" +
                "- section 1 must summarize the user's body state in one sharp sentence.\n" +
                "- section 2 must classify the current body tendency clearly, such as muscle-deficient, fat-loss-priority, skinny-fat tendency, balanced, or muscle-building-ready.\n" +
                "- section 3 must explain each meaningful metric with: what it means, what the current value suggests, why it matters, and how it connects to other metrics.\n" +
                "- section 4 must mention only genuine strengths supported by the data, not empty compliments.\n" +
                "- section 5 must rank the most urgent issues in priority order and explain why that order matters.\n" +
                "- section 6 must be split into \uc6b4\ub3d9, \uc2dd\ub2e8, \uc0dd\ud65c\uc2b5\uad00. Each part must include concrete actions, realistic numbers, and beginner-friendly reasoning.\n" +
                "- section 6 must also include at least one '\ud558\uc9c0 \ub9d0\uc544\uc57c \ud560 \uac83' warning for each of \uc6b4\ub3d9, \uc2dd\ub2e8, \uc0dd\ud65c\uc2b5\uad00 when applicable.\n" +
                "- section 7 must give a realistic week-by-week 4-week action plan. Each week needs a clear focus, a simple success condition, and a warning about common failure points.\n" +
                "- section 8 must tell the user exactly which numbers to compare next time and what kind of change would count as meaningful progress.\n" +
                "- structured_report.overall must be a compact premium summary sentence or two.\n" +
                "- structured_report.diagnosis must summarize the current body tendency in dense but easy Korean.\n" +
                "- structured_report.priority_order must rank the top priorities in order, with brief reason phrases.\n" +
                "- structured_report.issues must summarize the biggest current problems in short but clear Korean.\n" +
                "- structured_report.exercise_plan must summarize the most important exercise actions to start now.\n" +
                "- structured_report.nutrition_plan must summarize the most important eating actions to start now.\n" +
                "- structured_report.lifestyle_plan must summarize sleep, recovery, stress, activity, or routine management.\n" +
                "- structured_report.risk_signals must summarize the main warning signs, overdoing patterns, or things requiring extra caution.\n" +
                "- structured_report.misconceptions must explain common misreadings the user is likely to make.\n" +
                "- structured_report.donts must list the most important mistakes or risky approaches to avoid.\n" +
                "- include concrete numbers whenever possible, but never invent unsupported precision.\n" +
                "- mention once that this is not medical diagnosis.\n";
    }

    private Map<String, Object> normalizeInbodyResult(Map<String, Object> result) {
        @SuppressWarnings("unchecked")
        Map<String, String> metrics = new LinkedHashMap<>((Map<String, String>) result.getOrDefault("metrics", Map.of()));
        @SuppressWarnings("unchecked")
        Map<String, String> targets = new LinkedHashMap<>((Map<String, String>) result.getOrDefault("targets", Map.of()));
        @SuppressWarnings("unchecked")
        Map<String, String> dailyNutrition = new LinkedHashMap<>((Map<String, String>) result.getOrDefault("dailyNutrition", Map.of()));
        @SuppressWarnings("unchecked")
        Map<String, String> structuredReport = new LinkedHashMap<>((Map<String, String>) result.getOrDefault("structuredReport", Map.of()));
        @SuppressWarnings("unchecked")
        List<Map<String, String>> weeklyCheckpoints = new ArrayList<>((List<Map<String, String>>) result.getOrDefault("weeklyCheckpoints", List.of()));
        @SuppressWarnings("unchecked")
        List<String> warnings = new ArrayList<>((List<String>) result.getOrDefault("warnings", new ArrayList<String>()));
        int confidence = toInt(result.get("confidence"));

        normalizeMetrics(metrics, warnings);

        applyDerivedMetrics(metrics, warnings);
        normalizeTargetNumbers(targets);
        normalizeNutritionNumbers(dailyNutrition);
        structuredReport = normalizeStructuredReport(structuredReport, metrics, dailyNutrition);
        weeklyCheckpoints = normalizeWeeklyCheckpoints(weeklyCheckpoints, metrics, targets);

        int audited = qualityScore(metrics, weeklyCheckpoints);
        int boundedOriginal = Math.max(0, Math.min(100, confidence));
        int finalConfidence = Math.min(boundedOriginal, audited);
        if (finalConfidence < 55) {
            warnings.add("핵심 수치 정확도가 낮습니다. 인바디 원본 값 확인 후 재상담을 권장합니다.");
        } else if (finalConfidence < 80) {
            warnings.add("일부 수치의 불확실성이 있어 핵심 지표 확인 후 재상담하면 정확도가 올라갑니다.");
        }

        Map<String, Object> normalized = new LinkedHashMap<>(result);
        normalized.put("metrics", metrics);
        normalized.put("targets", targets);
        normalized.put("dailyNutrition", dailyNutrition);
        normalized.put("structuredReport", structuredReport);
        normalized.put("weeklyCheckpoints", weeklyCheckpoints);
        normalized.put("warnings", dedupeWarnings(warnings));
        normalized.put("confidence", finalConfidence);
        return normalized;
    }

    private Map<String, String> normalizeStructuredReport(
            Map<String, String> raw,
            Map<String, String> metrics,
            Map<String, String> dailyNutrition
    ) {
        Map<String, String> normalized = new LinkedHashMap<>();
        for (String key : STRUCTURED_REPORT_KEYS) {
            normalized.put(key, sanitizeMarkdown(raw.getOrDefault(key, "")).trim());
        }

        if (normalized.values().stream().allMatch(String::isBlank)) {
            String weight = metrics.getOrDefault("weight_kg", "-");
            String muscle = metrics.getOrDefault("skeletal_muscle_kg", "-");
            String bodyFat = metrics.getOrDefault("body_fat_percent", "-");
            String calories = dailyNutrition.getOrDefault("calories_kcal", "-");
            String protein = dailyNutrition.getOrDefault("protein_g", "-");
            normalized.put("overall", "현재 체중 " + weight + "kg, 골격근량 " + muscle + "kg, 체지방률 " + bodyFat + "%를 함께 보는 해석이 우선입니다.");
            normalized.put("diagnosis", "체중만 보기보다 근육과 체지방 균형을 같이 보면서 현재 몸 구성의 방향을 판단해야 합니다.");
            normalized.put("priority_order", "1) 가장 큰 문제부터 해결 2) 체지방과 근육량을 함께 점검 3) 체중 숫자만 보지 않기");
            normalized.put("issues", "단기 체중 변화에만 매달리기보다 현재 몸 구성의 핵심 문제를 먼저 구분하는 것이 중요합니다.");
            normalized.put("exercise_plan", "주 3회 이상 기본 근력운동을 고정하고, 무리한 강도 상승보다 루틴 지속을 우선하는 쪽이 현실적입니다.");
            normalized.put("nutrition_plan", "하루 섭취는 약 " + calories + "kcal, 단백질은 " + protein + "g 기준으로 맞추고 과식과 야식을 먼저 줄이는 편이 좋습니다.");
            normalized.put("lifestyle_plan", "수면, 수분, 활동량, 회복 리듬을 먼저 안정시키는 것이 체성분 변화에 직접적으로 연결됩니다.");
            normalized.put("risk_signals", "과도한 감량 속도, 수면 부족, 피로 누적, 통증 무시는 결과를 망칠 수 있는 대표 신호입니다.");
            normalized.put("misconceptions", "체중이 줄었다고 항상 좋은 변화는 아니며, 같은 체중이라도 근육과 체지방 비율에 따라 몸 상태는 크게 달라질 수 있습니다.");
            normalized.put("donts", "무리한 감량, 과도한 운동량 증가, 수면 부족 상태에서의 억지 진행은 피하는 편이 좋습니다.");
        }

        return normalized;
    }

    /** 숫자 9개의 형식을 맞추고, 사람 몸에서 나올 수 없는 범위의 값은 비운다. 읽기와 상담이 같이 쓴다. */
    private void normalizeMetrics(Map<String, String> metrics, List<String> warnings) {
        normalizeMetricNumber(metrics, "height_cm", 120, 230, 1, warnings);
        normalizeMetricNumber(metrics, "weight_kg", 25, 250, 1, warnings);
        normalizeMetricNumber(metrics, "skeletal_muscle_kg", 10, 80, 1, warnings);
        normalizeMetricNumber(metrics, "body_fat_kg", 1, 120, 1, warnings);
        normalizeMetricNumber(metrics, "body_fat_percent", 3, 65, 1, warnings);
        normalizeMetricNumber(metrics, "bmi", 10, 60, 1, warnings);
        normalizeMetricNumber(metrics, "bmr_kcal", 600, 4000, 0, warnings);
        normalizeMetricNumber(metrics, "visceral_fat_level", 1, 25, 0, warnings);
        normalizeMetricNumber(metrics, "inbody_score", 20, 110, 0, warnings);
    }

    private void normalizeMetricNumber(
            Map<String, String> metrics,
            String key,
            double min,
            double max,
            int decimals,
            List<String> warnings
    ) {
        Double value = parseNumber(metrics.get(key));
        if (value == null) {
            metrics.put(key, "");
            return;
        }
        if (value < min || value > max) {
            metrics.put(key, "");
            warnings.add("수치 범위를 벗어난 항목을 비워 처리했습니다: " + key);
            return;
        }
        metrics.put(key, formatNumber(value, decimals));
    }

    private void normalizeTargetNumbers(Map<String, String> targets) {
        normalizeOptionalNumber(targets, "target_weight_kg", 25, 250, 1);
        normalizeOptionalNumber(targets, "target_skeletal_muscle_kg", 10, 80, 1);
        normalizeOptionalNumber(targets, "target_body_fat_kg", 1, 120, 1);
        normalizeOptionalNumber(targets, "target_body_fat_percent", 3, 65, 1);
    }

    private void normalizeNutritionNumbers(Map<String, String> nutrition) {
        normalizeOptionalNumber(nutrition, "calories_kcal", 800, 5000, 0);
        normalizeOptionalNumber(nutrition, "carb_g", 0, 700, 0);
        normalizeOptionalNumber(nutrition, "protein_g", 0, 350, 0);
        normalizeOptionalNumber(nutrition, "fat_g", 0, 250, 0);
        normalizeOptionalNumber(nutrition, "carb_ratio_percent", 0, 100, 0);
        normalizeOptionalNumber(nutrition, "protein_ratio_percent", 0, 100, 0);
        normalizeOptionalNumber(nutrition, "fat_ratio_percent", 0, 100, 0);
    }

    private void normalizeOptionalNumber(Map<String, String> map, String key, double min, double max, int decimals) {
        Double value = parseNumber(map.get(key));
        if (value == null || value < min || value > max) {
            map.put(key, "");
            return;
        }
        map.put(key, formatNumber(value, decimals));
    }

    private void applyDerivedMetrics(Map<String, String> metrics, List<String> warnings) {
        Double heightCm = parseNumber(metrics.get("height_cm"));
        Double weightKg = parseNumber(metrics.get("weight_kg"));
        Double bodyFatPercent = parseNumber(metrics.get("body_fat_percent"));
        Double bodyFatKg = parseNumber(metrics.get("body_fat_kg"));
        Double bmi = parseNumber(metrics.get("bmi"));
        Double skeletal = parseNumber(metrics.get("skeletal_muscle_kg"));

        if (heightCm != null && weightKg != null && bmi == null && heightCm > 0) {
            double heightM = heightCm / 100.0;
            metrics.put("bmi", formatNumber(weightKg / (heightM * heightM), 1));
        }

        if (weightKg != null && bodyFatPercent != null && bodyFatKg == null) {
            metrics.put("body_fat_kg", formatNumber(weightKg * bodyFatPercent / 100.0, 1));
            warnings.add("체지방량은 체중/체지방률로 계산 보정했습니다.");
        } else if (weightKg != null && bodyFatKg != null && bodyFatPercent == null && weightKg > 0) {
            metrics.put("body_fat_percent", formatNumber((bodyFatKg / weightKg) * 100.0, 1));
            warnings.add("체지방률은 체중/체지방량으로 계산 보정했습니다.");
        } else if (weightKg != null && bodyFatPercent != null && bodyFatKg != null) {
            double inferredFatKg = weightKg * bodyFatPercent / 100.0;
            double diff = Math.abs(inferredFatKg - bodyFatKg);
            if (diff > 2.0) {
                warnings.add("체지방량과 체지방률 사이 일관성이 낮아 확인이 필요합니다.");
            }
        }

        if (weightKg != null && skeletal != null && skeletal > weightKg) {
            warnings.add("골격근량이 체중보다 크게 추출되어 값 확인이 필요합니다.");
            metrics.put("skeletal_muscle_kg", "");
        }
    }

    private List<Map<String, String>> normalizeWeeklyCheckpoints(
            List<Map<String, String>> raw,
            Map<String, String> metrics,
            Map<String, String> targets
    ) {
        List<Map<String, String>> cleaned = new ArrayList<>();
        for (Map<String, String> row : raw) {
            Map<String, String> item = new LinkedHashMap<>();
            item.put("week", safeWeek(row.get("week")));
            item.put("target_weight_kg", normalizeFreeNumber(row.get("target_weight_kg"), 1));
            item.put("target_body_fat_kg", normalizeFreeNumber(row.get("target_body_fat_kg"), 1));
            String focus = row.get("focus");
            item.put("focus", (focus == null || focus.isBlank()) ? "식단/운동 기록 유지" : focus.trim());
            cleaned.add(item);
        }

        if (cleaned.size() >= 4) {
            return cleaned;
        }

        Double currentWeight = parseNumber(metrics.get("weight_kg"));
        Double currentFatKg = parseNumber(metrics.get("body_fat_kg"));
        Double targetWeight = parseNumber(targets.get("target_weight_kg"));
        Double targetFatKg = parseNumber(targets.get("target_body_fat_kg"));

        if (targetFatKg == null) {
            Double targetBodyFatPercent = parseNumber(targets.get("target_body_fat_percent"));
            if (targetBodyFatPercent != null && targetWeight != null) {
                targetFatKg = targetWeight * targetBodyFatPercent / 100.0;
            }
        }

        if (currentWeight == null || targetWeight == null) {
            return cleaned;
        }

        int existing = cleaned.size();
        for (int week = existing + 1; week <= 4; week++) {
            double progress = week / 4.0;
            double weight = lerp(currentWeight, targetWeight, progress);
            String fatStr = "";
            if (currentFatKg != null && targetFatKg != null) {
                fatStr = formatNumber(lerp(currentFatKg, targetFatKg, progress), 1);
            }
            Map<String, String> generated = new LinkedHashMap<>();
            generated.put("week", String.valueOf(week));
            generated.put("target_weight_kg", formatNumber(weight, 1));
            generated.put("target_body_fat_kg", fatStr);
            generated.put("focus", "기록 유지와 강도 점진 증가");
            cleaned.add(generated);
        }
        return cleaned;
    }

    private int qualityScore(Map<String, Object> result) {
        @SuppressWarnings("unchecked")
        Map<String, String> metrics = (Map<String, String>) result.getOrDefault("metrics", Collections.emptyMap());
        @SuppressWarnings("unchecked")
        List<Map<String, String>> weekly = (List<Map<String, String>>) result.getOrDefault("weeklyCheckpoints", Collections.emptyList());
        return qualityScore(metrics, weekly);
    }

    private int qualityScore(Map<String, String> metrics, List<Map<String, String>> weeklyCheckpoints) {
        int score = 20;
        int corePresent = 0;
        for (String key : CORE_METRIC_KEYS) {
            if (parseNumber(metrics.get(key)) != null) corePresent++;
        }
        score += corePresent * 15;

        if (parseNumber(metrics.get("height_cm")) != null) score += 3;
        if (parseNumber(metrics.get("bmi")) != null) score += 3;
        if (parseNumber(metrics.get("bmr_kcal")) != null) score += 3;
        if (weeklyCheckpoints != null && weeklyCheckpoints.size() >= 4) score += 6;

        Double weight = parseNumber(metrics.get("weight_kg"));
        Double bodyFatPercent = parseNumber(metrics.get("body_fat_percent"));
        Double bodyFatKg = parseNumber(metrics.get("body_fat_kg"));
        Double skeletal = parseNumber(metrics.get("skeletal_muscle_kg"));

        if (weight != null && skeletal != null && skeletal > weight) score -= 25;
        if (weight != null && bodyFatPercent != null && bodyFatKg != null) {
            double diff = Math.abs((weight * bodyFatPercent / 100.0) - bodyFatKg);
            if (diff > 3.0) score -= 20;
            else if (diff > 1.5) score -= 10;
        }
        return Math.max(0, Math.min(100, score));
    }

    private String normalizeFreeNumber(String raw, int decimals) {
        Double value = parseNumber(raw);
        if (value == null) return "";
        return formatNumber(value, decimals);
    }

    private String safeWeek(String raw) {
        Double value = parseNumber(raw);
        if (value == null) return "";
        int week = Math.max(1, Math.min(52, value.intValue()));
        return String.valueOf(week);
    }

    private List<String> dedupeWarnings(List<String> warnings) {
        List<String> out = new ArrayList<>();
        for (String warning : warnings) {
            if (warning == null) continue;
            String normalized = warning.trim();
            if (normalized.isEmpty()) continue;
            if (!out.contains(normalized)) out.add(normalized);
        }
        return out;
    }

    private static double lerp(double from, double to, double t) {
        return from + (to - from) * t;
    }

    private Double parseNumber(String raw) {
        if (raw == null) return null;
        String normalized = raw.replace(",", ".").trim();
        Matcher matcher = NUMBER_PATTERN.matcher(normalized);
        if (!matcher.find()) return null;
        try {
            return Double.parseDouble(matcher.group());
        } catch (Exception ignore) {
            return null;
        }
    }

    private int toInt(Object value) {
        if (value instanceof Number number) return number.intValue();
        if (value instanceof String s) {
            Double parsed = parseNumber(s);
            return parsed == null ? 0 : parsed.intValue();
        }
        return 0;
    }

    private String formatNumber(double value, int decimals) {
        if (decimals <= 0) {
            return String.valueOf((int) Math.round(value));
        }
        double rounded = Math.round(value * 10.0) / 10.0;
        if (Math.abs(rounded - Math.rint(rounded)) < 0.00001) {
            return String.valueOf((int) Math.round(rounded));
        }
        return String.format(java.util.Locale.US, "%.1f", rounded);
    }

    private ObjectNode buildStringMapSchema(List<String> keys) {
        ObjectNode schema = objectMapper.createObjectNode();
        schema.put("type", "object");
        ObjectNode props = schema.putObject("properties");
        ArrayNode required = schema.putArray("required");
        for (String key : keys) {
            props.putObject(key).put("type", "string");
            required.add(key);
        }
        schema.put("additionalProperties", false);
        return schema;
    }
}

