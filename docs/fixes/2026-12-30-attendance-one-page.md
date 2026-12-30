# 2026-12-30 · 출석 체크를 한 페이지로 — 3단계 탭 · 강도 · 메모 · 자랑 멘트 제거, 점수 규칙 정리 (#94)

요약은 [fix-log](../fix-log.md) 맨 위. 이 문서는 어떤 파일의 어디를 어떻게 바꿨는지 적는다.

## 1. 무엇이 문제였나

- 출석 화면이 모바일에서 "1단계 기록 → 2단계 미디어 → 3단계 공유" 탭 세 개였고, 저장 버튼은 3단계에만 있었다. 써 본 사람이 "너무 길다"고 했다.
- 1단계에 운동 종류 · 강도 · 한 줄 메모 · 자랑 멘트 · 예시 문구가 다 들어 있었다. 강도 · 메모 · 자랑 멘트는 필요 없다고 결정했다(사용자).
- 그런데 강도와 메모는 출석 점수에 들어 있었다. 화면에서만 지우면 받을 길이 없는 점수가 된다.

## 2. 점수 규칙 (서버)

| 항목 | 전 | 후 |
|---|---|---|
| 기본 | 5 | **7** |
| 운동 종류 | 1개당 1 (최대 3) | 그대로 |
| 강도 | 가벼움 1 · 보통 2 · 강함 3 | **없음** |
| 메모를 적으면 | 1 | **없음** |
| 메모 속 키워드 | 최대 3 | **없음** |
| 사진 · 영상 | 1 | 그대로 |
| 연속 출석 | 0~6 | 그대로 |

기본을 2점 올린 근거: 로컬 DB 의 운동한 출석 18건을 세어 보니 강도를 고른 것이 5건(강함 3 · 가벼움 2), 메모 5건, 키워드에 걸린 것은 0건이었다.
세 항목으로 실제 받은 점수는 평균 1점쯤이다. 표본이 작아(3명, 18건) 평균을 그대로 쓰지 않고, 줄어드는 사람이 없도록 강도 "보통"만큼인 2점으로 정했다.
강함(3)에 메모와 키워드까지 채우던 경우는 최대 5점이 줄지만 그런 기록은 없었다.

키워드 보너스는 원래도 동작이 어긋나 있었다. 서버는 `PR · deadlift · squat · bench · record`(영어), 화면은 `3대 · 갱신 · PR · 데드 · 스쿼트`(한국어)로 세어서, 화면의 예상 EXP 와 실제 받는 점수가 달랐다.

### `backend/.../service/AttendanceServiceImpl.java`

- 55행 근처: 상수 `INTENSITY_POINTS`(Map) 와 `MEMO_KEYWORDS`(List) 를 지우고 `BASE_POINTS = 7` 을 넣었다.
- 601행 `calculatePointsEarned`: 인자에서 `memo` 를 빼고, 강도 · 메모 · 키워드를 더하던 줄을 지웠다.
- `countKeywordBonus` 메서드 삭제.
- 445행: 호출하는 곳에서 `request.getMemo()` 를 넘기지 않는다.

```java
// 전
private int calculatePointsEarned(User user, LocalDate date, AttendanceInput input, String memo) {
    int points = 0;
    points += 5;
    points += input.workoutTypes().size();
    if (input.workoutIntensity() != null) {
        points += INTENSITY_POINTS.getOrDefault(input.workoutIntensity(), 0);
    }
    String normalizedMemo = normalizeMemo(memo);
    if (normalizedMemo != null) {
        points += 1;
        points += countKeywordBonus(normalizedMemo);
    }
    if (input.mediaUrlsCsv() != null) { points += 1; }
    ...

// 후
private int calculatePointsEarned(User user, LocalDate date, AttendanceInput input) {
    int points = BASE_POINTS;                 // 7
    points += input.workoutTypes().size();
    if (input.mediaUrlsCsv() != null) { points += 1; }
    ...
```

바꾸지 않은 것: 요청에서 메모 · 강도 · 자랑 멘트를 받아 저장하는 코드(`existing.setMemo(...)`, 강도 값 검사 등)는 그대로다.
예전 화면을 저장해 둔 기기가 값을 보내도 오류 없이 저장되고, 점수에만 들어가지 않는다. DB 칸도 그대로다.

### `backend/.../controller/AttendanceController.java`, `dto/attendance/AttendanceUpsertRequest.java`

API 문서 설명만 고쳤다. "오늘 출석 저장" 설명에 점수 규칙 한 줄을 넣고, `memo` · `workoutIntensity` 설명에 "점수에 넣지 않는다"를 붙였다.

### `backend/src/test/.../controller/AttendancePointsTest.java` (새 파일)

출석 점수만 보는 테스트가 없었다(다른 테스트는 "19점 이상"처럼 느슨하게만 봤다). 5개를 넣었다.

| 테스트 | 보내는 것 | 기대 |
|---|---|---|
| 운동만_체크하면_기본_7점 | `didWorkout:true` | 7 |
| 운동_종류는_하나에_1점씩 | 종류 2개 | 9 |
| 사진이_있으면_1점 | 사진 1장 | 8 |
| 강도와_메모는_저장하지만_점수에_넣지_않는다 | 강도 hard, 메모 "bench PR record squat" | 7, 응답에 강도 · 메모는 그대로 |
| 쉬었다는_0점 | `didWorkout:false` | 0 |

