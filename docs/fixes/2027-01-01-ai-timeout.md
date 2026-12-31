# AI 호출 시간 제한 (#99)

파일: `backend/src/main/java/com/ajou/muscleup/service/AiService.java`

## 전

세 곳에 같은 코드가 있었다.

```java
HttpRequest request = HttpRequest.newBuilder()
        .uri(URI.create(openAiBase + "/v1/chat/completions"))
        .header("Authorization", "Bearer " + key)
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(root.toString(), StandardCharsets.UTF_8))
        .build();                                   // 응답 시간 제한 없음

HttpResponse<String> resp = HttpClient.newHttpClient()   // 호출마다 새로, 연결 제한 없음
        .send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
```

## 후

```java
@Value("${openai.timeout.text:30s}")
private Duration textTimeout;

@Value("${openai.timeout.vision:60s}")
private Duration visionTimeout;

private final HttpClient http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(5))
        .build();

private String callOpenAi(String key, ObjectNode root, Duration timeout) throws Exception {
    HttpRequest request = HttpRequest.newBuilder()
            ...
            .timeout(timeout)
            .build();

    HttpResponse<String> resp;
    try {
        resp = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    } catch (HttpTimeoutException e) {
        throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT,
                "AI 응답이 늦어지고 있어요. 잠시 후 다시 시도해 주세요.");
    }
    ...
}
```

| 부르는 곳 | 바뀐 줄 | 제한 |
|---|---|---|
| `requestCompletion` (AI 코치 · 플래너 · 챗봇) | `sanitizeMarkdown(callOpenAi(key, root, textTimeout))` | 30초 |
| `requestInbodyConsultationFromMetrics` | `parseInbodyJson(callOpenAi(key, root, textTimeout))` | 30초 |
| `requestInbodyConsultationInternal` (사진) | `parseInbodyJson(callOpenAi(key, root, visionTimeout))` | 60초 |

## 테스트

`AiServiceTimeoutTest` — `new ServerSocket(0)` 은 연결은 받지만 답하지 않는다. 1초 제한으로 부르면:

| | 결과 |
|---|---|
| 고치기 전 | 20초 안전 제한(`@Timeout`)에 걸려 실패 |
| 고친 뒤 | 1.6초에 504 |
