# 인바디: 숫자 읽기를 상담과 나누기 (#100, 서버)

## 흐름

```text
전   POST /inbody/consult (사진) → AI 1~2번: 숫자 + 목표 + 영양 + 상담 글
후   POST /inbody/extract (사진) → AI 1번: 숫자 9개 + 확신 정도        ← 이번에 추가
     (사용자가 숫자 확인 · 수정 — #101)
     POST /inbody/review-consult (숫자) → 상담                          ← 원래 있던 것
```

## 응답

```json
{
  "metrics":    { "height_cm": "175.0", "weight_kg": "72.4", "body_fat_percent": "", "…": "9칸" },
  "confidence": { "height_cm": "high",  "weight_kg": "low",  "body_fat_percent": "none" },
  "missingCore": ["body_fat_percent"],
  "sourceType": "image",
  "warnings": []
}
```

## 바뀐 곳

| 파일 | 내용 |
|---|---|
| `service/AiService.java` | `requestInbodyExtraction` · `buildInbodyExtractPrompt` · `buildInbodyExtractSchemaFormat` 추가. 범위 검사 9줄을 `normalizeMetrics` 로 빼서 상담과 같이 쓴다. `INBODY_METRIC_KEYS` 추가, `CORE_METRIC_KEYS` 를 public 으로 |
| `controller/AiController.java` | `extractInbody` 추가. `requireInbodyFile`(빈 파일 · 10MB · 종류)로 검사를 모으고 한도 차감 앞으로. `ProcessedInbodyFile` 에 `pageCount` |
| `dto/ai/AiInbodyExtractResponse.java` | 응답 |
| `dto/ai/InbodyExtraction.java` | 서비스가 돌려주는 묶음(record) |
| `dto/ai/InbodyReadConfidence.java` | HIGH · LOW · NONE (JSON 은 소문자) |
| `test/.../AiInbodyExtractTest.java` | 가짜 AI 서버(`com.sun.net.httpserver.HttpServer`)로 9개 |

## 한도 차감 순서

```java
// 전
checkAiQuota(userEmail);
if (file == null || file.isEmpty()) …      // 400 이어도 이미 1회 썼다
if (file.getSize() > 10MB) …

// 후
String sourceType = requireInbodyFile(file);   // 400 이면 여기서 끝
checkAiQuota(userEmail);
```

## AI 가 한 말을 서버가 고치는 규칙

| AI 의 답 | 서버가 돌려주는 것 |
|---|---|
| 값 있음 + high | 값 + high |
| 값 있음 + low 또는 none | 값 + low |
| 값 없음 + 무엇이든 | 빈 칸 + none |
| 범위 밖 값(체중 720) | 빈 칸 + none + 경고 |