네 번째가 이번 변경의 핵심이다. 고치기 전 규칙이면 5 + 3 + 1 + 3 = 12점이 나온다.

## 3. 화면

### `frontend/src/pages/Attendance.tsx` (1,048줄 → 922줄)

지운 것
- 상수 `INTENSITIES` · `MEMO_KEYWORDS` · `SHARE_COMMENT_TEMPLATES`, 타입 `IntensityOption`
- 상태 `workoutIntensity` · `memo` · `shareComment` · `mobileStep` 과 그 값을 채우던 `useEffect` 안의 줄들
- `keywordMatches`, `jumpTo`, `stepIndex`
- 화면: "1단계 기록 / 2단계 미디어 / 3단계 공유" 탭, 강도 버튼 3개, 화이트보드 메모 칸, 자랑 멘트 칸과 예시 문구 3개
- 주간 통계의 "평균 강도" 줄(새 기록에는 강도가 없어 늘 "-"가 된다)

고친 것
- 60행 `BASE_EXP = 7`: 서버의 `BASE_POINTS` 와 같은 값. 예상 EXP 표시에만 쓴다.
- 474행 `estimatedExp`: 서버 규칙과 같게.

```ts
// 전
return base + typeBonus + intensityBonus + memoBonus + keywordBonus + mediaBonus + streakBonus(projectedStreak);
// 후
return BASE_EXP + workoutTypes.length + mediaBonus + streakBonus(projectedStreak);
```

- 345행 `saveToday` 의 요청 본문: 메모 · 자랑 멘트 · 강도를 입력 상태에서 읽지 않고, 오늘 기록에 이미 있던 값을 그대로 돌려보낸다.
  서버는 수정 요청에 빠진 값을 지우기 때문에, 이렇게 하지 않으면 예전에 적은 메모가 "오늘 기록 고치기 → 저장" 한 번에 사라진다.

```ts
memo: todayLog?.memo ?? null,
shareComment: todayLog?.shareComment ?? null,
workoutIntensity: didWorkout ? todayLog?.workoutIntensity ?? null : null,
```

- 565행: 구역 세 개(`att-record` · `att-media` · `att-share`, 모바일에서는 하나만 보였다)를 `stack-section` 하나로 합쳤다. 순서는 운동했다/쉬었다 → 운동 종류 → 사진 · 영상 → 예상 EXP 와 저장.
- 659행 아래 저장 바: `mobileStep === "share"` 일 때만 보이던 조건을 없앴다. 모바일에서 입력 폼이 열려 있는 동안 늘 보인다.
- 문구: 머리말 "오늘 운동했는지 고르고 저장하면 끝이에요.", 카드 "운동 종류와 사진은 골라도, 안 골라도 돼요.", 사진 구역 "사진 · 영상 (선택, 최대 10개) · 올리면 EXP +1".
- 888행 지난 날짜 상세: 메모가 없으면 "메모 없음" 칸을 그리지 않는다(새 기록은 늘 메모가 없다).

남긴 것: 오늘 요약 카드와 지난 날짜 상세는 예전 기록에 메모 · 강도가 있으면 계속 보여 준다. 공유 카드(`AttendanceShareView.tsx`)와 관리자 화면은 건드리지 않았다.

### `frontend/src/styles/attendance.css` (−244줄)

- 삭제: `.intensity-row` · `.intensity-chip` · `.power-meter` · `.memo-block` · `.memo-board` · `.memo-meta` · `.keyword-tag` · `.keyword-chip` · `.template-chip` · `.attendance-mobile-steps` · `.step-slider` · `.step-btn` · `.step-mobile-hidden`
- `.workout-chip, .intensity-chip { … }` 처럼 묶여 있던 선택자 다섯 곳에서 `.intensity-chip` 만 뺐다.
- 모바일 `.mobile-save-bar`: `display: none` + `.show` 일 때 `flex` → 바로 `display: flex`.

## 4. 확인

- 백엔드 전체 테스트 145개 통과(새 5개 포함). Docker 의 PostgreSQL 에서.
- `bash scripts/verify.sh --quick`: 타입 검사 통과, 린트 `Attendance.tsx` 1 → 1(늘지 않음).
- 줄바꿈: 고친 파일 모두 CRLF 그대로, `attendance.css` 의 BOM 유지.

## 5. 아직 못 한 것

- **바뀐 화면을 눈으로 보지 못했다.** 출석 화면은 로그인해야 열리고 Google 로그인은 사용자가 직접 한다. 데스크톱 · 모바일(375px)에서 저장까지 눌러 보는 확인이 남았다.
- 기본 점수 7 은 로컬 기록 18건으로 정한 값이다. 운영 기록으로 다시 보지 않았다.
- 공유 카드의 "한마디" 자리는 새 기록에서 비게 된다(값이 없으면 그리지 않아 깨지지는 않는다). 공유 화면에서 문구를 넣게 할지는 정하지 않았다.
