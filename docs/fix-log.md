# 득근득근 수정 기록 (Fix Log)

사용자가 겪은 불편 → 원인 → 고친 방법 → 확인한 방법을 남긴다.
새 항목은 **위에** 추가한다. 형식은 맨 아래 [기록 양식](#기록-양식)을 따른다.

- 브랜치: `design/gym-floor`(merge 됨, PR #5) → `design/gym-map`
- 작업 방식: Claude Code 와 페어 작업. 규칙은 저장소 루트 `CLAUDE.md`.

---

## 2027-01-01 · 인바디: 몸 상태를 판단하는 서버 규칙 — 1/3, 규칙과 테스트만 (#102)

**불편**
- "체지방이 많은 편인가", "무엇이 1순위인가"를 AI 가 정해서 같은 숫자에 다른 판단이 나올 수 있었다. 칸별 판정은 화면(`lib/inbodyVerdict.ts`)이 따로 해서 AI 의 말과 화면의 칩이 어긋날 수 있었다.
- 판단이 맞는지 보려면 AI 를 불러 사람이 읽어야 했다. `sample-cases.json` 8개를 쓰는 품질 테스트는 키가 없으면 건너뛰어 GitHub 검사에서는 돌지 않았다.

**고친 방법** (새 파일만 — 아직 어디에도 연결하지 않아 지금 동작은 그대로다)
- `service/inbody/InbodyAssessor`: 확정된 숫자 · 성별 · 나이 · 키를 받아 칸별 구간 · 몸 유형 6가지 · 먼저 할 일 3개 · 경고 · "감량을 권해도 되는가"를 낸다. AI 도 DB 도 쓰지 않고 같은 입력이면 같은 결과.
- `InbodyThresholds`: 경계값 모음. 화면이 쓰던 값을 그대로 옮긴 **임시 값**(출처 없음). 근거 있는 표는 #103 — 그때 이 파일만 바꾼다.
- `InbodyAssessment`: 결과를 담는 record 와 enum(유형 · 할 일 · 경고에 한국어 문구).
- 안전 규칙: 저체중(BMI 18.5 미만)이면 다른 칸이 어떻든 증량 유형이고 감량은 나오지 않는다 · 숫자가 서로 맞지 않으면(골격근량 > 체중, 체지방량이 체중 × 체지방률과 2kg 넘게 다름, BMI 가 키 · 체중과 1.5 넘게 다름) 판단을 보류하고 다시 확인을 청한다 · 만 19세 미만은 판단하지 않는다 · 빠진 숫자가 있으면 있는 것으로만 판단하고 "다시 확인"을 맨 앞에 둔다.
- 사용자가 정한 것: 경계값은 화면 값을 그대로 · 미성년은 판정과 감량 권고를 내지 않는다 · 세 번에 나눠서(이번은 규칙과 테스트, 다음은 응답 · 화면 연결, 그다음 목표 수치 · 영양).

**확인한 방법**
- `InbodyAssessorTest` 148건(스프링 없이 2초): 샘플 8개의 유형 · 할 일 · 감량 여부, 경계값 앞 · 딱 · 뒤(체지방률 40 · BMI 16 · 내장지방 20 · 골격근 20), 유형 표 30줄, 안전 규칙. 경계값 표는 기준값 파일을 부르지 않고 숫자를 직접 적었다.
- 그중 한 건은 성별 · 나이 · 숫자 조합 324,000가지를 모두 돌려, 저체중에 감량이 나오지 않는지 · 할 일이 3개를 넘거나 겹치지 않는지 등을 본다.
- 백엔드 전체 315건 통과. `bash scripts/verify.sh --quick` 통과.

**아직 못 한 것**
- 상담 응답과 화면에 연결하지 않았다(2/3). 목표 수치 · 하루 영양 목표는 AI 가 그대로 정한다(3/3, #104 와 같이 볼지 그때 정한다).
- 샘플 8개의 기대 방향은 문장이라 유형 · 할 일 코드로 옮긴 것은 내 해석이다(테스트 파일 맨 위 표).
- 성별을 모르면 화면처럼 남성 기준을 쓴다(체지방률 · 골격근). 여성에게는 엄격한 쪽이다 — #103 에서 같이 정한다.
- 60세 이상은 화면처럼 경계값만 느슨하게 했다. 고령의 감량 권고를 따로 다루는 규칙은 없다.

---

## 2027-01-01 · 라운지 입장 · 퇴장을 한 사람분만 보내기 2/2 — 200명 입장 14.6초 → 0.8초 (#86)

**불편**
- 라운지에 여러 명이 한꺼번에 들어오면 입장이 느려진다. 실시간 서버가 재시작돼 모두 다시 붙을 때 생긴다.

**원인**
- 누가 들어오거나 나갈 때마다 방 전원에게 전원 목록을 다시 보냈다(`server.ts` 의 `broadcastPlayers`).
- 고치기 전에 쟀다(`bench/lounge-ramp-split.mjs`, 3회 중앙값): 200명이 한꺼번에 들어오면 14.6초가 걸리고, 맨 먼저 온 한 명이 전체 목록을 199번(14.7MB) 받았다.

**고친 방법**
- 입장: 새로 온 사람에게만 전체 목록(`socket.emit("lounge:players")`), 먼저 있던 사람들에게는 그 한 사람분만(`socket.to(방).emit("lounge:joined")`).
- 퇴장: 남은 사람들에게 나간 번호만(`lounge:left`).
- 부르는 곳이 없어진 `broadcastPlayers` 를 지웠다.
- 화면은 앞 PR(#134)에서 이 두 소식을 받게 해 뒀다. 이번에는 주석만 맞췄다.
- 측정 · 검사 스크립트 3개가 `lounge:players` 로만 세고 있어서 새 소식도 세게 고쳤다. `room-isolation.mjs` 는 화면과 같은 방법으로 명단을 맞추고, "전체 목록은 들어올 때 한 번만 받는다" 검사를 하나 더했다.

**확인한 방법**
- 같은 PC 에서 고치기 전 · 후를 이어서 쟀다(자세한 표는 `docs/BENCHMARKS.md` 2절 끝).

| 동시 입장 | 전원 입장까지 | 한 명이 받은 전체 목록 | 한 명이 받은 양 |
|---|---|---|---|
| 100 | 2.5초 → 0.3초 | 100번 → 1번 | 3.7MB → 0.07MB |
| 200 | 14.6초 → 0.8초 | 199번 → 1번 | 14.7MB → 0.15MB |
| 300 | (12월에 약 2분) → 1.6초 | - → 1번 | - → 0.2MB |

- `npm run check:rooms` 와 같은 검사(`room-isolation.mjs`): 고치기 전 9개 통과, 고친 뒤 10개 통과. 광장과 모임 방이 섞이지 않는다.
- 화면: 앞 PR 을 확인할 때 서버를 이번과 같은 내용으로 임시로 바꿔 라운지를 띄웠고, 봇 둘을 넣고 빼니 인원이 2명 → 3명 → 2명 → 1명으로 바뀌었다. 이번 PR 의 서버 코드로 화면을 다시 띄우지는 않았다.
- 실시간 서버 빌드(`tsc`) 통과, 프론트 타입 검사 · 린트 통과.

**아직 못 한 것**
- 예전 화면(#134 전)과 새 서버의 조합은 띄워 보지 않았다. 그 화면은 `lounge:joined` 를 모르므로 자기가 들어온 뒤의 입장 · 퇴장이 보이지 않고, 새로고침하면 고쳐진다. 지금은 서비스를 멈춰 접속자가 없다(사용자 확인).
- 로그인한 계정 · 실제 폰 · 실제 망에서는 보지 않았다. 측정은 한 대 · 루프백이다.

---

## 2027-01-01 · 인바디: 숫자 읽기가 얼마나 틀리는지 세기 — 칸 이름과 횟수만 (#101, 집계)

**불편**
- AI 가 결과지에서 숫자를 얼마나 자주 틀리게 읽는지, 어느 칸을 못 읽는지 알 방법이 없었다. 지시문을 어디부터 고칠지 근거가 없다.

**원인**
- 숫자 확인 화면(#101 화면)에서 사용자가 고친 내용이 상담 요청에 섞여 들어갈 뿐 어디에도 남지 않았다.

**고친 방법**
- 표 `inbody_read_stats`(`V9`): 칸마다 한 줄, 9줄. 읽은 횟수 · 고친 횟수 · 직접 채운 횟수만 있다. 사용자를 가리키는 칸이 없어 탈퇴 처리에 넣을 것이 없다.
- 화면(`InbodyConsult.tsx`): 읽어 온 원래 값을 기억해 두었다가 "이 숫자로 상담 시작" 때 지금 값과 견줘 칸 이름 목록(`readFeedback`)만 상담 요청에 싣는다. 값은 보내지 않는다. `72.4` 와 `72.40` 은 같은 값으로 본다. 한 번 보내면 비워서 같은 사진으로 다시 상담해도 두 번 세지 않는다. 직접 입력은 보내지 않는다.
- 서버(`InbodyReadStatService`): 아는 칸 이름 9개만 · 겹치지 않게 받고, 고친 칸은 읽은 칸 안에서만 · 채운 칸은 읽지 못한 칸 안에서만 인정한다. 상담이 된 뒤에 세고, 세다가 실패해도 상담 결과는 돌려준다.
- 올리는 방법은 DB 에 "1 더해"를 시키는 쿼리(`InbodyReadStatRepository`) — 동시에 눌러도 하나가 사라지지 않는다.
- 사용자가 정한 것: 보는 화면은 만들지 않고 DB 에서 조회(`SELECT * FROM inbody_read_stats;`) · "못 읽어서 채운 횟수"도 같이 센다.

**확인한 방법**
- `AiInbodyReadStatTest` 5개(실제 PostgreSQL, 상담 답은 가짜 AI 서버): `V9` 가 9줄을 0 으로 넣음 · 읽은 3칸 / 고친 1칸 / 채운 1칸이 그 칸만 1 오름 · 목록이 없으면 아무것도 안 오름 · 모르는 이름 · 중복 · 앞뒤 안 맞는 목록은 걸러짐 · 목록이 10개면 AI 를 부르기 전에 400.
- 화면의 비교 함수를 따로 실행: `72.4`→`72.40` 은 안 고친 것, `33.1`→`31.3` 과 값을 지운 것은 고친 것, 빈 칸에 넣은 것은 채운 것.
- 백엔드 전체 테스트 167개 통과. `bash scripts/verify.sh --quick` 통과.

**아직 못 한 것**
- 로그인한 실제 화면에서 숫자를 고친 뒤 DB 의 횟수가 오르는 것은 보지 못했다(로컬에서 사용자가 해 보고 DB 를 조회하면 된다).
- 화면이 보낸 이름이라 일부러 틀린 목록을 보내면 집계가 흐려질 수 있다. 내부 참고 자료로만 쓴다.
- 숫자를 읽기만 하고 상담을 시작하지 않은 경우는 세지 않는다.
- 운영 배포 전 Railway 에서 DB 스냅샷(새 표를 만들기만 하고 기존 데이터는 건드리지 않는다).

---

## 2027-01-01 · 라운지 입장 · 퇴장을 한 사람분만 받기 1/2 — 화면이 먼저 알아듣게 (#86)

**불편**
- 라운지에 여러 명이 한꺼번에 들어오면 입장이 느려진다(200명 15.8초, 300명 약 2분 — `docs/BENCHMARKS.md` 2절). 실시간 서버가 재시작돼 모두 다시 붙을 때 생긴다.

**원인**
- 누가 들어오거나 나갈 때마다 서버가 방 전원에게 전원 목록(`lounge:players`)을 다시 보낸다(`realtime/src/server.ts` 의 `broadcastPlayers`). 움직임은 12월에 바뀐 것만 보내게 고쳤지만 입장 · 퇴장은 그대로였다.

**고친 방법 (이번 PR 은 화면만)**
- `Lounge.tsx` 가 `lounge:joined`(한 명 추가) · `lounge:left`(한 명 빼기)를 알아듣게 했다. 전체 목록(`lounge:players`)도 그대로 받는다.
- 같은 번호가 이미 있으면 빼고 붙인다(다시 들어온 사람이 두 번 그려지지 않게).
- 서버는 아직 바꾸지 않았다. 화면과 실시간 서버는 따로 배포되고 폰에 예전 화면이 남아 있을 수 있어서, 받는 쪽을 먼저 내보낸다. 서버는 다음 PR.

**확인한 방법**
- 개발용 손님 입장으로 라운지를 띄우고(로그인 확인을 뺀 임시 경로, 커밋하지 않음) 손님 봇을 들여보냈다 내보냈다.
- 지금 서버: 화면 인원 1명 → 2명 → 1명. 전과 같다.
- 서버를 임시로 새 방식으로 바꿔서(커밋하지 않음): 봇 둘을 시간차로 넣고 빼니 2명 → 3명 → 2명 → 1명. 먼저 있던 봇은 전체 목록 1번 · `lounge:joined` 1번 · `lounge:left` 1번을 받았다.
- 타입 검사 0 오류, 린트 늘지 않음, 빌드 통과.

**아직 못 한 것**
- 로그인한 계정으로는 보지 않았다(손님 입장으로만). 모바일 폭으로도 보지 않았다 — 화면 배치는 바꾸지 않았다.
- 서버 쪽 변경과 측정(`bench/lounge-ramp-split.mjs`) · 방 분리 검사(`npm run check:rooms`)는 다음 PR (#86).
## 2027-01-01 · 인바디: 숫자를 확인한 뒤에 상담 — 올리기 → 숫자 확인 → 상담 (#101, 화면)

**불편**
- "입력값 재확인"이 결과가 다 나온 뒤에 있었다. 숫자가 틀렸으면 틀린 숫자로 쓴 긴 상담을 먼저 읽게 된다.
- 기다리는 동안 "AI 상담 중..."만 보여서 얼마나 걸리는지 알 수 없었다.

**원인**
- `InbodyConsult.tsx` 의 `onSubmit` 이 숫자 읽기와 상담을 한 번에 하는 `POST /api/ai/inbody/consult` 를 불렀다. 숫자를 고치는 칸은 결과 화면 아래쪽 `입력값 재확인 (핵심 4개)` 하나였다.

**고친 방법**
- 화면을 세 단계로 나눴다(`step`: input → confirm → result).
  - 1단계: 파일이면 `POST /api/ai/inbody/extract` 로 숫자만 읽어 온다. 직접 입력이면 AI 를 부르지 않고 바로 2단계로.
  - 2단계: 새 부품 `components/inbody/MetricConfirmStep.tsx`. 9칸(필수 4칸 + 5칸)에 읽은 값이 채워져 있다. 또렷하지 않은 칸(low)은 노란 테두리와 "확인", 못 읽은 필수 칸은 빨간 테두리와 안내. 필수 4칸이 다 차야 "이 숫자로 상담 시작"이 눌린다.
  - 3단계: 확인한 숫자로 `POST /api/ai/inbody/review-consult`. 결과 화면은 그대로.
- 결과 아래 `입력값 재확인` 칸을 없애고 "숫자 다시 확인하기" 버튼으로 바꿨다 — 2단계로 돌아간다. 판정 장면의 "숫자 확인하기"도 같은 곳으로.
- 기다리는 동안 무엇을 하는지(읽는 중 / 상담 쓰는 중)와 지난 초, "길면 1분쯤"을 보여 준다. "보통 몇 초"는 쓰지 않았다(아직 재지 않은 값이라서).
- 안내 문구의 개발자용 표현("OCR 추출")을 걷어 냈다.
- 칸 이름 · 확신 정도 타입은 `lib/inbodyMetrics.ts` 로(부품 파일에서 상수를 내보내면 린트에 걸린다).
- 서버 · DB 는 바꾸지 않았다. 예전 `POST /inbody/consult` 는 화면에서 안 쓰게 됐지만 지우지 않았다.

**확인한 방법**
- 새 부품을 임시 미리보기 화면에 띄워 확인(확인 뒤 지움): 데스크톱에서 필수 4칸의 입력칸 높이가 같음(352px), 375px 에서 가로 넘침 0. 못 읽은 필수 칸을 채우면 버튼이 켜지고 누르면 상담 시작이 불린다. 직접 입력(빈 칸)은 빨간 테두리 없이 시작.
- `bash scripts/verify.sh --quick` 통과(타입 검사 0 오류, 린트 `InbodyConsult.tsx` 8 → 7).
- 실제 화면(`/ai/inbody`)은 로그인이 필요해 사용자가 로컬에서 직접 확인했다: 올리기 → 숫자 확인 → 상담 흐름에 문제 없음.

**아직 못 한 것**
- 읽기 응답 시간과 칸별 정확도는 재지 않았다(#100 에 남은 일).
- 사용자가 어떤 항목을 고쳤는지 세는 일(이슈의 할 일)은 다음 PR 로 — 서버와 DB 가 필요하다. #101 은 열어 둔다.

---

## 2027-01-01 · 인바디: 숫자 읽기를 상담과 나누기 — `POST /api/ai/inbody/extract` (#100, 서버)

**불편**
- 인바디 사진을 올리면 AI 호출 한 번이 숫자를 읽고 긴 상담 글까지 쓴다. 숫자를 잘못 읽으면 틀린 숫자로 쓴 상담이 그대로 나온다.
- 빈 파일 · 10MB 넘는 파일을 올려 거절당해도 하루 AI 한도가 1회 줄었다.

**원인**
- `AiService.requestInbodyConsultation` 의 지시문 하나가 "숫자를 읽고 한국어로 코칭해라"였고, 답 형식도 숫자 · 목표 · 영양 · 상담 글이 한 덩어리였다.
- `AiController.consultInbody` 가 `checkAiQuota` 를 파일 검사보다 먼저 불렀다.

**고친 방법**
- 새 API `POST /api/ai/inbody/extract`: 사진 · PDF 를 받아 숫자 9개 · 칸마다 확신 정도(high · low · none) · 빠진 핵심 칸(`missingCore`)만 돌려준다. 글은 쓰지 않는다.
- `AiService.requestInbodyExtraction`: 읽기만 시키는 지시문과 작은 답 형식(`inbody_extract_result`)을 따로 뒀다. 호출은 한 번(재시도 없음).
- 서버가 맞추는 것: 범위를 벗어난 값은 비운다(상담과 같은 검사 `normalizeMetrics`). 값이 빈 칸은 AI 가 뭐라고 했든 none, 값이 있는데 high 가 아니면 low. 계산으로 빈 칸을 채우지 않는다.
- 파일 검사(`requireInbodyFile`)를 한도 차감 앞으로 옮겼다 — 새 API 와 예전 `consult` 둘 다.
- 사용자가 정한 것: 못 읽어도 200 에 빈 칸 · PDF 는 첫 장만 읽고 여러 장이면 안내 · 읽기도 AI 한도 1회 · 숫자는 기존처럼 `Map`(클래스로 바꾸는 일은 #104 에서 세 API 같이).
- 예전 `POST /inbody/consult` 는 화면이 옮겨 갈 때까지 그대로 둔다. 화면 · DB 는 바꾸지 않았다.
- 자세한 코드: [docs/fixes/2027-01-01-inbody-extract.md](fixes/2027-01-01-inbody-extract.md)

**확인한 방법**
- `AiInbodyExtractTest` 9개(정해 둔 답을 돌려주는 가짜 AI 서버를 상대로): 9칸을 다 읽음 · 상담 칸 없음 · AI 에 보낸 요청에 코칭 지시가 없고 그림이 실림 · 핵심 칸을 못 읽으면 `missingCore` · 체중 720 은 비움 · 빈 칸의 high 는 none 으로 · 계산으로 채우지 않음 · 2장 PDF 는 안내 · 거절된 파일 9번 뒤에도 1분 3회 한도가 그대로(네 번째에 429) · 로그인 필요.
- 백엔드 전체 테스트 161개 통과.

**아직 못 한 것**
- 실제 OpenAI 로는 한 번도 부르지 않았다. 사진에서 숫자를 얼마나 맞게 읽는지, 읽기 응답이 몇 초인지(이슈의 "끝난 모습")는 인바디 결과지 사진이 있어야 잴 수 있다 — #100 은 열어 둔다.
- AI 가 스스로 매긴 확신 정도가 실제 정확도와 맞는지는 모른다. 사용자가 확인하는 화면(#101)이 안전장치다.
- 화면은 아직 예전 API 를 쓴다(#101).

---

## 2027-01-01 · 리프트 무게 0.1kg 이 0kg 으로 저장됐다 — 단위를 맞춘 뒤에 검사 (#77)

**불편**
- 리프트 기록에 0.125kg 보다 작은 무게를 넣으면 오류 없이 0kg 으로 저장됐다. 그 종목의 첫 기록이면 개인 최고로 잡히고 점수 5점도 들어왔다.

**원인**
- `LiftService.add` 가 받은 값 그대로 `weight <= 0` 을 검사하고, 그다음 `record` 에서 0.25kg 단위로 맞췄다. 0.1 은 검사를 통과한 뒤에 0 이 됐다.
- 재현: 고치기 전 코드에 새 테스트(`weightThatRoundsToZeroIsRejected`)를 돌리면 `Status expected:<400> but was:<201>`.
- 운동 세션(`WorkoutSessionService`)은 이미 단위를 맞춘 뒤에 검사하고 있어서 같은 문제가 없었다.

**고친 방법**
- `add` 에서 단위를 먼저 맞추고 검사한다. 맞추는 계산은 `LiftService.roundToStep` 하나로 모아 `record` 와 운동 세션도 같이 쓴다.
- 오류 문구의 "0.5~500kg" 을 실제 최솟값인 "0.25~500kg" 으로 고쳤다(리프트 · 운동 세션 두 곳). 0.25kg 은 예전부터 저장되던 값이라 막지 않았다.

**확인한 방법**
- 새 테스트: 0.1 · 0.12 는 400 이고 기록이 남지 않는다. 0.13 은 0.25kg 으로 저장된다.
- 백엔드 테스트 153개 통과.

**아직 못 한 것**
- 화면에서는 확인하지 않았다. 입력 칸이 0.5 단위(`step={0.5}`)라 화면으로는 이 값을 넣기 어렵고, 화면 코드는 바꾸지 않았다.
- 이미 0kg 으로 저장된 기록이 운영에 있는지는 보지 않았다.

---

## 2027-01-01 · AI 호출에 시간 제한이 없었다 — 연결 5초 · 응답 30초(사진 60초) (#99)

**불편**
- OpenAI 가 답하지 않으면 AI 요청이 끝나지 않는다. 사용자는 "AI 상담 중..."만 계속 보고, 서버는 그 요청을 붙잡고 있다.
- 같은 파일의 오류 문구 4개가 깨져 있고(`AI ?占쎈떟...`) 6개는 영어였다.

**원인**
- `AiService` 의 OpenAI 호출 세 곳(AI 코치 · 플래너 · 챗봇 / 인바디 숫자 상담 / 인바디 사진)이 시간 제한 없이 `HttpClient.newHttpClient().send(...)` 를 썼다. 호출마다 클라이언트도 새로 만들었다.
- 이슈에는 네 곳이라고 적었는데 네 번째인 `OpenAiFoodPhotoRecognizer` 는 이미 45초 제한이 있었다.
- 재현: 연결만 받고 답하지 않는 가짜 서버(`ServerSocket`)를 상대로 부르면 고치기 전 코드는 20초 안전 제한에 걸릴 때까지 돌아오지 않았다.

**고친 방법**
- 세 곳에 복사돼 있던 "보내기 → 상태 검사 → 답 글 꺼내기"를 `callOpenAi(key, root, timeout)` 하나로 모았다.
- 응답 제한은 요청에(`.timeout`), 연결 제한 5초는 같이 쓰는 클라이언트 하나에 넣었다. 값은 설정으로 바꿀 수 있다: `openai.timeout.text`(기본 30초) · `openai.timeout.vision`(기본 60초).
- 시간 초과는 504 와 "AI 응답이 늦어지고 있어요. 잠시 후 다시 시도해 주세요."로 알린다. 나머지 문구도 한국어로 바꿨고, 문구 끝에 붙던 상태 번호는 로그로 옮겼다.
- 자세한 코드: [docs/fixes/2027-01-01-ai-timeout.md](fixes/2027-01-01-ai-timeout.md)

**확인한 방법**
- `AiServiceTimeoutTest` 추가: 답하지 않는 서버를 상대로 1초 제한을 주면 1.6초 만에 504 와 한국어 문구가 나온다(고치기 전에는 20초 제한에 걸려 실패).
- 백엔드 전체 테스트 152개 통과(`@Value` 의 `30s` 가 `Duration` 으로 읽히는 것도 여기서 확인).

**아직 못 한 것**
- 30초 · 60초는 실제 응답 시간을 재서 정한 값이 아니다(음식 사진 인식의 45초를 참고한 시작값). 실제 OpenAI 호출로는 확인하지 못했다.
- 인바디 사진 분석은 품질 점수가 낮으면 한 번 더 불러서 최악의 경우 2분까지 기다린다 — #100 에서 다룬다.
- 화면에서 504 문구가 뜨는 모습은 직접 보지 못했다(`lib/httpError.ts` 가 서버의 한국어 `message` 를 살리는 것까지 코드로 확인).

---

## 2027-01-01 · 출석의 강도 · 자랑 멘트 칸을 DB 에서 지우기 — `V8` (#94 후속, 칸 지우기 2/2)

**불편** 코드는 어제(PR #126)부터 두 칸을 쓰지 않는데 DB 에는 칸이 남아 있었다.

**원인** 칸 지우기를 둘로 나눴다. 코드부터 그 칸을 안 쓰게 해서 배포하고(되돌릴 수 있음), 그다음에 칸을 지운다(되돌릴 수 없음). 한 번에 하면 배포 중에 예전 서버가 사라진 칸을 읽다가 오류가 난다.

**고친 방법**
- 새 이전 파일 `db/migration/postgresql/V8__drop_attendance_intensity_share_comment.sql`: `attendance_logs` 에서 `workout_intensity` · `share_comment` 를 `DROP COLUMN IF EXISTS`. 두 칸에는 인덱스 · 제약이 없다(V0 에서 확인). `memo` 는 남긴다.
- `db/migration/README.md` 에 "칸을 지울 때(PR 두 번)" 절을 넣었다.
- 코드 변경은 없다. Flyway 로 표 모양을 바꾼 첫 사례다(#85 뒤).

**확인한 방법**
- 저장소 전체에서 두 칸 이름을 찾았다: V0(기준선)과, 예전 화면이 강도를 보내도 무시하는지 보는 테스트 한 곳뿐.
- 백엔드 전체 테스트 151개 통과. 테스트 DB 로그에 `Migrating schema "public" to version "8 - ..."` · `Successfully applied 9 migrations`.
- 운영과 같은 DB 에서 연습: 임시 PostgreSQL 18 에 운영 구조 + 백업에서 꺼낸 실제 운영 Flyway 기록(0~7)을 올리고, 두 칸에 값이 든 시험용 출석 3건을 넣은 뒤 `prod` 프로필로 서버를 띄웠다.
  - `Successfully validated 10 migrations` → `Current version: 7` → `Migrating ... to version "8"` → `Successfully applied 1 migration`(0.015초) → `Started BackendApplication`
  - 칸 18 → 16, 두 칸 없음. 행 3건 · 메모 3건 · 응원 수 그대로. 공유 응답 200.
- 로컬 DB: 서버를 다시 띄워 V8 적용, `/ping` · `/api/gyms` 200.

**아직 못 한 것**
- 실제 운영 배포. 머지하면 운영 DB 에서 두 칸의 값이 사라지고 되돌릴 수 없다. 운영에 값이 몇 건 있는지는 세지 않았다(2026-12-31 백업 파일에는 들어 있다).
- 연습은 구조만 운영과 같고 데이터는 시험용 3건이다. `attendance_logs` 가 작은 표라 잠금 시간은 문제 되지 않을 것으로 보지만 운영에서 재지는 않았다.

---

## 2026-12-31 · 가입 신청 목록에 신청자 이메일이 실렸다 — 응답과 화면에서 빼기 (#76)

**불편**
- 운동 모임 · 짐의 가입 신청 목록(`GET /api/crew/groups/{id}/join-requests`)이 신청자 이메일을 돌려주고, 모임장 · 운영진 화면이 닉네임 아래에 그대로 보여 줬다. 처리방침에는 "이메일은 보여 주지 않아요"라고 썼다.

**원인**
- `CrewServiceImpl.listJoinRequests` 가 `CrewJoinRequestResponse.email` 을 채웠다. 친구 API 는 10월에 뺐는데 여기가 남았다.
- 화면은 `CrewChallenge.tsx` · `GymPage.tsx` 가 이 값을 그렸다.

**고친 방법**
- 서버: `CrewJoinRequestResponse` 에서 `email` 칸을 없애고 채우는 줄을 지웠다. `userId`(승인 · 거절 · 신고 대상)는 남긴다.
- 화면: 두 타입(`types/crew.ts` · `types/gym.ts`)의 `email` 과 두 화면의 이메일 줄, 쓰지 않게 된 `displayEmail` import 를 지웠다.
- 서버 응답 · 타입 · `CrewChallenge.tsx` 의 이메일 줄은 사용자가 직접 고쳤고, 나머지(import · `GymPage.tsx` · 테스트)를 이어서 했다.

**확인한 방법**
- `GymControllerTest.joinRequestListHasNoEmail` 추가: 모임장이 목록을 부르면 닉네임 · `userId` 는 있고 `email` 은 없다. 신청자 본인이 부르면 403.
- 백엔드 전체 테스트 151개 통과. `bash scripts/verify.sh --quick` 통과(타입 검사 0 오류, 린트는 늘지 않음).

**아직 못 한 것**
- 로그인한 모임장 화면은 직접 보지 못했다(코드에서 이메일 줄이 없어진 것까지 확인).
- 닉네임이 같은 신청자를 구분할 방법은 따로 두지 않았다.

---

## 2026-12-31 · 출석의 강도 · 자랑 멘트를 코드에서 걷어 내기 (#94 후속, 칸 지우기 1/2)

**불편** #94 에서 출석 화면의 강도 · 메모 · 자랑 멘트 입력란을 없앴는데, DB 칸과 그 칸을 나르는 코드는 그대로였다. 화면은 예전 값을 지키려고 받은 값을 그대로 돌려보내고 있었다.

**원인** #94 는 "API · 저장 구조는 바꾸지 않는다"로 했다. 표 모양을 SQL 로 바꿀 수 있게 된 것은 #85 뒤다.

**쓰는 곳을 찾아보니**
- 강도(`workout_intensity`) · 자랑 멘트(`share_comment`): 새로 쓰는 곳이 없다. 읽는 곳만 남아 있었다(출석 상세의 강도 칩, 공유 카드의 강도 · 한마디, 링크 미리보기 설명, 관리자 응답).
- 메모(`memo`): **남긴다.** 입력란은 없앴지만 러닝(`RunService`) · 운동 세션(`WorkoutSessionService`) · 활동(`ActivityService`)이 출석을 같이 남길 때 요약("러닝 5.2km · 31분")을 여기에 넣고, 출석 화면 · 달력 · 공유 화면이 보여 준다.

**고친 방법** 칸을 지우기 전에 코드부터 그 칸을 안 쓰게 한다(이번). 칸은 다음 PR 에서 `V8` 로 지운다.
- 백엔드: `AttendanceLog` 에서 두 필드 삭제, 요청(`AttendanceUpsertRequest`)과 응답 4개(`AttendanceLogResponse` · `AttendanceShareResponse` · `AttendancePublicShareResponse` · `AdminAttendanceLogResponse`)에서 삭제, `AttendanceServiceImpl` 의 강도 검사 · 자랑 멘트 정리 · 비교 삭제, 링크 미리보기 설명(`AttendanceSharePageController`)은 고정 문구로.
- 프론트: `Attendance.tsx`(타입 · 돌려보내기 · 강도 칩), `AttendanceShareView.tsx`(강도 표시 삭제, 한마디는 메모만), `Home.tsx` · `adminApi.ts`(타입).
- 테스트: 강도를 보내도 오류 없이 무시하고 응답에 싣지 않는지로 바꿨다.

**확인한 방법**
- 백엔드 전체 테스트 150개 통과. DB(V0)에는 두 칸이 그대로 있고 엔티티에만 없다 — Hibernate `validate` 는 남는 칸을 문제 삼지 않는다.
- `bash scripts/verify.sh --quick` 통과(타입 0 오류, 린트 늘지 않음).
- 로컬 DB 에 강도 · 자랑 멘트가 든 시험용 공유 기록을 넣고(끝난 뒤 삭제) 새 서버로 확인: 공개 응답에 두 값이 없고, 링크 미리보기 설명은 "오늘 운동 완료 · 득근득근".
- **예전 화면 + 새 서버**: 다른 작업 폴더에서 떠 있던 고치기 전 프론트(5173)로 공유 화면을 열었다 → 정상 표시(캐시된 예전 화면이 깨지지 않는지 본 것).

**아직 못 한 것**
- 고친 프론트로는 화면을 보지 못했다. 5173 을 다른 작업이 쓰고 있어 5174 로 띄웠는데 로컬 서버가 그 주소를 허용하지 않는다(CORS). 로그인이 필요한 출석 화면 · 달력 상세도 보지 못했다.
- 예전에 적어 둔 강도 · 자랑 멘트는 이 배포부터 화면에 보이지 않는다(DB 에는 `V8` 전까지 남아 있다). 운영에 몇 건 있는지는 세지 않았다.
- 칸 삭제(`V8`)는 이 PR 을 배포하고 문제없는 것을 본 뒤 다음 PR 로.

---

## 2026-12-31 · 예전 방식의 실행기 · MySQL 용 파일 · 겹친 설정 치우기 (#85 6단계, 마지막)

**불편** 세 환경이 모두 새 방식(Flyway 먼저 + `validate`)이 됐는데 예전 방식의 부품이 꺼진 채 남아 있었다. 켜질 때마다 "데이터 이전이 꺼져 있습니다" 경고가 찍혔고, 같은 설정이 세 파일에 따로 적혀 있었다.

**원인** 옮기는 동안에는 운영이 예전 방식으로 돌아야 해서 지우지 않고 스위치로 꺼 두기만 했다.

**고친 방법**
- 지움: `config/DataMigrationRunner.java`(Hibernate 다음에 Flyway 를 돌리던 실행기), `db/migration/mysql/`(MySQL 용 이전 파일 5개 + `.gitkeep`).
- `application.properties`(공통): `spring.flyway.enabled=false` · `app.data-migrations.enabled` 를 지우고 `ddl-auto=validate` · `spring.flyway.enabled=true` · `locations` · `baseline-on-migrate=true` · `baseline-version=0` 을 넣었다.
- `application-prod.properties` · `application-local.example.properties`(· 내 PC 의 `application-local.properties`): 공통으로 올라간 줄을 뺐다.
- `application-test.properties`: 예전 실행기 스위치만 뺐다. Flyway 줄은 남겼다 — 테스트는 `src/test/resources/application.properties` 가 공통 파일을 가려서 읽지 않는다.
- `build.gradle`: `mysql-connector-j` · `flyway-mysql` 을 뺐다.
- `BackendApplication` 주석, `db/migration/README.md` · `README.md` · `CLAUDE.md` 의 예전 방식 설명 정리.
- 남긴 것: `common/` 의 `V1` · `V3`, `postgresql/` 의 `V0`~`V7`(운영 기록에 있는 파일).

**확인한 방법**
- 지우기 전에 저장소 전체에서 `DataMigrationRunner` · `data-migrations` · `mysql` 을 쓰는 곳을 찾았다(코드 · 테스트에 남은 것 없음).
- 백엔드 전체 테스트 150개 통과.
- 로컬 서버를 다시 띄움 → `Schema "public" is up to date`, `/ping` · `/api/gyms` 200.
- 운영과 같은 DB 에 `prod` 프로필로 띄움: 임시 PostgreSQL 18 에 운영 구조를 올리고, 이번에는 백업에서 꺼낸 **실제 운영 Flyway 기록**을 넣었다 → `Successfully validated 9 migrations` · `Current version: 7` · `No migration necessary` · `Started BackendApplication`. 기록은 그대로.

**아직 못 한 것**
- 실제 운영 배포 뒤 확인(Railway 로그의 `Started BackendApplication`, 로그인 · 출석).
- 이 PC 의 Windows 환경변수(`SPRING_PROFILES_ACTIVE=mysql`, `SPRING_DATASOURCE_USERNAME` · `PASSWORD`)는 그대로다. launch.json 이 덮어쓰고 있어 동작에는 문제없다. 지울지는 사용자가 정한다.

---

## 2026-12-31 · 관리자 출석 · 문의 목록이 검색어 없이 열면 500 이었다 (#120)

**불편** 운영 로그에 `GET /api/admin/attendance/logs` 가 `function lower(bytea) does not exist` 로 실패한 기록이 있었다. 관리자 화면을 처음 열 때(검색어 없음)가 그 경우다.

**원인** 두 쿼리가 `:query is null or lower(u.email) like lower(concat('%', :query, '%'))` 모양이었다. 검색어가 null 이면 PostgreSQL 이 매개변수 타입을 알 수 없어 `bytea` 로 보고, `lower(bytea)` 가 없어 실패한다. MySQL 은 통과해서 로컬(예전 MySQL)에서는 드러나지 않았다. 2026-03-31 관리자 페이지 개편 때부터 있던 것이고 #85 배포와는 관계없다. 공동구매 검색(`ProteinRepository`)은 같은 문제를 이미 고쳤는데 이 두 곳이 빠져 있었다.
- 같은 쿼리를 검색어를 넣어 먼저 한 번 부르면 그 뒤로는 null 도 통과한다(실행 순서에 따라 될 때도 있었다). 테스트에서 직접 확인했다.

**고친 방법** 공동구매와 같은 방식. 검색어가 없으면 null 대신 `""` 를 넘기고 조건을 `:query = ''` 로.
- `AttendanceLogRepository.searchForAdmin` · `InquiryRepository.searchForAdmin`: `:query is null` → `:query = ''`
- `AttendanceServiceImpl.listLogsForAdmin`: 빈 검색어를 `null` → `""`
- `AdminController.listSupportInquiries`: 같은 처리
- `AdminSearchTest`(새 파일, 5개): 두 API 를 검색어 없이 · 공백만 · 검색어 넣어 부른다. 검색어 없는 호출을 먼저 돌리도록 순서를 고정했다.

**확인한 방법**
- 고치기 전: 임시 테스트로 쿼리를 직접 불러 출석 · 문의 모두 검색어 null 이면 실패, 검색어가 있으면 성공(PostgreSQL 18).
- 새 테스트를 고치기 전 코드로 실행 → 5개 중 3개 실패. 고친 뒤 → 5개 통과.
- 백엔드 전체 테스트 150개 통과.

**아직 못 한 것**
- 관리자 화면을 직접 열어 보지는 못했다(관리자 로그인 필요). 운영 배포 뒤 관리자 출석 · 문의 화면이 열리는지 사용자가 확인.

---

## 2026-12-31 · 라운지에서만 캐릭터 색이 달랐다 — 입장할 때 MBTI 를 보내지 않았다 (#121)

**불편**
- #117 로 홈 지도는 카드 그림과 같아졌는데, 라운지에 들어가면 내 캐릭터가 또 다른 색이었다(사용자 확인).

**원인**
- 피부 · 머리 · 기본 옷 색은 MBTI 로 정한다. 라운지의 사람 정보는 실시간 서버가 주는데, MBTI 는 입장권에 없고 클라이언트가 `lounge:join` 에 실어 보내야 한다(`realtime/src/server.ts` `extrasFromPayload`).
- `Lounge.tsx` 는 `{ nickname }` 만 보냈다. 그래서 라운지에서는 모두가 MBTI 없는 기본 색(회색 옷 `#4A4E57`)이었다.
- 로컬 실시간 서버에 직접 붙어 확인: MBTI 없이 입장 → 돌아온 값 `mbti: null`, 옷 `#4A4E57`. `mbti: "ENFP"` 로 입장 → `mbti: "ENFP"`, 옷 `#F0BE2E`.
- 옷 색을 `plaza.ts` 가 "서버 장착 색 → MBTI 색"으로 따로 정해서, 머리띠 색(겉모습 계산 쪽)과도 어긋날 수 있었다.

**고친 방법**
- `pages/Lounge.tsx`: 연결하는 동안 `/api/mypage/stats` 에서 내 MBTI 를 받아 `lounge:join` 에 같이 보낸다. 못 받으면 전처럼 없이 입장한다.
- 옷 색도 `spriteOf`(look.ts) 결과를 넘긴다.

**확인한 방법**
- 위의 서버 실험(보내기 전 / 뒤 값 비교).
- `bash scripts/verify.sh --quick` 통과.

**아직 못 한 것**
- 로그인한 실제 라운지는 화면으로 보지 못했다(사용자가 확인).
- 진화 갈래 색 · 이 기기에만 저장된 장착 색은 다른 사람 화면에는 안 보인다(서버가 모르는 값). 내 화면에서만 카드와 같다.

---

## 2026-12-31 · 운영도 표 모양을 Flyway 가 정하고 Hibernate 는 검사만 (#85 5단계)

**불편** 운영만 Hibernate 가 표를 알아서 고쳤다(`ddl-auto=update`). 칸을 지우거나 이름을 바꿀 수 없고, 무엇이 언제 바뀌었는지 남지 않았다.

**원인** `application-prod.properties` 8행이 `update` 였고, Flyway 는 Hibernate 다음에 `DataMigrationRunner` 가 돌렸다.

**고친 방법** `application-prod.properties` 한 곳.
- `spring.jpa.hibernate.ddl-auto` `update` → `validate`
- `spring.flyway.enabled=true`, `spring.flyway.locations`(common · postgresql) — Flyway 가 Hibernate 보다 먼저
- `spring.flyway.baseline-on-migrate=true`, `baseline-version=0` — 기록 표가 없는 DB 를 만나도 예전 실행기와 똑같이 동작하게(운영에는 기록이 있을 것이라 쓰이지 않을 안전장치)
- `app.data-migrations.enabled=false` — 예전 실행기는 끔
- `db/migration/README.md` · `CLAUDE.md`: 세 환경이 같은 방식이라고 고쳐 쓰고, 옮기는 동안의 `IF NOT EXISTS` 규칙을 뺐다.

**확인한 방법** 운영과 같은 DB 를 이 PC 에 만들어 먼저 해 봤다.
- 임시 PostgreSQL 18 에 운영에서 내보낸 구조를 올리고, 운영이 지금까지 해 온 방식(기준선 0 + `V1`~`V7`)으로 Flyway 기록을 만들었다. 그 뒤 구조가 운영과 그대로인지 다시 비교(차이 0, CHECK 표기만 다름).
- 그 DB 에 **운영 프로필(`prod`)** 로 서버를 띄움(비밀 값은 가짜로) → `Current version of schema "public": 7` · `Schema "public" is up to date. No migration necessary.` · `Started BackendApplication`. `V0` 은 실행되지 않았고 기록은 `0:BASELINE, 1~7` 그대로, `/ping` · `/api/gyms` 200.
- 로컬 프로필로도 같은 DB 에 띄워 같은 결과.
- 운영 Flyway 기록: `0`(기준선, 2026-10-11) · `1`~`7` 모두 성공. 연습 때 가정한 것과 같고, `V1`~`V7` 체크섬 7개가 지금 파일과 모두 같다(배포 뒤 고친 파일 없음).
- Railway 백엔드 서비스에 `SPRING_JPA_HIBERNATE_DDL_AUTO` · `SPRING_FLYWAY_*` · `DATA_MIGRATIONS_ENABLED` 환경변수가 없는 것을 사용자가 확인(있으면 설정 파일을 이긴다).
- 배포 전 백업: Railway 요금제로는 새 백업을 만들 수 없어 사용자가 `pg_dump --format=custom` 으로 받아 저장소 밖에 뒀다(표 65개 데이터, `pg_restore --list` 로 읽히는 것 확인).

**아직 못 한 것**
- 실제 운영 배포 뒤 확인(로그의 Flyway 줄, 로그인 · 출석).
- `DataMigrationRunner` · `mysql/` 폴더 지우기는 6단계.

---

## 2026-12-31 · 지도의 작은 내 캐릭터가 카드 그림과 달랐다 — 겉모습 계산을 한 곳(look.ts)으로 (#117)

**불편**
- 홈 지도의 작은 "나"는 노란 민소매에 빨간 머리띠인데, 거울 · 카드의 큰 그림은 빨간 민소매에 파란 머리띠였다(사용자가 두 화면을 나란히 보여 줌). 벨트 · 무릎 보호대 · 손목 붕대도 큰 그림에만 있었다.

**원인**
- 겉모습을 "정하는" 코드가 두 벌이었다. 큰 그림은 `AvatarRenderer` 안에서, 작은 그림은 `spriteShape.ts` 와 각 화면(`Home.tsx` 등)에서 따로 정했다.
- 민소매 색: 큰 그림은 장착 색 → 이 기기에 저장된 장착 색 → 진화 갈래 색 → MBTI 색 순서인데, 홈은 지도에 장착 색 → MBTI 색만 넘겼다. 머리띠 색은 민소매 색에서 정해져 같이 어긋났다.
- 티어 장비는 `chibiArt.ts` 그리는 코드 안에 `tier >= 2` 같은 조건으로 흩어져 있어서 작은 그림이 가져다 쓸 수 없었다.
- 반바지 색(남색 / 회색), MBTI 가 없을 때 기본 색도 서로 달랐다. 같은 MBTI 색 표가 `AvatarRenderer` 와 `engine.ts` 에 한 벌씩 있었다.

**고친 방법**
- `components/avatar/look.ts`(새 파일): `resolveLook` 이 색 · 머리 모양 · 성별 · 몸 단계 · 티어 장비 · 근근이 원판을 한 번에 정한다. MBTI 색 표 · 갈래 색 · 몸 단계 계산을 여기로 옮겼다.
- `chibiArt.ts`: 티어 장비 규칙을 `gearOf(tierStep, tank)` 로 뽑았다. 큰 그림은 이 결과로 그린다(그림은 그대로).
- `AvatarRenderer.tsx`: 직접 정하던 색 · 몸 단계 · 성별 · 머리 모양을 `resolveLook` 결과로 바꿨다.
- `spriteShape.ts`: `resolveLook` 결과를 작은 그림용으로 옮기기만 한다(`spriteOf`). 홈 · 친구 헬스장 · 라운지 · 던전이 쓴다.
- `gymMap/engine.ts`: 작은 그림에 손목 붕대 · 벨트(버클) · 무릎 보호대 · 금 신발을 한 칸짜리로 그린다. 반바지는 큰 그림과 같은 남색.

**확인한 방법**
- 개발 서버에서 티어 8단계의 작은 그림을 크게 그려 봤다: 실버 손목 붕대, 골드 벨트, 플래티넘 무릎 보호대, 다이아 머리띠가 차례로 붙고 민소매가 빨강이면 머리띠가 파랑.
- `/dev/avatars` 의 큰 그림이 전과 같이 나온다.
- `bash scripts/verify.sh --quick` 통과(타입 검사 0 오류, 린트는 늘지 않음).

**아직 못 한 것**
- 로그인한 실제 홈 지도 · 라운지 · 던전 · 친구 헬스장은 화면으로 보지 못했다(사용자가 확인).
- 작은 그림의 머리 모양은 4가지로 단순하다(큰 그림을 줄이면 픽셀이 뭉개져서 그리는 코드는 크기마다 따로 둔다).
- 다른 사람의 캐릭터는 서버가 준 장착 색만 쓴다(그 사람 기기에 저장된 값은 알 수 없다). 던전의 내 민소매 색은 던전 화면이 넘겨주는 값을 그대로 쓴다.
- 운동 동작용 옆모습 그림(`pixelAvatar.ts`)은 장비 규칙을 아직 따로 갖고 있다.

---

## 2026-12-31 · 운영 DB 구조가 기준선(V0)과 같은지 비교 — 같았다, 운영은 PostgreSQL 18 (#85 4단계)

**불편** `V0` 은 "지금 엔티티대로 만들면 이런 구조"인데, 운영 DB 는 몇 달 동안 Hibernate 가 조금씩 고쳐 온 것이라 같다는 보장이 없었다. 다른 채로 운영을 `validate` 로 바꾸면 서버가 뜨지 않는다.

**원인** 운영 구조를 직접 본 적이 없었다.

**고친 방법**
- 사용자가 운영 구조를 내보냈다(`pg_dump --schema-only`, 데이터 없음, 읽기만). 이 PC 의 pg_dump 는 17 이라 `서버 버전이 일치하지 않아` 로 거절됐고, Docker 의 `postgres:18-alpine` 안의 pg_dump 로 내보냈다.
- 임시 PostgreSQL 18 컨테이너에 DB 두 개를 만들었다: 운영 구조를 그대로 올린 것, 빈 DB 에 Flyway 로 `V0`~`V7` 을 실행한 것.
- 비교 결과 구조가 같아서 맞추는 이전 파일(`V8`)은 필요 없다.
- 운영이 18 인 것을 이때 알았다. 테스트 DB(Testcontainers)를 `17-alpine` → `18-alpine` 으로 올렸다.
- 로컬 DB(`docker-compose.yml`)도 18 로. 17 의 데이터 파일을 18 이 읽지 못해 볼륨을 지우고 새로 만들었다(사용자 확인). 18 이미지는 볼륨을 `/var/lib/postgresql/data` 가 아니라 `/var/lib/postgresql` 에 붙인다.

**확인한 방법**
| 비교한 것 | 운영 | V0~V7 | 차이 |
|---|---|---|---|
| 표 | 65 | 65 | 0 |
| 칸(이름 · 타입 · 길이 · NULL · 기본값 · 자동 증가) | 587 | 587 | 0 |
| 제약(PK 62 · FK 83 · UNIQUE 30 · CHECK 28 · NOT NULL 353, 이름과 정의) | 556 | 556 | 0 |
| 인덱스 정의 | 121 | 121 | 0 |
| 확장 | pg_trgm | pg_trgm | 0 |

- 같은 pg_dump 로 두 DB 를 다시 뽑아 줄 단위로 비교: 3,637줄씩, 순서를 무시하면 차이 0. 순서까지 보면 표 10개(`users` · `proteins` · `workout_crews` 등)에서 칸 순서만 다르다 — 운영은 나중에 추가한 칸이 뒤에 붙어 있어서다. 칸 순서는 Hibernate 검사에도 코드에도 영향이 없다(이전 SQL 은 칸 이름을 적어서 넣는다).
- 테스트 145개 통과, 로그에 `PostgreSQL 18.7`.
- 로컬: 18.7 에서 서버를 다시 띄움 → Flyway 기록 0~7 성공, 표 65개, `/ping` 200.

**아직 못 한 것**
- 운영의 Flyway 기록(`flyway_schema_history` 의 줄)은 보지 못했다. 구조만 내보내서 데이터가 없다. 5단계 전에 0~7 이 모두 성공으로 적혀 있는지 확인해야 한다.
- 내보내는 중 운영 DB 주소가 채팅 캡처에 찍혔다. 비밀번호 교체를 권했다.

---

## 2026-12-31 · 근근이가 확인용 화면에만 있었다 — 홈의 할 일 보드 위에 세우기 (#108)

**불편**
- 근근이 그림과 동작은 만들었지만 `/dev/avatars`(개발 서버 전용)에만 있어서 사용자는 볼 수 없었다.

**원인**
- #108 첫 단계에서 그림만 넣고 실제 화면 배치는 다음으로 미뤘다.

**고친 방법**
- 새 부품 `components/mascot/GeungeuniGuide.tsx`: 근근이 버튼 + 말풍선 하나. 눌러야 말하고 4초 뒤 닫힌다(다시 누르면 바로 닫힘). 창은 띄우지 않는다.
- 홈 "지금 해야 할 일" 화이트보드 오른쪽 위 틀에 올라서 있다. 보드가 넘치는 그림을 자르기 때문에(`overflow: hidden`) 보드를 `action-hub-wrap` 으로 감싸고 그 안에 세웠다.
- 상태에 맞는 동작과 한마디(`Home.tsx` 의 `geun`) — 이미 받아 온 값만 쓴다: 로그인 전 인사, 할 일이 남으면 다음 할 일, 다 하면 뿌듯, 이번 달 마지막 기록이 사흘 넘게 전이면 시무룩 + "기다렸어요".
- 대사는 상황마다 서너 개를 두고 누를 때마다 차례로 말한다(같은 말만 반복하면 금방 지루하다는 사용자 요청). AI 가 만드는 말이 아니라 정해 둔 문장이다.
- 처음 온 기기에서 한 번만 스스로 인사한다(localStorage `geun_intro_seen_v1`).
- 문구에 캐릭터 이름은 아직 넣지 않았다(상표 상담 전, #110).
- 사용자가 로컬에서 보고 알려 준 두 가지를 같이 고쳤다.
  - 모바일에서 말풍선이 위쪽 "커뮤니티 펼치기" 버튼 뒤로 잘렸다 → 보드 틀에 `z-index` 를 주고, 한 줄로 쌓이는 폭(767px 이하)에서는 보드 위에 자리(`margin-top`)를 뒀다.
  - 홈 지도의 작은 내 캐릭터에는 머리 위 근근이가 없었다(#113 은 큰 그림 `chibiArt` 만 고쳤고, 지도 · 라운지 · 던전의 10×16 그림은 `gymMap/engine.ts` 가 따로 그린다) → `SpriteShape.buddy` 를 넣어 같은 규칙(`buddyPlateOf`)으로 그린다. 둘러보기 캐릭터도 초록 한 장. "나" 이름표는 근근이만큼(3칸) 올렸다.

**확인한 방법**
- 로그인 전 홈을 데스크톱(1200px) · 모바일(375px)에서 띄워 봤다. 누르면 말풍선이 뜨고, 375px 에서 가로 넘침 없음(scrollWidth 375 = clientWidth 375).
- 첫 인사: 저장 값을 지우고 새로 고쳐 말풍선이 저절로 뜨고 닫히는 것을 확인. 처음엔 개발 모드가 효과를 두 번 돌려 인사가 안 나왔다 → "봤음"을 실제로 인사할 때 적도록 고쳤다.
- 대사 돌아가기: 로그인 전 홈에서 다섯 번 눌러 네 문장이 차례로 나오고 다섯 번째에 처음 문장으로 돌아오는 것을 확인. 지도는 화면 폭에 따라 보드 위에 있기도 해서 "아래 지도를…" 문구를 "헬스장 지도를…"로 바꿨다.
- 말풍선: 375px 에서 눌렀을 때 말풍선 맨 위 자리에 있는 요소가 말풍선 자신인 것을 `elementFromPoint` 로 확인하고 화면으로 봤다.
- 작은 그림: 개발 서버에서 `drawChar` 로 티어별 5명을 크게 그려 원판 색 · 한 장 / 두 장 · 머리띠와 같이 나오는 것을 봤다. 지도에서는 둘러보기 캐릭터 머리 위에 초록 원판이 보인다(작아서 표정은 안 읽힌다).
- `bash scripts/verify.sh --quick` 통과(타입 검사 0 오류, 린트는 늘지 않음).

**아직 못 한 것**
- 로그인한 홈(할 일 남음 · 다 함 · 사흘 쉼)의 문구와 동작은 화면으로 못 봤다 — 사용자가 로컬에서 로그인해 확인하기로 했다.
- 빈 화면 두세 곳에 넣기는 #108 에 남아 있다.
- 라운지 광장 · 던전 지도의 다른 사람 캐릭터에도 근근이가 올라가는데(같은 `spriteShapeOf`), 그 화면은 띄워 보지 않았다.

---

## 2026-12-31 · 로컬 DB 를 PostgreSQL 로, 표는 Flyway 가 (#85 3단계)

**불편** 로컬만 MySQL 이라 운영(PostgreSQL)과 종류가 달랐고, 로컬에서는 Hibernate 가 여전히 표를 알아서 고쳤다. 이전 파일을 빠뜨려도 로컬에서는 티가 나지 않았다.

**원인** 로컬 설정(`application-local.properties`, Git 제외)이 MySQL · `ddl-auto=update` 였다.

**고친 방법**
- `docker-compose.yml`(새 파일): 로컬용 PostgreSQL 17. 이 PC 에서만 접속되게 `127.0.0.1:5432` 로 열었다. 아이디 · 비밀번호는 개발용 값.
- 로컬 설정: 접속 주소를 PostgreSQL 로, `ddl-auto=validate`, `spring.flyway.enabled=true`, `app.data-migrations.enabled=false`(테스트와 같은 4줄). 예전 MySQL 줄은 주석으로 남겼다. 이 파일은 Git 에 안 올라가므로 같은 내용을 `application-local.example.properties` 와 README 실행 안내에 적었다.
- `.claude/launch.json`: 이 PC 의 환경변수 `SPRING_DATASOURCE_USERNAME` · `PASSWORD`(예전 MySQL 용)를 개발용 값으로 덮어쓴다.
- `db/migration/README.md` · `CLAUDE.md`: 로컬도 새 방식이라고 고쳤다.
- 로컬 데이터는 옮기지 않았다(사용자 결정 — 테스트용 데이터). MySQL 과 그 안의 데이터는 건드리지 않았다.

**확인한 방법**
- 빈 DB 에서 서버를 띄움 → Flyway 기록 0~7 모두 성공, 표 65개(기록 표 포함), `/ping` 200, `/v3/api-docs` 200, `/api/gyms` 200.
- 처음에는 서버가 뜨지 않았다: `password authentication failed for user "root"`. 설정 파일에는 `muscleup` 이라고 썼는데 환경변수가 이겼다 → launch.json 에서 덮어써서 해결.

**아직 못 한 것**
- 로그인 뒤 화면(출석 · 캐릭터)은 보지 못했다. Google 로그인은 사용자가 직접 해야 한다. 새 DB 라 계정이 새로 만들어진다.
- 새 DB 에는 아주대 짐이 없다. `V2` 가 관리자 계정이 있을 때만 만들기 때문(배포한 파일이라 고치지 않는다). 동아리 화면을 로컬에서 보려면 따로 넣어야 한다.
- 운영은 아직 예전 방식이다(#85 4 · 5단계).

---

## 2026-12-31 · 캐릭터가 단계가 오르면 다른 얼굴 · 덩어리 같은 몸이 됐다 — 더 귀엽게, 여자는 따로, 머리 위 근근이

**불편**
- 사용자: "더 애정 가는 캐릭터였으면", "남자는 귀엽지만 확실하게 몸이 좋게, 여자는 불끈불끈이 아니라 여성미 있는 이쁜 몸".
- 남자 4 · 5단계는 팔 · 어깨가 살색 덩어리로 뭉쳐 보였고, 여자도 단계가 오르면 남자와 같은 넓은 어깨 · 승모 · 식스팩이 나왔다.
- 단계가 높은 사람은 늘 웃는 눈(^^) + 벌린 입이라 큰 눈을 볼 일이 없었다.
- 큰 머리 치비는 다른 게임에도 많아서 그림자만 보고 이 앱 캐릭터인지 알 수 없었다. 아바타(사람)와 마스코트 근근이(아령)도 서로 관계가 없었다.

**원인**
- `chibiArt.ts` 의 치수표 `STAGE` 가 하나뿐이라 `spec.female` 은 머리 모양과 4단계 이상의 크롭탑만 바꿨다. 어깨 반폭 10 · 팔 두께 5 · 알통 3 · 승모 3 을 여자도 그대로 썼다.
- 남자 최대치(팔 5칸 + 알통 3칸 + 바깥 벌림 1칸)가 24칸 폭을 넘어 윤곽이 뭉쳤다.
- `AvatarRenderer` 가 알통 자세(진화 3단계 이상)거나 MASTER 이상이면 표정을 `smile` 로 고정했다.

**고친 방법**
- 머리를 키우고 몸을 줄였다(B: 머리 12줄 · 반폭 7 → 13줄 · 반폭 8, 몸통 7 → 6줄).
- 남자 `STAGE_M`: 팔 최대 5 → 4, 알통 3 → 2, 승모 3 → 2, 다리 5 → 4, 키 +2 → +1. 바깥 벌림은 5단계만. 어깨 폭 순서는 그대로 둬서 단계 차이는 남겼다.
- 여자 `STAGE_F` 를 따로: 어깨 · 팔은 거의 그대로, 승모 · 바깥 알통 없음, 골반(`hip`)이 3단계부터 나온다. 옷으로 단계를 보여 준다 — 0~1 헐렁, 2 몸에 붙음, 3 크롭탑, 4~5 크롭탑 + 레깅스 + 11자 복근(가로 마디 삭제).
- 얼굴: 기본 입을 살짝 웃는 모양으로, 여자는 속눈썹 한 칸. 자세 · 티어로 표정을 바꾸지 않는다(펌핑 · 누르면 반응 · 이긴 순간은 그대로).
- 머리 위 근근이(`spec.buddy`, `buildBuddy`): 가로 아령 근근이가 머리에 앉는다. 사용자가 고른 방향(초크 손 · 아령 머리 · 머리 위 근근이 시안 중).
  - 원판 색 · 장수가 티어: 초록 → 노랑 → 파랑 → 빨강(실제 원판 규격 순서), 색마다 한 장 → 두 장(`buddyPlateOf`).
  - 기분: 쉬는 중 · 출석이 끊길 때는 졸고, 운동 직후(펌핑) · 이긴 순간엔 폴짝 뛴다(`.pxa-buddy-hop`). 아바타 얼굴은 그대로.
  - 따로 묶어 그려서(`art.buddy.runs`) 혼자 뛸 수 있고, 숨쉬기 묶음 안이라 머리와 같이 움직인다. 운동 동작 중에는 그리지 않는다. `AvatarRenderer` 의 `buddy={false}` 로 끈다.
  - "휴식 중" · "경고" 띠가 근근이를 가려서 근근이가 있으면 띠를 14px 올렸다(`.avatar-has-buddy`).
- 눈 깜빡임: 그림이 눈꺼풀 칸(`lids`)을 같이 돌려주고 `.pxa-blink` 가 4초에 한 번 덮는다. 숨쉬기 묶음 안에 넣어 머리와 같이 움직이고, 시드로 박자를 어긋나게 했다.

**확인한 방법**
- `/dev/avatars` 데스크톱(1200px): 남 · 여 서기 · 알통 0~5단계, 표정 6가지, 운동 동작(스쿼트 · 프레스 · 턱걸이 등 정면 동작)이 깨지지 않는 것을 화면으로 봤다.
- 모바일 375px: 가로 넘침 없음(scrollWidth 375 = clientWidth 375).
- 근근이: 티어 8개 원판, 졸음 · 폴짝 · 알통 자세 · 똥머리 · 작은 크기(56 · 40px)를 화면으로 봤다. 폴짝은 `.pxa-buddy-hop` 의 transform 을 1.4초 재서 0 · -6 · -12px 이 나오는 것을 확인.
- 깜빡임: `.pxa-blink` 칸의 opacity 를 4.6초 동안 재서 0 과 1 이 모두 나오는 것을 확인.
- `bash scripts/verify.sh --quick` 통과(타입 검사 0 오류, 린트 5개 파일 0 → 0).

**아직 못 한 것**
- 로그인한 실제 화면(홈 카드 · 친구 · 모임 · 라운지 · 지도)에서는 보지 못했다. 전체 빌드도 돌리지 않았다.
- 옆모습 동작(벤치 · 러닝 등, `pixelPoses.ts`)은 머리 크기를 맞추지 않았다.
- 레깅스는 다리를 반바지 색으로 칠한 것이라 색을 고를 수 없다.
- 운동 동작 중 근근이(바닥에서 응원)는 넣지 않았다 — 지금은 동작 중에 사라진다. 똥머리 · 삐죽 머리는 근근이에 가려진다.
- 띠를 올린 것이 홈 카드 말풍선 등 실제 화면에서 다른 것과 겹치는지는 로그인 화면에서 봐야 한다.
- 그림자 보스 · 종목 그림 · 옆모습 동작에는 근근이가 없다(의도). 라운지 · 지도처럼 `AvatarRenderer` 를 쓰는 곳에는 모두 나온다.

---

## 2026-12-31 · 테스트에서 표를 Flyway 가 만들고 Hibernate 는 검사만 (#85 2단계)

**불편**
- 엔티티와 DB 의 표 모양이 어긋나도 알려 주는 것이 없었다. 테스트 DB 도 Hibernate 가 알아서 맞췄기 때문에(`ddl-auto=update`) 테스트는 늘 통과했다.

**원인**
- Flyway 가 Hibernate 다음에 돌도록 돼 있었다: `BackendApplication` 이 Spring Boot 기본 Flyway 를 빼고(`exclude = FlywayAutoConfiguration.class`), `DataMigrationRunner` 가 `entityManagerFactory` 뒤에 실행.

**고친 방법**
- `BackendApplication.java`: `exclude` 를 지웠다. Spring Boot 기본 Flyway(Hibernate 보다 먼저 실행)를 설정으로 켜고 끌 수 있게 됐다.
- `application.properties`: `spring.flyway.enabled=false`. 로컬 · 운영은 전과 같다(`DataMigrationRunner` 가 Hibernate 다음에).
- `application-test.properties`: `spring.flyway.enabled=true`, 위치 `db/migration/common` · `postgresql`, `ddl-auto=validate`, `app.data-migrations.enabled=false`.
- `db/migration/README.md` · `CLAUDE.md`: 옮기는 동안의 규칙. 엔티티에 칸을 넣으면 `postgresql/` 이전 파일을 같이 쓰고, 운영은 아직 Hibernate 가 먼저 만들므로 `IF NOT EXISTS` 로 쓴다.

**확인한 방법**
- 테스트 로그: `Migrating schema "public" to version "0 - baseline schema"` … `Successfully applied 8 migrations`. 뒤이은 컨텍스트는 `Schema "public" is up to date`.
- 백엔드 전체 테스트 145개 통과 — 0번 기준선이 엔티티와 맞는다는 뜻이다.
- 일부러 어긋나게: `AttendanceLog` 에 필드 하나를 넣고 돌리니 `Schema-validation: missing column [probe_column] in table [attendance_logs]` 로 5개가 모두 실패했다. 되돌렸다.
- 로컬(`local` 프로필, MySQL) 서버를 다시 띄워 전과 같이 뜨는 것을 확인(`/ping` 200).

**아직 못 한 것** (#85)
- 로컬을 PostgreSQL 과 새 방식으로, 운영 스키마 비교, 운영을 `validate` 로. 끝나면 `DataMigrationRunner` 와 `mysql/` 폴더를 지운다.
- `validate` 가 보는 것은 표 · 칸 · 타입이다. 제약(CHECK · UNIQUE)과 인덱스가 어긋난 것은 잡지 못한다.

---

## 2026-12-31 · 표 모양을 만드는 SQL 이 어디에도 없었다 — 기준선 파일 추가 (#85 1단계)

**불편**
- 운영 DB 의 표를 Hibernate(`ddl-auto=update`)가 서버 시작 때 알아서 고친다. 어떤 명령이 실행되는지 PR 에 보이지 않고, 칸을 지우거나 이름을 바꾸는 것은 반영되지 않는다.
- 이것을 "SQL 파일이 표 모양을 정하고 Hibernate 는 검사만" 하도록 바꾸려면, 빈 DB 에 표를 만들 SQL 이 먼저 있어야 하는데 없었다(표 64개 전부 Hibernate 가 만들었다).

**원인**
- 로컬 MySQL 을 엔티티와 비교: 엔티티에 없는 표 `protein`, 칸 `food_items.serving_label` 이 남아 있었다. `update` 는 추가만 하고 지우지 않는다. 운영 PostgreSQL 은 아직 비교하지 못했다.

**고친 방법**
- `backend/src/main/resources/db/migration/postgresql/V0__baseline_schema.sql` 추가. 빈 PostgreSQL 17 에 이전을 끈 채 서버를 띄워 Hibernate 가 표를 만들게 한 뒤 `pg_dump --schema-only --no-owner --no-privileges` 로 내보냈다. `SET` 줄 · `search_path` 를 비우는 줄 · 주석 · `\restrict` 줄은 지웠다.
- 번호를 0 으로 한 이유: 이미 쓰던 DB 는 Flyway 를 처음 켤 때 "버전 0 까지는 된 것"으로 표시돼 있어(`DataMigrationRunner` 의 `baselineVersion("0")`) 0번 파일을 건너뛴다. 빈 DB 에서만 실행된다.
- 설정과 실행 순서는 바꾸지 않았다. 동작은 전과 같다.

**확인한 방법**
- 이미 쓰던 DB: Hibernate 가 만든 DB 에 서버를 두 번 띄웠다. 두 번 다 기록은 `0 기준선, 1~7` 그대로이고 0번 파일은 실행되지 않았다.
- 빈 DB: Flyway 만으로 실행했더니 0번부터 7번까지 8개가 적용됐다.
- 두 DB 의 구조를 내보내 비교: 둘 다 3,635줄, 표 · 칸 · 제약이 같다. 다른 것은 CHECK 제약 31개의 표기(괄호 위치)뿐이고 허용 값은 같다.
- 백엔드 전체 테스트 145개 통과.

**아직 못 한 것** (#85)
- Flyway 를 Hibernate 보다 먼저 돌리고 `validate` 로 바꾸는 것(테스트 → 로컬 → 운영 순서로).
- 로컬을 PostgreSQL 로 맞추는 것. MySQL 용 0번 파일은 만들지 않았다.
- 운영 스키마와 0번 파일의 비교. 운영 구조 내보내기가 필요하다.

---

## 2026-12-30 · 앱을 안내해 줄 캐릭터가 없었다 — 근근이(가로 아령 마스코트)를 확인용 화면에 추가 (#108)

**불편**
- 처음 온 사람에게 출석 · 원판 · 캐릭터 성장을 알려 줄 얼굴이 없다. 안내가 전부 글자다.
- 내 아바타는 사람마다 생김새가 달라서 앱을 대표하는 그림으로 쓰기 어렵다.

**원인**
- 마스코트가 없었다. 캐릭터 그림은 내 아바타(`pixelAvatar.ts`)와 치비 시안(`chibiArt.ts`)뿐이다.

**고친 방법**
- 시안을 대화에서 여러 번 그려 보고 가로 아령 모양으로 정했다(사용자 선택). 가운데 흰 손잡이가 얼굴이고 양옆 추는 귀처럼 움직인다.
- `frontend/src/components/mascot/geungeuniArt.ts`(새 파일): 24×24 칸 그림. 자세를 숫자 몇 개(`GeunPose`)로 정하고, 동작 7개(가만히 · 쫄래쫄래 · 인사 · 뿌듯 · 낑낑 · 시무룩 · 삐짐)는 "몇 번째 장면이면 어떤 자세인가"를 돌려준다. 걷기는 가는 쪽으로 몸을 돌리고(가까운 추는 크게 앞, 먼 추는 작게 뒤), 출발 · 멈춤 장면이 따로 있다. 동작마다 장면 간격이 다르다(낑낑 65ms ~ 시무룩 230ms).
- `frontend/src/components/mascot/Geungeuni.tsx`(새 파일): SVG 로 그린다. 동작이 바뀌면 사이에 눌렸다 펴지는 두 장면을 끼운다. 움직임 줄이기를 켠 기기에서는 첫 장면만 보여 준다.
- `frontend/src/pages/DevAvatars.tsx`: 맨 위에 "근근이" 줄(동작 7개, 추 색 4개, 32 · 48 · 64px, 따라다니기).
- 앱의 실제 화면에는 아직 넣지 않았다. 홈 · 빈 화면은 #108 의 다음 단계다.

**확인한 방법**
- `bash scripts/verify.sh --quick`: 타입 검사 통과, 린트 세 파일 모두 0 → 0.
- `/dev/avatars` 를 데스크톱과 375px 에서 띄워 봤다. 375px 에서 가로 넘침 없음(scrollWidth 375 = clientWidth 375).
- 처음엔 테두리와 발이 `#1B1C1F` 라 앱의 어두운 바탕에서 안 보였다. 테두리 · 발만 `#4A4E57` 로 바꾸고 다시 봤다(눈 · 입은 흰 몸 위라 그대로).
- 따라다니기: "오른쪽으로 부르기"를 누르고 위치를 읽었다. 69% → 1.5초 뒤 85.6% → 8.5초 뒤 91.0%(목표 92%, 1.5 안에서 멈춤). "왼쪽으로 부르기" 1.5초 뒤 71.8%.

**아직 못 한 것**
- 전체 빌드(`verify.sh` 3단계)는 돌리지 않았다(`--quick`).
- 움직임 줄이기를 켠 상태로는 직접 보지 못했다(코드만).
- 옆모습은 정면을 살짝 돌린 그림이다. 완전한 옆모습은 그리지 않았다.
- 손이 추 위에 겹쳐서 32px 에서는 거의 안 보인다. 아이콘용은 손 없는 그림이 따로 필요하다.
- 실제 폰에서는 보지 못했다.

---

## 2026-12-30 · 출석 체크가 세 단계라 길었다 — 한 페이지로 (#94)

**불편**
- 써 본 사람이 출석 체크가 너무 길다고 했다. 모바일에서 "1단계 기록 → 2단계 미디어 → 3단계 공유" 탭을 넘겨야 저장 버튼이 나왔고, 1단계에 운동 종류 · 강도 · 메모 · 자랑 멘트 · 예시 문구가 다 있었다.

**원인**
- 저장 버튼이 3단계 구역과, 3단계일 때만 보이는 아래 저장 바에만 있었다(`Attendance.tsx` 의 `mobileStep`).
- 강도 · 메모는 필요 없다고 정했지만 출석 점수에 들어 있었다(`AttendanceServiceImpl.calculatePointsEarned`). 화면에서만 지우면 받을 길이 없는 점수가 된다.
- 메모 키워드 보너스는 서버(영어 5개)와 화면(한국어 5개)이 서로 다른 낱말을 세고 있어 예상 EXP 와 실제 점수가 달랐다.

**고친 방법**
- 화면: 탭 세 개를 없애고 한 페이지로(운동했다/쉬었다 → 운동 종류 → 사진 · 영상 → 저장). 강도 · 메모 · 자랑 멘트 입력란 삭제. 모바일 저장 바는 늘 보인다.
- 점수: 강도 · 메모 · 키워드 점수를 없애고 기본 점수를 5 → 7 로. 화면의 예상 EXP 도 같은 규칙으로.
- 예전에 적어 둔 메모 · 강도는 지우지 않는다. 수정 저장 때 화면이 그 값을 그대로 돌려보내고, 서버는 받아서 저장하되 점수에 넣지 않는다.
- 코드 단위 기록: [fixes/2026-12-30-attendance-one-page.md](fixes/2026-12-30-attendance-one-page.md)

**확인한 방법**
- 새 테스트 `AttendancePointsTest` 5개(기본 7점, 종류 1점씩, 사진 1점, 강도 · 메모는 저장하되 0점, 휴식 0점)와 백엔드 전체 145개 통과.
- `bash scripts/verify.sh --quick` 통과(타입 검사 0 오류, 린트 1 → 1).

**아직 못 한 것**
- 바뀐 화면을 직접 띄워 보지 못했다(로그인 필요). 데스크톱 · 모바일에서 저장까지 눌러 보는 확인이 남았다.
- 기본 점수 7 은 로컬 기록 18건으로 정했다. 운영 기록으로 다시 보지 않았다.

---

## 2026-12-28 · 할 일이 네 군데에 흩어져 있었다 — 백로그를 GitHub 이슈로 모음

**불편**
- "지금 급한 게 뭐였지?"에 답하려면 GitHub 이슈, 이 파일 각 항목의 "아직 못 한 것", 맨 아래 "남은 문제" 표, 따로 적어 둔 메모를 다 뒤져야 했다.

**원인**
- 할 일을 적는 곳이 정해져 있지 않았다. CLAUDE.md 는 이 파일의 표를 백로그라고 했고, 버그는 이슈로 올리기 시작해 둘로 갈렸다.

**고친 방법**
- 우선순위 라벨 `P1` · `P2` · `P3` 를 만들고, "남은 문제" 표 7건 · 로그인 쪽에 남은 4건 · 운영에서 확인할 것 묶음 1건을 이슈 #82~#92 로 올렸다(표의 작은 정리 2건은 #92 하나로 묶음). 앞서 올린 #76~#79 에도 라벨을 붙였다.
- 이 파일 맨 아래 "남은 문제" 표를 지우고 이슈 주소만 남겼다.
- CLAUDE.md 5절: 백로그는 GitHub 이슈, 새로 찾은 문제는 재현 뒤 이슈로.

**확인한 방법**
- `gh issue list` 로 열린 이슈 15개와 라벨을 확인했다.

**아직 못 한 것**
- 각 항목의 "아직 못 한 것"을 전부 옮기지는 않았다(로그인 쪽과 표만). 예: #73 에서 남긴 "같은 방식(없으면 만들기)이 다른 다섯 곳에도 있다"는 이슈가 없다.
- 식단 사진 양 추정은 이슈로 올리지 않았다(맨 아래 "남은 문제"에 이유).
- 우선순위는 한 번 매긴 것이다. 실제 순서는 그때그때 라벨을 고친다.

---

## 2026-12-28 · API 목록을 한눈에 볼 문서가 없었다 — springdoc 으로 자동 생성(로컬에서만)

**불편**
- API 가 230개인데 목록 · 요청 · 응답 모양을 보려면 컨트롤러 46개를 하나씩 열어야 했다. 화면과 서버를 혼자 만들 때는 코드가 명세 노릇을 했지만, 다른 사람이 API 를 쓰려면 볼 문서가 없다.

**원인(근거)**
- 문서 도구가 없었다: `backend` 에서 `springdoc|restdocs|swagger` 검색 0건.
- 규모: `@RestController`/`@Controller` 파일 46개, `@Get/Post/Put/Patch/DeleteMapping` 230개.

**고친 방법**
- `backend/build.gradle`: `springdoc-openapi-starter-webmvc-ui:2.10.3` 추가. 컨트롤러를 읽어 OpenAPI 문서(`/v3/api-docs`)와 Swagger 화면(`/swagger-ui/index.html`)을 만든다. 2.x 가 Spring Boot 3 용이고(3.x 는 Boot 4 용), 2.10.3 은 Boot 3.5 계열로 빌드된 판이다(Maven Central 의 pom 에서 확인).
- `application.properties`: 기본값은 꺼짐(`springdoc.api-docs.enabled=false`), 같은 파일의 `local` 프로필 구간에서만 켠다. API 목록 전체가 운영에서 열리지 않게 "설정을 빠뜨리면 꺼지는" 쪽으로 잡았다.
- `config/SecurityConfig.java`: `/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html` 을 로그인 없이 열리게. 꺼져 있으면 주소 자체가 없어 404.
- `config/OpenApiConfig.java`(새 파일): 문서 제목 · 설명, 인증 방식(accessToken 쿠키)을 한 번만 적는다. 문서가 켜졌을 때만 만들어진다.
- `config/ApiDocsToggleTest.java`(새 파일): 기본값이면 두 주소가 404, 켜면 로그인 없이 200 이고 `/api/character/me` 의 요약 · 쿠키 인증이 들어 있는지.
- 설명 다는 예시 하나: `controller/CharacterController.java` 의 `GET /api/character/me` 에 `@Operation`(요약 · 설명 · 200/401), 클래스에 `@Tag("캐릭터")`. `dto/character/CharacterProfileResponse.java` 에서 이름만으로 뜻을 알기 어려운 필드 9개에 `@Schema`(설명 · 예시). 동작은 바꾸지 않았다(어노테이션만).
- 파라미터 설명: `controller/AttendanceController.java` 에서 `month` 를 받는 세 곳(`GET /api/attendance` · `/summary` · `/rankings/monthly-media`)에 `@Parameter`(설명 "YYYY-MM 형식" · 예시 `2026-12`). 문서에는 `string` · 필수로만 나와서 Swagger 에서 `12` 를 넣었다가 400 을 받은 것이 계기다(형식은 `parseMonthOrThrow` 를 열어야 알 수 있었다).
- 출석 묶음 전체: `AttendanceController` 의 API 11개에 `@Tag("출석")` · `@Operation`(요약 · 코드만 봐서는 모르는 규칙 · 응답 코드) · 날짜 · 주소 · limit 의 `@Parameter`. 요청 · 응답 DTO 4개(`AttendanceUpsertRequest` · `AttendanceLogResponse` · `AttendanceSummaryResponse` · `AttendanceRankingItemResponse`)에 `@Schema`. 설명은 `AttendanceServiceImpl` 을 읽어 확인한 것만 적었다: 오늘 · 어제만 수정, 운동 종류 `weight|cardio|stretch` · 강도 `light|normal|hard`, 응원 10분에 한 번, 신고 1인 1회, 랭킹 limit 1~50 · 2분 캐시, 동시 저장 409. 로그인 없이 열리는 두 개(`GET /share/{slug}` · 응원)는 `@SecurityRequirements` 로 자물쇠를 뗐다. 동작 코드는 바꾸지 않았다.
- 로그인 묶음: `AuthController` 9개에 `@Tag("로그인")` · `@Operation`. 적은 규칙: 성공하면 `accessToken` · `refreshToken` · `rememberMe` 쿠키(httpOnly)가 온다, 본문의 `token` 은 예전 화면용이고 `refreshToken` 은 항상 null, `rememberMe` 생략은 true · false 면 브라우저를 닫을 때 사라지는 쿠키, 갱신은 쿠키로만 · 쓸 때마다 새 토큰, 로그아웃은 토큰이 없어도 200, 탈퇴는 확인 문구 필요. 응답 코드는 `RateLimiter`(429) · `EmailVerificationService` · `UserService.login` · `RefreshTokenService` · `KakaoOAuthClient`(400/401/503)에서 읽었다. `/api/auth/**` 는 permitAll 이라 7개는 자물쇠를 떼고, 안에서 401 을 내는 `/me` · `/withdraw` 는 남겼다. `LoginResponse` · `AccessTokenResponse` 에 `@Schema`.
- 캐릭터 나머지 4개(`/evaluate` · `/me/public` · `/me/resting` · `/reroll`)에 `@Operation`, 요청 DTO 2개에 `@Schema`. 공개 여부는 레벨 랭킹에 나오는지를 정하고(`RankingServiceImpl` 이 `isPublic` 으로 거른다), 휴식 표시는 랭킹 · 운동 모임 멤버 목록 · 라운지 입장권에 실린다.
- 식단 묶음: `DietController` 16개에 `@Tag("식단")` · `@Operation` · 날짜 · 검색어 · 바코드 `@Parameter`. 식단의 요청 · 응답은 `dto` 폴더가 아니라 서비스 안의 record 라서 `DietService` · `MyFoodService` · `BarcodeService` · `FoodPhotoService` · `FoodCatalogService` 의 record 구성 요소에 `@Schema` 를 붙였다(한 줄이던 선언을 여러 줄로 풀었고 타입 · 이름 · 순서는 그대로). 적은 규칙: 값 범위(칼로리 0~5000 등), 고칠 때 뺀 영양값은 null 로 지워진다, 바코드는 꺼져 있으면 503 · 외부 조회 실패 502 · 하루 한도 429, 한도는 서버 기본 설정(바코드 100 · 사진 10). 16개 모두 로그인 필요.
- 운동 묶음: `WorkoutSessionController`(5) · `LiftController`(11) · `RunController`(5)에 `@Tag`("운동 세션" · "리프트 기록" · "러닝") · `@Operation` · `@Parameter`. 요청 · 응답이 서비스 안의 record 라 `WorkoutSessionService` · `LiftService` · `RunService` · `ExerciseCatalog` · `LiftExercise` 에 `@Schema`. 21개 모두 로그인 필요.
- **이름이 같은 타입이 문서에서 서로 덮어쓰던 것**: springdoc 은 스키마를 클래스 이름만으로 구분하는데 `EntryRequest`(식단 · 리프트) · `SaveRequest`(운동 세션 · 러닝) · `FoodView`(음식 검색 · 내 음식) 등이 겹친다. 실행 중인 문서에서 `POST /api/runs` 요청 본문이 운동 세션 모양으로, `POST /api/lifts` 요청 본문이 식단 모양으로 나왔다(설명을 달기 전부터 있던 문제). 겹치는 record 에 `@Schema(name = ...)` 로 문서용 이름을 줬다 — 운동 13개(`WorkoutSaveRequest` · `LiftEntryRequest` · `RunSaveRequest` 등), 식단 4개(`DietEntryRequest` · `DietEntryView` · `DietDayView` · `MyFoodView`). 자바 클래스 이름은 그대로.
- 친구 · 운동 모임 · 짐 묶음: `FriendController`(11) · `CrewController`(15) · `GymController`(7)에 `@Tag` · `@Operation`, `dto/friend` 5개 · `dto/crew` 12개 · `dto/gym` 5개에 `@Schema`. 누가 무엇을 할 수 있는지(403 조건)는 `GymPermissionService` 에서 읽었다. 로그인 없이 열리는 짐 찾기 · 정보 · 멤버(운영진만 볼 때) 3개는 자물쇠를 뗐다(`SecurityConfig` 의 permitAll). 가입 신청 응답의 `email` 에는 설명을 달지 않았다(아래 "아직 못 한 것").

**확인한 방법**
- 처음 쓴 "기본값" 테스트가 200 으로 실패했다. 원인: `src/test/resources/application.properties` 가 같은 이름의 운영용 파일을 가려서, 테스트는 운영용 `application.properties` 를 읽지 않는다(로그의 활성 프로필은 `test` 로 정상). 테스트가 `spring.config.location=file:src/main/resources/` 로 운영용 파일을 직접 읽게 고친 뒤 통과.
- 백엔드 테스트 전체: 139개, 실패 0 (Docker · Testcontainers PostgreSQL).
- 로컬(local 프로필, 8081 포트)로 띄워서: `/v3/api-docs` 200, `/swagger-ui.html` 200, 로그인 없는 `/api/character/me` 는 그대로 401. 문서 안에 경로 187개 · API 230개 · 묶음 45개 — 코드에서 센 230개와 같다. `@AuthenticationPrincipal` 같은 내부 인자가 요청 파라미터로 새어 나온 것은 없었다.
- 브라우저에서 Swagger 화면을 열어 제목 · 설명 · 목록이 나오는 것을 봤다. 콘솔 오류 없음.
- 설명 예시: `/v3/api-docs` 에서 `/api/character/me` 의 tags=`캐릭터`, summary, 응답 200 · 401, `CharacterProfileResponse` 필드의 description · example 을 확인. 화면에서도 "캐릭터" 묶음이 맨 위에 설명과 함께 나온다(이름을 붙인 묶음이 먼저 온다). 전체 API 수는 그대로 230.
- 로그인한 채 "Try it out": 같은 브라우저에서 화면(5173)에 로그인한 뒤 8080 의 Swagger 에서 `GET /api/character/me` 를 실행해 200 과 캐릭터 JSON 을 받았다(Authorize 창에는 아무것도 넣지 않음 — 쿠키가 같이 간다). `GET /api/attendance` 는 `month=12` 로 400, `2026-12` 로 200.
- `month` 설명을 넣은 뒤: `gradlew compileJava` 통과. 서버를 다시 띄워 `/v3/api-docs` 에서 `month` 의 description · example(`2026-12`)을 확인했다. 처음엔 한 곳만 달았고, 그때 달지 않은 `/summary` 의 `month` 는 이름 · 타입 · 필수만 나왔다. 나머지 두 곳에도 단 뒤 세 곳 모두 description · example 이 나온다. 전체 230 그대로. Swagger 화면에서 입력칸에 예시가 채워지는지는 아직 보지 않았다.

**아직 못 한 것**
- 운영 배포 뒤 `/v3/api-docs` 가 404 인지 확인(운영 프로필이 `local` 이 아니어야 꺼진다).
- 설명은 10개 묶음 95개에 있다. 나머지 135개(관리자 · 이벤트 · 공동구매 · 자랑방 · 도감 · AI 등)는 코드에서 읽히는 것(경로 · 필드 · 타입)만 나오고 응답도 200 만 보인다. 핵심 API 부터 같은 모양으로 채운다.
- 묶음 이름은 10개에 붙였다. 나머지 35개는 `activity-controller` 같은 클래스 이름 그대로다.
- 응답 형식이 `*/*` 로 나온다(`application/json` 으로 고정하지 않았다).
- 이름이 겹치는 타입이 아직 남아 있다: `EntryView`(짐 방문) · `AttendanceResult`(활동) · `Summary` · `View` · `ItemView`(도감 · 헬스장 꾸미기). 그 묶음을 할 때 문서용 이름을 준다.
- 문서와 따로, 코드를 읽다 본 것(고치지 않음): 리프트 무게를 반올림 전에 검사해 0.1kg 이 0kg 으로 저장된다, 운동 세션 무게 오류 문구는 "0.5~500kg" 인데 0.25kg 도 통과한다, `POST /api/diet/my-foods` 는 새로 만들어도 200 이다, 식단 기록 출처에 `INBODY` 를 보내면 오류 없이 `MANUAL` 로 저장된다(주석은 "받지 않는다"). **운동 모임 가입 신청 목록 응답에 신청자 이메일이 실린다**(`CrewJoinRequestResponse.email` — "다른 사용자에게 가는 응답에 이메일을 싣지 않는다"와 어긋남). 로컬 테스트로 재현했다: 승인제 모임에 가입 신청 → 모임장이 `GET /api/crew/groups/{id}/join-requests` → 응답에 `"email":"repro-applicant@test.local"`(신청자 본인이 부르면 403). 화면도 이 값을 닉네임 아래에 표시한다(`CrewChallenge.tsx` · `GymPage.tsx`). 재현 테스트는 저장소에 넣지 않았다 — 고치는 PR 에서 "이메일이 없다"를 확인하는 테스트로 넣는다. 나머지 세 건도 같은 방식으로 재현했다: 리프트 `weightKg` 0.1 → 201, 0kg 저장, 첫 기록이면 개인 최고 · 5점(0.12 도 0kg, 0.13 은 0.25kg) / 수락한 친구 요청을 거절 → 200, 친구 관계는 그대로 / 내 번호로 대화방 메시지 → 200, 대화방 목록에 나 자신(친구 아닌 사람은 403). 이슈로 올렸다: #76(이메일) · #77(리프트) · #78(거절) · #79(대화방). 모임 종류 확인 · 문구 · 200/201 은 재현하지 않았고 이슈로 올리지 않았다. 친구 요청 거절이 상태를 확인하지 않아 이미 수락된 요청도 REJECTED 로 바뀐다, `friendId` 에 내 번호를 넣으면 나와의 대화방이 만들어진다, `/api/crew/groups/{crewId}` 상세 · 가입은 종류(CREW)를 확인하지 않는다.
- 자물쇠 표시가 로그인 없이 열리는 API 에도 붙는다(전역 설정). 출석의 두 개만 뗐다 — 로그인 · 공개 이벤트 등은 그대로다.
- 출석 묶음: `compileJava` 통과, `ApiDocsToggleTest` 통과. 서버를 다시 띄워 `/v3/api-docs` 에서 11개 모두 tags=`출석` · 요약 · 응답 코드(예: 오늘 출석 200/400/401/409, 공유 끄기 204/400/401/404)와 예시 값이 들어간 것을 확인. 자물쇠는 공유 보기 · 응원 두 개만 떼어졌다. 전체 230 그대로. 실제 동작도 문서와 같다: 로그인 없이 없는 공유 주소 404, 로그인 없는 랭킹 401.
- 로그인 · 캐릭터 묶음: `compileJava` 통과. `/v3/api-docs` 에서 14개의 묶음 이름 · 요약 · 응답 코드 · 자물쇠를 확인(로그인 9개 중 7개가 열림 표시). 실제 동작: 로그인 없는 `/api/auth/me` 401, 쿠키 없는 `/refresh` 401, 쿠키 없는 `/logout` 200 — 문서에 적은 것과 같다. 전체 230 그대로.
- 운동 묶음: 리프트 설명의 "신체 정보"를 코드가 보는 대상(체성분 기록)에 맞춰 고쳤다.
- 식단 · 운동 · 친구/모임 묶음을 합쳐서: `compileJava` 통과. 서버를 다시 띄워 `/v3/api-docs` 에서 10개 묶음 95개 API 모두 요약이 있고(빠진 것 0) 전체는 230 그대로인 것을 확인. 이름 겹침이 풀렸다 — `POST /api/runs` 는 `RunSaveRequest`, `/api/lifts` 는 `LiftEntryRequest`, `/api/workouts` 는 `WorkoutSaveRequest`, `/api/diet/entries` 는 `DietEntryRequest` 로 각자 자기 필드가 나온다. 실제 동작 대조: 로그인 없이 `GET /api/gyms` 200, `/api/gyms/mine` 401, `/api/diet/day` 401, `/api/lifts/exercises` 401.
- 백엔드 전체 테스트: 139개, 실패 0, 오류 0(Docker · Testcontainers PostgreSQL). 설명이 들어간 코드로 컴파일된 것을 `build/classes` 의 `LiftController` · `CrewController` · `DietController` 에서 확인했다.
- 식단 묶음: 근거가 약한 문장은 뺐다(음식 번호가 "기록에 저장되지 않는다"는 추론, 확인하지 않은 실제 상표 예시).
- Swagger 화면에서 새 묶음들을 눈으로 보지 않았다(JSON 으로만). 설명 문장이 사실과 맞는지는 코드를 읽어 적었지만 API 를 하나하나 불러 대조하지는 않았다.
- 모바일 폭은 보지 않았다(개발자용 화면).
- 프론트 검증(`scripts/verify.sh`)은 돌리지 않았다 — 프론트 파일을 건드리지 않았다.

---

## 2026-12-27 · (진행 중) 새 계정이 마이페이지에 처음 들어가면 "이미 처리되었거나 중복된 요청이에요" (#73)

**불편**
- 새로 가입한 계정으로 마이페이지에 처음 들어가면 오류 문구가 뜬다. 새로고침하면 사라진다.

**원인(근거)**
- `CharacterServiceImpl` 이 프로필이 없으면 만들어 저장한다(`findByUser(...).orElseGet(() -> save(...))`). `GET /api/character/me` 가 겹쳐서 오면 둘 다 "없다"고 보고 둘 다 저장하고, `character_profiles.user_id` 유일 제약에 걸린 쪽이 409 로 나간다.
- 로컬 개발 모드에서 2026-12-27 재현(이슈 #73). 운영에서 얼마나 자주 나는지는 재지 않았다.

**고친 방법**
- `CharacterServiceImpl` 수정은 진행 중 — 끝나면 방법을 여기에 적는다. 먼저 재현 테스트를 추가: `backend/src/test/java/com/ajou/muscleup/service/CharacterProfileConcurrencyDbTest.java` — 프로필 없는 사용자에게 요청 6개를 동시에, 10번 반복. 모두 성공하고 프로필이 하나인지 본다.

**확인한 방법**
- 이 항목을 쓰는 시점에는 테스트를 돌린 결과를 적지 못했다. 고치기 전 실패 · 고친 뒤 통과 결과를 여기에 채운다.

**아직 못 한 것**
- 같은 "없으면 만들기"가 출석 퀘스트 · 수집 지갑 · 친구 채팅방에도 있다. 여기서는 캐릭터 프로필만 다룬다.

---

## 2026-12-28 · 새 계정이 마이페이지에 처음 들어가면 "이미 처리되었거나 중복된 요청이에요"가 떴다 — 프로필을 동시에 두 번 만들려던 것 (#73)

**불편**
- 새로 가입한 계정으로 마이페이지에 처음 들어가면 빨간 오류 문구가 뜬다. 새로고침하면 사라진다.

**원인(근거)**
- 로컬 브라우저 요청 기록: `GET /api/character/me` 가 두 번 나가고 하나가 409.
- `CharacterServiceImpl` 이 프로필이 없으면 만들어 저장한다(`findByUser(...).orElseGet(() -> save(...))`). 같은 사용자의 요청이 겹치면 둘 다 "없다"고 보고 둘 다 저장하고, `character_profiles.user_id` 유일 제약에 걸린 쪽이 `DataIntegrityViolationException` → 409.
- 고치기 전 코드로 새 테스트를 돌리면 요청 60개(사용자 10명 × 6개) 중 20개가 실패했다.

**고친 방법**
- [CharacterServiceImpl.java](../backend/src/main/java/com/ajou/muscleup/service/CharacterServiceImpl.java): 진입점 다섯 개(`getOrCreateProfile` · `evaluate` · `updatePublic` · `updateResting` · `reroll`)를 `inTransactionRetryingProfileCreate` 로 감쌌다. 유일 제약으로 실패하면 트랜잭션을 한 번 더 돌린다. 먼저 들어간 프로필이 이미 커밋돼 있어 두 번째에는 그것을 읽는다. 출석의 `upsertWithRetry` 와 같은 방식.
- 처음엔 "만들기만 별도 트랜잭션으로" 하려 했으나 접었다. 로컬 MySQL 은 격리 수준이 REPEATABLE READ 라, 바깥 트랜잭션이 방금 다른 트랜잭션에서 커밋된 줄을 못 본다. 통째로 다시 돌리면 DB 종류와 상관없이 맞다.
- 이미 바깥 트랜잭션 안에서 불린 경우(출석 · 스탯 저장 중)는 다시 돌리지 않고 그대로 실행한다. 실패한 트랜잭션은 이어 쓸 수 없기 때문.
- "없으면 만들기" 다섯 줄을 `findOrCreateProfile` 하나로 모았다.
- 테스트: [CharacterProfileConcurrencyDbTest.java](../backend/src/test/java/com/ajou/muscleup/service/CharacterProfileConcurrencyDbTest.java) — 프로필 없는 사용자에게 요청 6개를 동시에, 10번 반복. 모두 성공하고 프로필이 하나인지.

**확인한 방법**
- 새 테스트: 고치기 전 실패(20/60) → 고친 뒤 통과.
- 백엔드 전체 테스트 138개 통과(Docker · Testcontainers PostgreSQL).
- 로컬 브라우저(MySQL, 로컬 전용 새 계정 — 끝나고 지움): 마이페이지 첫 진입에서 `GET /api/character/me` 두 번 모두 200, 오류 문구 없음, 프로필 1개. 데스크톱 · 모바일(375px).

**아직 못 한 것**
- 운영에서 이 오류가 얼마나 자주 났는지는 재지 않았다(오류 추적이 없다).
- 같은 "없으면 만들기" 가 `CharacterGrowthService`(2곳) · `DailyQuestService` · `CollectionService` · `FriendServiceImpl`(채팅방) · `EventServiceImpl` 에도 있다. 이번에는 손대지 않았다.
- 화면이 같은 API 를 두 번 부르는 것(개발 모드의 이중 실행 포함)은 그대로다.
- 라운지 프로필 조회(`LoungeServiceImpl.getProfile`)는 자기 트랜잭션 안에서 `getOrCreateProfile` 을 부른다. 이 경로는 다시 돌리지 않으므로, 프로필이 없는 사용자가 라운지 프로필과 겹쳐 요청하면 여전히 409 가 날 수 있다.

---

## 2026-12-27 · 액세스 토큰이 localStorage 에 있어 화면에 스크립트가 끼어들면 읽어 갈 수 있었다 — 화면에서 토큰을 없애고 쿠키로만

**불편**
- 사용자가 직접 짚은 약점: "액세스 토큰을 localStorage 에 썼던 것". 화면에 스크립트가 끼어들면 토큰을 밖으로 가져갈 수 있다.

**원인(근거)**
- `Login.tsx` `storeSession` 이 응답 본문의 토큰을 `user.accessToken` 에 저장하고, `lib/installFetchAuth.ts` · `lib/api.ts` 가 요청마다 `Authorization: Bearer …` 로 붙였다.
- 서버는 같은 토큰을 httpOnly 쿠키로도 주고, 헤더가 없으면 쿠키에서 읽는다(`JwtAuthenticationFilter.resolveToken`). 화면이 토큰을 들고 있을 필요가 없었다.
- 들고 있던 이유는 사파리가 다른 사이트 쿠키를 막아서였고, 그건 바로 아래 항목(API 주소 이전)에서 없앴다.

**고친 방법**
- 화면 6개 파일에서 토큰 저장 · 헤더 전송을 지웠다: [installFetchAuth.ts](../frontend/src/lib/installFetchAuth.ts) · [api.ts](../frontend/src/lib/api.ts) · [Login.tsx](../frontend/src/pages/Login.tsx) · [ProtectedRoute.tsx](../frontend/src/components/ProtectedRoute.tsx) · [Header.tsx](../frontend/src/layouts/Header.tsx) · [About.tsx](../frontend/src/pages/About.tsx).
- 401 → 갱신 → 다시 요청 흐름은 그대로. 갱신 응답 본문은 읽지 않는다. 앱이 켜질 때 예전에 저장된 `accessToken` 을 지운다(`scrubStoredTokens`).
- localStorage `user` 에는 이메일 · 닉네임 · 역할만 남는다.
- 서버는 바꾸지 않았다(예전 화면을 저장해 둔 기기가 아직 헤더를 보낸다). `CLAUDE.md` 함정 목록을 새 규칙으로 고쳤다.
- 세부 기록(diff · 확인 표): [docs/fixes/2026-12-27-no-access-token-in-js.md](fixes/2026-12-27-no-access-token-in-js.md)

**확인한 방법**
- `bash scripts/verify.sh`: 타입 검사 통과, 린트 늘어난 파일 없음, 빌드 통과. 빌드 결과물에 `Bearer ` 가 든 파일 0개.
- 로컬 브라우저(로컬 전용 시험 계정, 끝나고 지움): 예전 형태 저장값이 새로고침 때 지워짐 → 쿠키만으로 마이페이지 · API 200 → 액세스 쿠키 만료 뒤(로드 972초) fetch · axios 동시 요청이 401 → 갱신 200 → 다시 200 → 로그아웃 뒤 401 · `/login` 이동.
- 데스크톱 · 모바일(375px) 마이페이지 화면.

**아직 못 한 것**
- 구글 · 카카오 로그인 직후의 저장(`storeSession`)은 실행해 보지 못했다. 로컬에서는 `/api/auth/login` 을 직접 불러 로그인했다.
- 운영 배포 뒤 확인, 아이폰 사파리.
- 서버 응답 본문의 토큰 제거, 사파리용 우회 코드 정리, 화면 쪽 CSP 는 하지 않았다.
- 새 계정이 마이페이지에 처음 들어갈 때 `GET /api/character/me` 가 한 번 409 를 내는 것을 봤다(기본 프로필을 동시에 두 번 만들려다). 이번 변경과 무관해 고치지 않았다.

---

## 2026-12-27 · API 가 화면과 다른 사이트에 있어 로그인 쿠키가 제3자 쿠키였다 — `api.musclehub.co.kr` 로 옮기고 SameSite=Lax, CSRF 방어 점검

**불편**
- 액세스 토큰을 localStorage 에서 없애려고 계획을 세우다 나온 문제. 그대로 토큰만 없애면 사파리 사용자가 새로고침마다 로그아웃될 구조였다.
- 사용자 질문: "CSRF 를 설정해야 좋은 것 아닌가?"

**원인(근거)**
- 운영 빌드 파일의 API 주소가 `ajoumuscleup-production.up.railway.app` 이었다. 화면(`musclehub.co.kr`)과 다른 사이트다.
- 그래서 쿠키를 `SameSite=None` 으로 내려 주고 있었다(Railway `APP_COOKIE_SAME_SITE=None`). 사파리는 이런 쿠키를 막는다 — 화면 코드 주석 "Safari may fail cookie reads".
- `None` + `csrf.disable()` + 쿠키 토큰 허용(`JwtAuthenticationFilter.resolveToken`)이 겹쳐, 브라우저가 쿠키를 안 붙여 주는 방어가 없었다.

**고친 방법**
- 운영 설정(사용자가 직접): Railway 커스텀 도메인 `api.musclehub.co.kr` + 가비아 DNS(CNAME · TXT) → Vercel `VITE_API_BASE` 변경 · 재배포 → Railway `APP_COOKIE_SAME_SITE=Lax`.
- 출처 검사 필터를 만들려 했으나 만들지 않았다. 운영 서버에 보내 보니 Spring `CorsFilter` 가 다른 출처의 POST 를 이미 403(`Invalid CORS request`)으로 거부하고 있었다.
- 대신 그 동작을 테스트로 고정: [CorsOriginGuardTest](../backend/src/test/java/com/ajou/muscleup/config/CorsOriginGuardTest.java)(5개, DB 없이) · [CrossOriginRequestTest](../backend/src/test/java/com/ajou/muscleup/controller/CrossOriginRequestTest.java)(4개, 실제 보안 설정). [CorsConfig](../backend/src/main/java/com/ajou/muscleup/config/CorsConfig.java) 에 "이 목록이 CSRF 방어를 겸한다"는 주석.
- 세부 기록(확인한 값 · GET 98개 점검 결과): [docs/fixes/2026-12-27-same-site-api-and-csrf.md](fixes/2026-12-27-same-site-api-and-csrf.md)

**확인한 방법**
- `https://api.musclehub.co.kr/ping` 200. 재배포 뒤 운영 빌드 파일의 API 주소가 새 주소 6곳 · 옛 주소 0곳.
- 쿠키 없는 로그아웃 응답의 `Set-Cookie`: 세 쿠키 모두 `Secure; HttpOnly; SameSite=Lax`.
- 운영 API 에 `Origin: https://evil.example` POST → 403, `Origin: null` → 403.
- `gradlew test --tests "com.ajou.muscleup.config.CorsOriginGuardTest"`: 5개 통과.
- 로그인 → 새로고침 유지는 사용자가 운영 화면에서 확인(`Lax` 로 바꾸기 전).

**아직 못 한 것**
- `CrossOriginRequestTest` 와 백엔드 전체 테스트는 로컬에서 못 돌렸다(Docker 꺼짐). CI 에서 돈다.
- `Lax` 로 바꾼 뒤의 로그인 유지, 아이폰 사파리는 확인하지 못했다.
- 화면의 액세스 토큰은 아직 localStorage 에 있다. Spring CSRF 토큰도 꺼져 있다.
- 라운지 프로필 조회(GET)가 방문 기록을 남긴다(`LoungeServiceImpl.getProfile`). 위험은 낮아 그대로 뒀다.
- `docs/roadmap.md` 0절의 "`api.musclehub.co.kr` DNS 연결" 문구는 실시간 서버용인데, 이제 이 주소는 백엔드를 가리킨다. 고치지 않았다.

---

## 2026-12-26 · 운영 설정에 JWT 서명 비밀값 기본값이 공개돼 있었다 — 환경변수가 빠지면 누구나 토큰을 만들 수 있는 상태

**불편**
- 사용자가 "액세스 토큰을 localStorage 에 뒀던 것 같은 개발 쪽 약점"을 찾아 달라고 했다. 코드를 읽다가 나온 것 중 가장 급한 것.
- 겉으로 드러난 증상은 없다. `JWT_SECRET` 이 빠진 채 배포되면 조용히 공개된 값으로 서명하게 되는 구조였다.

**원인(근거)**
- `backend/src/main/resources/application-prod.properties:36` 이 `jwt.secret=${JWT_SECRET:change-me-…}`(기본값 45자)였다.
- `JwtUtil` 의 검사는 "32자 이상"뿐이라 이 기본값이 통과한다.
- 저장소가 공개다(`gh repo view` → PUBLIC). 기본값은 누구나 볼 수 있다.
- 액세스 토큰에 `role` 이 들어 있어, 그 값으로 서명하면 관리자 토큰도 만들 수 있다.

**고친 방법**
- [application-prod.properties](../backend/src/main/resources/application-prod.properties): 기본값을 지웠다(`jwt.secret=${JWT_SECRET}`). 환경변수가 없으면 서버가 켜지지 않는다.
- [JwtUtil.java](../backend/src/main/java/com/ajou/muscleup/config/JwtUtil.java): `change-me` 로 시작하는 값은 길어도 거부한다(누가 예전 기본값을 Railway 에 그대로 넣는 경우).
- [JwtUtilSecretTest.java](../backend/src/test/java/com/ajou/muscleup/config/JwtUtilSecretTest.java) 추가(6개): 없음 · 짧음 · 자리표시 값은 실패, 정상 값은 토큰을 만들고 읽음, 운영 설정에 기본값이 없음, 환경변수 없이는 값이 풀리지 않음.
- 이 PC 의 `application-local.properties`(git 제외)도 같은 기본값을 쓰고 있어, 로컬 전용 값으로 바꿨다. 안 바꾸면 로컬 서버가 새 검사에 걸려 안 켜진다. 로컬 로그인은 한 번 풀린다.

**확인한 방법**
- `gradlew test --tests "com.ajou.muscleup.config.JwtUtilSecretTest"`: 6개 통과(DB 없이 도는 테스트).
- `bash scripts/verify.sh --quick` 통과(바뀐 TS 파일 없음).
- Railway 의 `JWT_SECRET` 은 사용자가 직접 확인했다.

**아직 못 한 것**
- 백엔드 전체 테스트는 돌리지 않았다(Docker 가 꺼져 있었다). CI 에서 돈다.
- 운영 프로필로 `JWT_SECRET` 없이 서버를 켜 보는 확인은 결론을 못 냈다. 이 PC 에는 운영 DB 변수(`PGHOST` 등)가 없어 DB 연결에서 먼저 실패했다. 대신 "환경변수 없이는 값이 풀리지 않는다"를 테스트로 확인했다.
- 로컬 서버가 새 로컬 값으로 켜지는지는 보지 않았다(로컬 DB 가 꺼져 있다).
- git 기록에는 예전 기본값이 남아 있다. 더는 쓰이지 않으므로 기록을 고치지는 않는다.
- 같은 점검에서 나온 나머지: 액세스 토큰 localStorage 저장, 화면 쪽 CSP 없음, IP 기준 요청 제한이 `X-Forwarded-For` 를 믿음, 오류 추적 없음, 프론트 테스트 0개 · CI 는 백엔드만. 고치지 않았다.

---

## 2026-12-20 · 검색 · 링크 미리보기 기본 파일 — 미리보기 그림 · 파비콘 · robots.txt · sitemap.xml 이 앱 화면(HTML)으로 나가던 문제

**불편** — 링크를 카톡 등에 올려도 미리보기 그림이 없고, 브라우저 탭 아이콘이 깨지고, 검색 로봇에게 줄 안내 파일이 없었다.

**원인(근거)**
- 운영 사이트에 한 번씩 요청해 봤더니 `/og-image.png` · `/favicon.png` · `/robots.txt` · `/sitemap.xml` 이 모두 `200 text/html`(앱 화면)로 왔다. `index.html` 이 가리키는 `og-image.png` · `favicon.png` 가 `frontend/public` 에 없어서, Vercel 의 SPA 재작성 규칙(`vercel.json`)이 모든 주소를 `index.html` 로 보낸 것.
- 실제 파일이 있으면 재작성보다 먼저 나간다는 건 `/push-sw.js`(재작성 예외 목록에 없음)가 `application/javascript` 로 나오는 것으로 확인했다.
- `og:image` 가 `/og-image.png` 처럼 앞부분이 빠진 주소였고(미리보기 로봇은 전체 주소를 기대함), `og:description` 은 "프로틴 공동구매 · 클래스 후기…"라는 옛 문구였다.

**고친 방법**
- `frontend/public/og-image.png`(새 파일, 1200×630) — 짐 플로어 v2 색 · 서체로 만든 틀 `frontend/scripts/og-image.html` 을 Chrome 헤드리스로 찍었다. 다시 찍는 명령은 틀 머리 주석에 있다.
- `frontend/public/robots.txt`(새 파일) — 전부 허용, `/admin` · `/mypage` · `/dev/` · `/login` · `/forbidden` 제외, 사이트맵 위치.
- `frontend/public/sitemap.xml`(새 파일) — 로그인 없이 내용이 보이는 `/` · `/about` · `/programs` · `/events` · `/gyms` 만. 개인 기록 공유 카드(출석 · AI)와 운영진 실명 페이지(`/executives`), 사진 API 가 로그인 뒤에 있는 `/gallery` 는 넣지 않았다.
- `frontend/index.html` — 파비콘을 있는 `/icons/icon-192.png` 로, `canonical` · `og:url` · `og:site_name` · 그림 크기 추가, `og:image` · `twitter:image` 를 전체 주소로, `og:description` 을 `description` 과 같은 문구로. BOM · LF 유지.

**확인한 방법**
- `bash scripts/verify.sh` 통과(타입 0 · 바뀐 TS 없음 · 빌드 통과). `dist/` 에 세 파일이 들어가고 `dist/index.html` 의 `og:image` · `canonical` 이 전체 주소인 것 확인.
- 개발 서버에서 `/robots.txt` `text/plain` · `/sitemap.xml` `text/xml` · `/og-image.png` · `/icons/icon-192.png` `image/png` 로 나오는 것 확인. 그림은 직접 열어 봤다.
- 사이트맵에 넣은 페이지는 로그아웃 상태로 열어 내용이 뜨는지 봤다(`/events` · `/gyms` 는 로컬 DB 가 꺼져 데이터는 못 봤고, `SecurityConfig` 에서 GET 이 공개인 것으로 판단).

**아직 못 한 것** — 배포 전이라 운영에서 실제 미리보기(카톡 · 구글)는 못 봤다. 구글 서치 콘솔 · 네이버 서치어드바이저 등록과 사이트맵 제출은 사용자가 본인 계정으로 해야 한다. 앱이 한 장짜리 HTML 이라 페이지마다 제목 · 설명이 같은 문제(특히 네이버 로봇)는 그대로다. 앱 아이콘은 옛 보라색 그림 그대로다.

**덧붙임(같은 날)** — 사용자가 구글 서치 콘솔 · 네이버 서치어드바이저에 사이트를 등록하고 받은 소유 확인 태그(`google-site-verification` · `naver-site-verification`)를 `frontend/index.html` `<head>` 에 넣었다. 배포된 뒤 두 화면에서 "확인"을 누르고 `sitemap.xml` 을 제출하는 건 사용자가 한다.

---

## 2026-12-13 · 라운지 측정 두 가지 재실행 — 출력을 거르지 않고 다시 잼 (코드 · 문서 숫자 변경 없음)

**왜** — 12-12 의 터미널 기록은 출력을 골라 보여 준 화면이었다. 같은 측정을 서버를 띄우고 부하 스크립트 출력 전체를 보는 방식으로 다시 돌려 두 번의 숫자를 비교했다(실험용 서버 `localhost:4012`, 12-12 18:59 ~ 12-13 08:35).

**결과**
- 동시접속(25 ~ 300명): 서버 송신량은 두 번이 같다(200명 10.0 → 10.1MB/s). 움직임 p95 는 100명 16 → 16ms, 200명 50 → 34ms 로 흔들린다. 300명은 이번에도 움직임 표본 0.
- 방송 간격(30 · 60 · 100 · 200 · 400ms): 한 사람 갱신 횟수(9.3 · 9.1 · 8.9 · 4.8 · 2.5 /초, 100명)와 도착 지연 p95 는 두 번이 몇 ms 차이로 같다. "100ms 는 화면이 보내는 위치를 버리지 않는 가장 긴 간격"이라는 결론은 그대로. 100ms 의 지연 p50 과 CPU 는 실행마다 크게 달랐다(CPU 는 30ms 가 가장 높다는 것만 같다).

**하다가 틀어진 것** — 서버가 뜨기 전에 PID 를 읽어 동시접속 측정의 CPU 칸이 비었고, 그 서버가 안 꺼져 첫 30ms 측정이 100ms 서버로 재졌다(묶음 9.1/초로 드러남). 버리고 다시 쟀다. 200ms 에서 한 번 멈춰(절전으로 보임) 30 · 200 · 400ms 는 다음 날 아침에 쟀다.

**아직 못 한 것** — 다시 잰 결과 파일은 저장소에 넣지 않았다. `docs/BENCHMARKS.md` 의 숫자는 12-12 것 그대로다. 한 PC · 루프백이라는 한계도 그대로.

---

## 2026-12-12 · 리프레시 토큰 — 같은 토큰으로 동시에 갱신하면 새 토큰이 여러 개 생기던 문제 (행 잠금으로 수정)

세부 기록(바꾼 줄 · 실행 결과): [docs/fixes/2026-12-12-refresh-token-concurrent-rotation.md](fixes/2026-12-12-refresh-token-concurrent-rotation.md)

**불편** — README 에 "두 요청이 정말 동시에 들어오는 경우의 테스트는 아직 없다"고 적어 둔 채였다. 30초 유예 테스트(`RefreshTokenServiceTest`)는 가짜 저장소로 요청을 차례로 보낼 뿐이라, 동시에 오면 어떻게 되는지 확인한 적이 없었다.

**원인(근거)**
- `RefreshTokenService.rotate` 의 유예는 "이미 폐기된 토큰이 다시 온 경우"만 다룬다. 두 요청이 같은 순간에 와서 둘 다 `revokedAt == null` 로 읽으면 둘 다 새 토큰을 발급한다. 읽을 때 잠그지 않았고 `@Version` 도 없었다.
- 실제 DB(Testcontainers PostgreSQL 17)로 재현: 스레드를 `CountDownLatch` 로 동시에 출발시켜 50판씩 셌다. 거절은 450개 요청 중 0 이었지만, 동시 2개는 50판 모두 서로 다른 새 토큰을 받아 살아 있는 토큰이 2개, 동시 5개는 3개였다(테스트 DB 연결 수가 3). 0.2초 간격으로 보내면 같은 토큰 1개(설계대로).
- 쿠키에는 나중 응답의 토큰만 남고, 나머지는 아무도 쓰지 않는 유효한 토큰으로 DB 에 남는다.

**고친 방법**
- `repository/RefreshTokenRepository.java` — `@Lock(PESSIMISTIC_WRITE) findWithLockByToken` 추가(`SELECT … FOR UPDATE`).
- `service/RefreshTokenService.java` — `rotate` 가 토큰 행을 잠그고 읽는다(`findByRawForUpdate`). 뒤 요청은 기다렸다가 폐기된 행을 보고 이미 있는 유예 갈래로 간다. 낙관적 락은 뒤 요청이 예외로 실패해 401(= 4월의 로그아웃)이 되므로 쓰지 않았다.
- `test/.../RefreshTokenConcurrencyDbTest.java`(새 파일) — 동시 요청을 실제 DB 로 세는 테스트 3개. `test/.../RefreshTokenServiceTest.java` — 가짜 저장소에 새 메서드 추가.

**확인한 방법**
- 고치기 전: `RefreshTokenConcurrencyDbTest` 3개 중 2개 실패(`rounds where requests got different new tokens ==> expected: <0> but was: <50>`).
- 고친 뒤: 3개 통과. 동시 2개 · 5개 모두 50판 전부 같은 새 토큰, 살아 있는 토큰 1개, 거절 0.
- 백엔드 전체 테스트: 35개 클래스 122개, 실패 0(BUILD SUCCESSFUL in 2m 56s).
- 한 번 더(18:44 ~ 18:52, 출력을 거르지 않고 · 결과는 Gradle 결과 페이지로): 87줄을 잠깐 `findByRaw` 로 되돌려 실패 재확인(3개 중 2개 실패, 동시 5개는 50판 중 49판이 3개 · 1판이 2개) → 되돌린 뒤 3개 통과 → 전체 122개 · 실패 0(4m 10s). 파일은 체크섬으로 고친 상태와 같은지 확인했다.

**아직 못 한 것**
- 뒤 요청이 기다리는 시간은 재지 않았다.
- 서버가 여러 대면 유예 캐시(서버 메모리)가 달라 새 토큰이 또 생긴다. 지금은 한 대.
- HTTP · 쿠키까지 거친 동시 요청, 로컬 MySQL 에서는 확인하지 않았다. 운영 배포 전.
- 30초라는 값의 근거, 4월에 실제로 어느 경로였는지는 여전히 없다.

---

## 2026-12-12 · 라운지 위치 방송 간격(100ms) 근거 측정 — 30 · 60 · 100 · 200 · 400ms 비교 (기본 동작 변경 없음)

**불편** — `realtime/src/server.ts` 의 `MOVES_BROADCAST_MS = 100` 이 왜 100 인지 어느 문서에도 없었고, 다른 값과 비교한 기록도 없었다. "왜 100ms 냐"는 질문에 "비교해서 고른 값은 아니다"라고밖에 답할 수 없었다.

**원인** — 2026-10-11 에 움직임만 묶어 보내게 고칠 때 간격을 정한 이유를 적지 않았고, 고친 뒤 벤치도 돌리지 않았다(`docs/fixes/2026-10-11-realtime-lounge.md` §3). 코드를 읽어 보니 화면이 걷는 동안 자기 위치를 100ms 에 한 번까지만 보낸다(`frontend/src/components/lounge/plaza.ts` 532줄). 서버 값이 이것과 같다는 사실은 코드에도 문서에도 적혀 있지 않았다.

**고친 방법**
- `realtime/src/server.ts` — `MOVES_BROADCAST_MS` 를 환경변수로 덮어쓸 수 있게 했다(없거나 20 ~ 1000 밖이면 100). 실험용이고 운영에는 넣지 않는다. 주석에 "화면의 송신 간격과 같은 값"이라고 적었다.
- `realtime/bench/lounge-ramp-split.mjs` — `--move-ms` 옵션(접속자마다 그 간격으로, 서로 다른 박자로 이동)과 "한 사람 갱신/s" · "도착 지연" 측정을 더했다. 옵션을 안 주면 예전과 같게 돈다.
- `docs/BENCHMARKS.md` — "방송 간격 비교" 꼭지(방법 · 표 · 읽은 것 · 한계). 원본 `realtime/bench/results/lounge-interval-2026-12-12.csv`.

**확인한 방법**
- 간격마다 실험용 서버(localhost:4012)를 따로 띄워 100명 · 200명, 16초 × 3회 중앙값(16:42 ~ 17:07, 실제 터미널 창에서 실행).
- 30 · 60 · 100ms: 한 사람 갱신 9.3 · 9.1 · 9.1번/s, 서버 송신 4.6 · 4.5 · 4.5MB/s(100명)로 같고, CPU 만 40.7 · 20.4 · 22.2%(200명 67.5 · 45.7 · 36.9%). 도착 지연 p50 28 · 33 · 86ms.
- 200 · 400ms: 한 사람 갱신 4.8 · 2.5번/s 로 위치를 버리고, 지연 172 · 367ms, 송신 2.4 · 1.2MB/s.
- 결론: 100ms 는 화면이 보내는 위치를 하나도 버리지 않는 가장 긴 간격이다. 더 짧으면 같은 양을 잘게 나눠 CPU 만 더 쓰고(대신 지연은 준다), 더 길면 위치가 빠진다.
- 환경변수 없이 띄우면 초당 9.2묶음(100ms)으로 도는 것 확인. `npm run check:rooms`(4012) 9개 통과. `npx tsc --noEmit` 0 오류. 실험용 서버는 모두 종료.

**아직 못 한 것**
- 눈으로 보기에 어떤지는 재지 않았다(화면이 받은 위치로 걸어가게 그려서 지연이 그대로 끊김은 아니다).
- 60ms 가 더 나은 선택인지는 가리지 못했다(100명에서는 CPU 가 같고 지연이 짧았다, 200명에서 CPU +9%p).
- 한 대 · 루프백, 전원이 쉬지 않고 움직이는 조건. 운영 서버에서는 재지 않았다.

---

## 2026-12-12 · 라운지 동시접속 재측정 — README · BENCHMARKS 의 "지금 몇 명까지 되는지는 모릅니다"를 숫자로 (앱 동작 변경 없음)

**불편** — README 와 `docs/BENCHMARKS.md` 의 라운지 표는 2026-09 구조(전원에게 전원 목록)의 수치였고, 2026-10-11 에 움직임만 보내게 고친 뒤로는 다시 재지 않아 "지금 몇 명까지 되는지는 모릅니다"라고 적혀 있었다.

**원인 · 측정** — 2026-12-12, 한 대 · 루프백 · 16초 × 3회 중앙값, 서버는 `npm run dev`(개발 모드), 커밋 `727c3e1`.
- 원래 스크립트(`realtime/bench/lounge-ramp.mjs`) 그대로: p95 가 200명까지 60ms 아래(100명 85 → 16ms, 200명 1115 → 27ms). 그런데 서버 송신은 200명 216.8 → 194.3MB/s 로 거의 그대로였다.
- 이유: 그 스크립트는 소켓을 만든 순간부터 받은 바이트를 세고(`bytes += size`) 전원 접속 뒤에 시작한 시계로 나눈다. 한꺼번에 입장할 때 받은 `lounge:players` 가 초당 송신에 섞인다. 검산 769B × 200² ÷ 2 ÷ 16초 ≒ 960KB/s, 측정 995KB/s.
- 입장과 움직임을 따로 세니: 움직임 송신 100명 2.5MB/s · 200명 10.0MB/s(한 사람분 55B, 움직이는 동안 전체 목록 0번). 입장은 100명 2.2초 · 200명 15.8초 · 300명 119.5초, 전송량이 N³(100명 370MB → 200명 2,948MB).
- 300명은 원래 스크립트로도 따로 센 스크립트로도 ping 표본이 0~1개라 측정되지 않았다.

**고친 방법**
- `README.md`(CRLF 유지): 라운지 절 제목과 마지막 문장을 바꾸고 12월 표 · 새 약점(입장) · 비교의 한계를 적었다.
- `docs/BENCHMARKS.md`(CRLF 유지): 9월 표 제목에 "고치기 전 구조"를 붙이고, 끝에 "재측정 (2026-12-12)" 절을 추가(환경, 명령, 두 표, 읽은 것).
- 새 파일 `realtime/bench/lounge-ramp-split.mjs`: 원래 스크립트에서 세는 방법만 바꾼 판(전원이 든 목록을 받을 때까지 기다린 뒤 측정, 입장 · 움직임을 다른 변수에). 원래 스크립트와 9월 CSV 는 건드리지 않았다.
- 새 결과 파일 `realtime/bench/results/`: `lounge-ramp-2026-12-12.csv`, `lounge-ramp-capture.csv`(300명을 뺀 반복), `lounge-split-2026-12-12.csv`.

**확인한 것** — 문서의 숫자를 세 CSV 와 대조했다. 새 스크립트는 `node --check` 통과, 25명 4초로 한 번 돌려 표가 나오는 것을 봤다. 측정 전후 `/status` 가 `activePlayers: 0`, 서버 로그에 오류 없음. 앱 코드(frontend · backend · realtime/src)는 바꾸지 않아 `verify.sh` 는 돌리지 않았다.

**아직 못 한 것**
- 9월 측정 때의 PC 상태 기록이 없고 예전 코드를 같은 날 다시 재지 않았다 → 엄밀한 전후 비교가 아니다.
- 300명에서 입장 뒤 표본이 0 이 된 원인을 확인하지 못했다(서버 로그 오류 없음, 그 구간 서버 CPU 0.1%).
- 입장 몰림(N³)은 고치지 않았다. 아래 "남은 문제" 표에 올렸다.
- 루프백 · 한 대 · 개발 모드 조건이다. 운영 환경 수치가 아니다.

---

## 2026-12-07 · `docs/ai-workflow.md` 빈칸(✍️) 채우기 — 동작 변경 없음

**불편** — README 의 "인원" 칸이 이 문서로 연결되는데, "내 말로 직접 채울 칸" 6곳이 비어 있었다(중요한 결정 1~2개, 핵심 결정 4개의 설명, 아쉬운 점). 4절의 "모든 AI 참여 커밋에는 `Co-Authored-By: Claude` 가 붙어 있다"는 앞으로의 커밋에는 맞지 않게 됐다(공동 작성 표시를 끄기로 한 사용자 결정).

**고친 방법** — `docs/ai-workflow.md`(CRLF 유지)
- 2절: 중요한 결정 두 가지. 모든 모임을 "짐" 하나로(근거 `docs/vision.md`), 러닝 경로를 휴대폰에만(이 기록 2026-10-13 러닝 항목의 사용자 결정).
- 6절: 네 항목에 "무엇을 봤고 → 왜 → 무엇을 포기했나"를 2~3줄씩. 내용은 이 기록의 2026-10-11 항목들(배포 직후 예전 화면 · 카카오 · Flyway · 짐 구조)에서만 가져왔다.
- 7절: 아쉬운 점 셋(기능을 넓게 벌림, 테스트 DB 를 늦게 맞춤, 로그인 화면 확인 부족).
- 4절: 공동 작성 표시는 2026-09 ~ 12-07 커밋에 있고, 그 뒤로는 이 문서와 README 에서 밝힌다고 고쳤다. 머리말의 "✍️ 표시는…" 안내 줄은 빈칸이 없어져 지웠다.

**확인한 것** — 적은 사실을 코드와 대조했다: 역할 이름표(`types/gym.ts`, `types/crew.ts` 의 모임장 · 운영진 · 멤버), `GymPermissionServiceTest`, `config/DataMigrationRunner`, 4초 NetworkFirst · `/assets` 1년 캐시(위 기록). 줄바꿈 CRLF 136줄 · LF 단독 0줄.

**아직 못 한 것** — 2 · 6 · 7절은 기록을 바탕으로 Claude 가 초안을 쓴 것이다. 사용자가 직접 읽고 자기 말투와 실제 기억에 맞게 고쳐야 한다(면접에서 그대로 설명할 내용).

---

## 2026-12-07 · README "인원" 칸의 AI 문장 다듬기 — 동작 변경 없음

**불편** — "Claude Code 와 함께 개발했고 그 커밋에는 공동 작성자 표시가 있습니다"가 해명처럼 읽혔다. 무엇을 AI 에게 맡겼고 무엇을 직접 했는지는 말하지 않았다. 또 앞으로의 커밋에는 공동 작성자 표시를 붙이지 않기로 해서(사용자 결정, Claude Code 전역 설정), "그 커밋에는"이라는 설명이 맞지 않게 된다.

**고친 방법** — `README.md` 10번째 줄 한 곳. AI 를 쓴 사실은 그대로 밝히되 역할 나누기로 바꿨다: 구현에 Claude Code, 방향 · 설계 판단 · merge · 운영 확인은 직접. 근거 문서 `docs/ai-workflow.md` 링크는 유지했다.

**확인한 것** — 바뀐 내용이 `docs/ai-workflow.md` 2절 역할 표와 맞는지 대조했다. 지난 커밋(2026-09~12)의 공동 작성자 표시는 그대로 남아 있다(히스토리는 고치지 않음).

---

## 2026-12-07 · 백엔드 테스트를 PostgreSQL(Testcontainers)로, GitHub Actions 에서 자동 실행

**불편**
- 백엔드 테스트 119개가 이 PC 의 MySQL 에서만 돌았다. 운영은 PostgreSQL 이라 테스트가 운영 DB 를 대표하지 못했고(enum 제약처럼 한쪽에서만 생기는 문제), DB 가 없는 CI 에서는 돌 수 없어 자동 검사가 없었다. PR 에 붙는 검사는 Vercel 두 개뿐이었다.
- 이 PC 의 `SPRING_PROFILES_ACTIVE=mysql` 이 테스트의 `spring.profiles.active=test` 를 덮어써서, 그동안 로컬 테스트는 실제로는 `local` 설정(`cmd //c set ...=local`)으로 돌고 있었다. `application-test.properties` 는 CI 에서만 쓰였을 설정이다.

**원인(근거)**
- `application-test.properties` 가 `jdbc:mysql://localhost:3306` 고정(비밀번호까지 적혀 있었다).
- 환경변수가 프로퍼티 파일보다 우선한다(스프링 설정 우선순위).
- `.github/workflows` 없음, `backend/nixpacks.toml` 은 `bootJar -x test`.

**고친 방법** (브랜치 `ci/testcontainers`)
- `backend/build.gradle`: `testImplementation 'org.testcontainers:postgresql'`(버전은 Spring Boot 가 관리, 1.21.3). 테스트 JVM 에 `environment 'SPRING_PROFILES_ACTIVE', 'test'` — PC 환경변수와 상관없이 같은 설정으로 돈다.
- `application-test.properties`: DB 주소를 `jdbc:tc:postgresql:17-alpine:///muscleup?TC_DAEMON=true`(Testcontainers 가 Docker 로 PostgreSQL 을 띄움)로, MySQL 방언 · 계정 · 비밀번호 줄 삭제. 접속 풀 `maximum-pool-size=3`, `minimum-idle=1`.
- `.github/workflows/backend-test.yml`(새 파일): `backend/**` 가 바뀐 PR 과 main push 에서 JDK 17 로 `./gradlew test`. 실패하면 테스트 리포트를 올린다.
- `CLAUDE.md`: "백엔드 테스트는 local 프로필로" 함정을 "Docker 를 켜고 그냥 돌린다"로 바꿈.

**확인한 방법**
- 첫 실행: 119개 중 40개 실패. 전부 스프링 컨텍스트를 못 띄운 것이었고 원인은 `FATAL: sorry, too many clients already` — 컨텍스트마다 접속 10개(Hikari 기본)를 붙잡아 11번째 컨텍스트에서 PostgreSQL 기본 한도 100 을 넘었다(MySQL 기본 한도는 151 이라 드러나지 않았다). 실제로 돈 79개는 모두 통과.
- 풀을 3개로 줄인 뒤: **119개 전부 통과, 2분 20초**(PC 환경변수 `mysql` 그대로). 로그로 프로필 `test`, `Database version: 17.12`, 데이터 이전 `(postgresql)`, MySQL 언급 0 을 확인.
- Docker Desktop 이 `AppData/Local/Docker/run/userAnalyticsOtlpHttp.sock`(11-13 에 남은 파일)을 못 지워 켜지지 않았다. 파일 삭제가 `del` · `fsutil` 모두 거부돼서 `run` 폴더 이름을 `run.stale-20261207` 로 바꾸고 다시 켰다(지우지는 않음).

**아직 못 한 것**
- GitHub Actions 첫 실행(PR #66, 실행기 `ubuntu-26.04`)은 119개 중 105개 실패. 스프링을 띄우는 테스트가 처음부터 DB 방언을 못 정했다(컨테이너 DB 에 접속 못 함). DB 를 안 쓰는 14개만 통과. Spring Boot 3.5.5 가 고른 Testcontainers 1.21.3 이 최신 Docker 엔진과 맞지 않는 것으로 보고(1.21.4 릴리스 노트: "works with recent Docker Engine changes") `ext['testcontainers.version'] = '1.21.4'` 로 올렸다. 로컬(Docker 27.3.1)에서 1.21.4 로 119개 통과(3분 17초). 워크플로에 `docker version` 단계와 Gradle `testLogging`(실패 원인 전문)을 넣었다. 두 번째 실행 로그에서 실행기 Docker 가 **29.4.2(API 1.54)** 로 찍혔고, 1.21.4 로 **119개 전부 통과(3분 14초)** — 최신 Docker 엔진과 1.21.3 이 맞지 않았다는 판단이 맞았다. 2026-12-07 main 에 머지(c7c093d).
- 운영 PostgreSQL 의 정확한 버전은 확인하지 않고 17 로 맞췄다(벤치마크 기록이 17.4).
- 검사가 실패해도 머지 · 배포를 막지는 않는다. 막으려면 GitHub 브랜치 보호에서 이 검사를 필수로 지정해야 한다(저장소 설정, 사용자 몫). `backend/**` 경로 조건이 있어 화면만 바뀐 PR 에서는 돌지 않으므로, 필수로 지정할 때는 이 조건을 함께 봐야 한다.
- 로컬 개발 서버(`local` 프로필)는 여전히 MySQL 이다. 개발용 DB 까지 PostgreSQL 로 맞추는 일은 남았다.

---

## 2026-12-06 · README 낡은 문장 정리 — 동작 변경 없음

**불편** (면접 준비 중 README 와 코드를 대조하다 발견)
- README 가 2026년 9월 상태에 멈춰 있었다. "Refresh 로테이션을 뺐다"(10월에 다시 넣음), "라운지 N² 는 아직 안 고쳤다"(10월에 고침), "테스트가 사실상 없다"(117개), 배포 주소 · 커밋 · 컨트롤러 · 엔티티 · 페이지 수, 실시간 서버 환경변수가 지금 코드와 달랐다.

**원인(근거)** — origin/main(2026-10-20, 커밋 341개)에서 직접 셈
- 컨트롤러 45(`@RestControllerAdvice` 1개 제외), `@Entity` 62, `@Test` 117개 · 33파일(`@TestConfiguration` · `@TestPropertySource` 13줄은 테스트가 아님), pages tsx 최상위 53.
- `realtime/src/server.ts:35` `MOVES_BROADCAST_MS = 100`, 입장권 인증(`auth.ts`), 방별 전송(`89bd39c` · `52e4ca5`).
- 회전 이력: `5857656`(2025-10-13 도입) → `bacef85`(2026-04-01 중단) → `2e4fa65`(04-02 본문 · localStorage 예비 경로) → `64e41f2`(2026-10-11 해시 · 30초 유예 · 재사용 감지로 재도입).
- `application-prod.properties` 의 `JWT_SECRET` 에 기본값이 있어 "전부 환경변수로만"이 사실이 아니었다.

**고친 방법** — `README.md` 24곳(CRLF 유지)
- "Refresh 로테이션을 뺀 이유" 절을 "멈췄다가 다시 넣은 과정"으로 다시 씀(남은 결함 · PR #64 · 측정 안 한 것 포함).
- 라운지 절: 표는 고치기 전 수치라고 밝히고, 고친 뒤 재측정이 없다고 적음. CPU 18.9% 를 "원인은 CPU 가 아님"의 증거로 쓰던 문장은 단정하지 않게 바꿈(부하 클라이언트가 같은 PC, 이벤트 루프 지연 미측정).
- "사용자 체감 2배" → "한 페이지의 SQL 실행 시간 합 2배"(HTTP · 화면에서 잰 값이 아님).
- 숫자 · 배포 주소 · 환경변수 · 폴더 설명 · 남은 과제(테스트/CI, 잠금, ddl-auto, JWT 기본값) 갱신. 줄 번호 링크(`#L39-L51`)는 밀리므로 뺌.

**확인한 방법 / 아직 못 한 것**
- README 안 상대 링크가 모두 실제 파일을 가리키는지, 커밋 해시 6개가 실제로 있는지 스크립트로 확인.
- 회원 55명은 `docs/fixes/2026-10-11-gyms.md` 의 운영 API 값을 옮긴 것이고 지금 다시 세지 않았다.
- 커밋 전이다. 이력서 페이지(jaehun.co.kr/resume/muscleup)의 같은 종류 문장은 이 저장소 밖이라 고치지 않았다.

---

## 2026-12-06 · 리프레시 토큰 재사용 감지 — "전부 지우고 거절"이 롤백되던 문제

**불편** (면접 준비 중 코드 읽다가 발견)
- 폐기된 지 30초 넘은 리프레시 토큰이 다시 오면 "복제된 토큰"으로 보고 그 사용자의 토큰을 전부 지운 뒤 401 을 내도록 썼는데, 삭제가 DB 에 남지 않는 구조였다. 최악의 경우 진짜 주인만 로그아웃되고 공격자가 가진 새 토큰은 살아남는다.

**원인(근거)**
- `RefreshTokenService.rotate` 는 기본 `@Transactional` 이고, `deleteByUser_Id(...)` 바로 다음 줄에서 `ResponseStatusException`(RuntimeException 계열)을 던진다. Spring 기본 규칙은 RuntimeException 이면 트랜잭션을 되돌리므로 삭제도 취소된다. `noRollbackFor` 도, 삭제를 따로 커밋하는 트랜잭션도 없었다. 만료 토큰을 지우고 401 을 내는 줄도 같은 구조.
- 기존 `RefreshTokenServiceTest` 5개는 Mockito 가짜 저장소(메모리 목록)라 트랜잭션이 없어 이 문제를 볼 수 없다.
- **실제 DB(로컬 MySQL)로 재현했다**: 수정 한 줄을 되돌린 코드에서 새 테스트를 돌리니, 재사용을 감지해 401 을 낸 뒤에도 토큰이 `expected: <0> but was: <2>`(폐기된 이전 토큰 + 새 토큰), 만료 쪽은 `expected: <0> but was: <1>` 로 남았다.

**고친 방법**
- `service/RefreshTokenService.java` — `rotate` 를 `@Transactional(noRollbackFor = ResponseStatusException.class)` 로. 401 을 던져도 그 전에 한 삭제는 커밋된다. 다른 401(빈 토큰 · 모르는 토큰)은 쓰기 전에 던져지므로 영향 없다.
- `test/.../service/RefreshTokenReuseDbTest.java`(새 파일) — 실제 DB 로 확인하는 테스트 2개. 테스트에 `@Transactional` 을 붙이지 않고(서비스 트랜잭션이 진짜 끝난 뒤를 봐야 함) 거절 뒤 그 사용자의 토큰 행 수가 0 인지 센다. 만든 행은 끝나고 직접 지운다.

**확인한 방법**
- 고치기 전(수정 한 줄 되돌림): `RefreshTokenReuseDbTest` 2개 실패 — 위 재현 결과.
- 고친 뒤: `RefreshTokenReuseDbTest` 2개 통과(거절 뒤 토큰 0개, 남아 있던 새 토큰으로 다시 갱신하면 401).
- 백엔드 전체 테스트(`SPRING_PROFILES_ACTIVE=local`, 로컬 MySQL): 34개 클래스 103개, 실패 0.

**아직 못 한 것**
- 두 재발급 요청이 정말 동시에 들어올 때의 동작(스레드 테스트)은 여전히 없다.
- 운영(Postgres)에서는 돌려 보지 않았다. 트랜잭션 규칙은 DB 종류와 무관한 Spring 동작이라 같을 것으로 보지만 확인한 것은 로컬 MySQL 뿐.
- 배포 전이다. 운영에는 아직 고치기 전 코드가 돈다.

---

## 2026-10-20 · 로그인 화면 실제 확인 + 보인 문제 세 가지 고침(자세 어깨 · 카드 말풍선 · 축하 창 띠)

**불편** (사용자: "너가 이거 해볼래?" — 오늘 만든 치비 · 움직임을 로그인한 실제 화면에서 확인)
- 실제 계정(MASTER · Lv 88 · 몸 단계 5)으로 로컬 서버 세 개(화면 · 백엔드 8081 · 실시간 4001)를 띄워 Chrome 에서 돌아봤다. 대부분 의도대로였고, 세 가지가 어색했다.
  1. 라운지 이모트 · 거울 알통처럼 자세를 취하면 몸 단계 5인데 어깨가 좁아졌다.
  2. 홈 카드를 누르면 말풍선이 "다시 시작해요" 띠와 겹쳤다.
  3. "티어가 올랐어요" · "몸이 커졌어요" 축하 창 속 캐릭터에도 "다시 시작해요" 띠가 붙었다.

**원인(근거)**
1. `drawChar` 의 자세 팔 지우기가 몸통 첫 줄(어깨)까지 몸통 밖 칸을 지웠다(`x < 2 · x > 7`).
2. `TapAvatar` 말풍선이 카드 맨 위 가운데(`top-0`)라 위험 띠와 같은 자리.
3. `AvatarRenderer` 가 출석 경고를 이 기기 저장값(`persistedAppearance.attendanceRisk`)에서 읽어, 넘기는 값으로 끌 수 없었다.

**고친 방법**
1. 어깨 줄은 가장 바깥 팔 칸(x < 0 · x > 9)만 지운다 — 넓은 어깨가 자세를 취해도 그대로.
2. 말풍선을 캐릭터 오른쪽 어깨 높이로.
3. `AvatarRenderer banner={false}`: 휴식 · 경고 띠와 지친 표정을 끈다. 홈 축하 창 두 곳에 넘긴다.

**확인한 방법** (로그인한 실제 화면, Chrome)
- 홈 지도: 내 캐릭터가 파란 머리띠 · 빨간 민소매 · 넓은 어깨(뒷모습). 파워랙 스쿼트(앉았다 일어나기), 거울 알통, 러닝머신 제자리 달리기.
- 홈 카드: 누를 때마다 알통 봐! → 오늘도 득근!(윙크) → 가보자!, 고친 뒤 말풍선이 띠와 안 겹침.
- 축하 창: 이 Chrome 의 기억값을 낮춰 "티어가 올랐어요(PLATINUM → MASTER, 새 장비 머리띠 · 금 버클)" → "몸이 커졌어요(벌크 → 전설)"가 차례로 뜨는 것, 고친 뒤 띠 없음.
- 라운지 광장(실시간 연결): 내 캐릭터 머리띠 · 넓은 어깨, 이모트 인사 · 화이팅 · GG · 박수 몸 동작, 고친 뒤 어깨 유지.
- 던전 지도 · 친구 헬스장: 걷는 사람이 같은 내 캐릭터.
- `verify.sh` 통과.

**아직 못 한 것**
- 도감 갈아입기: 이 계정에 얻은 민소매가 없어(0/11) 실제로 못 해 봤다(`/dev/avatars` 로만 확인). 던전 전투(이긴 순간): 이 계정의 던전 힘이 0이라 못 해 봤다. 출석 축하 점프: 오늘 출석을 실제로 찍지 않았다(기록이 남는 일이라).

---

## 2026-10-20 · 친구 헬스장에서 걷는 사람을 나(구경 온 사람)로

**불편** (사용자: "나(구경 온 사람)로 … 이렇게 하자")
- 친구 헬스장 구경 화면의 지도 위를 걷는 작은 캐릭터가 기본 색 · 기본 머리 · 보통 체형이라, 나도 친구도 아닌 "아무개"로 보였다. 홈 지도 · 라운지 · 던전은 카드와 같은 모습인데 여기만 빠져 있었다.

**원인(근거)**
- `pages/FriendGym.tsx` 가 지도를 만들 때 `tone: toneForMbti(null)` 만 넘기고 모양(`shape`)은 넘기지 않았다.

**고친 방법**
- 친구 헬스장 화면이 내 캐릭터(`/api/character/me`)와 MBTI(`/api/mypage/stats`)를 불러와 홈 지도와 같은 규칙(`spriteShapeOf`: 머리 모양 · 성별 · 몸 단계 + 펌핑 · 티어 머리띠, 장착한 민소매 색)으로 걷는 사람을 그린다. 지도는 한 번 만들고, 내 정보가 늦게 오면 `setState` 로 바꾼다. 못 불러오면 예전 기본 모습.

**확인한 방법**
- `verify.sh` 통과(타입 · 린트 늘어난 파일 없음 · 빌드). `/friends/1/gym` 화면이 콘솔 오류 없이 열리는 것을 확인.

**아직 못 한 것**
- 로컬 백엔드를 띄우지 않아 친구 헬스장 데이터와 실제 내 모습은 보지 못했다. 친구가 있는 계정으로 사용자가 확인.

---

## 2026-10-20 · 출석 축하 점프 · 티어가 오르는 순간 · 민소매 갈아입기

**불편** (사용자: 다음 후보 세 가지로 "어어 가자")
- 출석하면 지도 위 캐릭터가 바로 바를 들 뿐이고, 홈 카드는 그대로였다. 티어가 올라 장비가 생겨도 그 순간이 없었다. 도감에서 민소매를 장착해도 그림만 휙 바뀌었다.

**원인(근거)**
- `engine.celebrate()` 는 원판 비행 + `overUntil`(바 들기)만, 홈 카드에는 출석 신호(`showReaction`)가 넘어가지 않았다. 성장 순간 창은 몸 단계(`BodyStageUp`)만 있었다. 도감 내 모습은 바뀐 민소매를 이 기기 저장값으로만 읽었다.

**고친 방법** — 세부: [docs/fixes/2026-10-20-chibi-moments.md](fixes/2026-10-20-chibi-moments.md)
- 출석 축하: 지도 위 캐릭터가 화이팅 자세로 두 번 점프(0.64초, 4칸 포물선) → 바벨 번쩍. 홈 카드는 같은 순간 알통 자랑 + 펄쩍. 움직임 줄이기면 점프 없이 바로 든다.
- 티어가 오르는 순간(`avatar/TierUp`): 홈에서 티어가 이 기기에서 지난번 본 것보다 오르면 "티어가 올랐어요" 창 — 예전 티어 모습이 떨리다가 새 장비를 찬 모습이 튀어나오고, 새로 얻은 장비 이름(손목 보호대 · 벨트 · 무릎 보호대 · 머리띠 · 금 버클 · 금 벨트 · 금 신발)을 적는다. 끝나면 "몸이 커졌어요" 창이 차례로(겹치지 않게).
- 성장 순간 기억을 `avatar/seenStore.ts` 한 곳으로(몸 단계 · 티어가 같이 쓴다).
- 민소매 갈아입기: 도감에서 민소매를 바꾸면 내 모습이 제자리에서 한 바퀴(0.6초) 돌며 새 색으로. 도감 내 모습은 서버 장착값을 그대로 쓴다.
- `/dev/avatars` "움직임" 줄에 갈아입기 칸 · 티어가 오르는 순간 버튼.

**확인한 방법**
- `verify.sh` 통과(타입 · 린트 늘어난 파일 없음 · 빌드).
- `/dev/avatars`: 갈아입기를 누르면 민소매 초록 → 빨강 + `pxa-turn`, 티어 창 "SILVER → DIAMOND · 새 장비: 벨트 · 무릎 보호대 · 머리띠" 와 예전 → 새 모습 바뀜을 DOM 으로 확인. 콘솔 오류 없음.

**아직 못 한 것**
- 출석 축하 점프(홈 지도) · 홈 카드 반응 · 도감 갈아입기 · 홈 티어 창은 로그인 화면이라 사용자가 확인. 미리보기 창이 숨겨져 움직임은 DOM 값으로만 봤다.

---

## 2026-10-20 · 라운지 이모트 동작 · 홈 지도 기구 운동 · 카드 누르면 반응

**불편** (사용자: "또또 다양한 움직음 뭐가 있어야 하지?" → 추천 1순위 세 가지로 "어어 하자")
- 라운지 이모트(인사 · 화이팅 · GG · 박수)는 말풍선 글자만 뜨고 몸은 그대로였다. 홈 지도에서 파워랙 · 거울 · 러닝머신 앞에 서도 아무것도 안 했다. 홈 캐릭터 카드는 눌러도 반응이 없었다.
- 덤으로 찾은 것: 라운지 광장은 움직임 · 말풍선이 있을 때만 다시 그려서, 지난번(#59)에 넣은 숨쉬기가 광장에서 서 있을 때는 멈춰 있었다.

**원인(근거)**
- `plaza.say` 가 말풍선만 만들고, `drawChar` 에 팔 자세가 없었다(걷기 다리 · 머리 위 바뿐). 광장 `loop` 의 `busy` 조건에 시간 흐름이 없었다.

**고친 방법** — 세부: [docs/fixes/2026-10-20-chibi-emotes.md](fixes/2026-10-20-chibi-emotes.md)
- 작은 그림 자세(`SpritePose`, 두 장면 번갈아): 인사(오른손 흔들기) · 화이팅(두 주먹 머리 옆 → 위, 살짝 뜀) · 박수(벌렸다 가슴 앞에서 모으기) · 꾸벅(GG, 머리를 두 칸 숙임) · 스쿼트(목 뒤 바벨, 앉으면 두 칸 내려가고 다리 접힘) · 알통(알통이 부풀었다 줄었다). 몸통 밖 팔 칸을 지우고 자세 팔을 따로 그린다.
- 라운지: 이모트를 보내면 말풍선과 같이 2.5초 동안 몸 동작. 서 있어도 0.1초마다 한 번 다시 그려 숨쉬기가 보인다.
- 홈 지도 1층: 파워랙 앞에 멈추면 스쿼트, 거울 앞이면 알통, 러닝머신 위면 제자리 달리기(앞을 보며).
- 홈 "캐릭터 미리보기"(`avatar/TapAvatar`): 누를 때마다 알통 자랑(반짝 눈 + 펄쩍) → 윙크(새 표정) → 펄쩍, 말풍선 "알통 봐! · 오늘도 득근! · 가보자!", 1.4초 뒤 원래대로. 쉬는 중이면 말만.

**확인한 방법**
- `verify.sh` 통과(타입 · 린트 늘어난 파일 없음 · 빌드).
- 여섯 자세 × 두 장면 × 몸 단계 2 · 5, 윙크를 node + Pillow 로 그려 봤다(`docs/screenshots/2026-10-20-chibi-poses.png`).
- `/dev/avatars` "누르면 반응" 칸을 세 번 눌러 말풍선 · 펄쩍 순서와 1.4초 뒤 끝나는 것을 DOM 으로 확인. 콘솔 오류 없음.

**아직 못 한 것**
- 라운지(로그인 · 실시간 서버)와 홈 지도(로그인)의 실제 움직임은 사용자가 확인. 미리보기 창이 숨겨져 있어 캔버스 움직임은 오프라인 그림으로만 봤다.
- 다음 후보(2순위): 출석 축하 점프, 티어 승급 장면, 민소매 갈아입기.

---

## 2026-10-20 · 캐릭터 움직임 — 통통 걷기 · 숨쉬기 · 몸이 커지는 순간 · 이긴 순간

**불편** (사용자: "이제 각 캐릭터가 움직이는거지?" → 남은 움직임을 만들기로)
- 작은 그림은 걸을 때 다리만 바뀌고, 서 있으면 완전히 멈춰 있었다. 카드 치비는 전체가 위아래로 흔들리는 예전 CSS 뿐이었다. 몸 단계가 올라도, 몬스터를 쓰러뜨려도 그 순간을 보여 주는 장면이 없었다.

**원인(근거)**
- `drawChar` 의 걷기는 다리 그림 2장 번갈아(`frame`)만 있었다(홈 지도 플레이어만 1칸 들썩). 치비 설계 문서 4절 5번 "움직임"이 남은 일이었다.

**고친 방법** — 세부: [docs/fixes/2026-10-20-chibi-motion-life.md](fixes/2026-10-20-chibi-motion-life.md)
- 작은 그림(`gymMap/engine.walkPose`): 걷기를 4박자로 — 걸음마다 몸이 한 칸 뜨고, 땅에 닿을 때 머리가 한 박자 늦게 어깨에 내려앉는다(`hop` · `squash`). 서 있으면 1.6초마다 머리가 한 칸 내려앉는 숨쉬기, 사람마다 박자를 어긋나게. 홈 지도(나 · 직원 · 앉은 손님) · 라운지 광장 · 던전 지도가 같이 쓴다.
- 카드 치비(`AvatarRenderer`): 동작이 없을 때 턱 위 줄(머리 · 알통 주먹)만 묶어 2.4초마다 한 칸 내려앉는 숨쉬기(쉬는 중은 3.6초). 칸 단위(steps)로 끊어 픽셀이 번지지 않게.
- 몸이 커지는 순간(`avatar/BodyStageUp`): 홈에서 몸 단계가 이 기기에서 지난번 본 값보다 오르면 "몸이 커졌어요" 창 — 예전 몸이 떨리다가 새 몸이 튀어나온다. 펌핑(+1)은 빼서 운동 직후마다 뜨지 않게, 처음 보는 기기는 기억만.
- 이긴 순간(`celebrate`): 던전 전투 창 · 1차 보스 전투에서 쓰러뜨리면 반짝이는 눈 + 한 번 펄쩍(0.6초).
- `/dev/avatars` 맨 위 "움직임" 줄(숨쉬기 3가지 · 이긴 순간 다시 보기 · 몸이 커지는 순간 창 열기).

**확인한 방법**
- `verify.sh` 통과(타입 · 린트 늘어난 파일 없음 · 빌드).
- 걷기 4박자 · 숨쉬기를 node + Pillow 로 그려 봤다(`docs/screenshots/2026-10-20-chibi-walk.png`).
- `/dev/avatars`: 숨쉬기 묶음 46개, 2.6초 동안 `translateY 0 ↔ 6` 두 값이 번갈아 나오는 것, 이긴 순간 반짝 눈, "몸이 커졌어요" 창이 뜨고 0.7초 뒤 새 몸(단계 4, 어깨 폭 -1~25칸)으로 바뀌는 것을 DOM 으로 확인. 콘솔 오류 없음.

**아직 못 한 것**
- 미리보기 창이 숨겨진 상태(`document.hidden`)라 CSS 움직임 · 지도 걷기를 영상처럼 보지는 못했다(멈춘 화면 + DOM 값으로 확인). 실제 움직임은 사용자가 확인.
- 홈의 "몸이 커졌어요"는 로그인 화면이라 직접 못 봤다. 몸 단계 기억은 이 기기(localStorage)에만 있어 다른 기기에서는 한 번 더 뜰 수 있다.

---

## 2026-10-20 · 라운지 · 홈 지도 · 던전에서도 카드와 같은 캐릭터로(작은 그림 모양 · 그림자 보스 · 종목 그림)

**불편** (사용자: "캐릭터 바뀐건 좋은데 그럼 이제 이게 실제 라운지 지도 몬스터잡을떄도 다 같은 모습이어야지")
- 작은 그림(홈 지도 · 라운지 광장 · 던전 지도 10×16)은 치비 틀만 같고 모두 같은 머리 · 같은 체형이라, 카드의 내 캐릭터와 같은 사람으로 보이지 않았다. 그림자 보스(전투 창)와 종목 그림은 아직 예전 리프터였다.

**원인(근거)**
- `drawChar` 가 색(`Pal`)만 받아 머리 모양 · 성별 · 몸 단계를 몰랐다. 홈 지도는 MBTI 색만 넘겨 장착한 민소매도 안 보였다(`GymMap` → `toneForMbti(mbti)`).
- 라운지 입장권에 몸 단계가 없었다(머리 모양 시드 · 성별 · 펌핑은 이미 있음). `ShadowSprite` · `ExerciseIcon` 은 `buildPixelAvatar` 를 직접 불렀다.

**고친 방법** — 세부: [docs/fixes/2026-10-20-chibi-everywhere.md](fixes/2026-10-20-chibi-everywhere.md)
- 작은 그림에 사람마다 다른 모양(`SpriteShape`): 머리 모양 4가지 · 여자 긴 머리 · 똥머리 · 몸 단계(0 마른 몸 → 2~3 넓은 어깨 → 4~5 12칸 어깨) · 티어 다이아 이상 머리띠. 값은 카드 그림과 같은 규칙으로 `avatar/spriteShape.ts` 한 곳에서 만든다.
- 홈 지도: 내 민소매 색 · 모양을 넘긴다(체험은 고른 성별). 던전 지도: 나와 그림자 보스가 같은 모양(보스는 어두운 색 · 빨간 눈), 캐릭터 정보가 늦게 와도 `setShape` 로 바꾼다. 라운지: 다른 사람 모양도 입장권 값으로.
- 입장권에 몸 단계 `bs`(백엔드 `AvatarLookService.bodyStage`) → 실시간 서버 `bodyStage` → 광장 작은 그림.
- 그림자 보스(전투 창 · 보스 페이지) · 종목 그림을 치비로(정면 동작), 옆모습은 큰 머리(그림자는 볼 없음).

**확인한 방법**
- `verify.sh` 통과(타입 · 린트 늘어난 파일 없음 · 빌드), 실시간 서버 타입 검사 통과, 백엔드 `RealtimeTicketRoomTest`(입장권에 `bs`) 통과(local).
- 작은 그림 13가지 · 나와 그림자 12장을 node + Pillow 로 그려 봤다: `docs/screenshots/2026-10-20-chibi-small-shapes.png` · `-chibi-shadow.png`.
- `/dev/dungeon` 지도에서 나와 그림자 보스가 같은 체형으로 그려지는 것, `/dev/avatars` 종목 그림이 치비인 것(콘솔 오류 없음)을 화면으로 봤다.

**아직 못 한 것**
- 로그인이 필요한 홈 지도 · 라운지 광장(다른 사람 포함)의 실제 모습은 사용자가 확인. 운영 실시간 서버는 배포 뒤부터 몸 단계가 실린다(그 전 입장권은 기본 체형).
- 친구 헬스장 구경(`FriendGym`)의 걷는 사람은 아직 기본 모양. 미리보기 창에서 던전 전투 창까지 걸어 들어가는 조작은 안 돼서, 전투 창 그림자는 오프라인 그림으로만 봤다.

---

## 2026-10-20 · 운동 동작 · 작은 지도 그림도 치비로(정면 9 · 옆모습 16 · 지도 10×16)

**불편** (사용자: "다음으로 운동 동작 · 작은 지도 그림도 치비로 바꿔 줘")
- 카드 · 홈은 머리 큰 치비가 됐는데, 운동 세션 · 전투 · 러닝 · 던전의 동작 그림과 홈 지도 · 라운지 광장 · 던전의 작은 사람은 예전 4등신 리프터라 한 화면에서 그림체가 둘이었다.

**원인(근거)**
- `AvatarRenderer` 가 동작(action)이 있으면 늘 `buildPixelAvatar` 로 그렸다(치비 분기는 `!act` 일 때만). 옆모습은 `pixelPoses.ts` 의 5×5 머리, 작은 그림은 `gymMap/engine.ts` 의 `drawChar`(머리 7줄 · 작은 점 눈).

**고친 방법** — 세부: [docs/fixes/2026-10-20-chibi-motions.md](fixes/2026-10-20-chibi-motions.md)
- 정면 동작 9가지(스쿼트 · 데드 · 프레스 · 컬 · 레이즈 · 플라이 · 턱걸이 · 다리 들기 · 알통)를 `chibiArt.ts` 가 몸 단계 0~5 그대로 그린다. 치비는 머리가 어깨보다 넓어서 머리 위 · 목 뒤로 가는 팔은 팔꿈치를 머리 바깥으로 빼고, 바벨 · 철봉은 머리 뒤에 그려 턱걸이 때 머리가 봉 앞을 지나게 했다. 앉기 · 데드는 몸을 내리고 무릎을 옆으로, 다리 들기는 신발 바닥이 몸 앞에 보이게. 힘주는 프레임은 꾹 감은 눈.
- 옆모습 16가지(벤치 · 푸시업 · 머신 · 러닝 등): 머리를 5×5 → 9×9 치비 머리(큰 눈 · 반짝임 · 볼 · 귀 · 앞머리)로, 목 쪽 끝은 그대로 두고 정수리 쪽으로 키워 몸을 더 가리지 않게(`pixelPoses.drawSideHead`).
- 작은 그림(`drawChar` 10×16): 머리 8줄(키의 절반) · 2×2 큰 눈 · 볼 · 짧은 몸. 크기 · 옵션(걷기 · 앉기 · 뒷모습 · 머리 위 바)은 그대로라 홈 지도 · 직원 · 라운지 · 던전(나 · 그림자 보스)이 같이 바뀐다.

**확인한 방법**
- `verify.sh` 통과(타입 · 린트 늘어난 파일 없음 · 빌드).
- 정면 동작을 몸 단계 0 · 2 · 5(× 프레임 0 · 1)로, 옆모습 32장, 작은 그림 7가지를 node + Pillow 로 그려 직접 봤다: `docs/screenshots/2026-10-20-chibi-motions-front.png` · `-motions-side.png` · `-chibi-small-sprite.png`.
- `/dev/avatars` "운동 동작" 줄(데스크톱 · 375px, 가로 넘침 없음, 콘솔 오류 없음)과 `/dev/dungeon` 지도에서 새 작은 그림(뒷모습)을 화면으로 봤다.

**아직 못 한 것**
- 로그인 화면(운동 세션 · 러닝 결과 · 홈 지도 · 라운지)의 실제 모습은 사용자가 확인. 옆모습 몸통 · 팔다리는 예전 굵기(몸 단계 0~5 반영 안 됨), 작은 그림은 몸 단계 · 머리 모양 차이 없음. 라운지 입장권에 몸 단계 싣기, 움직임(통통 걷기 · 숨쉬기)은 다음.

---

## 2026-10-20 · 캐릭터 카드를 치비로 교체 + 몸 단계를 레벨 · 활동 · 근육으로 연결(서버 BodyStage)

**불편** (사용자: "이 그림으로 큰 그림(카드)부터 바꾸고, 레벨 · 활동 · 근육으로 몸 단계 연결해 줘")
- 새 치비는 `/dev/avatars` 시안에만 있었고, 실제 카드 · 홈 · 친구 · 모임은 예전 리프터였다. 몸 단계는 인바디 근육량만 봐서 체성분을 안 넣은 사람은 레벨이 올라도 몸이 그대로였다.

**원인(근거)**
- `AvatarRenderer` 가 늘 `buildPixelAvatar` 로 그렸고, `build` 는 `growthParams.muscularityNormalized` 중심(`CharacterGrowthCalculator.zero()` 면 0).

**고친 방법** — 설계: [docs/design/character-chibi.md](design/character-chibi.md) 3 · 4절
- 서버 `service/BodyStage.java`: 몸 단계 = max(근육량 → 0~5, 캐릭터 레벨 10 · 25 · 40 · 60 · 80, 활동 레벨 3 · 6 · 10 · 15 · 22). `AvatarLookService.Look` 에 `bodyStage`(캐릭터 · 체성분을 한 번씩 읽음) → `/api/character/me` · 친구 · 모임(출석 · 챌린지) · 지금 운동 중 응답에 `bodyStage`.
- `AvatarRenderer`: 운동 동작이 없을 때(서기 · 알통 · 휴식) **치비 B** 로 그린다. 몸 단계는 `bodyStage` prop(없으면 근육량 · 진화 단계로 짐작), 펌핑 +1. 표정: 경고 → 지침, 알통 · 티어 5+ · 펌핑 → 웃음.
- `chibiArt.ts` 에 카드 기능을 옮김: 티어 장비(손목 보호대 · 벨트 · 무릎 보호대 · 머리띠 · 금 버클 · 금 벨트 · 금 신발), 휴식(어깨 수건 · 감은 눈 · zz), 진화 갈래 마크, 펌핑 땀 · 김, 스킬(오라 · 파동 · 폭발) 효과.
- 호출하는 곳 전부에 `bodyStage` 전달(홈 · 캐릭터 카드 · 도감 · 친구 · 친구 헬스장 · 모임 챌린지 · 지금 운동 중 · 결과 화면 등). 운동 동작(운동 세션 · 전투 · 러닝 · 던전)은 아직 예전 리프터.

**확인한 방법**
- `AvatarLookTest` 에 몸 단계(레벨 30 · 활동 720 → 3, 근육 21/50kg → 3, 갓 시작 → 0 · 응답에서 빠짐, `/api/character/me` 의 `bodyStage`, 규칙 경계) 추가, 백엔드 전체 117개 통과(local). `verify.sh` 통과.
- 카드용 치비(티어 0~7 · 휴식 · 펌핑 · 경고 · 마크 · 스킬)를 node + Pillow 로 그려 직접 봤다(`docs/screenshots/2026-10-20-chibi-card-gear.png`). `/dev/avatars` 의 기존 갤러리 78개가 치비로 그려지는 것(진화 단계별 칸 수 · 알통 자세)을 DOM 으로 확인. 미리보기 창이 숨겨져 화면 스크린샷은 없음.

**아직 못 한 것**
- 작은 그림(지도 · 라운지 · 던전 10×16) 통일, 운동 동작 20여 가지 · 그림자(ShadowSprite) 치비화, 라운지 입장권에 몸 단계 싣기. 로그인 화면(홈 · 카드)의 실제 모습은 사용자가 확인.

---

## 2026-10-20 · 캐릭터 치비 B 확정 + 몸 단계를 더 극적으로(헐렁 → V → 끈 나시 · 크롭탑, 목 · 승모 · 허벅지 · 키)

**불편** (사용자: "B가 좋은데, 바뀔 때마다 조금 더 다이나믹하게")
- 첫 시안은 단계 0~2 가 비슷하고, 4~5 는 팔이 네모 덩어리라 근육으로 안 읽혔다.

**원인(근거)**
- 단계 차이가 어깨 폭 · 팔 두께 1칸씩뿐이었다(옷 · 목 · 승모 · 다리 · 키는 그대로).

**고친 방법** — 세부: [docs/design/character-chibi.md](design/character-chibi.md) 2.1
- `chibiArt.ts` 단계 표를 넓혔다: 어깨 반폭 3 → 10 · 팔 1 → 5 · 다리 1 → 5 · 키 -1 → +2, 새싹은 가는 목 · 큰 신발, 벌크부터 승모 · 허벅지 · 종아리, 괴력부터 어깨가 머리보다 넓고 팔이 벌어짐.
- 옷이 단계를 말한다: 헐렁한 민소매(0~1) → 몸에 붙는 V(2~3) → 끈 나시(남) · 크롭탑 + 복근(여)(4~5). 점 음영 · 핏줄 점은 얼룩처럼 보여 뺐다. 전설은 김 · 반짝.
- `/dev/avatars` 시안 줄을 B 중심으로(남 · 여 × 서기 · 알통 × 단계 0~5, 표정, 작은 크기 비교, A · C 는 접어 둠).

**확인한 방법**
- `verify.sh` 통과. 그림 규칙을 esbuild + node 로 돌려 Pillow PNG 로 직접 봤다(4판: 단계가 확 달라짐 · 팔이 몸과 붙고 점 음영이 지저분 → 5판: 끈 나시 앞판 넓게 · 크롭탑 복근 · 팔 벌림). `docs/screenshots/2026-10-20-chibi-b-stages.png`.

**아직 못 한 것**
- 실제 화면 교체(AvatarRenderer · 몸 단계 연결 · 작은 그림 · 운동 동작)는 사용자 확인 뒤.

---

## 2026-10-20 · 캐릭터 새 그림 시안 — 머리 큰 치비 3안 + 레벨 · 성장으로 확실히 바뀌는 몸 단계 0~5 (/dev/avatars)

**불편** (사용자: "코드로 최고의 디자인, 귀엽게, 얼굴 더 크게, 레벨이나 성장에 따라 몸도 확실하게 바뀌었으면")
- 지금 리프터는 4등신이라 얼굴이 작고 눈이 1칸이다. 레벨이 올라도 몸이 그대로인 사람이 많다.

**원인(근거)**
- `pixelAvatar.ts` 머리 8줄 / 32줄. 몸 단계 `build`(0~3)는 `AvatarRenderer` 에서 인바디 근육량(`muscularityNormalized`) 중심이라, 체성분을 안 넣으면 `CharacterGrowthCalculator.zero()` 로 근육 0 → 레벨 · 3대 · 출석과 상관없이 단계 0.

**고친 방법** — 설계: [docs/design/character-chibi.md](design/character-chibi.md)
- 시안 그림 규칙 `components/avatar/chibiArt.ts`(같은 24×32 · Grid · 자동 외곽선): 비율 A 2등신 · B 2.5등신 · C 3등신, 만두형 얼굴 · 큰 눈(하이라이트 · 반사광) · 볼터치 · 표정 5가지, 몸 단계 0 새싹 → 5 전설(어깨 · 팔 · 알통 · 가슴선 · 승모 · 키), 알통 자세, 셀 셰이딩. `ChibiAvatar.tsx` 로 `/dev/avatars` 맨 위 "치비 시안" 줄. 실제 화면은 아직 그대로.
- 몸 단계 제안 `bodyStageOf`: 근육량 · 캐릭터 레벨 · 활동 레벨 중 가장 높은 단계(운동만 해도 커진다).

**확인한 방법**
- `verify.sh` 통과. 미리보기 창이 숨겨져 스크린샷이 안 돼, 그림 규칙을 esbuild 로 묶어 node 로 돌리고 Pillow 로 PNG 를 그려 직접 봤다: 1판(사각 얼굴 · 단계 0~2 비슷 · 주먹이 머리와 겹침) → 2판(만두형 얼굴 · 큰 눈 · 단계 차이) → 3판(알통 자세 팔꿈치 바깥으로). 시트 `docs/screenshots/2026-10-20-chibi-prototype.png`(1판 `…-v1.png`).

**아직 못 한 것**
- 사용자가 비율을 고른 뒤: 큰 그림 교체 · 몸 단계 연결(서버 활동 레벨 싣기) · 작은 그림(지도 · 라운지 · 던전) 통일 · 운동 동작 20여 가지 · 움직임.

---

## 2026-10-20 · 그림자 던전 지도판 D3 — 꾸미기 보상(헬스장 물품 4 · 그림자 테두리 · 몬스터 도감 · 처치 공유 카드)

**불편** (사용자: "몬스터를 잡으면 캐릭터를 꾸밀 수 있는 거나 그런 것들을 받을 수 있게")
- 던전에서 잡몹 · 보스를 잡아도 조각 · 점수 · 상자 말고 눈에 보이는 꾸미기 보상이 없었다.

**원인(근거)**
- `GymDecorItem.Goal` · `CollectionItem.Achievement` 에 그림자 · 잡몹 처치 조건이 없었고, 도감에 몬스터 칸이 없었다. 공유 카드도 그림자 처치용이 없었다.

**고친 방법** — 세부: [docs/fixes/2026-10-20-shadow-dungeon-rewards.md](fixes/2026-10-20-shadow-dungeon-rewards.md)
- 꾸미기 목표 `SHADOW_KILLS` · `MOB_KILLS` + 물품 그림자 트로피(5) · 던전 문 장식(10) · 그림자 조끼(20, 직원 유니폼) · 야식 슬라임 인형(잡몹 30). 그림은 `decor.ts`. 못 얻은 유니폼은 잠금 + 진행도.
- 도감: 그림자 사냥 테두리(`F_SHADOW`, 8주 연속), 새 칸 **몬스터 도감**(잡몹 5종, 처음 잡으면 등록, 장착 없음).
- 처치 공유 카드(`ShadowShareEditor`, 러닝 · 출석과 같은 사진 카드): 던전 보스 처치 카드 · `/shadow` 에서.

**확인한 방법**
- 새 테스트 3개, 백엔드 전체 116개 통과(꾸미기 전체 수 33 → 36). `verify.sh` 통과. 8081 실제 호출로 몬스터 카드 · 테두리 진행도 · 꾸미기 진행도 · 트로피 놓기, `/collection` 몬스터 탭(375px 포함), `/dev/dungeon` 처치 → 공유 카드 캔버스 그려짐. 시험 계정 정리.

**아직 못 한 것**
- 눈으로 본 확인(새 물품 · 몬스터 카드 · 공유 카드 그림), 휴대폰 Web Share.

---

## 2026-10-20 · 그림자 던전 지도판 D2 — 걸어 다니는 던전 · 조이스틱 · 잡몹 그림 · 전투 창

**불편** (사용자: "지도처럼 움직이고, 조이스틱으로 다니다 몬스터를 만나면 스킬로 잡는 것")
- PR #54 의 던전은 전체 화면 한 장이라 돌아다닐 수 없었고, D1 로 생긴 잡몹을 볼 화면이 없었다.

**원인(근거)**
- `/shadow/dungeon` 이 `DungeonView`(무대 + 기술 원판)만 그렸다. 지도 엔진 · 입력 · 잡몹 그림이 없었다.

**고친 방법** — 세부: [docs/fixes/2026-10-20-shadow-dungeon-map.md](fixes/2026-10-20-shadow-dungeon-map.md)
- `components/dungeon/dungeonWorld.ts`: 20×36칸 캔버스 던전(입구 → 방 A → 가운데 방 → 보스 방), 카메라 따라감, 조이스틱 · 방향키 · WASD 연속 이동 + 벽 충돌, 바닥 · 몬스터 탭 길찾기, 잡몹 순찰(쫓아오지 않음), 닿으면 전투, 출구 매트.
- `Joystick.tsx`(고무 원 + 빨간 원판 손잡이), `mobArt.ts` · `MobSprite.tsx`(잡몹 5종 픽셀 — 지도 · 전투 창 공용), `DungeonMap.tsx`(HUD · 조이스틱 · 전투 창 = 기존 `DungeonStage` · `TimingGauge` · `SkillPlates`).
- `DungeonStage` 에 상대 그림(`foe`) · 체력 바 이름, `/shadow/dungeon` · `/dev/dungeon` 을 지도판으로, 전체 화면판 `DungeonView` 삭제, 로컬 셈에 잡몹.

**확인한 방법**
- `verify.sh` 통과. 미리보기 창이 숨겨져 rAF 가 0번이라, rAF 를 손으로 돌리는 심으로 엔진을 움직여 확인: 이동 83px/초 · 벽 · 잡몹 닿음 → 전투 → 처치 · 조각 · 반환 → 물러나 재개 · 보스 전투 · 탭 길찾기 · 조이스틱. 실제 서버(8081)에서 잡몹 처치까지. 375px 넘침 없음.

**아직 못 한 것**
- 눈으로 본 확인 · 스크린샷(사용자가 `/dev/dungeon` 에서), 실제 휴대폰 터치, D3 보상.

---

## 2026-10-20 · 그림자 던전 지도판 D1 — 백엔드 잡몹(배치 · 잡몹 strike · 남은 힘 반환 · 조각 · 타이밍 +5/+2%)

**불편** (사용자: "D1(백엔드 잡몹)부터 시작해")
- 지도판 설계대로 던전에 잡몹 여러 마리를 두려면 서버가 잡몹을 만들고, strike 가 보스 말고 잡몹도 칠 수 있어야 했다.

**원인(근거)**
- PR #54 의 `strike` 는 보스(`shadow_weeks.damage` · `shadow_hits`)만 쳤고 잡몹을 둘 자리가 없었다. 타이밍 보너스는 +10/+5% 였다(`ShadowRules.TIMING_*`).

**고친 방법** — 세부: [docs/fixes/2026-10-20-shadow-dungeon-mobs.md](fixes/2026-10-20-shadow-dungeon-mobs.md)
- 새 표 `shadow_mobs`(`ShadowMob`) · `shadow_weeks.mob_force`. 주마다 4종(내일부터 · 야식 슬라임 · 알람 스누즈 · 핑계) + 지난주 보스를 50% 이상 오버킬하면 희귀 소파 괴물. 체력 = 보스 체력 × 10~20%(최소 15), 배치는 사용자 · 주 시드.
- `strike` 에 `target`(BOSS 또는 잡몹 id). 잡몹은 체력을 채우는 최소 힘만 쓰고 나머지는 통으로(오버킬 없음), 잡으면 조각 · 종류별 첫 처치 표시. 잡몹 피해는 보스 합계와 섞지 않고, 잡몹에 쓴 힘은 다음 주 체력 계산에 센다.
- 타이밍 PERFECT +5% · GOOD +2%. `status` · `enter` 에 `mobs`. 탈퇴에 `ShadowMob`. 프론트는 타입 · 문구만(화면은 D2).

**확인한 방법**
- 테스트 24개(새 6), 백엔드 전체 113개 통과. `verify.sh` 통과. 8081 실제 호출로 잡몹 처치 · 반환 46 · 조각 · 첫 처치 · 다시 치면 400 · 보스 타 · DB `mob_force` 14 확인, 시험 계정 정리.

**아직 못 한 것**
- D2(맵 · 조이스틱 · 잡몹 그림 · 전투 창) · D3(꾸미기 보상). Postgres 확인.

---

## 2026-10-20 · 그림자 던전 지도판 설계(걸어 다니는 던전 · 조이스틱 · 잡몹 · 꾸미기 보상)

**불편** (사용자: "지도처럼 움직이고, 조이스틱으로 다니다 몬스터를 만나면 스킬로 잡는 것. 컨트롤로 갈리는 건 거의 없게. 보상은 제안해 줘")
- PR #54 의 던전은 전체 화면 한 장(무대 + 기술 원판)이라 "들어가서 돌아다니는" 느낌이 없었다.

**원인(근거)**
- 2차 설계 5절이 "선택 + 타이밍"만 정했고 맵 · 이동 · 여러 적이 없었다. 홈 지도(`gymMap/engine.ts`, 16×26칸 한 화면)보다 라운지 광장(`lounge/plaza.ts`, 28×40칸 · 카메라 따라감 · 방향키 · 탭 이동)이 던전에 맞다는 걸 코드로 확인.

**고친 방법**
- 설계 [docs/design/shadow-dungeon-map.md](design/shadow-dungeon-map.md) 새로 씀(2차 설계 5절을 대신함): 광장 엔진을 본뜬 20×36칸 던전 맵 · 조이스틱(모바일) · 방향키 · 탭 이동, 잡몹 5종(내일부터 · 야식 슬라임 · 알람 스누즈 · 핑계 · 희귀 소파 괴물)은 쫓아오지 않고 내 캐릭터는 체력이 없음, 닿으면 지금 전투 부품으로 전투 창, 타이밍 보너스 +5 · +2% 로 낮춤, 잡몹과 보스가 힘을 나눠 씀(배분이 전략), 보상은 꾸미기 · 자랑만(조각 · 도감 몬스터 카드 · 누적 처치 꾸미기 물품 · 연속 테두리 · 희귀 잡몹 · 공유 카드). PR D1 백엔드 잡몹 · D2 맵 · D3 보상, #54 는 D2 뒤에 함께 머지.

**확인한 방법**
- 설계 문서만(코드 변경 없음). 사용자와 "운동 = 힘, 잡으면 꾸미기" 한 줄 합의, 9절 결정 3개는 추천값.

**아직 못 한 것**
- D1 · D2 · D3 구현 전부.

---

## 2026-10-20 · 그림자 던전 PR B + C — 화면(전체 화면 던전 · 기술 원판 · 타이밍 · 충전 연출 · 입구)

**불편** (사용자: "화면까지 한번에 하고 볼게")
- PR A 로 서버는 힘을 모으고 던전 API 를 열었지만 화면이 없었다. 저장 결과의 1차 전투 장면도 응답 칸이 바뀌어 안 떴다.

**원인(근거)**
- `/shadow/dungeon` 라우트 · 던전 부품이 없었고, `WorkoutSession.tsx` · `Running.tsx` 가 사라진 `result.shadow` 를 읽었다(`lib/workoutSession.ts` · `lib/running.ts` 타입도 1차).

**고친 방법** — 세부: [docs/fixes/2026-10-20-shadow-dungeon-screens.md](fixes/2026-10-20-shadow-dungeon-screens.md)
- **던전** `/shadow/dungeon`(`pages/ShadowDungeon.tsx` + `components/boss/DungeonView.tsx`): 전체 화면(머리 · 탭바 위), 무대(`DungeonStage`) · 능력치 칩 · 패시브 칩 · 타이밍 게이지(`TimingGauge`, 0.8초 · ±6% PERFECT · ±15% GOOD) · 기술 원판 5개 + 초크 통(`SkillPlates`). 원판 탭 → 힘주는 자세 + 게이지 → 탭 → `POST /api/shadow/dungeon/strike` → 기술별 연출(지진 점프 · 밀어내기 넉백 · 들어 던지기 2타 · 연타 4타 · 돌진 관통) → 합계 쾅 + 등급 · 치명타 도장 → 처치면 DOWN + 전리품.
- **충전 연출** `ChargeScene`: 운동 · 러닝 결과 맨 위에서 원판이 던전 문으로 날아가 쌓임 → "+65 모음" → [던전 가서 쓰기]. 타입 `shadow` → `shadowCharge`.
- **입구**: 홈 지도 입구 매트 목록 맨 위 "그림자 던전", 홈 한 줄 "힘 120 모음 · 던전 →", `/shadow` 맨 위 통 5개 + [던전 들어가기]. `/dev/dungeon` 가짜 4종(서버 없이).
- CSS "그림자 던전" 블록(`.dg-jump` `.dg-launch` `.dg-knock-far` `.dg-lift-up` `.dg-slam-down` `.dg-dash-jab` `.dg-through` `.dg-ghost` `.dg-crack` `.dg-dust` `.dg-gauge-slide` `.dg-fly` …). 새 픽셀 그림 · 블러 · 글로우 없음.

**확인한 방법**
- `verify.sh` 통과(tsc 0 · 린트 늘지 않음 · 빌드). main 의 바코드 패키지가 worktree 에 없어 tsc 가 깨진 건 `npm install`.
- `/dev/dungeon` 서버 없이 4종(보통 주 치명타 +108 · 돌진 2타 · 들어 던지기 · 연타 · 빈 통 토스트 · 처치 DOWN + 전리품). 이 브랜치 백엔드(8081) + 시험 계정으로 실제 `/shadow/dungeon`(enter → 치명타 지진 +95, 통 80 → 20) · `/shadow` 통 현황 · 홈 한 줄. 계정 · 행 정리.
- 미리보기 창이 숨겨진 세션이라 타이머가 늦춰지고 스크린샷이 안 찍혔다 — DOM · 숫자로 확인. 눈으로는 사용자가 `localhost:5174/dev/dungeon` 에서(375px 도).

**아직 못 한 것**
- 실제 세션 저장 흐름에서 충전 연출 · 375px 스크린샷 · 처치 공유 카드. 개발 서버 StrictMode 에서 `enter` 가 2번(통계 칸만).

---

## 2026-10-20 · 그림자 던전 PR A — 백엔드(저장 = 힘 모으기, 던전 strike · 타이밍 · 패시브 · 정산)

**불편** (사용자: "던전에 들어가서 스킬 · 능력치로 내가 직접 잡는 느낌")
- 1차 그림자는 저장하면 혼자 때리고 끝나 고를 게 없었다. 설계 [docs/design/shadow-dungeon.md](design/shadow-dungeon.md)(8절 결정은 추천값으로 확정).

**원인(근거)**
- `ShadowBossService.onSession/onRun` 이 저장 끝에 바로 `attack` 을 불렀고(`shadow_hits` 한 줄 = 세션 하나), 힘을 모아 두는 자리 · 기술 · 보너스 규칙이 없었다.

**고친 방법** — 세부: [docs/fixes/2026-10-20-shadow-dungeon-backend.md](fixes/2026-10-20-shadow-dungeon-backend.md)
- **새 표 `shadow_charges`**(`ShadowCharge`): 저장 한 번 = 통(LEGS · CHEST · BACK · ARMS · RUN)별 한 줄. `shadow_weeks` 에 통 5칸 · `crit_tokens` · `settled` · `visits`, `shadow_hits` 에 `skill` · `grade` · `bonus`(전부 `@ColumnDefault`).
- **규칙** `ShadowRules`: 종목 category → 통, 한 번 누름 60, PERFECT +10% · GOOD +5%, 패시브 4개(삼대장 · 장거리 · 꾸준함 · 그림자 사냥꾼) 각 +5% 합 15%, 치명타 토큰은 내가 고른 타에, 연출용 타 분배 `shares`.
- **서비스**: 저장 → `charge`(하루 상한 300 은 충전 기준, 큰 통부터) · `POST /api/shadow/dungeon/enter` · `POST /api/shadow/dungeon/strike {skill, grade, crit}` · 안 쓴 힘은 **월요일 00:05 자동 정산**(`ShadowScheduler`, 못 돌면 상태 볼 때) · 삭제는 통에서 먼저 빼고 이미 쓴 힘은 마지막 타부터 깎음 · 탈퇴에 `ShadowCharge`.
- 저장 응답 `shadow` → **`shadowCharge`**(모은 힘 · 토큰 · 상한 · 통 현황). `GET /api/shadow` 에 `charge` · `critTokens` · `passives` · `stats`.
- `force` 는 MySQL 예약어라 칸 이름을 `gained` 로(설계 3절과 다름).

**확인한 방법**
- `ShadowBossServiceTest` 19개로 다시 씀(통 분배 · 상한 · 60 묶음 · 타이밍 · 토큰 · 패시브 · 처치 · 연속 · 삭제 · 1차 행 · 휴식 · 정산 · 스케줄러 · API · 이메일 없음), 백엔드 전체 101개 통과(local 프로필). `verify.sh --quick` 통과(화면 변경 없음).
- 8081 에 이 브랜치 백엔드를 띄워 시험 계정으로 운동 · 러닝 저장 → 충전 → enter → strike(치명타 · 보너스 · 분배) → 빈 통 400 → 세션 삭제 재계산 → 401 → 탈퇴까지 실제 호출. 계정 · 행 정리.

**아직 못 한 것**
- Postgres 17 에서 `@ColumnDefault` 칸 추가 미확인 — 배포 전 Railway 스냅샷 + 첫 기동 로그 확인(안 되면 migration SQL).
- PR B(던전 화면) · PR C(입구 · 충전 연출 · 홈 한 줄). 그동안 저장 결과의 1차 전투 장면은 안 뜬다(응답 칸 이름이 바뀜).
---
---

## 2026-10-20 · 인바디 "판정 장면" — 상담 결과 맨 위에 원판이 쾅 떨어지고 도장이 찍힌다

**불편** (사용자 요청)
- 인바디 상담 결과가 영문 라벨 카드("Beginner Friendly Summary" · "Priority Ladder" …)가 세로로 쌓이는 보고서라, 인바디 점수 · 골격근 · 체지방률처럼 극적인 숫자가 글자 더미에 묻혔다. 더 게임 같고 두근거리게 바꾸고 싶다는 요청.
- 의견을 먼저 나눠 "전체를 화려하게"가 아니라 **세 장면(스캔 · 판정 · 현재 vs 목표 바벨)에만 효과**를 주기로 했고, 그중 판정 장면 하나를 먼저 만들어 톤을 보기로 했다.

**원인(근거)**
- `pages/InbodyConsult.tsx` 2,256줄 한 파일. 결과 머리(780~840줄)는 신뢰도 배지 + 요약 카드로, 숫자가 쾅 찍히는 순간이 없다. 분석 대기도 원판 로딩만.
- 효과 부품은 이미 있다: 그림자 전투(`components/boss/BossFight.tsx`)의 `dg-slam` · `dg-stamp` · `dg-quake` · `dg-plate-in`, 초크 가루(`lib/chalkBurst`), `useCountUp`. 새 CSS 없이 같은 문법으로 만들 수 있었다.

**고친 방법**
- `lib/inbodyVerdict.ts` — 판정 계산(순수 함수). 핵심 4칸(골격근량 · 체지방률 · BMI · 내장지방)을 **좋음 · 보통 · 다음 목표**로(기준값은 InbodyConsult 의 개인 기준 해석 `get*Threshold` 와 같게 성별 · 나이 · 키 보정), 인바디 점수(없으면 네 칸 합)로 **"오늘 올린 원판"** 5 · 10 · 15 · 20 · 25kg = 출발선 · 기본기 · 탄탄 · 단단 · 강철. 낮은 쪽도 "패배"가 아니라 출발선. `reviewRequired` · 신뢰도 60% 미만 · 숫자 없음이면 **판정 보류**(원판 안 떨어뜨림).
- `components/inbody/InbodyVerdict.tsx` — 장면. 네 칸이 원판처럼 하나씩 철컥 끼워지며 숫자가 굴러 올라가고(칸마다 520ms, 살짝 흔들림, 상태 칩 도장), 내 캐릭터가 칸마다 힘을 준다 → 가운데 원판(SVG)이 쾅 떨어지고 초크가 튀며 이름 도장 → 한 줄 총평. 보류면 "판정 보류" 카드가 조용히 올라오고 "숫자 확인하기" 버튼. 건너뛰기 항상 표시, `prefers-reduced-motion` 은 마지막 상태. 전체 ≈3초.
- `pages/DevInbody.tsx` + `App.tsx` 라우트 `/dev/inbody`(DEV 에서만) — 가짜 결과 6종(탄탄 · 강철 · 출발선 · 점수 없음 · 보류 2종). 톤을 여기서 먼저 확인하고(사용자 승인) 상담 화면에 붙였다.
- **상담 화면 `pages/InbodyConsult.tsx`**: 결과(`result`)가 오면 맨 위에 `InbodyVerdict` 를 끼운다. 판정 입력은 `result.metrics` · `confidence` · `reviewRequired` + 입력칸의 성별 · 나이 · 키(키가 비면 결과의 `height_cm`). 결과가 새로 올 때마다 `verdictKey` 를 올려 처음부터 재생. 내 캐릭터는 `/api/character/me` · MBTI 는 `/api/mypage/stats`(그림자 화면과 같은 방식, 못 불러와도 장면은 돈다). 보류의 "숫자 확인하기"는 "입력값 재확인" 화이트보드로 스크롤(`recheckRef`, `scroll-mt-28`). 장면에는 `data-pdf-block` 을 붙이지 않아 **PDF 에는 들어가지 않는다**(움직이는 장면이라).
- 기준값 함수(`getBodyFatThreshold` 등 4개)는 **`lib/inbodyVerdict.ts` 한 벌**로 합치고 페이지는 import 한다(페이지 쪽 37줄 삭제, 값은 동일).

**확인한 방법**
- `verify.sh`: 타입 0 오류, 새 파일 린트 0, 빌드 통과.
- `/dev/inbody` 를 데스크톱 · 375px 에서: 준비 → 칸 1·2 → 3/4(BMI 가 22.7→23.1 로 굴러감) → 4/4 → 원판 + 도장 순서로 재생됨. 보류 2종은 원판 없이 카드만. 콘솔에 React 오류 없음(`/api/auth/me` CORS 는 미리보기 포트 5175 때문, 무관).

**아직 못 한 것 / 함정**
- **실제 상담 화면(`/ai/inbody`)은 로그인 + 실제 상담 호출이 필요해 화면으로는 못 봤다.** 타입 · 빌드로만 확인. 장면 자체는 `/dev/inbody` 와 같은 컴포넌트다. 사용자가 로그인해서 한 번 돌려 보고, 결과 머리에서 장면 → 기존 카드 순서가 자연스러운지 · 보류의 "숫자 확인하기" 스크롤이 맞는지 봐야 한다.
- PDF 에 판정(원판 · 도장 마지막 상태)을 넣을지는 미정. 넣으려면 움직임 없는 정적 버전이 따로 필요하다.
- 탭이 숨겨진 채 재생되면 타이머가 한꺼번에 터져 칸 4개와 원판이 동시에 나온다(그림자 전투와 같은 성질). 마지막 상태는 맞다.
- 다음 장면(스캔 연출 · 현재 vs 목표 바벨)은 미착수. 이전 인바디 기록이 저장되지 않아 "지난번 대비" 연출은 데이터부터 필요하다.

---

## 2026-10-19 · 식단 바코드로 음식 넣기 — 포장 바코드를 찍으면 제품 이름 · 영양값 후보

**불편** (사용자 요청, 백로그 "식단: 바코드로 음식 넣기")
- 편의점 닭가슴살 · 프로틴바 · 음료처럼 포장된 음식도 이름을 쳐서 찾아야 했다. 제품 이름을 정확히 모르면 비슷한 것 중에 골라야 했다.

**원인(근거)**
- 바코드로 제품을 알아낼 자료가 없었다. 음식 검색 DB(K-FIND 32만 건)에는 바코드 칸이 없다.
- 식약처 식품안전나라 "바코드연계제품정보"(C005, 약 26만 줄)를 실제 키로 불러 보니 이름 · 회사 · 유형은 있고 영양값은 없다 → 받은 이름으로 기존 음식 검색을 돌리면 된다. 실제 바코드 9개 모두 같은 이름의 제품이 음식 DB 에 있었다(표: 세부 기록).

**고친 방법**
- **서버** `GET /api/diet/barcode/{code}`(`BarcodeService`, 저장 안 함)
  - 숫자 8~14자리만, 한 사람 하루 100번, 조회 결과는 서버 메모리에 잠깐(찾음 7일 · 없음 12시간).
  - 같은 바코드의 여러 줄 중 생산 중인 줄의 이름 → 음식 검색(이름 → 괄호 · 용량 뺀 이름 → 첫 낱말 순으로 넓힘) → 이름이 같은 것 · 같은 회사 · 제품 순으로 5개.
  - 회사 이름 정리("(주)농심" → 농심, "(주)오리온제4청주공장" → 오리온).
  - 식약처 호출은 `FoodSafetyBarcodeSource` 한 곳. 키 `FOODSAFETY_API_KEY` 가 주소에 들어가서 서버에서만 부르고 로그엔 결과 코드만. 키가 없으면 503.
- **화면**
  - 식단 "사진으로 기록" 카드 → "찍어서 기록"(사진으로 기록 + **바코드 찍기**). 음식 추가 창 "음식 이름" 옆 **바코드로 찾기**.
  - `BarcodeScanPanel`: 카메라(안드로이드 Chrome 은 내장 BarcodeDetector, 아이폰 등은 zxing 을 그때만 불러옴) + 숫자 직접 입력. 결과에서 추천을 고르면 기존 검색과 똑같이 양 · 영양소가 채워진다. 영양 정보가 없으면 "이름만 채우기"(내 음식 저장을 켜 둠), 없는 바코드는 안내 + 다시 찍기.
- 세부 기록(파일 · 흐름 · 실제 조회 표 · 함정): [docs/fixes/2026-10-19-diet-barcode.md](fixes/2026-10-19-diet-barcode.md)

**확인한 방법**
- 실제 키로 로컬 서버에서 바코드 10개 조회: 9개 제품 이름 + 영양 후보, 1개(없는 번호) "등록되지 않은 바코드".
- `BarcodeTest` 6개(같은 이름 · 같은 회사 먼저, 용량 뺀 이름으로 찾기, 없는 바코드 캐시, 형식 · 하루 한도 · 로그인, 회사 이름 정리, 키 없으면 503).
- 백엔드 전체 테스트: 89개 MySQL · Postgres 17 둘 다 통과.
- `verify.sh` 통과(타입 · 린트 늘어난 파일 없음 · 빌드). zxing 은 처음 화면 묶음에 들어가지 않고 따로 떨어진다.
- 모바일 375px 화면: 찍어서 기록 카드 → 바코드 칸(카메라를 못 쓸 때 안내) → 신라면 결과 → 추천 선택 시 "농심 신라면 120g 500kcal" 채워짐. 캡처 `docs/screenshots/diet-barcode/`.
- 처음엔 숫자 칸을 `<form>` 으로 감싸 Enter 가 바깥 음식 추가 form 을 건드려 창이 닫혔다 → form 을 없애고 Enter 를 직접 받게 고친 뒤 다시 확인.

**아직 못 한 것**
- **카메라로 실제 바코드를 읽는 것은 못 봤다**(앱 미리보기 브라우저는 카메라가 막혀 있음). 배포 후 안드로이드 · 아이폰에서 찍어 확인 필요. 특히 아이폰 zxing 인식 속도.
- 운영 서버에서 키로 조회되는지는 배포 뒤 확인.
- 기록의 출처는 MANUAL 그대로(BARCODE 로 따로 남기려면 enum 제약부터 풀어야 함).

---

## 2026-10-19 · 주간 보스 "그림자" PR 2 — 화면(전투 장면 · 홈 카드 · /shadow · /dev/boss)

**불편** (사용자: "화면까지 만들자, 역동적으로")
- PR 1 로 서버는 그림자를 공격하고 있었지만 화면이 없어 사용자는 아무것도 못 봤다(응답의 `shadow` 가 버려짐).

**원인(근거)**
- `WorkoutSession.tsx:334-` · `Running.tsx:425-` 결과 화면이 `shadow` 를 읽지 않았고, 응답 타입(`lib/workoutSession.ts` · `lib/running.ts`)에도 칸이 없었다. 홈 · 라우트에도 없음.

**고친 방법** — 세부: [docs/fixes/2026-10-19-shadow-boss-screens.md](fixes/2026-10-19-shadow-boss-screens.md)
- **전투 장면** `components/boss/BossFight.tsx`(사용자 피드백 "진짜 공격하는 느낌으로" 뒤 격투 게임 문법으로): 내 캐릭터가 움츠렸다 그림자까지 **돌진** → 닿는 순간 멈칫(히트스톱) + 타격 자국 + 그림자 색 반전 · 넉백 + 무대 흔들림 + 체력 바 즉시 깎임(초크 잔상이 뒤따름) + "+조각" 숫자 → 힘이 클수록 2~3연타, 마지막 타는 세게 → 합계 "+N" 이 쾅 찍힘 · 치명타(초크 가루 + 큰 흔들림 + 도장) · 처치(4단계 무너짐 → 원판 조각 10개 + "DOWN" 도장 → 전리품 카드 → 알통). 건너뛰기 상시. 상한 · 이미 쓰러짐 · 보상 없음 문구.
- **그림자** `components/boss/ShadowSprite.tsx`: 내 픽셀 리프터를 어두운 색 + 빨간 눈으로(새 그림 0장). `pixelAvatar.ts` 에 `eyeColor` 선택 칸(기본 그대로). 옆모습 동작은 svg 를 뒤집어 마주 본다.
- **체력 바** `components/boss/HpBar.tsx`(고무 매트 홈, 빨강은 바로 깎이고 초크 잔상이 0.5초 뒤따름, 눈금, 숫자 트윈) · CSS 15개(`.dg-dash` `.dg-hit` `.dg-hit-hard` `.dg-impact` `.dg-float` `.dg-slam` `.dg-stamp` `.dg-quake(-hard)` `.dg-collapse` `.dg-shard` `.dg-hp-ghost` …).
- **결과 화면**: 운동 · 러닝 결과 맨 위에 전투 장면(운동은 첫 종목 동작 + 원판, 러닝은 달리기). 응답 타입에 `shadow`.
- **홈**: 주간 목표 화이트보드 카드 안에 한 줄 "그림자 ████░░ 228 남음 →"(`ShadowHomeRow`, 새 카드 없음) → `/shadow`.
- **그림자 화면** `/shadow`(`pages/ShadowBoss.tsx`): 마지막 공격 다시 보기 · 이번 주 공격 목록 · 최근 8주 원판 줄 · 규칙 한 문단. 휴식 주 · 빈 상태 따로.
- **개발 확인** `/dev/boss`(`pages/DevBoss.tsx`): 가짜 공격 6종.
- 서버 `ShadowHitResponse` 에 `hp` · `hitOn` 두 칸(바 길이 · 요일에 필요).

**확인한 방법**
- `tsc` 0 오류, `verify.sh` 통과. `ShadowBossServiceTest` 12개 통과(응답 칸 추가 뒤).
- `/dev/boss` 6종 데스크톱 · 375px(`docs/screenshots/2026-10-19-shadow-dev-boss-*.jpg`), 처치 장면을 0.6초 간격으로 찍어 순서 확인.
- 시험용 로컬 계정으로 로그인해 홈 한 줄("100 남음" → 처치 뒤 "처치! 오버킬 36%") · `/shadow` 빈 상태 · 공격 2번 · 8주 전적 · 375px(`docs/screenshots/2026-10-19-shadow-page-*.jpg`, `…-home-row.jpg`). 계정 · 행은 SQL 로 지움.

**아직 못 한 것**
- 운동 · 러닝 결과 화면 자체는 실제 세션 흐름(시작 → 세트 → 끝내기)을 돌리지 않았다 — `/dev/boss` 와 삽입 위치로만 확인. 사용자가 세션 한 번 저장해 보면 된다.
- 돌진 · 연타로 바꾼 뒤의 장면은 앱 창이 화면에 없어 미리보기가 그림을 새로 그리지 않았다 — 타이머를 손으로 돌려 접촉 순간의 계산된 스타일(돌진 226px · 넉백 14px · 반전 · 타격 자국 · 잔상)로만 확인했고 **눈으로는 못 봤다**. `/dev/boss` 에서 직접 보고 세기를 정해 주면 된다.
- PR 3 처치 공유 카드는 2차 던전 안으로 옮김. **2차 "그림자 던전" 설계** [docs/design/shadow-dungeon.md](design/shadow-dungeon.md) — 저장은 공격이 아니라 "힘 모으기", 전체 화면 던전에서 종목별 기술 5개 · 타이밍 · 패시브로 쏜다(조이스틱 실시간 조작은 안 함). PR A 백엔드 · B 화면 · C 입구, 1차 머지 뒤 main 기준.

---

## 2026-10-19 · 주간 보스 "그림자" PR 1 — 백엔드(표 · 규칙 · API · 저장 응답 · 칭호 · 탈퇴)

**불편** (사용자와 정한 방향, [설계](design/shadow-boss.md))
- 캐릭터 레벨 · 티어 · 칭호가 쌓여도 쓰이는 곳이 "보여 주는 데"뿐이라 성장이 곧 결말이었다. 성장 → 더 센 상대 → 보상의 고리가 없었다.

**원인(근거)**
- 점수는 `CharacterGrowthService.applyAttendance` 로만 오르고(`CharacterGrowthService.java:23`), 레벨을 읽어 무언가를 바꾸는 코드가 없었다(랭킹 · 카드 · 광장 표시만).
- 운동 세션(`WorkoutSessionService.save`) · 러닝(`RunService.save`)은 PR · 기록 갱신까지 판정해 두고 거기서 끝났다.

**고친 방법** — 세부: [docs/fixes/2026-10-19-shadow-boss-backend.md](fixes/2026-10-19-shadow-boss-backend.md)
- **표 2개** `shadow_weeks`(한 사람의 한 주: hp · damage · hits · crits · killed_at · rewarded · level_at_start · rest) · `shadow_hits`(공격 한 번: source SESSION|RUN 문자열 · source_id · hit_on · raw · damage · crit · hp_after). `ddl-auto` 로 생김, 이전 SQL 없음. 설계 표에 `hit_on`(공격한 날, KST) 한 칸을 더했다 — 하루 상한을 `created_at`(서버 시계)으로 세면 고정 시계 테스트 · 시간대 경계에서 틀린다.
- **규칙** `ShadowRules`(상수 · 순수 함수): 힘 = 볼륨 ÷ 100(맨몸 세트는 횟수 × 20kg 더함) · 러닝 거리 ÷ 100, 하루 상한 300, 힘 1 미만은 공격 아님, 체력 = max(100, round(최근 4주 힘 > 0 인 주 평균 × 1.05)), 치명타(PR · 기록 갱신, 세션당 한 번) × (1.5 + 레벨 × 0.01). 8절 결정은 기본값(이름 그림자 · 20kg/회 · 상한 300 · 상자 1개).
- **서비스** `ShadowBossService`: `status` · `history` · `onSession` · `onRun` · `onDeleted`. 주 경계는 `WeeklyGoalService.weekStart`(public static 으로 열었다), 시간은 `Clock`. 휴식 주(`WeeklyGoalWeek.rest`)는 힘은 쌓이되 처치 안 됨 · 연속 안 끊김. 처치 보상은 한 주 한 번: 점수 +10(`applyAttendance`) · 상자 1(`CollectionService.grantBox`, 출처 SHADOW) · 칭호 "그림자를 넘은 자"(RARE, 업적 SHADOW_1) · "그림자 사냥꾼"(EPIC, 4주 연속 SHADOW_STREAK_4). 세션 · 러닝을 지우면 공격을 지우고 합계를 다시 더하되 `killed_at` 은 둔다.
- **API** `GET /api/shadow`(이번 주 상태 · 공격 목록 · 연속 · 지난주) · `GET /api/shadow/history?weeks=8`, `POST /api/workouts` · `/api/runs` 응답에 `shadow: Hit | null`. (PR 2 에서 `Hit` 에 `hp` · `hitOn` 추가) `SecurityConfig` 인증 경로. 응답에 이메일 · 사용자 번호 없음.
- **탈퇴** `AccountDeletionService` 에 두 표 삭제, `AccountSafetyTest` 확인.

**확인한 방법**
- 새 `ShadowBossServiceTest` 12개(7절 "PR 1 테스트" 전부: HP 100 · 420, 힘 60 · 5, 상한 150+150+0, Lv20 ×1.7, PR 3개도 치명타 한 번, 처치 보상 1회 · 오버킬, 삭제 재계산 · killed_at 유지, 휴식 주 · 연속, 4주 연속 칭호, API 모양 · 이메일 없음 · 로그인 필요). 백엔드 전체 95개 통과(로컬 MySQL, `test` 프로필 — 작업 폴더가 git worktree 라 gitignore 된 `application-local.properties` 가 없어 같은 DB 를 가리키는 `test` 로 돌렸다).
- `verify.sh`: 통과(타입 검사 0 오류 · 바뀐 TS 파일 없음 · 빌드 통과). 화면 코드는 바꾸지 않았다.
- 로컬 서버(`local` 프로필, MySQL): 미리보기 서버로 띄우고 시험용 계정(가입 → 확인 뒤 SQL 로 계정 · 관련 행 삭제)으로 실제 호출 — `GET /api/shadow` 첫 호출 `hp 100 · remaining 100 · hits []`(이번 주 2026-10-19~25), `POST /api/workouts`(스쿼트 100×5 ×3 + 턱걸이 8회 ×2) 응답 `shadow { raw 18, crit true(첫 PR), damage 27, hpBefore 100, hpAfter 73 }`, 다시 `GET /api/shadow` → `damage 27 · hits 1`, `/history?weeks=8` 1주, 로그인 없이 401, `DELETE /api/workouts/{id}` 뒤 `damage 0 · hits []`. MySQL 에 `shadow_weeks`(UNIQUE user_id+week_start) · `shadow_hits`(INDEX source+source_id) 가 `ddl-auto` 로 생겼다.

**아직 못 한 것**
- 화면은 PR 2(전투 장면 · 홈 카드 · `/dev/boss`) · PR 3(`/shadow` · 공유 카드). 지금은 응답의 `shadow` 를 화면이 쓰지 않는다(무시됨).
- Postgres 17 에서는 돌리지 못했다(이 PC 에 임시 Postgres 없음) — 새 표는 enum · 제약 없는 평범한 칸이라 `ddl-auto` 로 생기지만 배포 뒤 첫 `GET /api/shadow` 응답은 확인해야 한다.
- 2차: 일요일 푸시 · 꾸미기 `SHADOW_KILLS` · 홈 지도 NPC.

---

## 2026-10-17 · 모임 방 라운지 꾸미기 — 모임장이 고르는 광장 모습 5가지 + 건물 간판에 모임 이름

**불편** (사용자 요청, 득근 광장 PR #49 의 남은 일)
- 모임 방(gym:{id}) 라운지도 광장과 똑같은 그림이라, 우리 모임 방이라는 느낌이 없었다.

**원인(근거)**
- `plaza.ts` 의 `paintPlaza` 가 한 가지 색만 그렸다. 모임에는 이미 `WorkoutCrew.mapTheme` 칸(새 모임은 "GYM")이 있었지만 설정할 길도, 쓰는 곳도 없었다.

**고친 방법**
- **광장 모습 5가지**(`plaza.ts` `PLAZA_THEMES`, 배치 · 걷는 길 · 장소는 같고 바닥 · 둘레 · 장식만 다름)
  - 기본 광장(PLAZA) · 실내 체육관(GYM: 메이플 마루 · 고무 매트 · 벽) · 트랙 광장(TRACK: 분수 둘레 빨간 트랙)
  - 밤 광장(NIGHT: 어두운 바닥 · 밝은 창 · 가로등 6개) · 벚꽃 광장(BLOSSOM: 분홍 나무 · 꽃잎)
  - 모르는 값 · 빈 값은 기본 광장. 예전에 만든 모임(값 "GYM")은 실내 체육관으로 보인다.
- **모임 방에서**(`Lounge.tsx`): 서버가 "모임 방에 들어왔다"고 답하면 그 모임의 모습을 쓰고, 건물 간판(문 위)에 모임 이름을 건다. 게시판 카드는 "모임 페이지"(`/g/:slug`)로 간다. 광장은 늘 기본 광장.
- **모임 설정**(`GymPage.tsx`, 모임장만, 라운지 기능이 켜진 모임): "라운지 모습" — 다섯 칸 미리보기(`PlazaThemePicker`, 분수 둘레를 잘라 그림)에서 고르고 설정 저장.
- **서버**: `GymUpdateRequest.mapTheme`(PLAZA · GYM · TRACK · NIGHT · BLOSSOM 만, 아니면 400), `GymService.update` 에서 저장. 권한은 기존 모임 설정과 같다(모임장만).
- 개발용 시안 `/dev/lounge?theme=NIGHT&title=모임이름`.

**확인한 방법**
- 백엔드 테스트 83개 Postgres 17 통과(`GymControllerTest`: 새 모임 GYM, 모임장 NIGHT 저장 · 이름 그대로, 모르는 값 400, 운영진 403).
- `verify.sh` 통과.
- 다섯 모습 그림: 앱 창이 화면에 없어 스크린샷 대신 페이지 안에서 미리보기 함수로 그려 받은 그림(분수 둘레)을 사용자에게 보냄.

**아직 못 한 것**
- ~~로컬 MySQL 이 꺼져 있어 MySQL 쪽 테스트는 못 돌렸다.~~ → 머지 뒤 사용자가 MySQL 을 켜서 MySQL 에서도 83개 통과(2026-10-19 확인).
- 모임 방에 실제로 들어가 간판 · 모습을 보는 것, 모임 설정 화면의 미리보기 칸은 화면으로 보지 못했다(앱 창이 열려 있지 않음) — 배포 후 사용자 확인.

---

## 2026-10-17 · 득근 광장으로 바꾼 뒤 남은 예전 라운지 코드 정리

**불편**
- 라운지를 "득근 광장"으로 바꾸면서(PR #49) 예전 옆 보기 라운지에서만 쓰던 코드가 남았다. 특히 `styles/lounge.css`(1,934줄)는 `index.css` 가 모든 화면에 불러와 쓸데없이 무거웠다.

**원인(근거)**
- `styles/lounge.css`: 클래스 151개 중 어느 화면에서도 쓰는 것이 없었다(`.on` 은 다른 파일의 이름과 겹칠 뿐). 키프레임 10개도 다른 곳에서 안 씀(스크립트로 전부 찾아봄).
- `components/PlayerAvatar.tsx`: 예전 라운지만 불러 썼다(지금 0곳).
- 실시간 서버: 새 화면이 안 보내는 신호를 받는 코드가 남아 있었다 — 입력 중 표시(`chat:typing`) · 스티커(`social:sticker`) · 근처 보이스(`voice:listen` · `voice:chunk`) · 따라가기 · 순간이동(`party:*`).

**고친 방법**
- 삭제: `frontend/src/styles/lounge.css`(+ `index.css` 의 불러오기 한 줄), `frontend/src/components/PlayerAvatar.tsx`.
- 실시간 서버
  - `server.ts`: 위 신호 처리 · 보이스 상수 · 스티커 목록 · 대상 고르기 도우미를 지웠다.
  - `rateLimit.ts`: typing · party · voice · voiceListen 한도를 지웠다.
  - `rooms.ts`: 이제 안 쓰는 `sameRoom` 을 지웠다.
  - `types.ts`: `TypingPayload` 를 지웠다.
  - `ping:check` 는 부하 측정 도구(`bench/lounge-ramp.mjs`)가 써서 남겼다.

**확인한 방법**
- `verify.sh` 통과, 실시간 서버 `npm run build` 통과.
- `npm run check:rooms`(개발 모드 임시 서버 4011): 방 나누기 9개 모두 통과(입장 · 명단 · 채팅 · 이모트 · 나가기).
- 브라우저 375px: `/dev/lounge` 광장 · 홈 화면이 CSS 를 지운 뒤에도 그대로.

**아직 못 한 것**
- 로컬 MySQL 이 꺼져 있어 로그인한 실제 `/lounge` 연결은 이번에 다시 보지 않았다(서버 쪽은 방 나누기 검사로 확인).

---

## 2026-10-16 · 라운지를 위에서 보는 "득근 광장"으로 — 누르면 걸어가기, 세로 화면, 실시간 연결

**불편** (사용자 요청)
- 라운지가 옆에서 보는 점프 게임(중력 · 점프 · 사다리 · 방향키, 휴대폰은 가로 화면 안내)이라 움직이기 어려웠다. "홈 지도처럼 누르면 걸어가는 느낌으로, 디자인도 예쁘게."

**원인(근거)**
- `pages/Lounge.tsx`(약 3,600줄)가 옆 보기 발판 물리로 이동했다(`MOVEMENT_PRESETS`, 사다리 · 한쪽 발판, 가로 화면 잠금).

**고친 방법**
- **광장 엔진** `components/lounge/plaza.ts`
  - 28×40칸 픽셀 광장: 득근 헬스장 건물 · 게시판 · 랭킹 단상(1 · 2 · 3) · 단백질 자판기 · 원판 분수 · 벤치 · 철봉 · 평행봉 · 잔디 · 나무 · 꽃밭 · 남쪽 입구.
  - 누르면 길찾기로 걸어감(PC 는 방향키). 카메라가 나를 따라감(가로 17칸).
  - 다른 사람은 받은 위치로 걸어가듯 따라감. 사람 그림은 홈 지도와 같은 10×16 리프터(`engine.ts` 의 `drawChar` · `palOf` 를 내보냄, MBTI 색 · 장착 민소매 색).
  - 이름표(닉네임 · 레벨, 나는 노랑) · 말풍선(채팅 4.5초) · 이모트(노랑 2.5초) · 누른 자리 표시. 입구 네 칸 중 한 곳에서 시작(겹쳐 서지 않게).
- **광장 화면** `components/lounge/PlazaView.tsx`(세로 그대로): 방 이름 · 인원 · 연결 상태 / 지도 / 대화 3줄("대화 더 보기"로 펼치면 남의 말 "신고") · 이모트 4개 · 입력.
  - 장소에 서면 안내 카드: 랭킹 단상 → 랭킹, 게시판 → 이벤트, 자판기 → 공동구매, 분수, 운동기구 → "철봉 매달리기" + 예전 "지금 운동 중"(`LiveZone`).
  - 사람을 누르면 이름표 카드(레벨 · 칭호) → 응원 보내기 · 대화 숨기기.
- **라운지 화면** `pages/Lounge.tsx` 다시 만듦(약 3,600줄 → 300줄): 입장권 · 방(광장 / 모임 방 고르기) · 명단 · 100ms 위치 묶음 · 채팅 · 이모트 · 채팅 신고(문의로 접수) · 대화 숨기기(예전 저장 키 그대로). 다시 붙으면 있던 자리를 알려 준다.
  - 뺀 것: 옆 보기 물리 · 가로 화면 안내 · 미니맵 · 확대 · 이동 감도 · 보이스 · 스티커 · 따라가기 · 순간이동 · 입력 중 표시.
- **실시간 서버**(`realtime/`)
  - 지도 크기 2000×1200 → 광장 448×640, 새로 들어온 사람은 남쪽 입구에 세운다(`rooms.ts`).
  - `chat:message` 에 `fromSocketId` 를 넣어 말풍선을 그 사람 머리 위에(`server.ts`). 기존 필드는 그대로.
  - `bench/lounge-ramp.mjs` 지도 크기도 맞춤.
- 개발 서버 전용 시안 `/dev/lounge`(`pages/DevLounge.tsx`, `?at=칸,줄`): 가짜 사람들이 걷고 말한다.
- 안 쓰게 된 예전 출석 카드 파일 삭제(사용자 허락): `utils/attendanceShareCard.ts`, `styles/attendanceShare.css`.

**확인한 방법**
- `verify.sh` 통과(바뀐 파일 린트 `Lounge.tsx` 9 → 0). 실시간 서버 `npm run build` 통과.
- `npm run check:rooms`(개발 모드 임시 서버 4011): 방 나누기 9개 모두 통과.
- 브라우저 375px, 로컬 실시간 서버 + 시험 계정 둘(탭 두 개, 개발 손님 입장)
  - 둘 다 "득근 광장 · 2명 · 연결됨".
  - B 가 보낸 "분수 앞에서 만나요!"가 A 화면에서 B 머리 위 말풍선 · 대화창에 보임.
  - A 가 걸어간 자리를 B 화면에서 같은 자리로 봄.
  - 시험 계정 B 는 확인 뒤 지웠다.
- 시안 캡처(입구 · 랭킹 단상 카드 · 운동기구 카드)는 사용자에게 보냄.

**아직 못 한 것**
- 실제 휴대폰 · 운영 실시간 서버(배포 후 사용자 확인).
- 로컬에서는 입장권 쿠키가 없어 개발 손님으로 확인했다(운영은 입장권 이름 · 레벨 · 칭호를 쓴다).
- 모임 방(gym:{id})은 같은 화면 · 같은 광장 그림을 쓴다(모임마다 다른 장식은 다음에).
- 이름표가 바로 옆 칸끼리 조금 겹칠 수 있다.

---


## 2026-10-16 · 출석 공유 카드를 러닝 카드와 같은 사진 카드로 — 워터마크 하나(왼쪽 위), 꾸밈 상자 · 스티커 · 캐릭터 · 장식 없음

**불편** (사용자 요청)
- 출석 공유 이미지에 "ATTENDANCE · 오늘 출석 완료!" 상자, 아래 장식, 스티커 · 캐릭터가 들어가 지저분했다. "워터마크 하나만, 나이키 러닝 앱처럼 더 깔끔하게. 워터마크는 왼쪽 위."

**원인(근거)**
- `AttendanceShareView.tsx`(약 2,070줄)가 테마 팩 · 스티커 · 캐릭터 포즈 · 장식 · 글꼴 · 필터를 DOM 으로 꾸미고 html2canvas 로 캡처했다. 대체 렌더러(`utils/attendanceShareCard.ts`)까지 두 벌이었다.

**고친 방법**
- **공유 카드 공용화**: 러닝 카드의 그리기를 `lib/photoCard.ts`(사진 · 워터마크 · 윗줄 · 한마디 · 큰 숫자 · 작은 숫자 줄 · 코스)로, 편집 화면을 `components/share/PhotoShareEditor.tsx`(전체 화면 · 화면 안 두 모양)로 옮겼다. 러닝은 내용만 정한다(`lib/runShareCard.ts`, `RunShareEditor`).
- **출석 공유 화면 다시 만듦**(약 280줄)
  - 출석 사진(첫 이미지)을 내려받아 카드 바탕에 깐다. 다른 사진은 찍기 · 앨범.
  - 보일 것: 연속 출석(큰 숫자 "N 일 연속 출석") · 운동(웨이트 · 유산소 + 강도) · 날짜("2026.03.31 출석") · 한마디(공유 한마디나 메모, 두 줄까지).
  - 크기 · 숫자 위치 · 글자색 · 어둡게는 러닝과 같다.
  - 공유하기(파일 공유 안 되면 링크 공유, 공유 창이 없으면 저장 + 링크 복사) · 이미지 저장.
  - 오늘의 메모, 응원하기 · 링크 복사 · 홈으로 · 신고하기는 그대로.
  - 출석 화면에서 `?auto=share` 면 공유 버튼을 눈에 띄게, `?auto=save` 면 준비되는 대로 한 번 저장(예전 동작 유지).
- 카드 숫자 줄은 값이 길면(웨이트 · 유산소 · 스트레칭) 다음 칸을 그만큼 민다.
- CLAUDE.md 함정: html2canvas · `cqw` 항목을 "공유 카드는 캔버스로 직접" 항목으로 바꿨다.

**확인한 방법**
- `verify.sh` 통과(바뀐 파일 린트 문제 2 → 0).
- 브라우저(375px, 로컬 공유 출석 하나): 출석 사진을 내려받아 카드에 깔리고 공유하기가 켜짐(캔버스 막힘 없음). 사진을 테스트용 헬스장 그림으로 바꿔 "2026.03.31 출석 · 3 일 연속 출석" 카드, 아래 버튼 줄 확인. 운동 · 한마디가 없는 출석이라 두 칩은 꺼져 있음.
- 러닝 공유 카드(공용 부품으로 옮긴 뒤): 로컬 시험 러닝 5.21km → "공유 카드" → 1080×1920 캔버스, 거리 · 페이스 · 시간 · 코스 · 날짜, 공유하기 켜짐(시험 러닝은 지웠다).

**아직 못 한 것**
- 실제 휴대폰 공유 시트 · 카메라.
- 안 쓰게 된 `utils/attendanceShareCard.ts` · `styles/attendanceShare.css` 삭제는 사용자 확인 후(남은 문제 표).

---

## 2026-10-16 · 러닝 끝나면 사진으로 공유 — 나이키 런클럽처럼 사진 + 거리 · 페이스 · 시간 · 코스, 워터마크는 왼쪽 위 하나

**불편** (사용자 요청)
- 러닝을 끝내도 공유할 방법이 없었다. 사진 위에 몇 km를 몇 분 페이스로 뛰었는지, 코스를 넣어 올리고 싶다.
- 지금 공유 이미지(출석 카드)는 "ATTENDANCE · 오늘 출석 완료!" 상자와 아래 장식이 많다 → 워터마크 하나만, 더 깔끔하게(출석 카드는 다음 PR).

**원인(근거)**
- `Running.tsx` 결과 화면 · 러닝 목록에 공유 기능이 없었다. 코스는 이 기기에만 저장돼 있어(`loadRoute`) 카드에 바로 쓸 수 있다.

**고친 방법**
- **공유 카드 만들기**(`components/running/RunShareEditor.tsx`, 전체 화면)
  - 러닝 결과 화면 "사진으로 공유하기", 러닝 목록을 펼치면 "공유 카드".
  - 사진 찍기 · 앨범에서 고르기 → 미리보기를 끌어 사진 위치 맞추기. 사진이 없으면 단색 바탕.
  - 꾸미기: 보일 것(거리 · 페이스 · 시간 · 코스 · 날짜), 크기(스토리 1080×1920 · 게시물 1080×1350), 숫자 위치(위 · 아래), 글자색(흰색 · 검정), 사진 어둡게 · 밝게.
  - 워터마크는 왼쪽 위 작은 "원판 로고 + 득근득근" 하나뿐.
  - 공유하기(Web Share, 파일 공유가 안 되면 이미지 저장) · 이미지 저장.
- **그리기**(`lib/runShareCard.ts`): html2canvas 없이 캔버스에 직접 그린다. 글꼴(Big Shoulders · Black Han Sans · IBM Plex)을 먼저 받아 둔다.
  - 코스는 숫자와 겹치지 않는 남은 칸 가운데, 스토리 520 · 게시물 400 크기까지. 출발 초록 · 도착 빨강 점.
  - 사진 위 흰 글자는 옅은 그림자.
- 공유 파일은 바뀔 때마다 미리 만들어 둔다 — `navigator.share` 는 누른 직후에만 열린다(CLAUDE.md 함정).

**확인한 방법**
- `verify.sh` 통과.
- 브라우저(375px, 로컬 시험 계정에 GPS 러닝 5.21km · 28:51 + 가짜 코스를 넣고, 사진은 캔버스로 그린 트랙 그림)
  - 스토리 + 사진: 왼쪽 위 워터마크, 가운데 코스, 아래 "5.21 킬로미터 · 5'32" 평균 페이스 · 28:51 시간".
  - 게시물 + 숫자 위, 사진 없음(단색) 모두 겹치지 않음. 공유하기 · 이미지 저장 버튼이 파일 준비 후 켜짐.
  - 시험 러닝 · 코스는 지웠다.

**아직 못 한 것**
- 실제 휴대폰에서 공유 시트(인스타 스토리 등)로 보내기 · 카메라로 찍기.
- 러닝을 실제로 끝낸 직후의 결과 화면 버튼은 코드로만 확인(같은 편집 화면을 연다).

---

## 2026-10-15 · "운동 시작"에서 헬스 · 러닝 · 내 운동(필라테스 · 수영 등)을 고른다 — 내 운동은 시간 + 메모만

**불편** (사용자 요청)
- "운동 시작"을 누르면 바로 헬스 세션으로 갔다. 러닝은 운동 기록 화면 안에서 따로 찾아 들어가야 했다.
- 필라테스 · 수영처럼 세트 · 무게가 없는 운동은 기록할 곳이 없었다.

**원인(근거)**
- 홈 바로 가기 "운동 시작"이 `/workout/session` 으로 바로 갔다(`GymMap.tsx` `DOCK`).
- 기록할 수 있는 운동은 헬스(`WorkoutSession` · `LiftEntry`, 종목 · 세트 · 무게)와 러닝(`RunSession`)뿐이었다.
  - "나만의 종목"(`CustomExercise`)은 헬스 종목(세트 · 무게)용이라 시간만 적을 수 없다.

**고친 방법**
- **운동 고르기 화면 `/workout/start`**(홈 바로 가기 "운동 시작"이 여기로 온다)
  - 헬스 · 러닝 큰 칸 + 내 운동 칸들 + "+ 운동 추가".
  - 진행 중인 것이 있으면 "진행 중 · N분 째 · 이어서 하기".
- **+ 운동 추가**: 이름(20자) + 출석에 남을 종류(유산소 · 스트레칭 · 근력). 예시 칩(필라테스 · 수영 · 요가 · 클라이밍 · 자전거 · 복싱). "편집"으로 뺄 수 있다(지난 기록은 남음).
- **내 운동 화면 `/activity/:id`**: 시간 + 메모만.
  - "시작" → 시간을 잰다(이 기기에 저장 — 나갔다 와도 이어짐). "끝내기" → 메모 · 출석 체크 → 저장.
  - "이미 했어요 · 시간 직접 적기": 30분 · 45분 · 1시간 · 1시간 30분 또는 분 숫자.
  - 끝내기를 잊어 12시간을 넘기면 실제 시간을 고르게 한다(헬스 세션과 같은 방식). 끝내기 창에 "기록하지 않고 그만두기".
- **운동 기록 화면**에 "내 운동 이번 달 N번" 목록(날짜 · 이름 · 메모 · 시간, 지우기).
- **서버**
  - 새 표 `custom_activities`(이름 · 종류 · 지움) · `activity_logs`(날짜 · 시작 시각 · 시간 · 메모). Hibernate 가 만든다(새 표라 이전 SQL 없음).
  - `/api/activities` — 종류 12개까지, 같은 이름 409. 기록은 1분 ~ 12시간, 끝난 시각은 지금 ~ 하루 전, 하루 10번. 출석은 아직 안 했을 때만, 메모 "수영 45분", 종류는 근력=weight · 유산소=cardio · 스트레칭=stretch.
  - 탈퇴하면 둘 다 지운다(`AccountDeletionService`, `AccountSafetyTest` 에 확인 추가).

**확인한 방법**
- 백엔드 테스트 83개가 MySQL · Postgres 17 모두 통과했다.
  - 새 `ActivityTest`: 추가 · 목록 · 같은 이름 409 · 빈 이름 · 21자 · 모르는 종류 400 · 남의 것 404 · 지운 이름 다시 추가.
  - 기록: 45분 → 시작 11:15, 출석 메모 "수영 45분", 출석은 한 번만. 30초 · 12시간 넘음 · 미래 · 이틀 전은 400. 어제 저녁 끝난 시각이면 어제 날짜. 지운 운동 · 남의 운동 404.
  - `AccountSafetyTest`: 탈퇴하면 둘 다 0.
- `verify.sh` 통과.
- 브라우저(375px, 로컬 시험 계정)
  - 고르기(헬스 · 러닝 · 내 운동 · + 운동 추가) → 추가 창(예시 "필라테스" → 종류 스트레칭 자동) → 필라테스 · 수영 칸.
  - 필라테스 "시작" → 50:19 시간 재기 → 끝내기(운동 시간 51분 · 메모) → "수고했어요! 51분 · 오늘 출석도 체크했어요 · 경험치 +7".
  - 운동 기록 화면에 "내 운동 이번 달 1번 · 10/15 · 필라테스 · 51분".
  - 시험 기록 · 출석은 확인 뒤 지웠다.

**아직 못 한 것**
- 실제 휴대폰.
- 내 운동은 캐릭터 성장 점수(활동 점수)를 주지 않는다. 출석 경험치만.

---

## 2026-10-13 · 처음 온 사람 점검 나머지 — 메뉴 정리, 체험 창 반쯤 가림, 첫 꾸미기 물품 안내

**불편** (점검 #4 · #6 · #7, [docs/fixes/2026-10-13-first-run-ux.md](fixes/2026-10-13-first-run-ux.md))
- #4 메뉴가 22개로 길고, 매일 쓰는 식단이 아래쪽에 있었다. 동아리 소개 · 갤러리 같은 것도 같은 무게로 늘어서 있었다.
- #6 "이걸로 둘러보기"를 누르면 만들기 창이 닫히며 화면이 밀려, 열린 "출석 체험" 창이 반쯤 가려졌다.
- #7 꾸미기 물품을 얻어도 "꾸미기" 버튼의 "새 N" 표시뿐이라, 어디서 놓는지 몰랐다.

**원인(근거)**
- #4 `Header.tsx` `navGroups` 가 기능이 생긴 순서대로 묶여 있었다.
- #6 `createGuest` 가 만들기 창을 닫고 바로 걸어가기만 했다. 창이 사라진 만큼 문서 높이가 줄어 스크롤 위치가 지도 아래쪽으로 갔다(점검 때 화면).
- #7 안내하는 코드가 없었다.

**고친 방법**
- #4 메뉴 묶음
  - 오늘 운동(출석 · 식단 · 운동 기록 · 러닝)
  - 라운지(라운지 · 도감 · 랭킹)
  - 커뮤니티(자랑방 · 운동 모임 · 모임 찾기 · 친구 · 공동구매 · 리뷰)
  - AI
  - **동아리 · 소식**(이벤트 · 반 추천 · 소개 · 운영진 · 멤버 · 갤러리)
  - 내 정보
  - 휴대폰 메뉴에서는 "동아리 · 소식"을 접어 두고(지금 보는 화면이 그 안이면 펼침) "펼치기 / 접기"로 연다. 데스크톱 위 메뉴는 묶음 이름만 바뀐다.
- #6 지도 맞추기를 `revealMap` 하나로 모았다. 지도 아래쪽(장소 창이 뜨는 곳)이 헤더 · 휴대폰 고정 바로 가기에 가리지 않게 스크롤한다. "이걸로 둘러보기" 뒤와 바로 가기 누를 때 쓴다.
- #7 로그인한 사람이 조건 있는 꾸미기 물품을 처음 갖고 있으면, 홈에서 한 번만 알려 준다.
  - 관장님 말풍선 "OO 받았네요! 아래 꾸미기로 놓아 봐요." + 알림 "새 꾸미기 물품 · OO. 지도 아래 '꾸미기'를 눌러 놓아 보세요."
  - 이 기기에서 한 번만(`dg.decor.tipShown`).

**확인한 방법**
- `verify.sh` 통과.
- 브라우저 375px
  - 메뉴: 위에서부터 출석 체크 · 식단 기록 · 운동 기록 · 러닝 … "동아리 · 소식 펼치기"를 누르면 이벤트 · 반 추천 · 득근득근 소개 …
  - 체험: 캐릭터를 처음 만들고 "이걸로 둘러보기" → 지도 전체가 보이고, "출석 체험 해 보기" 창(원판 꽂아 보기 · Google로 시작하기 · 닫기)이 다 보인다.
  - 꾸미기 안내: 로컬 시험 계정에 벤치 기록을 잠시 넣어 "플랫 벤치"를 얻게 함 → 홈에서 말풍선 + "새 꾸미기 물품 · 플랫 벤치…" 알림. 새로고침하면 다시 안 뜬다. 넣은 기록은 지웠다.
- 데스크톱: 위 메뉴 "오늘 운동 · 라운지 · 커뮤니티 · AI · 동아리 · 소식 · 내 정보"가 한 줄.

**아직 못 한 것**
- 실제 휴대폰.
- 꾸미기 안내는 기기마다 한 번이다. 다른 기기에서 처음 들어오면 그 기기에서 한 번 더 나온다.

---

## 2026-10-13 · 휴대폰 홈: 아래 고정 바를 바로 가기(출석 · 식단 · 운동 시작 · 내 기록)로 합침

**불편** (처음 온 사람 시점 점검 #2, [docs/fixes/2026-10-13-first-run-ux.md](fixes/2026-10-13-first-run-ux.md))
- 휴대폰 홈 한 화면에 출석으로 가는 버튼이 셋이었다: 지도 아래 바로 가기 "출석", 할 일 "출석 체크", 화면 아래 고정 바 "출석하기"(+ "운동 모임").
- 고정 바가 화면 아래를 늘 차지하면서 정작 자주 쓰는 식단 · 운동 시작은 지도 아래까지 내려가야 눌렀다.

**원인(근거)**
- `Home.tsx` 의 `.mobile-fixed-actions`(휴대폰에서만, 홈에서만)와 `GymMap.tsx` 바로 가기가 따로 있었다.

**고친 방법** (사용자 선택: "바로 가기를 아래에 고정")
- 휴대폰(≤768px)에서는 바로 가기 줄(`.gm-dock`)을 화면 아래에 고정하고, 예전 고정 바(출석하기 · 운동 모임)는 지웠다. 데스크톱은 그대로 지도 아래.
  - 운동 모임은 지도 러닝머신 · 메뉴에 그대로 있다.
- 지도 위 머리줄에는 방명록 · 꾸미기만 남긴다("바로 가기" 글자 · 로그인 전 안내 문구는 휴대폰에서 숨김).
- 출석 · 내 기록처럼 지도에서 걸어가는 버튼은, 지도가 화면 밖이면 지도로 먼저 스크롤한다(걸어가서 열리는 창이 보이게).
- 고정 줄에 `data-bottom-dock` 을 달아 문의 "?" 가 그 위에 뜬다.
- 할 일 목록의 "출석 체크"는 체크리스트라 그대로 둔다.

**확인한 방법**
- `verify.sh` 통과.
- 브라우저 375px
  - 로그인 전: 아래 고정 줄 "출석 체험 · 식단 · 운동 시작 · 내 기록", "?" 는 그 위. 맨 아래까지 내려도 줄이 보인다. 맨 아래에서 "출석 체험" → 지도로 스크롤되고 "출석 체험 해 보기" 창이 보인다.
  - 로그인(로컬 시험 계정): "출석 완료"(초록) · 식단 · 운동 시작 · 내 기록, 지도 아래엔 방명록 · 꾸미기.
- 데스크톱(1024px): 바로 가기는 예전처럼 지도 아래(`position: static`).

**아직 못 한 것**
- 실제 휴대폰(아이폰 홈 표시줄 여백 `safe-area-inset-bottom`).

---

## 2026-10-13 · 운동 세션을 끝내기 잊고 6시간이 넘으면 "운동 시간은 1분 ~ 6시간 사이만 저장할 수 있어요"로 끝낼 수 없다

**불편**
- 운동 세션을 켜 둔 채 잊으면(사용자 화면: 운동 시간 13:37:09) "저장하고 끝내기"를 눌러도 "운동 시간은 1분 ~ 6시간 사이만 저장할 수 있어요."만 뜨고 끝낼 수 없었다.
- "기록하지 않고 그만두기"는 화면 맨 아래 작은 글씨라 찾기 어려웠고, 누르면 한 세트도 남지 않았다.

**원인(근거)**
- 화면이 끝낸 시각을 항상 "지금"으로 보낸다(`WorkoutSession.tsx` `finish`, `endedAt: new Date()`).
- 서버는 1분 ~ 6시간만 받는다(`WorkoutSessionService.MAX_DURATION`, 400). 화면에 이 한도를 넘었을 때의 길이 없었다.

**고친 방법** (서버 한도는 그대로 — 13시간짜리 기록이 쌓이지 않게)
- 세션에 "마지막으로 세트를 체크한 시각"(`lastDoneAt`)을 남긴다.
- 6시간을 넘긴 세션의 끝내기 창에 **"끝내기를 잊으셨나요?"**와 실제 운동 시간 고르기를 띄운다.
  - "마지막 세트까지 · N분"(마지막 체크 + 3분, 기본) · 30분 · 1시간 · 1시간 30분 · 2시간.
  - 끝낸 시각 = 시작 + 고른 시간으로 보낸다.
- 끝내기 창 아래에도 "기록하지 않고 그만두기"를 둔다.

**확인한 방법**
- `verify.sh` 통과.
- 브라우저(375px, 로컬 시험 계정): 13시간 30분 전에 시작한 세션(벤치 100kg × 10 체크, 마지막 체크는 시작 50분 뒤)을 넣고 끝내기 → "마지막 세트까지 · 53분"이 기본. "1시간"을 골라 저장 → "수고했어요! 운동 시간 1시간", DB `duration_sec=3600`. 시험 기록은 지웠다.

**아직 못 한 것**
- 실제 휴대폰.
- 이 수정 전에 켜 둔 세션은 `lastDoneAt` 이 없어 "마지막 세트까지"가 안 나오고 30분 ~ 2시간 중에서 고른다.
- 24시간이 지난 세션은 예전처럼 화면에서 버린다(서버도 하루 지난 시작 시각은 받지 않음).

---

## 2026-10-13 · 처음 온 사람이 걸리던 작은 것 셋 — 베타 안내 창, 문의 "?" 겹침, 메뉴에 없던 러닝

**불편** (처음 온 사람 시점 점검 #1 · #3 · #5, [docs/fixes/2026-10-13-first-run-ux.md](fixes/2026-10-13-first-run-ux.md))
- 처음 들어오면 "베타 서비스 안내" 창이 화면을 덮어, 첫 행동이 "닫기"였다.
- 문의하기 "?" 동그라미가 스크롤 위치에 따라 홈 바로 가기 "내 기록"을 덮었다.
- 러닝 기록(`/run`)이 메뉴에 없어 운동 기록 화면 안 링크로만 들어갔다.

**원인(근거)**
- `BetaNoticeModal` 은 `fixed inset-0` 검은 배경 창이었다.
- `SupportWidget` 버튼은 화면 아래 고정 바 위로만 피하고, 스크롤되는 내용은 보지 않았다(375px 에서 버튼 671–719px, 바로 가기 709–769px 로 겹침을 측정).
- `Header.tsx` 메뉴 "오늘 운동"에 `/run` 이 없었다.

**고친 방법**
- **베타 안내 → 헤더 아래 한 줄 띠**(화면을 막지 않음). "닫기"를 누르면 이 안내 버전은 다시 안 뜬다(예전 키 그대로). "오늘 하루 보지 않기"는 뺐다(예전에 눌러 둔 시간은 지킨다).
  - 헤더가 `fixed` 라 띠도 헤더 바로 아래 `fixed` 로 두고, 띠 높이를 `--beta-h` 로 재서 `<main>` 을 그만큼 내린다(`App.tsx`). 닫으면 0.
- **"?" 버튼**: `data-fab-avoid` 를 단 요소(홈 바로 가기 줄 · 그 위 머리줄)와 겹치면 잠깐 숨는다(흐려지며 작아짐, 누를 수 없음). 스크롤로 벗어나면 다시 나온다. 문의창이 열려 있으면 숨지 않는다.
- **메뉴 "오늘 운동"에 "러닝"**(운동 기록 다음).
- 덤: 지도 장소 버튼의 읽어 주기 이름 "러닝머신로 가기" → "러닝머신 앞으로 가기"(받침 있는 이름에서 조사가 틀렸다).

**확인한 방법**
- `verify.sh` 통과(타입 · 린트 늘지 않음 · 빌드).
- 브라우저
  - 375px: 띠가 헤더 아래 두 줄로 보이고 화면 내용은 그만큼 내려간다. "닫기" → 띠가 사라지고 `main` 위 여백 0.
  - 바로 가기가 "?" 아래로 오게 스크롤 → "?" 가 숨는다. 위로 스크롤 → 다시 보인다.
  - 메뉴에 "러닝"(`/run`)이 있고, 로그인 전엔 로그인 화면으로 간다.
  - 데스크톱: 띠가 한 줄.

**아직 못 한 것**
- 실제 휴대폰(특히 iPhone 노치 · 주소창 높이 변화에서 띠 · "?" 위치).
- 점검의 나머지(#2 출석 버튼 셋, #4 메뉴 정리, #6 체험 창 반쯤 가림, #7 꾸미기 안내).

---

## 2026-10-13 · 홈 바로 가기를 출석 · 식단 · 운동 시작 · 내 기록으로, 처음 온 사람 시점 점검

**불편**
- 바로 가기가 출석 · 라운지 · 내 기록 · 캐릭터였다. 사용자는 매일 쓰는 출석 · 식단 · 운동 시작 · 내 기록이 있기를 원했다.
- "처음 온 사람이 쉽게 쓸 수 있나"를 화면 근거로 보고 싶다는 요청.

**원인(근거)**
- `GymMap.tsx` `DOCK` 은 지도 장소(zone)로 걸어가는 버튼만 받았다. 식단 · 운동 시작은 지도에 장소가 없다.

**고친 방법**
- `DOCK` 이 장소(`zone`, 걸어가서 창) 또는 화면 주소(`to`, 바로 이동)를 받는다. 식단 → `/diet`, 운동 시작 → `/workout/session`. 로그인 전엔 `/login`.
- 로그인 전 안내 문구를 "자주 쓰는 곳으로 바로"로.
- 점검 결과(걸리는 것 7가지 · 제안)는 [docs/fixes/2026-10-13-first-run-ux.md](fixes/2026-10-13-first-run-ux.md).

**확인한 방법**
- `verify.sh --quick` 통과.
- 브라우저(375px): 로그인 전 첫 방문(저장소 비움) · 로컬 전용 빈 새 계정 둘 다. 바로 가기 네 칸이 한 줄에 들어가고, "운동 시작" → `/workout/session`("오늘 운동 시작할까요?"), "식단" 링크 `/diet`. 시험 계정은 확인 뒤 지웠다.

**아직 못 한 것**
- 실제 휴대폰.
- 점검에서 찾은 7가지는 고치지 않았다(아래 "남은 문제" 표에 올림).

---

## 2026-10-13 · 공동구매 · 후기가 50개를 넘으면 그 뒤가 안 보인다 → "더 보기" 페이지 넘김, 후기 평균 · 개수는 서버 합계

**불편**
- 백로그 "남은 문제" 표에 있던 항목이다.
- 공동구매 · 후기 목록이 최근 50개에서 멈췄다. 오래된 글은 화면에서 찾을 수 없었다.
- 후기 화면의 "평균 만족도 · 후기 수"가 불러온 50개로만 계산됐다. 그래서 후기가 많으면 실제와 달랐다(문구도 "최근 50개").
- 후기 화면의 공동구매 고르기 목록도 처음 50개만 있었다.

**원인(근거)**
- 서버는 이미 페이지로 준다: `GET /api/proteins` · `GET /api/reviews` 에 `page` · `size`(최대 50), 응답에 `last` · `totalElements`.
- 화면이 `size=50` 으로 첫 페이지만 부르고 끝났다(`Protein.tsx` `fetchProteins`, `Reviews.tsx`).
- 후기 합계는 화면이 `items` 로 직접 평균을 냈다.

**고친 방법**
- **공동구매**(`Protein.tsx`)
  - 24개씩 불러오고, 목록 아래에 "N / 전체 개수 불러옴"과 **"더 보기"** 버튼을 둔다.
  - 다음 묶음을 붙일 때 이미 받은 글은 번호로 걸러서 겹치지 않게 한다. 도중에 탭을 바꾸면 늦게 온 응답은 버린다.
  - 정렬(최신 · 마감 임박 · 1인 부담 · 총 금액)은 원래 목록을 바꾸지 않고 정렬 상태로 둔다. 그래서 더 불러와도 고른 정렬이 유지된다. 고른 정렬 칩에 표시를 했다.
  - 지역 · 상태 · 분배 필터는 화면에서 거르는 방식이라, 더 남아 있으면 "불러온 글 안에서 적용돼요"라고 알린다.
- **후기**(`Reviews.tsx`)
  - 20개씩 불러오고 **"후기 더 보기"** 버튼을 둔다.
  - 평균 만족도 · 후기 수는 새 API `GET /api/reviews/summary?proteinId=` 의 전체 합계로 보여 준다(로그인 필요). 후기를 지우면 화면 합계도 바로 고친다.
  - 공동구매 고르기 목록은 50개씩 끝까지 불러온다(최대 20번 = 1,000개).
- 서버
  - `ReviewService.summary` 를 추가했다. 제품을 골랐으면 그 제품의 평균 · 개수, 아니면 전체 한 줄.
  - `ReviewRepository.statsAll` 을 추가했다.

**확인한 방법**
- 백엔드 테스트 79개가 MySQL · Postgres 17 모두 통과했다. 새 `ListPagingTest` 로 확인한 것:
  - 후기 2개씩 받으면 첫 페이지 `last=false` · `totalElements=3`, 다음 페이지 1개 `last=true`.
  - 합계는 5 · 4 · 3 → 평균 4.0 · 3개. 후기 없는 제품은 0. 로그인이 필요하다.
  - 공동구매도 `last` 를 준다.
- `verify.sh` 통과.
- 브라우저(375px, 로컬에 공동구매 30개 · 후기 30개를 넣어 확인한 뒤 지움)
  - 공동구매: 처음 24개("24 / 30개 불러옴") → "더 보기" → 30개, 버튼이 사라진다. "총 금액 높은 순"을 누르면 새로 불러온 글까지 포함해 30 · 29 · 28 순서다.
  - 후기: 처음 20개 → "후기 더 보기" → 30개. 평균 만족도 3.0이 DB 평균과 같다. 고르기 목록에 30개가 모두 있다.
- **로컬 DB 정리**(사용자 확인 후)
  - 로컬 MySQL 에만 예전 `protein` 표를 가리키는 후기 외래키가 남아 있어 로컬에서 후기를 저장할 수 없었다(새 테스트가 MySQL 에서만 실패).
  - 그 외래키(`FKtnnfs928l68tx8o9ojlmjwc3o`) 하나만 지웠다. 빈 `protein` 표는 남겨 두었다.
  - 코드는 처음부터 `proteins` 표만 쓰므로 운영과는 상관없다(Postgres 새 DB 테스트 통과).

**아직 못 한 것**
- 실제 휴대폰.
- 공동구매가 50개를 넘는 경우의 고르기 목록(여러 번 불러오기)은 코드로만 확인했다(로컬 데이터 30개).
- 공동구매의 지역 · 상태 필터를 서버 검색으로 옮기는 일. 지금은 불러온 글 안에서만 거른다.

---

## 2026-10-13 · 헬스장 꾸미기 5단계 — 트랙 · 식당 직원, 친구 헬스장의 다른 공간 구경, 방명록 신고

**불편**
- 4단계 뒤 남은 꾸미기 일 세 가지를 사용자가 골랐다.
  - 트랙 · 식당이 비어 보인다.
  - 친구 헬스장은 1층만 볼 수 있다.
  - 방명록에 나쁜 글이 와도 지우기 · 차단밖에 없다.

**원인(근거)**
- 직원 NPC 는 1층 전용(`BASE_NPCS` + 출근한 직원)이었고, 다른 공간에서는 그리지 않았다.
- `GymVisitService.friendGym` 은 자리 모습만 주고, 친구가 연 공간은 주지 않았다.
- 신고 대상(`ReportTargetType`)에 방명록이 없었다.
  - DB 의 신고 대상 칸도 기존 값만 허용했다: MySQL `enum(...)`, Postgres 검사 제약.

**고친 방법**
- **러닝 코치(트랙) · 영양사(식당)**
  - 공간마다 늘 있는 직원(`SCENE_NPCS`).
  - 러닝 코치는 트랙을 한 바퀴씩 뛴다(초시계 · 머리띠). 영양사는 흰 가운에 식단표를 들고 조리대 앞을 오간다.
  - 누르면 러닝 팁 · 식단 팁을 말하고, 가끔 혼잣말도 한다.
  - 공간을 옮기면 그 공간 직원으로 바뀌고 말풍선은 지운다.
- **친구 헬스장의 다른 공간**
  - 서버 `GymDecorService.ownerView` 가 친구가 연 공간 목록(`spaces`)을 같이 준다(진행도 · 조건은 주지 않음).
  - 구경 화면 위에 "1층 · 야외 러닝 트랙 …" 탭이 생긴다. 출구에 서면 1층으로 돌아간다.
- **방명록 신고**
  - `ReportTargetType.GYM_GUESTBOOK` 을 추가했다.
  - 신고할 수 있는 사람은 볼 수 있는 사람(헬스장 주인 · 주인의 친구)뿐이다. 자기 글은 못 한다. 같은 글은 한 번만.
  - 신고 순간의 글을 남긴다. 관리자가 "조치 + 삭제"하면 방명록 글이 지워진다.
  - 화면: 홈 방명록 창 · 친구 헬스장 방명록에 "신고" 버튼(내 글 제외) → 기존 신고 창. 관리자 화면 이름은 "헬스장 방명록".
  - **DB 제약 풀기**: `V7__report_target_guestbook.sql`.
    - MySQL 은 칸을 `VARCHAR(20)` 으로 바꾼다.
    - Postgres 는 target_type 검사 제약을 지운다(V2 와 같은 방식).
- 백로그 표의 "내 음식"은 끝난 일이라 "바코드"만 남겼다.

**확인한 방법**
- 백엔드 테스트 77개가 MySQL · Postgres 17 모두 통과했다.
  - `GymVisitTest`: `spaces` = [MAIN].
  - 방명록 신고: 쓴 사람은 400, 친구 아님은 404, 주인은 201, 같은 글 두 번은 409. 저장된 내용에 글이 들어 있는지도 봤다.
- 이전 SQL
  - 로컬 MySQL(기존 enum 칸)에 V7 이 적용되어 칸이 `varchar(20)` 이 됐다.
  - 임시 Postgres 에 "기존 4개 값만 허용" 검사 제약이 있는 표를 만들었다. V7 을 두 번 돌려도 오류가 없었고, `GYM_GUESTBOOK` 이 들어갔다.
- `verify.sh` 통과.
- 브라우저(375px, 로컬 시험 계정 + 로컬 전용 친구 계정, 확인 뒤 모두 지움)
  - 친구 헬스장에 "1층 · 야외 러닝 트랙" 탭이 나오고, 트랙으로 바꾸면 러닝 코치가 트랙을 뛴다.
  - 내 홈 방명록 "신고" → "이 방명록 글 신고하기" 창 → 욕설 · 괴롭힘으로 보내면 "신고했어요" 문구가 뜨고 DB 에 OPEN 으로 저장됐다.
  - 내 트랙에서 "러닝 코치" 이름표가 보였다. 식당 그림에서 영양사가 조리대 앞에 있었다.

**아직 못 한 것**
- 실제 휴대폰.
- 관리자 화면에서 방명록 신고를 "조치 + 삭제"하는 것은 서버 코드(`deleteTarget`)만 넣었다. 관리자 계정으로 눌러 보지는 않았다.
- 운영 배포 전에 Railway DB 스냅샷을 권장한다(V7 이 신고 표 제약을 바꾼다).

---

## 2026-10-13 · 헬스장 꾸미기 4단계 — 2층 · 야외 러닝 트랙 · 단백질 식당(입구 포탈)

**불편**
- 사용자 제안 중 마지막 단계다. 내용은 세 가지다.
  - 물품이 쌓이면 2층으로 간다.
  - 러닝을 많이 하면 러닝 배경으로, 식단을 꾸준히 하면 식당으로 간다.
  - 포탈로 오간다.

**원인(근거)**
- `engine.ts` 는 1층 지도 하나만 알았다. 고정 시설(`OBJ`), 막힌 칸(`solid`), 배경(`paintStatic`)이 모두 1층용 상수였다.

**고친 방법** — 세부: [fixes/2026-10-13-gym-decor.md](fixes/2026-10-13-gym-decor.md) "4단계"
- **포탈**
  - 1층 입구 매트에 "입구 · 다른 공간" 이름표를 달았다.
  - 매트에 서면 창이 열린다. 공간마다 미리보기 · 조건 · 진행 막대가 나오고, 열린 곳은 "가기"로 간다.
- **열리는 조건**(공간 = 서버 `SPACE_*` 물품, 기록에서 계산)
  - 헬스장 2층: 꾸미기 물품 6개 얻기
  - 야외 러닝 트랙: 러닝 누적 30km
  - 단백질 식당: 식단 기록 14일
- **공간마다**(`scenes.ts`)
  - 배경 그림과 막힌 칸이 따로 있다.
  - 아래 가운데 출구(계단 · 문)에 서면 1층으로 돌아온다. 돌아오면 입구 매트 바로 위에 선다.
  - 직원 · 라운지 손님 · 원판 · 출석 표시는 1층에만 있다.
- **2층**
  - 큰 창, 스트레칭 존, 정수기가 있다. 1층 테마가 같이 적용된다.
  - 자리 10곳: 벽 둘 · 바닥 셋 · 기구 둘 · 옆 하나 · 구석 둘.
  - 전용 물품: 스트레칭 매트(출석 45일), 샌드백(세션 40번), 철봉(종목 8가지).
- **러닝 트랙**
  - 잔디와 붉은 트랙(레인 줄), 나무, 울타리가 있다.
  - 자리 5곳: 안쪽 잔디 넷, 결승선 하나.
  - 전용 물품: 트랙 콘(러닝 5번), 음수대(누적 50km), 결승 깃발(누적 100km).
- **식당**
  - 체크 타일 바닥, 조리대, 식탁 넷이 있다.
  - 자리 8곳: 주방 벽 · 조리대 셋 · 옆 둘 · 구석 둘.
  - 전용 물품: 밥솥(식단 21일), 샐러드 바(내 음식 5개), 메뉴판(식단 30일).
- 1층 물품 중 크기가 맞는 것은 새 공간에도 놓을 수 있다(벽시계 · 벤치 · 냉장고 · 화분 등). 한 물품은 한 자리에만 놓인다는 규칙은 그대로다.
- 서버는 잠긴 공간의 자리에 놓기 · 비우기를 거절한다(400).
- 1층에 있지 않을 때 "바로 가기" 버튼을 누르면 1층으로 먼저 돌아간다.

**확인한 방법**
- 백엔드 테스트 76개가 MySQL · Postgres 17 모두 통과했다.
  - `GymDecorTest` 에 공간 테스트를 추가했다.
    - 처음엔 트랙이 잠겨 있어서 놓기가 거절된다.
    - 러닝 6번(30km) 뒤에는 트랙이 열리고, 콘과 화분을 놓을 수 있다.
    - 결승 깃발(100km)은 거절된다. 트랙 물품을 1층에 놓는 것도 거절된다.
    - 잠긴 식당 자리 비우기는 거절된다.
- `verify.sh` 통과.
- 브라우저(375px, 로컬 시험 계정에 러닝 6번 · 식단 14일을 넣어 확인한 뒤 지움)
  - 입구 이름표를 누르면 매트로 걸어가고, 창에 2층(3/6, 잠김) · 트랙 · 식당(열림)이 보였다.
  - 트랙에 들어가 꾸미기에서 트랙 자리 5곳이 나왔고, 콘을 놓으면 그려졌다.
  - "헬스장으로"를 누르면 1층 입구 위로 돌아왔다.
  - 2층 · 식당 · 트랙에 전용 물품을 모두 놓은 그림을 엔진으로 그려 봤다.
- 처음엔 포탈 창 아이콘을 CSS 그라데이션으로 그렸다. 디자인 규칙(장식 그라데이션 금지)에 맞지 않아 실제 공간 미리보기 그림으로 바꿨다.

**아직 못 한 것**
- 실제 휴대폰.
- 앱 안 미리보기 창이 가려져 있으면 그림이 멈춰서, 매 단계를 스크린샷으로 넘기며 확인했다(실제 브라우저에서는 문제없을 것으로 봄).
- 친구 헬스장 구경은 1층만 보여 준다.
- 트랙 · 식당에는 직원이 없다(다음에 러닝 코치 · 영양사 같은 직원을 넣을 수 있다).

---

## 2026-10-13 · 헬스장 꾸미기 3단계 — 친구 헬스장 구경 · 방명록

**불편**
- 꾸민 헬스장을 나만 봤다. 사용자 제안의 "친구들이 방문할 수 있는 시스템"이다.
- 놀러 오면 주인에게 알림이 가서 다시 들어올 이유가 생긴다.

**원인(근거)**
- 꾸미기는 본인 API(`/api/gym-decor`)뿐이었다.
- 친구 목록(`Friends.tsx`)에는 채팅만 있었다.

**고친 방법** — 세부: [fixes/2026-10-13-gym-decor.md](fixes/2026-10-13-gym-decor.md) "3단계"
- **친구 헬스장 구경**(`/friends/:userId/gym`)
  - 친구가 꾸민 물품 · 테마 · 직원이 그대로 보이고, 내 캐릭터로 걸어 다닌다.
  - 친구 캐릭터 · 칭호는 위쪽 카드에 나온다.
  - 장소를 눌러도 아무 화면도 열지 않는다. 남의 헬스장에서 내 기록 화면이 열리면 헷갈려서다.
- **방명록**(새 표 `gym_guestbook`)
  - 한 줄 60자, 같은 친구 헬스장에 24시간 동안 3개까지 쓸 수 있다.
  - 남기면 주인에게 "응원" 종류 웹 푸시가 간다("○○님이 내 헬스장에 다녀갔어요", 응원 알림을 끄면 안 감).
- **누가 보나**
  - 주인과 주인의 친구만 본다. 친구가 아니거나, 나 자신이거나, 서로 차단했으면 404로 있는지도 알리지 않는다.
  - 나와 서로 차단한 사람의 글은 목록에서 뺀다.
  - 응답에 이메일은 싣지 않는다(닉네임 · 사용자 번호만).
- **지우기**: 주인은 내 헬스장 글을 전부, 쓴 사람은 자기 글을 지울 수 있다. 탈퇴하면 주인 · 쓴 사람 쪽 글 모두 지운다.
- **화면**
  - 친구 목록에서 친구를 고르면 "헬스장 구경" 버튼이 있다.
  - 홈 지도 아래에 "방명록" 버튼이 있고, 이 기기에서 아직 안 본 새 글 수가 표시된다. 누르면 창이 열리고 글마다 지우기가 있다.
  - 칸이 모자라 "헬스장 꾸미기" 버튼 글자를 "꾸미기"로 줄였다.
- "n분 전" 공용 함수(`lib/timeAgo.ts`)를 새로 만들었다. 서버 시각은 한국 시간이라 +09:00 으로 읽는다.

**확인한 방법**
- 백엔드 테스트 75개가 MySQL · Postgres 17 모두 통과했다.
  - 새 `GymVisitTest`
    - 친구 아님 · 나 자신은 404, 친구는 모습과 닉네임을 본다.
    - 공백을 정리하고, 빈 글과 61자 글은 거절한다. 하루 4번째는 429.
    - 주인에게 3개가 보이고, 응답에 이메일이 없다.
    - 남은 못 지우고, 쓴 사람 · 주인은 지운다.
    - 차단하면 구경 · 쓰기가 막히고 글이 숨겨진다.
  - `AccountSafetyTest`: 탈퇴 뒤 방명록 0개.
- `verify.sh` 통과.
- 브라우저(375px, 로컬)
  - 시험 계정과 로컬 전용 친구 계정을 만들고 친구로 맺어 확인했다(확인 뒤 모두 지움).
  - 친구 목록 → "헬스장 구경" 링크가 맞는 주소로 간다.
  - 친구 헬스장 지도가 뜨고 걸어 다닐 수 있다. 방명록을 남기면 "나 · 방금"으로 바로 보인다.
  - 홈의 "방명록 1" → 창에 "구경친구 · 2시간 전" 글이 보인다.
  - 친구가 아닌 주소로 들어가면 "친구의 헬스장만 구경할 수 있어요"가 나온다.

**아직 못 한 것**
- 실제 휴대폰, 실제 푸시 알림 도착(로컬에는 VAPID 키가 없음).
- 방명록 신고 기능은 없다. 지우기 · 차단으로 대신한다.
- 개인정보 처리방침에 "방명록(친구에게 보이는 한 줄 글)" 항목을 넣을지 사용자 확인이 필요하다.

---

## 2026-10-13 · 헬스장 꾸미기 2단계 — 테마(바닥 · 벽) · 직원 꾸미기(유니폼 · 머리색) · 새 직원 출근

**불편**
- 1단계(물품 슬롯)에 이어, 사용자가 고른 다음 순서: 테마 교체와 직원 · 알바생 추가 · 커스텀.

**원인(근거)**
- `engine.ts` 의 바닥 · 벽 색이 `paintStatic` 에 고정이었다.
- 직원 3명(`NPC_PAL`)의 색과 인원도 고정이었다.

**고친 방법** — 세부: [fixes/2026-10-13-gym-decor.md](fixes/2026-10-13-gym-decor.md) "2단계"
- **테마 4종**: 바닥 무늬와 벽이 바뀐다. 기구 · 물품은 그대로다.
  - 고무 매트(기본)
  - 메이플 우드 — 운동 출석 30일
  - 콘크리트 박스 — 운동 세션 30번
  - 올드스쿨 벽돌 — 3대 합계 300kg. 종목마다 운동 기록 최고와 예전 3대 입력 중 큰 값으로 센다.
- **직원 겉모습**(처음부터)
  - 유니폼 4색(노랑 · 주황 · 흰 · 먹색)은 모두 같이 바뀐다. 회원 민소매 색(빨강 · 파랑 · 초록)은 빼서 회원과 헷갈리지 않게 했다.
  - 머리색 4가지는 직원마다 고른다.
- **새 직원 3명**: 기록으로 얻고 "출근 · 쉬게 하기"로 넣고 뺀다.
  - PT 트레이너(세션 20번): 가운데를 돌고, 누르면 종목 하나의 자세 팁(`exerciseGuide`)을 말한다.
  - 청소 알바(출석 14일): 라운지 아래 · 러닝머신 앞을 분무기로 닦는다.
  - 수건 알바(주간 목표 3주 연속): 출석 체크기 옆에서 수건을 건넨다.
- **저장 방식**: 1단계와 같은 `gym_decor_slots` 를 쓴다. 지도 밖 설정 칸을 자리로 추가했다(`THEME` · `UNIFORM` · `HIRE_*` · `HAIR_*`). 그래서 새 테이블은 없다.
- **화면**: 꾸미기 안내 줄에 "테마" · "직원" 버튼을 넣었다.
  - 테마 창: 미리보기, 바꾸기, 잠긴 테마의 진행 막대.
  - 직원 창: 유니폼 색, 직원별 머리색, 새 직원 출근.
  - 바꾸면 창을 연 채로 지도에 바로 반영된다.
- "얻은 것" 수에서 직원 겉모습(처음부터 다 있는 것)은 뺐다(21개 기준).

**확인한 방법**
- 백엔드 테스트 74개가 MySQL · Postgres 17 모두 통과했다. `GymDecorTest` 에 테마 · 직원 테스트를 추가했다.
  - 기본값을 확인했다.
  - 머리색은 여러 직원이 같이 쓸 수 있다. 유니폼 자리에 머리색을 넣으면 거절된다.
  - 3대 310kg이면 벽돌이 열린다.
  - 출석 14일이면 청소 알바가 출근하고, 쉬게 할 수 있다.
- `verify.sh` 통과.
- 브라우저(375px, 로컬 시험 계정 — 3대 입력을 넣어 확인한 뒤 지움)
  - 테마 창에서 진행도(출석 1/30 등)가 보인다. 벽돌로 바꾸면 벽 · 옆벽 · 바닥이 바뀐다.
  - 직원 창에서 주황 조끼, 코치 밝은 머리로 바꾸면 지도와 미리보기가 바로 바뀌고 안내 문구가 뜬다.
  - 메이플 · 콘크리트 · 고무 매트 + 새 직원 3명 + 흰 · 먹색 조끼를 엔진으로 직접 그려서 모양과 위치를 봤다.

**아직 못 한 것**
- 실제 휴대폰.
- 새 직원 "출근"을 브라우저에서 눌러 보지는 않았다(시험 계정 기록이 모자람). 서버 테스트와 엔진 직접 그리기로만 확인했다.
- 콘크리트 바닥 위 먹색 조끼는 대비가 약하다. 이름표가 있어 구분은 된다.
- 다음 단계: 친구 헬스장 구경 · 방명록.

---

## 2026-10-13 · 홈 헬스장 지도가 메뉴 길 역할만 해서 아깝다 → 헬스장 꾸미기 1단계(기록으로 물품 얻기 · 슬롯에 넣고 빼기)

**불편**
- 사용자 제안. 홈 첫 화면 픽셀 헬스장은 잘 만들었지만 메뉴로 가는 길 역할만 했다. 출석해도 공간이 달라지지 않았다.
- 기본 시설은 그대로 두고, 기록을 채우면 물품이 생겨서 정해진 자리에 넣고 빼는 방식으로 하기로 했다(자유 배치 대신 슬롯).

**원인(근거)**
- `engine.ts` 의 배경은 고정 그림(`paintStatic`)뿐이었다. 사람마다 다른 것은 원판 수 · 출석 화면 · 라운지 인원뿐이었다.
- 화분 세 개와 바닥 원판 무늬도 고정 그림이고, 화분 칸은 `OBJ` 고정 장애물이었다.

**고친 방법** — 세부: [fixes/2026-10-13-gym-decor.md](fixes/2026-10-13-gym-decor.md)
- **꾸미기 자리 9곳**
  - 벽 장식, 플랫폼 옆, 구석 셋, 왼쪽 바닥, 가운데 바닥, 출석 체크기 옆, 카운터 위.
  - 기본 시설 · 걷는 길 · 직원 동선과 겹치지 않는 빈자리만 썼다.
- **물품 14개**
  - 기본은 화분과 빨간 원판 무늬 두 개다. 줄이 없으면 이 둘이 놓여 있어서 업데이트해도 지금 지도와 똑같다.
  - 나머지 12개는 출석 · 세션 · 종목 · 3대 · 러닝 km · 식단 날 수 · 내 음식 · 주간 목표 연속 · 몸무게 · 모임 가입으로 열린다.
- **얻었는지는 저장하지 않고 기록에서 계산**한다(`GymDecorService`). 그래서 기존 사용자도 이미 한 만큼 열려 있다.
  - 저장하는 건 자리마다 놓인 물품뿐이다(`gym_decor_slots`, 탈퇴 시 삭제).
- **화면**
  - 지도 아래에 "헬스장 꾸미기" 버튼이 있고, 새로 얻은 물품 수가 표시된다.
  - 꾸미기 중에는 자리마다 노란 점선이 생긴다. 자리를 누르면 창이 열린다.
    - 창에는 그 자리에 맞는 물품이 미리보기와 함께 나온다.
    - 얻은 물품은 "놓기"로 넣는다. 다른 자리에 있던 물품이면 "○○에서 옮겨 와요"라고 보인다.
    - 아직 못 얻은 물품은 흐리게 보이고, 조건과 진행 막대가 나온다. "비우기"도 있다.
  - 놓으면 창이 닫히고 바로 지도에 그려진다. 막는 물품(벤치 · 냉장고 · 구석 물품)이 놓인 칸은 걸어서 지나갈 수 없다.
- 로그인 전 체험 화면은 바뀌지 않는다(기본 모습, 버튼 대신 원래 문구).
- 새 상태 이름과 겹쳐서 `GymMap.tsx` 의 모듈 함수 `pick` 을 `pickOne` 으로 바꿨다.

**확인한 방법**
- 백엔드 테스트 73개가 MySQL · Postgres 17 둘 다 통과했다.
  - 새 `GymDecorTest`: 기본 물품, 못 얻은 물품 거절, 기록으로 열기, 맞지 않는 자리 거절, 옮기면 원래 자리 비움, 화분 여러 자리, 남의 것 영향 없음, 로그인 필요.
  - `AccountSafetyTest`: 탈퇴 뒤 꾸미기 줄 0개.
- `verify.sh` 통과(타입 0 · 린트 늘어난 파일 없음 · 빌드).
- 브라우저(375px, 로컬 시험 계정)
  - 로그아웃 상태 지도가 전과 같다(화분 · 빨간 원).
  - 로그인 상태에서 진행도가 실제 기록대로 나온다(예: 러닝 8/10km, 식단 2/7일).
  - 로컬 DB 시험 계정에 몸무게 · 벤치를 넣었더니 "새 물품 2"가 떴다.
  - 벤치를 왼쪽 바닥에 놓으면 그려지고, 새로고침해도 남아 있었다.
  - 체중계를 체크기 옆에서 왼쪽 아래 구석으로 옮기면 원래 자리가 비었다. "비우기"와 안내 문구도 확인했다.
  - 물품 14개를 모든 자리에 놓은 그림을 한 번에 그려 위치와 겹침을 봤다.
  - 시험 데이터는 확인 뒤 지웠다.
- 처음에 놓은 뒤 지도 상자가 48px 밀렸다. 내려가는 창 안 버튼에 초점이 남아 있었기 때문이다. 지도 상자가 스크롤되지 않게 막아서 고쳤다.
- 꾸미기 중에는 안내 줄이 위쪽 안내 문구를 가렸다. 꾸미기 중에만 안내 문구를 아래로 내려서 고쳤다.

**아직 못 한 것**
- 실제 휴대폰에서 눌러 보기, 데스크톱 폭(지도 최대 400px라 같은 모양일 것으로 봄).
- 테스트로 직접 연 물품은 벽시계 · 트로피 · 벤치 · 체중계뿐이다. 나머지(모임 가입 · 세션 · 종목 수 · 러닝 · 식단 · 내 음식 · 주간 목표 연속)는 진행도 숫자가 맞게 나오는 것만 봤고 끝까지 채워 열어 보지는 않았다(도감 · 기존 화면과 같은 저장소 함수를 쓴다).
- 다음 단계: 테마 · 직원 꾸미기 → 친구 헬스장 구경 · 방명록 → 2층 · 러닝 트랙 · 식당 공간.

---

## 2026-10-13 · 출석 자랑 카드 워터마크가 예전 브랜드(분홍 · 보라 캐릭터)라 지금 화면과 안 어울린다 → 원판 로고 철판 이름표

**불편**
- 백로그 "남은 문제" 표에 있던 항목이다.
- 출석 카드 왼쪽 위 워터마크가 옛 PNG(분홍 · 보라 그라데이션 덤벨 캐릭터 + 분홍 글자)였다. 짐 플로어(v2) 화면과 앱 상단 로고(빨간 25kg 원판 + Black Han Sans)와 달랐다.

**원인(근거)**
- `AttendanceShareView.tsx` 가 `assets/images/워터마크.png` 를 `<img>` 로 깔았다.
- 캔버스 예비 렌더러(`utils/attendanceShareCard.ts`)는 Trebuchet 글자 "득근득근"만 그렸다.
- 그래서 저장 방식에 따라 워터마크가 달랐다.

**고친 방법**
- **이미지를 HTML 이름표로 바꿨다**(`.share-brand`)
  - 짙은 철판, 잉크 테두리, 아래 그림자.
  - 앱 상단 `Logo` 와 같은 25kg 원판 SVG(지름 34 기준 15 · 9 · 4.5).
  - "득근득근"(Black Han Sans, 분필색)과 그 아래 `musclehub.co.kr`(Big Shoulders, 노랑).
- 크기는 카드 폭 기준 `cqw` 다. 그래서 미리보기와 1080px 저장본이 같다.
- html2canvas 가 못 그리는 filter · 블러 · 그라데이션은 쓰지 않았다.
- **캔버스 예비 렌더러에도 같은 이름표**를 그리게 했다(`drawBrandTag`, 카드 폭의 1% 단위로 같은 비율).
- 옛 PNG는 이제 쓰지 않는다. 파일은 사용자 결정으로 남겨 둔다.

**확인한 방법**
- `verify.sh` 통과.
- 로컬 공개 출석 카드(`/attendance/share/<slug>`, 375px): 왼쪽 위에 앱 로고와 같은 원판 + 이름표가 보인다.
- html2canvas 로 1080×1350 저장본을 직접 그려 왼쪽 위를 잘라 봤다.
  - 처음에는 줄 높이가 1이라 주소 글자가 이름표 테두리에 걸쳤다. 줄 높이를 넉넉히 하고 안쪽 밝은 선을 빼서 고쳤다.
- 캔버스 예비 렌더러(`renderAttendanceShareCard`, 1080×1350)도 같은 이름표로 그려지는 것을 봤다.

**아직 못 한 것**
- 실제 휴대폰에서 "카드 저장" · "공유하기"로 만든 이미지는 아직 못 봤다. 내려받기는 하지 않고 같은 렌더러를 직접 불러 확인했다.
- 옛 `워터마크.png` 는 지우지 않고 남겨 두기로 했다(사용자 결정, 쓰는 곳은 없음).

---

## 2026-10-13 · 남은 여섯 가지: 내 종목 이름 고치기 · 내 음식 · 운동 끝 펌핑 · 러닝 캐릭터 · 도감 장착 공개 · 라운지 운동 구역

**불편**(사용자 요청 목록)
- 내 종목 이름을 고치려면 지우고 다시 추가해야 했다.
- 검색에 없는 음식은 매번 직접 적어야 했다.
- 운동 · 러닝을 해도 캐릭터나 다른 사람이 보는 모습에 변화가 없었다.
- 도감 장착(민소매 · 칭호)이 나에게만 보였다.

**원인(근거)**
- 고치기 API가 없었다.
- 내 음식 저장소가 없었다(최근 음식만 있음).
- 다른 사람 캐릭터 응답(친구 · 모임 · 입장권)에 장착 · 펌핑 정보가 없고, 민소매 색은 이 기기 저장값으로만 그렸다.
- 운동 중인 사람은 라운지에 접속해 있지 않아 실시간 접속 목록으로는 "운동 중"을 알 수 없었다.

**고친 방법** — 세부: [fixes/2026-10-13-six-features.md](fixes/2026-10-13-six-features.md)
- `PATCH /api/lifts/custom/{code}`: 코드는 그대로라 지난 기록도 새 이름으로 보인다. "내 종목" 탭에 "고치기"를 넣었다.
- 새 표 `my_foods` · `/api/diet/my-foods`
  - 같은 이름이면 새 값으로 바꾼다.
  - 음식 추가 창에 "내 음식으로 저장" 체크와 "내 음식" 칩을 넣고, 검색 목록 맨 위에도 띄운다.
  - 탈퇴하면 지운다.
- `AvatarLookService`: 장착 민소매 · 칭호, 운동 직후 1시간 펌핑을 내 캐릭터 · 친구 · 모임 · 라운지 입장권에 싣는다. `AvatarRenderer` `tank` · `pumped`.
- 러닝 화면 `RunTrack`: 지금 페이스 박자로 달리는 캐릭터와 다음 1km 깃발.
- `/api/live`(서버 메모리, 3분): 운동 세션 · 러닝이 1분마다 알리고, 라운지 "운동 구역"에서 그 사람 캐릭터가 종목 동작을 한다. "라운지에 보이기"로 끌 수 있다.

**확인한 방법**
- 새 테스트를 넣었다: `MyFoodTest`, `AvatarLookTest`, `LiveActivityTest`, 이름 고치기, 탈퇴.
- 백엔드 전체 테스트를 MySQL · Postgres 17에서 돌렸다(PR 본문). `verify.sh` 통과.
- 로컬 375px에서 봤다.
  - 내 음식 저장 → 칩 · 검색 맨 위
  - 내 종목 고치기
  - 라운지 운동 구역(랫풀다운 동작)
  - `/dev/avatars` 의 달리기 · 펌핑 · 장착 민소매 · 러닝 칸

**아직 못 한 것**
- 실제 GPS 러닝 중 화면은 아직 못 봤다.
- 라운지 지도 캐릭터의 펌핑 · 장착은 운영 실시간 서버 주소 문제가 풀려야 보인다.
- `/api/live` 는 백엔드 한 대 기준(메모리)이다.

---

## 2026-10-13 · 종목 이름만 있어서 어떤 동작인지 모르겠다 → 종목마다 동작 그림 · 한 줄 자세 팁

**불편**(사용자)
- "각 운동이 있는 건 좋은데, 운동마다 간단한 그림이라도 있으면 좋겠다."
- 방법 B(종목마다 맞는 픽셀 그림, 2장면)와 팁을 골랐다.

**원인(근거)**
- 종목 고르기 · 세션 카드에는 이름만 있었다.
- 캐릭터 동작은 11가지뿐이라, 레그 컬 · 랫풀다운 · 딥스 등 14종목이 다른 운동 그림을 빌려 썼다.

**고친 방법** — 세부: [fixes/2026-10-13-exercise-guide.md](fixes/2026-10-13-exercise-guide.md)
- 공용 바탕을 `pixelGrid.ts`로 옮겼다.
- 기구 · 옆모습 동작 13가지를 **관절 좌표 데이터**(`pixelPoses.ts`)로 그린다. 종류는 레그 프레스 · 컬 · 익스텐션, 카프, 런지, 로우, 시티드 로우, 랫풀다운, 딥스, 크런치, 인클라인, 라잉 익스텐션, 푸시다운이다.
- 종목 그림 `ExerciseIcon`을 붙였다.
  - 고르기 버튼: 36px
  - 세션 카드: 44px
  - "자세"를 누르면 움직이는 88px 그림과 주로 쓰는 근육 · 한 줄 팁(`exerciseGuide.ts`)
- 운동 세션 캐릭터도 새 동작을 그대로 쓴다.

**확인한 방법**
- `verify.sh` 통과.
- `/dev/avatars` "종목 그림" 줄에서 31종목 두 장면을 봤다. 바벨 로우 원판이 몸을 가리던 것을 고쳤고, 예전 아바타는 그대로다.
- 로컬 세션(375px)
  - "등" 탭 그림이 보였다.
  - 랫풀다운 "자세" 그림 · 팁이 열렸다.
  - 캐릭터 동작도 바뀌었다.
  - 가로 넘침은 없다.

**아직 못 한 것**
- 실제 폰에서 작은 그림이 잘 보이는지 아직 못 봤다.
- 위로 긴 기구 그림은 사람이 조금 작게 보인다.
- 팁 문구는 동아리가 검토하면 좋다.

---

## 2026-10-13 · 운동할 때 캐릭터가 같이 운동하면 좋겠다 → 운동 세션 캐릭터 · 실제 무게대로 원판

**불편**(사용자 요청)
- "운동할 때 내 캐릭터도 같이 비슷한 운동을 하는, 시각적으로 재밌는 거 없을까?"
- 낸 안 중에서 1(같이 운동하는 캐릭터)과 2(진짜 무게가 보이는 바벨)를 골랐다.

**원인(근거)**
- 운동 세션 화면에는 숫자 표만 있었다.
- 픽셀 아바타는 "서기 · 알통 · 바벨 들기" 세 자세뿐이었고, 원판은 진화 단계에 따라 1~3장이 고정이었다.

**고친 방법** — 세부: [fixes/2026-10-13-lift-stage.md](fixes/2026-10-13-lift-stage.md)
- 픽셀 아바타에 **운동 동작 11가지 × 2프레임**을 넣었다(`spec.action`).
  - 정면: 스쿼트 · 데드 · 프레스 · 컬 · 레이즈 · 플라이 · 턱걸이 · 레그 레이즈 · 알통
  - 옆모습: 벤치 · 푸시업
  - 종목과 동작은 `lib/liftMotion.ts` 에서 짝짓는다. 직접 추가한 종목은 부위로 정한다.
- **실제 무게대로 원판**을 끼운다(`platesForKg`, 국제 규격 색). 같은 색이 이어지면 번갈아 어둡게 칠한다.
- 운동 세션 위쪽에 **캐릭터 칸**을 넣었다.
  - 평소에는 천천히 반복한다.
  - 세트를 체크하면 빠르게 두 번 들고, 초크 가루와 "+1 세트"가 나온다.
  - 개인 최고를 넘으면 "PR!"과 휘청임, 처음 하는 종목이면 "첫 기록"이 나온다.
  - 휴식 중에는 수건을 걸친다.
  - "캐릭터 숨기기"로 숨길 수 있다.

**확인한 방법**
- `verify.sh` 통과.
- `/dev/avatars` 에 동작 · 무게별 줄을 넣어 그림을 봤다.
  - 예전 그림은 그대로다.
  - 벤치 원판이 얼굴을 가리던 것, 같은 색 원판이 붙어 보이던 것을 고쳤다.
- 로컬 세션(375px)
  - 스쿼트 80 · 85 · 100kg의 원판이 맞게 나왔다.
  - "+1 세트" 뒤에 휴식 그림으로 바뀌었다.
  - 140kg에서 "PR!"과 휘청임이 나왔다(화면 변화를 기록해서 확인).
  - 벤치 옆모습, 숨기기, 가로 넘침 없음을 확인했다.

**아직 못 한 것**
- 실제 폰에서 움직임과 고정 칸 높이를 확인하지 못했다.
- 결과 화면 펌핑 · 러닝 캐릭터 · 라운지 "운동 중"(안 3~5)은 아직 안 했다.

---

## 2026-10-13 · 없는 종목을 추가할 수 없고, 종목 고르기 · 운동 기록 화면이 헷갈린다 → 직접 추가 · 최근 종목 · 화면 정리

**불편**(사용자 스크린숏)
- "종목이 너무 적고 부위별로 고를 수도 없고, 없는 건 직접 추가할 수 있어야 하고, 운동 시간도 재야 한다."

**원인(근거)**
- 스크린숏은 옛 화면(8종목, PR F)이었다. 앱에 저장된 예전 화면으로 보인다.
- 31종목 · 부위 칩 · 운동 시간(세션)은 #25에 이미 있었다.
- **직접 추가는 정말 없었다.**
- "운동 기록" 화면은 빠른 기록 칸이 커서 운동 세션이 묻혀 보였다.

**고친 방법** — 세부: [fixes/2026-10-13-custom-exercises.md](fixes/2026-10-13-custom-exercises.md)
- **직접 추가**
  - 이름 · 부위(+기타) · 맨몸 여부를 받는다. 코드는 `C+번호`를 써서 개인 최고 · 지난번 값 · 그래프가 그대로 된다.
  - 지워도 지난 기록 이름은 남는다.
  - `ExerciseCatalog` 한 곳에서 기본 종목과 내 종목을 찾는다.
- **최근 한 종목 8개**: 고르기 화면을 "최근" 칩으로 먼저 연다. 종목 버튼도 키웠다.
- **"운동 기록" 화면**: "운동 시작"을 가장 크게 두고, 빠른 기록은 접어 둔다.

**확인한 방법**
- 새 `CustomExerciseTest`를 넣었고, 기존 기록 · 세션 · 탈퇴 테스트가 통과했다.
- 백엔드 전체 테스트를 MySQL과 Postgres 17에서 돌렸다(PR 본문). `verify.sh` 통과.
- 로컬 375px에서 확인했다.
  - 화면 순서
  - "최근" 칩
  - "케이블 풀오버" 검색 → 직접 추가 → 세션에 바로 들어감

**아직 못 한 것**
- 내 종목 이름 고치기.
- 운영에서 옛 화면이 보인 원인(앱이 저장한 화면)은 사용자 휴대폰에서 새로고침한 뒤 다시 확인해야 한다.

---

## 2026-10-13 · 앱을 안 열면 연속 기록 · 주간 목표 · 응원을 모른다 → 웹 푸시 알림(H)

**불편**
연속 기록이 끊기기 직전이거나, 주간 목표가 하나 남았거나, 누가 응원해 줘도 앱을 열기 전에는 알 수 없었다.

**원인(근거)**
- 알림 기능이 없었다. 서비스 워커는 캐시용(vite-plugin-pwa)뿐이었다.

**고친 방법** — 세부: [fixes/2026-10-13-web-push.md](fixes/2026-10-13-web-push.md)
- 웹 푸시를 JDK만으로 구현했다. 암호화는 RFC 8291, 서버 인증은 VAPID다. **RFC 예시 값으로 바이트까지 같은지 확인**했다.
- 알림 종류:
  - 매일 19시: 아직 출석하지 않았으면 출석 알림
  - 토 · 일 18시: 주간 목표가 남았으면 알림
  - 응원 · 댓글은 바로 알림
- 규칙(사용자 결정):
  - **하루 2개까지**
  - **종류별로 끌 수 있음**
  - **밤 10시 ~ 아침 8시엔 보내지 않음**
  - 구독 주소는 알려진 푸시 서비스만 받음
- 마이페이지에 "알림" 카드를 넣었다: 켜기 · 끄기, 종류 3개, 시험 알림, 아이폰 안내.
- 서비스 워커 `public/push-sw.js`를 `importScripts`로 붙였다.

**확인한 방법**
- 새 `PushTest` 5개: 구독 검사, 한도, 끄기, 410 정리, 정해진 시각 알림, 조용한 시간, 암호 왕복, JWT, RFC 예시.
- 백엔드 전체 테스트를 MySQL과 Postgres 17에서 돌렸다(PR 본문).
- 로컬 375px에서 알림 카드(차단 안내 · 종류 체크)와 설정 저장을 확인했다.

**아직 못 한 것**
- **운영 키(VAPID)를 Railway에 넣어야 켜진다** — 방법은 세부 문서 맨 위에 있다.
- 실제 휴대폰에 알림이 도착하는지는 키를 넣은 뒤 "시험 알림"으로 확인해야 한다.

---

## 2026-10-13 · 모으는 재미 · 의외의 보상이 없다 → 도감 + 보상 상자(G)

**불편**
출석 · 기록을 해도 "모으는 것"이나 가끔 오는 깜짝 보상이 없어 꾸준히 올 이유가 약했다(사용자가 고른 G).

**원인(근거)**
- 보상은 점수뿐이었다. 꾸미기는 이미지 덮기(이 기기)만 있었고 서버에 모으는 개념이 없었다.

**고친 방법** — 세부: [fixes/2026-10-13-collection.md](fixes/2026-10-13-collection.md)
- 도감 36개를 만들었다(칭호 19 · 민소매 색 11 · 카드 테두리 6). 등급은 보통 · 희귀 · 영웅 · 전설 4단계다.
  - 업적 칭호는 출석 · 주간 목표 연속 · 세션 · 러닝 · **활동 레벨**로 얻는다.
- 보상 상자를 받는 경우:
  - 주간 목표를 채우면 확정이다.
  - 운동한 날 20% 확률이다(하루 한 번).
  - 도감에 처음 오면 하나를 준다.
- 상자를 열 때 같은 게 나오면 조각이 된다. 조각으로 원하는 걸 만들 수 있다.
- `/collection` 화면:
  - 상자가 흔들린 뒤 열리고, 바로 장착할 수 있다.
  - 칸마다 진행도와 "만들기"가 있다.
- 장착한 것이 보이는 곳:
  - 칭호 패와 테두리는 내 캐릭터 카드에 보인다.
  - 민소매 색은 내 아바타에 보인다.
  - 홈에 "열지 않은 상자", 마이페이지에 활동 Lv · 도감 바로 가기를 넣었다.

**확인한 방법**
- 새 `CollectionTest` 2개를 만들었다(난수 고정). 탈퇴 삭제도 확인했다.
- 백엔드 전체 테스트는 MySQL과 Postgres 17에서 돌렸다(PR 본문). `verify.sh`는 통과했다.
- 로컬 375px에서 확인했다:
  - 홈 바로 가기 → 상자 열기 → 장착 → 아바타 색 바뀜
  - 마이페이지 카드에 칭호와 테이프 테두리

**아직 못 한 것**
- 장착한 것은 내 화면에서만 보인다. 남에게 보이게 하는 건 다음에 한다(라운지 · 랭킹 응답에 실어야 함).
- 확률과 조각 값은 써 보고 조절한다.

---

## 2026-10-13 · 달리기를 잴 수 없다 → 러닝 기록(나이키 런클럽처럼)

**불편**
나이키 런클럽처럼 달린 거리 · 시간 · 페이스를 재고 싶다. 앱에는 헬스 기록뿐이었다.

**원인(근거)**
- 러닝 기능이 없었다. 출석의 "유산소"를 체크하는 것뿐이었다.

**고친 방법** — 세부: [fixes/2026-10-13-running.md](fixes/2026-10-13-running.md)
- `/run`의 흐름은 다음과 같다.
  - GPS가 잡히면 출발한다.
  - 거리 · 시간 · 평균 페이스 · 지금 페이스를 보여 주고, 1km마다 음성과 진동으로 알린다.
  - 멈춤 → 끝내기(출석 · 메모) → 결과(새 기록 · 길 그림 · 구간).
  - 러닝머신은 직접 입력한다.
- **경로는 이 휴대폰에만 둔다**(사용자 결정). 서버(`POST /api/runs`)에는 거리 · 시간 · 1km 구간만 보낸다.
- 기록은 가장 긴 거리와 가장 빠른 1km · 5km · 10km다. 기록을 깨면 +5점이고 하루 10점까지다.
- 차 · 자전거 기록을 막으려고 평균 페이스가 2'30"/km보다 빠르면 거절한다.

**확인한 방법**
- 새 `RunTest` 2개를 만들었다. 백엔드 전체 테스트는 MySQL과 Postgres 17에서 돌린다(PR 본문).
- GPS 계산을 시뮬레이션했다. 7.8km를 달리면서 튄 값과 멈춤을 넣었고, 오차는 0.3% 안이었다.
- 로컬 화면 375px에서 가짜 GPS로 확인했다.
  - 2km 구간, 멈춤, 끝내기, 결과, 목록에서 길 그림, 직접 입력, 그만두기.

**아직 못 한 것**
- 실제 휴대폰으로 확인하지 못했다: GPS, 음성(iOS), 진동, 화면 켜 두기.
- 화면이 꺼지면 위치를 못 받는다. 웹앱의 한계라서 화면을 켜 둔 채 달리도록 안내한다.

---

## 2026-10-13 · 운동하면서 세트를 적고 시간 · 휴식을 잴 수 없다 → 운동 세션(번핏처럼)

**불편**
다른 운동 기록 앱처럼 운동하는 동안 종목 · 무게 · 횟수를 세트마다 체크하고, 운동 시간과 휴식을 재고 싶다(사용자가 꼽은 가장 중요한 기능). 지금은 끝난 뒤 한 줄씩 적는 빠른 기록뿐이었다.

**원인(근거)**
- 운동 기록은 `LiftEntry`(종목 · 가장 좋은 세트 한 줄)뿐 — 세트 단위 · 시간 · 휴식 개념이 없었다.

**고친 방법** — 세부: [fixes/2026-10-13-workout-session.md](fixes/2026-10-13-workout-session.md)(로드맵 순서 변경 포함)
- `/workout/session`: 시작 → 종목 추가(31개, 부위 · 검색, 지난번 세트 미리 채움) → 세트 kg · 회 · 체크 → 체크하면 휴식 타이머(진동 · 소리) → 끝내기(출석도 체크, 메모) → 결과.
- 진행 중 상태는 이 기기에만 두고 끝낼 때 한 번 저장(`POST /api/workouts`). 종목마다 가장 좋은 세트로 개인 최고 · 3대 · 점수(PR F 와 같은 규칙).
- `/workout` 에 "운동 시작 / 이어서", 이번 달 운동 목록(펼치기 · 지우기).

**확인한 방법**
- 새 `WorkoutSessionTest` 2개, 백엔드 58개 통과(MySQL · Postgres 17). `verify.sh` 통과.
- 로컬 화면 375px: 시작 · 종목 추가 · 세트 체크 · 휴식 막대 · 새로고침 뒤 이어짐 · 끝내기 · 결과 · 목록 · 지난번 값.

**아직 못 한 것**
- 휴식 끝 소리 · 진동은 실제 휴대폰에서 확인 필요. 화면이 꺼져 있으면 휴식 끝 알림이 안 온다(웹앱 — H 웹 푸시에서).

---

## 2026-10-13 · "세지고 있다"를 볼 곳이 없다 → 운동 기록 + 개인 최고 축하 + 3대 자동 갱신

**불편**
무게 · 횟수를 남길 곳이 없어 성장이 보이지 않았다. 3대 중량은 마이페이지에 직접 고쳐 적는 한 값뿐이었다.

**원인(근거)**
- 출석 기록은 운동 종류 · 강도만(`AttendanceLog`), 3대는 `UserBodyStats` 의 한 값 — 기록이 쌓이지 않는다.

**고친 방법** — 세부: [fixes/2026-10-13-lift-log.md](fixes/2026-10-13-lift-log.md)
- `/workout` "운동 기록": 종목 8개 · 무게 · 횟수 · 세트 → 추정 1RM(Epley)으로 개인 최고 판단, 축하 창(바벨 · 늘어난 kg), 활동 점수 +5(종목마다 하루 한 번, 하루 3종목까지).
- 3대를 5회 이하로 든 개인 최고는 마이페이지 3대 기록에도 반영하고 캐릭터를 다시 평가.
- 내 최고 기록판 · 종목별 성장 그래프, 출석 완료 카드에서 바로 가기.

**확인한 방법**
- 새 `LiftTest` 3개, 백엔드 56개 통과(MySQL · Postgres 17). `verify.sh` 통과.
- 로컬 화면 375px: 첫 기록 · 개인 최고 갱신 축하, 최고 기록판, 그래프.

**아직 못 한 것**
- 화면에서 3대 갱신 문구(시험용 계정에 신체 정보 없음 — 테스트로 확인). 개인 최고 공유 카드는 G 에서.

---

## 2026-10-13 · 출석 2~3번이면 활동이 레벨에 안 보이고, 매일 들어올 이유가 출석뿐 → 오늘 할 일 3개 + 활동 레벨

**불편**
홈의 "지금 해야 할 일"은 고정 바로 가기였고, 매일 할 거리가 출석 하나뿐이었다. 출석 · 주간 목표 보너스를 받아도 캐릭터 레벨이 오르지 않는 사람이 대부분이었다.

**원인(근거)**
- 캐릭터 레벨의 출석 보너스는 상한 8점(`CharacterServiceImpl.ATTENDANCE_BONUS_MAX`, 점수 × 0.4) → 출석 점수 20점(출석 2~3번)이면 그 뒤 활동은 레벨에 반영되지 않는다.
- 식단 · 응원 같은 다른 활동은 점수가 없었다.

**고친 방법** — 세부: [fixes/2026-10-13-daily-quests.md](fixes/2026-10-13-daily-quests.md)
- 캐릭터 레벨 · 티어 · 랭킹은 그대로 두고, 활동 점수를 상한 없이 쌓는 **활동 레벨**을 따로 만들었다(사용자와 정함).
- 오늘 할 일 3개(출석 · 식단 1끼 +3 · 다른 사람 응원 1번 +2), 세 개 다 +5, 단백질 목표 달성 +5 — 하루 한 번씩.
- 홈 "지금 해야 할 일"을 할 일 3개 + 보너스 · 단백질 줄 + 활동 레벨 막대로.

**확인한 방법**
- 새 `DailyQuestTest` 4개, 백엔드 53개 통과(MySQL · Postgres 17). `verify.sh` 통과.
- 로컬 화면 375px · 1280px: 식단 1끼 저장 → 할 일 체크 · 단백질 · 활동 점수 갱신.

**아직 못 한 것**
- 할 일을 끝낸 순간의 알림은 홈에서만 보인다. 활동 레벨은 홈에만 표시(마이페이지 · 랭킹은 PR G 에서).

---

## 2026-10-13 · 매일 연속 출석은 쉬는 날 끊겨 그만두게 된다 → 주간 목표 연속 기록

**불편**
연속 출석이 "매일" 기준이라 하루 쉬면 0이 됐다. 헬스는 쉬는 날이 필요한 운동이라 열심히 하는 사람도 연속이 끊기고, 끊기면 다시 올 이유가 약해진다. 앱이 계속 쓰게 만드는 장치가 부족했다(사용자 요청: 계속 오게 하는 기능 · 재미).

**원인(근거)**
- 출석 연속은 `AttendanceServiceImpl.calculateStreakForDate`(하루 단위)뿐이었고, 한 주 단위 목표는 없었다.

**고친 방법** — 세부: [fixes/2026-10-13-weekly-goal.md](fixes/2026-10-13-weekly-goal.md)(이어질 PR E~H 로드맵 포함)
- 주 목표(1~7번, 기본 3번)를 정하고 "N주 연속 달성"을 센다. 쉬는 주(4주에 한 번)는 연속을 끊지 않는다. 운동한 뒤 바꾼 목표는 다음 주부터.
- 이번 주를 처음 채우면 보너스 10~20점(연속이 길수록)이 출석 점수에 더해진다(한 주에 한 번).
- 출석 화면에 주간 목표 카드(원판 칸 = 목표), 홈 "지금 해야 할 일"에 "주간 목표 done/target · N주 연속".

**확인한 방법**
- 새 `WeeklyGoalTest` 4개, 백엔드 49개 통과(MySQL · Postgres 17). `verify.sh` 통과.
- 로컬 화면 375px · 1280px: 출석 저장 → 보너스 +10 · 카드 · 홈 숫자 갱신.

**아직 못 한 것**
- 운영 사용자들의 연속 주 분포(지난 기록을 목표 3번으로 소급 계산)는 배포 뒤 확인.

---

## 2026-10-12 · 먹은 걸 하나하나 찾아 적기 귀찮다 → 사진으로 기록(AI 인식 + DB 영양값 + 확인 화면)

**불편**
음식 검색이 생겼어도 한 끼에 여러 음식을 하나씩 찾아 넣어야 했다.

**원인(근거)**
- 사진 입력이 없었다. AI 만 쓰면 양 · 영양값이 부정확해 "확인 후 저장"과 DB 영양값이 필요했다(PR A · B 를 먼저 만든 이유).

**고친 방법** — 세부: [fixes/2026-10-12-diet-photo.md](fixes/2026-10-12-diet-photo.md)
- `POST /api/diet/photo`: 사진(JPG · PNG · WEBP, 6MB, 하루 10번) → OpenAI 이미지 모델이 음식 · 양 · 검색용 이름 → 음식 검색 DB 후보 3개(브랜드 제품 먼저). 저장 안 함, 사진도 저장 안 함.
- 식단 화면 "사진으로 기록" 창: 사진 줄여 보내기, 음식마다 체크 · 이름 · 영양값(DB 후보 / AI 추정) · 양 → 계산, 확인한 것만 PHOTO 로 저장.
- 처리방침 초안: 식단 사진 분석 · OpenAI 전송.

**확인한 방법**
- 새 `FoodPhotoTest` 3개, 백엔드 45개 통과(MySQL · Postgres 17). `verify.sh` 통과.
- 로컬 화면에서 확인 화면 계산 · 저장(PHOTO), 크레딧 소진 시 안내 문구.
- 머지(#20) 뒤 운영: Railway · Vercel 배포 성공, `/api/diet/photo` 로그인 없이 401. OpenAI 크레딧 충전 뒤 사용자가 휴대폰으로 실제 음식 사진을 찍어 인식이 잘 되는 것을 확인(2026-10-12).

**아직 못 한 것**
- 여러 사진에 걸친 양 추정 정확도는 아직 모름 — 계속 많거나 적게 잡히는 음식이 보이면 프롬프트 · 기본 양 조정.
- 사진 분석 횟수는 서버 메모리 기준(재시작하면 초기화).

---

## 2026-10-12 · [장애] 음식 검색 배포 직후 사이트의 DB 기능이 1시간 30분 멈춤 → 메모리 검색으로

**불편**
#17 머지 직후 로그인 · 모임 · 이벤트 등 DB 를 쓰는 모든 요청이 30초 뒤 오류로 끝났다.

**원인(근거)**
- 서버가 음식 데이터 32만 줄을 운영 DB 에 한 트랜잭션으로 넣다가 Postgres 볼륨(500MB)이 가득 참 — 사용자가 준 Postgres 로그 `No space left on device`, 볼륨 96%. 볼륨 한도를 확인하지 않은 설계 실수.

**고친 방법** — 세부: [fixes/2026-10-12-food-search-incident.md](fixes/2026-10-12-food-search-incident.md)
- 복구(사용자): 넣기 끄기 → 볼륨 5GB → Postgres 다시 배포. 데이터 손실 없음.
- 코드: 음식 검색을 서버 메모리로(읽기 2.5초 · 약 75MB · 검색 50ms 안팎), V6 으로 운영 `food_items` 비우기 · 인덱스 삭제.

**확인한 방법**
- 백엔드 42개 통과(MySQL · 새 Postgres 17 에서 V0~V6), 로컬 실제 데이터 검색 결과 동일.

**아직 못 한 것**
- 배포 뒤 운영 볼륨 사용량이 줄었는지, 운영 검색 동작.

---

## 2026-10-12 · 먹은 음식의 칼로리를 일일이 찾아 적어야 한다 → 음식 검색(식약처 · 농진청 영양 DB)

**불편**
식단 기록(PR A)은 칼로리 · 단백질을 직접 적어야 해서, "하림 닭가슴살"처럼 자주 먹는 제품도 매번 포장지를 찾아봐야 했다.

**원인(근거)**
- 음식 영양 데이터가 없었다. 공공 데이터(식약처 K-FIND 가공식품 · 음식, 농진청 국가표준식품성분)는 공공데이터포털 파일이 5만 건까지만 받아져 원본 사이트(활용정보 양식)에서 받아야 했다.

**고친 방법** — 세부: [fixes/2026-10-12-food-search.md](fixes/2026-10-12-food-search.md)
- 세 DB 에서 검색용 칸만 추린 32만 건(7.1MB)을 서버에 넣고(`FoodCatalogService`, 처음 한 번 몇 분), `GET /api/diet/foods` 로 검색. 운영 Postgres 는 `pg_trgm` 인덱스(V5).
- 추가 창 이름 칸에 검색 목록 · 고르면 먹은 양(1회 · 1개 · 100g · 절반 · 두 배)에 맞춰 영양소 자동 계산, 출처 표시.
- 데이터를 보고 고친 것: 공장별 중복 제품 합치기, "1회 섭취참고량"이 실제 양과 달라 포장 무게를 기본으로, 계란 → 달걀 같은 비슷한 말.

**확인한 방법**
- 새 `FoodSearchTest` 2개, 백엔드 43개 통과(MySQL · Postgres 17, PG 인덱스 생성 확인). `verify.sh` 통과.
- 로컬 실제 데이터로 375px · 1280px 에서 "하림 닭가슴살" 검색 → 고르기 → 두 배 → 저장까지 직접 확인.

**아직 못 한 것**
- 운영 첫 배포 뒤 데이터 넣는 몇 분 · 운영 검색 속도는 머지 뒤 확인. 내 음식 저장, 바코드, 사진 인식(PR C).

---

## 2026-10-12 · 운동만 기록하고 먹은 건 적을 곳이 없다 → 식단 기록(직접 입력 · 목표 비교)

**불편**
출석 · 캐릭터로 운동은 쌓이는데 식단은 기록할 곳이 없었다. 인바디 상담이 하루 영양 목표(칼로리 · 단백질 …)를 알려 줘도 그 화면에서 끝났다.
다음에 붙일 "음식 사진 인식"도 AI 가 양을 틀릴 수 있어, 결과를 고칠 기록이 먼저 있어야 했다.

**원인(근거)**
- 식단 테이블 · API · 화면 없음. 인바디 결과(`dailyNutrition`)는 서버에 저장하지 않고 응답으로만 준다(`AiController` · `InbodyConsult.tsx`).

**고친 방법** — 세부: [fixes/2026-10-12-diet-log.md](fixes/2026-10-12-diet-log.md)
- `MealEntry` · `DietGoal` + `/api/diet/**`(하루 · 7일 합계 · 최근 음식 · 추가/고치기/지우기 · 목표). 목표가 없으면 체중 × 1.6g 단백질 제안.
- 화면 `/diet`(헤더 "식단 기록"), 인바디 상담 결과에 "식단 목표로 저장".
- 탈퇴 시 식단도 삭제, 처리방침 초안에 식단 기록 추가.

**확인한 방법**
- 새 `DietLogTest` 3개 + 탈퇴 테스트 보강, 백엔드 41개 통과(MySQL · Postgres 17). `verify.sh` 통과.
- 로컬 시험용 계정으로 데스크톱 · 375px 에서 추가 · 목표 · 최근 음식 · 날짜 넘기기를 직접 눌러 봤다.

**아직 못 한 것**
- 사진 인식(PR B). 인바디 "식단 목표로 저장"은 실제 분석이 필요해 화면에서 누르지 못함(API 는 테스트로 확인).

---

## 2026-10-12 · 탈퇴할 방법이 없고, 신고는 문의함으로 가고, 차단이 없다 → 탈퇴 · 신고 · 차단

**불편**
약관 · 개인정보 처리방침(초안 `docs/legal/`)에 "언제든 탈퇴 · 지우면 바로 삭제 · 신고 · 차단"을 쓰려 했는데 그 기능이 하나도 없었다. 자랑방 "신고" 버튼은 고객 문의로 보내고 있었다.

**원인(근거)**
- 탈퇴 API · 화면 없음(`탈퇴` 검색 결과는 모임 나가기뿐).
- 신고 · 차단 테이블 없음. `BragDetail.tsx` 신고 → `/api/support/inquiries`.
- 덤으로 찾은 것: `BragPostResponse` · `BragCommentResponse` 가 작성자 **이메일**을 모든 로그인 사용자에게 보냄.

**고친 방법** — 세부: [fixes/2026-10-12-withdraw-report-block.md](fixes/2026-10-12-withdraw-report-block.md)
- `POST /api/auth/withdraw`(확인 문구) → `AccountDeletionService`: 개인 데이터 20여 곳 삭제, 사용자 행은 "탈퇴한 회원"으로 익명화, 모임장 자리는 운영진에게 넘기고 혼자면 보관.
- `ContentReport` · `/api/reports` · 관리자 처리(`/api/admin/reports`, 신고 순간 내용 보관, 삭제하고 조치), `UserBlock` · `/api/blocks`(친구 끊기, 서로 글 · 댓글 · 친구 요청 숨김).
- 자랑방 응답의 이메일 → `authorId` · `mine`.
- 화면: 마이페이지 차단 목록 · 탈퇴, 자랑방 글/댓글 신고 · 차단, 공동구매 신고, 관리자 "신고" 탭.

**확인한 방법**
- 새 `AccountSafetyTest` 3개 포함 백엔드 38개 통과(MySQL · Postgres 17). `verify.sh` 통과.

**아직 못 한 것**
- 화면 확인(전부 로그인 필요). 약관 빈칸 → `/terms` · `/privacy` · 가입 동의. 올린 파일 실제 삭제, 이용 정지, 라운지 · 공동구매에서의 차단.

---

## 2026-10-11 · 라운지가 방 하나라 모든 모임 사람이 섞인다 → 광장 + 모임 방

**불편**
라운지가 `lounge` 방 하나뿐이라 모임이 늘수록 모르는 모임 사람과 한 방에 섞이고, 우리 모임끼리 모일 곳이 없었다.

**원인(근거)**
`realtime/src/rooms.ts` 의 `ROOM_NAME = "lounge"` 고정, `server.ts` 의 모든 브로드캐스트가 그 방 하나로. 입장권(`RealtimeTicketController`)에도 방 정보가 없음.

**고친 방법** — 세부: [fixes/2026-10-11-gym-lounge-rooms.md](fixes/2026-10-11-gym-lounge-rooms.md)
- 백엔드가 입장권에 방(`square` | `gym:{id}`)을 넣는다 — 모임 방은 멤버 · 운영 중 · 라운지 기능 켜짐일 때만.
- 실시간 서버는 입장권의 방만 믿고, 명단 · 위치 · 채팅 · 이모트 · 음성 · 파티 요청을 방 안에서만 오가게. `/status?room=` 방별 인원.
- 라운지 화면에 "광장 / 우리 모임" 고르기와 지금 있는 방 표시, 홈 지도의 라운지 인원도 고른 모임 방 기준.

**확인한 방법**
- 새 확인 스크립트 `realtime/bench/room-isolation.mjs` 9개 통과(방끼리 명단 · 채팅 · 이모트 · 인원 수가 섞이지 않음, 잘못된 방 키 → 광장).
- 백엔드 35개 통과(입장권 방 규칙 2개 추가), `realtime` 빌드 · `verify.sh` 통과, 로컬 홈이 `/status?room=square` 200.

**아직 못 한 것**
- 로그인 라운지 화면에서 방 고르기 · 두 계정이 다른 방에 있는 모습(화면).
- 모임별 지도 테마, 비공개 모임 방 인원 수가 로그인 없이 보이는 것(이름 · 위치는 안 나감).

---

## 2026-10-11 · 소식 · 자랑방이 모든 모임에 한꺼번에 섞인다 → 헤더 모임 고르기 · 모임별 소식 / 이벤트 / 자랑방

**불편**
모임이 여럿 생길 수 있게 됐는데 소식 · 출석 이벤트 · 자랑방은 하나뿐이라, 다른 모임 소식이 섞이고 "우리 모임끼리만" 나눌 곳이 없었다. 출석하면 어느 모임 이벤트든 자동으로 참가됐다.

**원인(근거)**
- `cms_events` · `events` · `program_applications` · `brag_post` 에 모임 칸이 없음(설계 `docs/design/stage0-gyms.md` §2 에서 정한 칸이 아직 없음).
- 자랑방 목록 쿼리 `findByVisibilityOrUser_IdInOrderByCreatedAtDesc` 는 "친구 글이면 공개 범위 무관" — 모임 전용 범위를 넣으면 광장으로 샌다.
- `EventServiceImpl.updateAttendanceProgress` 는 진행 중인 이벤트 **전부**에 참가시킨다.

**고친 방법** — 세부: [fixes/2026-10-11-gym-scoped-content.md](fixes/2026-10-11-gym-scoped-content.md)
- `GymScope`(모임 볼 수 있나 · 올릴 수 있나 한 곳), `BragAccess`(자랑방 보기 규칙 한 곳).
- 네 테이블에 `gym_id`, 자랑방 공개 범위 "우리 모임만"(GYM). 이전 SQL V4: 제약 풀기 + 예전 소식 · 이벤트 · 신청 → 아주대 짐.
- API `?gym=`: 광장 = 앱 전체 + 공개 모임, 모임 = 그 모임 + 앱 전체, 닫힌 모임 = 멤버만(404). 출석 이벤트는 내가 멤버인 모임 것만 집계.
- 화면: 헤더 "지금 보는 곳"(광장 · 내 모임), 소식 · 자랑방 · 프로그램 신청 · 관리자 소식 작성이 그 값을 따름. 로그아웃하면 광장으로.
- 같이 고친 버그: 사진 없이 자랑방 글 수정 시 500(`List.of()` → `new ArrayList<>()`), 수정할 때 공개 범위 · 모임을 안 보내면 광장으로 옮겨지던 것(원래 값 유지).

**확인한 방법**
- 새 테스트 4개 포함 백엔드 33개 통과 — 로컬 MySQL, 임시 Postgres 17(예전 데이터에 V4 적용 확인).
- `verify.sh` 통과. 로그아웃 상태 `/events` 광장 · 아주대 짐을 375px 에서 확인(가로 넘침 0).

**아직 못 한 것**
- 로그인해야 보이는 헤더 모임 고르기 · 모임 자랑방 쓰기 · 관리자 소식 모임 고르기 화면.
- 모임 운영진이 직접 소식을 올리는 화면(지금은 앱 운영자만), 홈 지도를 고른 모임 기준으로.

---

## 2026-10-11 · 서비스 이름 "득근득근"으로 통일 · 모임 찾기 / 짐 페이지 · 초대 링크 규칙

**불편**
- 이름이 "득근" · "득근득근 MuscleUp" · "Ajou MuscleUp" · "MuscleUp"(공유 미리보기 · 메일 제목)로 섞여 있었고, 첫 화면 소개가 "아주대 헬스 동아리의 커뮤니티"라 다른 모임 사람에겐 남의 앱처럼 보였다. 공유 미리보기는 영어("Attendance Brag … on MuscleUp").
- 짐(모임)을 찾거나 만들거나 짐 페이지로 들어갈 화면이 없었다. 비공개 · 승인 대기 모임에도 번호만 알면 가입할 수 있었다(`CrewServiceImpl.join`).

**원인(근거)**
- 이름이 파일마다 따로 박혀 있음: `index.html:8-36`, `Logo.tsx:10`, `Footer.tsx:18`, `About.tsx:104,109`, `vite.config.ts:37`, `AttendanceSharePageController.java:34,59,96`, `EmailVerificationService.java:54` 등.
- `join(id)` 가 짐 상태 · 공개 범위를 보지 않았다.

**고친 방법**
- 이름 · 소개 문구: 사이트 제목 · 설명 · OG "득근득근 - 출석하면 캐릭터가 자라는 헬스장", 로고 · 푸터 · 앱 이름 "득근득근", 소개 "아주대 헬스 동아리에서 시작한 … 이제 어느 동아리 · 운동 모임이든", 메일 제목 "[득근득근]", 공유 미리보기 한국어("○○님의 오늘 출석 | 득근득근", "오늘 운동 완료 · 득근득근"), "동아리 소식" → "소식", 예시 문구의 "아주대 헬스장 · AJOU GYM" → "학교 체육관", 도움말 "회장님께" → "운영진에게".
- 가입 규칙: 번호로 가입은 운영 중 + 비공개 아님만(403), 초대 코드는 보관된 모임만 막음. `GET /api/gyms/{slug}?code=` 맞는 초대 코드면 비공개 · 승인 대기 모임도 보임(초대 링크로 멤버 모으기).
- 화면: 모임 찾기 `/gyms`(내 모임 · 찾기 · 만들기 · 운영자 승인), 짐 페이지 `/g/:slug`(가입 · 초대 링크 · 멤버 · 운영진 지정 · 신청 승인 · 설정), 헤더 "모임 찾기".
- 코드 단위 기록: [fixes/2026-10-11-brand-and-gym-ui.md](fixes/2026-10-11-brand-and-gym-ui.md)

**확인한 방법**
- 백엔드 테스트 29개 통과(새: 승인 대기 짐 — 번호 가입 403 · 주소만 404 · 틀린 코드 404 · 맞는 코드 보임 · 코드로 가입 OK).
- `verify.sh` 통과, 브라우저(로그아웃) 375px · 데스크톱: 헤더 로고 · `/gyms` · `/g/ajou-muscleup` · 없는 주소 안내, 가로 넘침 없음.

**아직 못 한 것**
- 로그인 흐름(가입 · 만들기 · 운영진 지정 · 승인)은 로컬 로그인 후 확인. 짐 전환 · 콘텐츠 짐별 나누기는 6-2.

---

## 2026-10-11 · 이메일을 주지 않는 카카오로는 가입할 수 없는 구조

**불편**
계정을 Google 이메일로만 찾아서, 이메일을 안 줄 수 있는 카카오 로그인을 붙일 수 없었다(한국 일반 사용자의 기본 로그인).

**원인(근거)**
- `AuthController.googleLogin` 이 `userRepository.findByEmail(email)` 로만 사용자를 찾고, 공급자 · 회원 번호를 저장하는 곳이 없었다.

**고친 방법**
- `social_accounts`(공급자 · 회원 번호 ↔ 사용자) + `SocialLoginService`: 연결 → 인증된 이메일로 기존 계정 연결 → 새 가입(이메일 없으면 내부용 주소). 인증 안 된 이메일로는 기존 계정에 붙지 않음.
- Google 은 고유 번호(sub)로도 찾음(예전 가입자는 다음 로그인 때 자동 연결). 카카오 `POST /api/auth/kakao`(키 없으면 503), 로그인 화면 카카오 버튼(키 있을 때만, state 확인).
- 내부용 주소는 화면에 이메일로 안 보이게(`lib/displayEmail.ts`).
- 코드 단위 기록 · 카카오 켜는 방법: [fixes/2026-10-11-social-accounts.md](fixes/2026-10-11-social-accounts.md)

**확인한 방법**
- 백엔드 테스트 28개(새 8개) MySQL · Postgres 통과, 카카오 엔드포인트 503, 화면은 가짜 시험 키로 버튼 · 카카오 창 이동 · 위조 state 거절 · 503 문구 · 375px, 키 제거 시 숨김.

**아직 못 한 것**
- 실제 카카오 계정 로그인(키 등록 후), 마이페이지 계정 연결, 로그인 주체 id 전환.

---

## 2026-10-11 · PR #11 미리보기 빌드 실패(TS2304 Response) — 로컬은 통과

**불편**
Vercel 빌드가 `vite.config.ts(68,124): error TS2304: Cannot find name 'Response'` 로 멈췄다. 로컬 `tsc -b --force` 와 `verify.sh` 는 통과했다(`console` TS2584 때도 같은 일).

**원인(근거)**
- 이 PC 의 상위 폴더 `C:/Users/jk636/node_modules/@types/node` 를 TypeScript 가 자동으로 끌어왔다(`tsc --explainFiles` 에 `../../…/node_modules/@types/node` · `@types/prop-types`). 그래서 `Response` · `console` 같은 Node 전역 타입이 로컬에만 있었다.
- 프로젝트에는 `@types/node` 가 없어 Vercel 에선 없음 → 실패.

**고친 방법**
- `frontend/package.json`: `@types/node` ^22 를 devDependencies 에 추가(Vite 템플릿과 같은 방식) — 로컬 · Vercel 이 같은 타입.
- `tsconfig.node.json` `"types": ["node"]`, `tsconfig.app.json` `"types": []` — 상위 폴더 `@types` 자동 포함 차단.
- `vite.config.ts`: 서비스 워커용 함수 반환 타입에 `Response` 이름을 쓰지 않음.

**확인한 방법**
- `tsc --explainFiles` 에서 상위 폴더 파일 0개(node · app), `tsc -b --force` 0 오류, `verify.sh` 통과.

**아직 못 한 것**
- Vercel 미리보기 빌드 재실행 결과 확인.

---

## 2026-10-11 · 배포 직후 예전 화면이 뜨고 "서버에 연결하지 못했어요"

**불편**
PR #10 배포 뒤 공동구매 화면을 열면 예전 화면(`index-BWppK04T.js`)이 뜨고 "서버에 연결하지 못했어요" 가 보였다. 새로고침 · 다시 열기를 거쳐 **세 번째 접속**에야 새 화면(`index-D2PRLEcG.js`)으로 바뀌었다(사용자 Chrome 에서 측정).

**원인(근거)**
- `vite.config.ts` 의 `navigateFallback: '/index.html'` — 서비스 워커가 첫 화면 HTML 을 **저장본에서 먼저** 내줬다. 새 서비스 워커가 설치 · 교체된 뒤에야 새 HTML 이 나와 두세 번 걸렸다(측정 시 저장소에는 이미 새 `index.html` 이 들어와 있었는데 화면은 예전 것).
- `vercel.json` 이 모든 주소를 `index.html` 로 돌려, 예전 화면이 이미 지워진 조각 파일(`/assets/*.js`)을 찾으면 404 대신 HTML 이 와서 화면 일부가 깨질 수 있었다.
- 지워진 조각 파일을 만났을 때 다시 받는 처리(`vite:preloadError`)가 없었다.

**고친 방법**
- `frontend/vite.config.ts`: `navigateFallback: null` + 화면 이동 요청은 `NetworkFirst`(4초) — 항상 서버에서 먼저 받고, 못 닿으면(오프라인) 미리 받아 둔 `index.html` 을 보여 준다(`handlerDidError`). `cleanupOutdatedCaches: true`.
- `frontend/src/main.tsx`: `vite:preloadError` 때 한 번만 새로고침(10초 안 반복 방지).
- `frontend/vercel.json`: `/assets/` · 아이콘 · 서비스 워커 파일은 `index.html` 로 돌리지 않음(없으면 404), `/assets/*` 1년 immutable, `sw.js` · `index.html` · manifest 는 no-cache.
- (같이) 공동구매 작성 폼의 기본 모임을 동아리(CLUB)로(`WriteProtein.tsx`) — 먼저 만들어진 소모임이 골라지던 것.
- `.claude/launch.json` 에 빌드본 미리보기 `frontend-built`(4173) 추가.

**확인한 방법**
- 빌드본을 사용자 Chrome 에서 `localhost:4173` 으로 열어 서비스 워커 · 저장소(precache)가 있는 상태를 만든 뒤, 코드를 바꿔 다시 빌드(= 새 배포) → **한 번 접속에 새 화면**(`D7DooEJ_` → `CEYMAuFH`), 저장소는 그대로.
- 만들어진 `sw.js` 에 NetworkFirst 화면 규칙 · 오프라인 대체가 들어간 것 확인. `verify.sh` 통과.
- 주의: 앱 안 미리보기 브라우저는 새로고침마다 Cache Storage 를 비운다(시험 값까지 사라짐) → 서비스 워커 시험은 Chrome 에서 해야 한다(CLAUDE.md 함정에 추가).

**아직 못 한 것**
- 오프라인 대체 화면(네트워크 끊김)은 직접 끊어 보지 못했다. `vite:preloadError` 새로고침도 실제 배포 전환에서 확인 필요.
- 이번 배포 직후 한 번은 여전히 예전 서비스 워커 규칙으로 동작한다(새 규칙이 설치된 뒤부터 적용).
- (운영 확인, #11 merge 후) 사용자 Chrome: 1 · 2번째 접속은 예전 화면(`D2PRLEcG`, 예전 규칙), 새 서비스 워커 설치가 끝나자 자동 새로고침으로 새 화면(`CxabfQK8`). 이제 새 규칙(NetworkFirst)이 동작 중 → 다음 배포부터 한 번 접속에 반영되는지 확인할 것. 서버: 없는 `/assets/*.js` 404, `/assets` 1년 immutable, `sw.js` no-cache, `/protein` 200.
- (후속) 시험 중 `main.tsx` 작업 사본의 줄바꿈이 LF 로 바뀐 것을 CRLF · BOM 으로 되돌렸다(저장소 내용 변화 없음).

---

## 2026-10-11 · 공동구매를 우리 모임 안에서도, 전체로도 모집하고 싶음 · 모임 안 랭킹

**불편**
공동구매는 앱 전체에 하나뿐이라, 우리 모임끼리만 사거나 모르는 사람과 크게 모집하는 걸 고를 수 없었다. 랭킹도 앱 전체 순위뿐이었다.

**원인(근거)**
- `Protein` 에 모임 · 모집 범위가 없고 목록은 전체 글(`ProteinServiceImpl.list`), 랭킹은 공개 캐릭터 전체(`RankingServiceImpl`).

**고친 방법**
- 공동구매에 모임 · 모집 범위(우리 모임만 / 전체 모집) · 지역 · 최대 인원. 규칙은 `GroupBuyAccess` 한 곳(우리 모임 글은 멤버만 보고 신청, 전체 모집은 가입 7일 · 운동 3일 이후에 열기).
- 목록 `scope=all|gym|public`, 상세에 여는 사람 신뢰 표시, 최대 인원이 차면 신청 · 승인 거절.
- 랭킹 `?gym=슬러그` — 그 모임 멤버 안에서의 순위(멤버만).
- 데이터 이전 V3: 예전 공동구매 → 아주대 짐의 "우리 모임만".
- 코드 단위 기록: [fixes/2026-10-11-group-buy-scope.md](fixes/2026-10-11-group-buy-scope.md)

**확인한 방법**
- 백엔드 테스트 20개(새 범위 · 권한 테스트 3개) — 로컬 MySQL 과 임시 Postgres 둘 다 통과. Postgres 에서만 나던 검색어 null 오류를 찾아 수정.

**아직 못 한 것**
- 화면(목록 탭 · 작성 폼의 모집 범위 · 상세 신뢰 표시 · 랭킹 범위)은 만들고 verify 통과, 로그인이 필요해 브라우저로는 못 봄.
- 소식 · 이벤트 · 자랑방의 모임 구분은 PR 6 으로 옮김.

---

## 2026-10-11 · 동아리 하나만 담을 수 있는 구조 → 짐(Gym) 구조 · 짐별 운영진

**불편**
앱이 아주대 동아리 하나만 전제로 만들어져, 다른 동아리 · 모임 · 헬스장이 쓸 수 없었다. 모임 관리도 모임장 한 명만 가능해 운영진을 둘 수 없었다.

**원인(근거)**
- 모임(`WorkoutCrew`)에 종류 · 공개 범위 · 상태가 없고, 권한은 `ensureLeader` 가 주인 id 만 비교(`CrewServiceImpl.java:660-664`).
- 멤버 역할은 LEADER · MEMBER 뿐, 화면에 코드 값이 그대로 보였다(`CrewChallenge.tsx:1059,1088`).

**고친 방법**
- `WorkoutCrew` 를 짐으로 확장(종류 · 주소 · 공개 범위 · 상태 · 부모 · 학교 · 기능), 역할 OWNER · STAFF · MEMBER + 직함.
- 권한을 `GymPermissionService` 한 곳으로, 짐 API `/api/gyms`(+ 운영자 승인 `/api/admin/gyms`).
- 데이터 이전 V2: 역할 제약 풀기 · LEADER → OWNER · 아주대 짐 생성 · 전원 멤버 · 기존 모임을 소모임으로.
- 코드 단위 기록: [fixes/2026-10-11-gyms.md](fixes/2026-10-11-gyms.md)

**확인한 방법**
- 백엔드 테스트 17개(권한 경계 포함), 임시 Postgres 에 옛 상태를 넣고 이전 → 결과 SQL 확인 · 2차 적용 0, 로컬 MySQL 이전 · API 응답, 프론트 verify 통과.

**아직 못 한 것**
- 운영 배포는 데이터 변경이 있어 Railway 스냅샷 후 진행해야 함.
- 로그인 화면 확인, 모임장 넘기기, 새 가입자 짐 선택(PR 6).

---

## 2026-10-11 · DB 데이터를 안전하게 옮길 방법이 없음 (Flyway 도입)

**불편**
짐 구조로 바꾸려면 운영 DB 의 기존 데이터를 옮겨야 하는데(아주대 짐 만들기 등), 지금은 Hibernate 가 테이블만 맞출 뿐 데이터 이전을 한 번만 · 기록 남기며 할 방법이 없었다.

**원인(근거)**
- 모든 프로필 `ddl-auto=update`, Flyway · Liquibase 없음(`build.gradle`).

**고친 방법**
- Flyway 를 **Hibernate 다음에** 도는 데이터 이전 전용으로 도입(`config/DataMigrationRunner`, Boot 기본 Flyway 는 제외). 구조는 당분간 Hibernate.
- SQL 위치 `db/migration/common` · `db/migration/{mysql|postgresql}`, 기존 DB 는 버전 0 기준선.
- 코드 단위 기록: [fixes/2026-10-11-flyway-data-migrations.md](fixes/2026-10-11-flyway-data-migrations.md)

**확인한 방법**
- 백엔드 테스트 통과(MySQL), 임시 Postgres 에서 1차 기준선 + V1 · 2차 적용 0.

**아직 못 한 것**
- 운영 Postgres 배포는 아직(첫 배포 때 기록 테이블만 생김).
- 운영 `ddl-auto=validate` 전환은 나중.

---

## 2026-10-11 · 회원 실명 명단이 누구나 받을 수 있는 JS 파일에 들어 있음

**불편**
`/members` 는 로그인해야 열리지만, 동아리 회원 실명 명단이 사이트 JS 파일에 그대로 들어 있어 로그인하지 않은 사람도 파일을 열어 볼 수 있었다(공개 저장소 소스에도 있음).

**원인(근거)**
- `frontend/src/pages/Members.tsx:3` 의 고정 배열. 화면 보호(ProtectedRoute)는 데이터를 숨기지 못한다.

**고친 방법**
- 명단을 DB(`club_roster_members`)로 옮기고 `GET /api/club/roster`(로그인 회원) · `PUT /api/admin/club/roster`(관리자) 추가.
- 화면은 서버에서 받아 그리고, 관리자에게만 "명단 고치기"(한 줄에 한 명).
- 설계 조사에서 문제로 적은 "모임 상세 노출"은 이미 고쳐져 있음을 확인(코드 변경 없음, 설계 문서 정정).
- 코드 단위 기록: [fixes/2026-10-11-roster-privacy.md](fixes/2026-10-11-roster-privacy.md)

**확인한 방법**
- 백엔드 테스트 12개 통과(권한 3 · 정리 규칙 2 포함), 로그인 없이 두 API → 401, 빌드 결과에서 이름 검색 0건, 로그아웃 `/members` → `/login`.

**아직 못 한 것**
- 로그인 회원 화면 · 관리자 편집 화면은 로그인이 필요해 못 봄.
- 배포 직후 운영 명단은 비어 있음 → 관리자가 붙여 넣어야 함.
- 공개 저장소 예전 커밋의 명단은 남아 있음(기록 다시 쓰기 또는 비공개 전환 — 사용자 결정).

---

## 2026-10-11 · 로그인 없이 지도 체험 + S 계열 MBTI 캐릭터 색

**불편**
처음 온 사람은 로그인 전 홈에서 "LV – · 0/7 · 0일" 빈 지도만 보고, 무엇을 하는 곳인지 느끼기 전에 로그인부터 요구받았다.
또 ISTJ · ESTP 같은 S 계열 MBTI 회원은 캐릭터가 정해진 색이 아니라 회색 민소매로 나왔다.

**원인(근거)**
- 로그인 전 지도는 모든 시트가 "로그인" 버튼뿐이고 체험할 수 있는 행동이 없었다(`GymMap.tsx` checkin/mirror 시트).
- 색 규칙이 `includes("SJ")` · `includes("SP")` 로 찾았는데 4글자 MBTI 에서 S 와 J/P 는 붙어 있지 않다(`AvatarRenderer.tsx:31-34`, `engine.ts:77-80`).

**고친 방법**
- 로그인 전 첫 진입에 지도 위 "내 캐릭터부터 만들어요" 창(성별 · MBTI) → 체크기로 걸어가 "원판 꽂아 보기"(기록 없음) → 원판이 꽂히는 연출 뒤 "Google로 시작하기".
- 체험 캐릭터는 이 기기에만 저장(`guestCharacter.ts`). 가입 뒤 마이페이지 스탯 입력칸을 성별 · MBTI 로 미리 채우고, 저장하면 지운다.
- 새 `avatar/mbti.ts` `temperament()` 로 기질을 정확히 계산(두 파일 모두).
- 측정 이벤트 4개(`guest_create` · `guest_skip` · `guest_trial_checkin` · `guest_signup_click`).
- 코드 단위 기록: [fixes/2026-10-11-guest-map-trial.md](fixes/2026-10-11-guest-map-trial.md)

**확인한 방법**
- `tsc -b --force` · 빌드 통과, 바뀐 파일 린트 증가 없음.
- 로그아웃 상태 브라우저 375px · 데스크톱: 만들기 → 걸어가기 → 원판 꽂기(0/7 → 1/7) → 가입 안내, 새로고침 뒤 유지, 거울 "다시 만들기", ESTP 빨간 민소매.

**아직 못 한 것**
- 가입 뒤 마이페이지 이어받기는 로그인이 필요해 화면으로 확인 못 함.
- 실제 휴대폰에서 걷는 속도 · 진동 체감.

---

## 2026-10-11 · PR #6 을 merge 했는데 사이트에 반영이 안 됨 (Vercel 빌드 실패)

**불편**
merge 뒤에도 musclehub.co.kr 은 예전 화면 그대로였다. 백엔드·실시간 서버(Railway)는 새 코드로 배포돼서, 예전 화면과 새 서버가 섞여 라운지 · 친구 채팅이 막힐 수 있는 상태가 됐다.

**원인(근거)**
- Vercel 빌드 로그: `vite.config.ts(21,5): error TS2584: Cannot find name 'console'` → `npm run build`(= `tsc -b && vite build`) 종료 코드 2.
- 이번 점검에서 `vite.config.ts` 에 넣은 환경변수 검사의 `console.warn` 때문. `tsconfig.node.json` 은 `lib: ["ES2023"]` 뿐이라 DOM 의 `console` 타입이 없다.
- 로컬에서는 `node_modules/.tmp` 의 증분 빌드 정보가 남아 `tsc -b` 가 다시 검사하지 않아 통과했고, `scripts/verify.sh` 는 `tsconfig.app.json` 만 검사해서 `vite.config.ts` 를 보지 않았다.

**고친 방법**
- `frontend/vite.config.ts`: `console.warn(message)` → `(globalThis as { console?: … }).console?.warn(message)`.
- `scripts/verify.sh`: 타입 검사를 `npx tsc -b --force` 로 바꿔 Vercel 과 같은 범위(앱 + 설정 파일)를 캐시 없이 검사.

**확인한 방법**
- `node_modules/.tmp` 를 지우고 `npx tsc -b --force` 0 오류, `vite build` 통과.
- `main` push(`ee17b9f`) 후 Vercel 배포 성공, musclehub.co.kr 이 새 화면(`index-BWppK04T.js`, 지도 · NPC 3명)으로 바뀐 것 확인. 예전에 방문한 브라우저는 서비스 워커가 새 파일을 받은 뒤 한 번 더 새로고침해야 바뀐다.
- **운영 점검에서 새로 찾은 것(설정 문제, 코드 아님)**:
  - 프론트의 실시간 서버 주소 `VITE_REALTIME_URL` 이 `https://api.musclehub.co.kr` 인데 이 도메인은 DNS 에 없다(구글 DNS 도 Non-existent domain). 실제 실시간 서버는 Railway `adaptable-motivation-production-3c65.up.railway.app`. → 라운지 · 친구 실시간이 운영에서 붙지 않는다(이번 배포 전부터였을 가능성이 크다).
  - 운영 실시간 서버에 `REALTIME_TICKET_SECRET` 이 없어 모든 연결을 `realtime_unavailable` 로 거절한다(직접 접속해 확인).
  - 해결은 사용자가 대시보드에서: Railway 백엔드 · 실시간 서버에 같은 `REALTIME_TICKET_SECRET`, 실시간 서버에 `ORIGIN`, Vercel `VITE_REALTIME_URL` 을 실제 주소로(또는 `api.musclehub.co.kr` DNS 를 실시간 서버로 연결) → Vercel 재배포.

---

## 2026-10-11 · 지도가 내 캐릭터 말고는 멈춰 있어 헬스장이 비어 보인다 → 직원 NPC

**불편**
홈 지도에서 움직이는 건 내 캐릭터뿐이라 "살아 있는 헬스장" 느낌이 약했다. 사용자가 "지속적으로 움직이는 AI 를 넣고 싶다"고 했다.

**원인(설계 판단)**
처음 지도를 옮길 때 시안의 가짜 회원(이름 · 레벨 · 말풍선)을 뺐다. 실제 라운지 인원과 섞이면 "사람 많네"로 오해하게 되기 때문. 그래서 회원이 아니라 **헬스장 직원**으로 넣었다.

**고친 방법**
- [gymMap/engine.ts](../frontend/src/components/gymMap/engine.ts): `NPC_PLANS` · `updateNpcs` · `drawNpc`.
  - 코치: 플랫폼과 가운데 바닥을 무작위로 돌아다님(1.5~4초 쉼, 호루라기).
  - 관장님: 카운터 옆 → 출석 체크기 앞 → 게시판 앞을 천천히 순회(4~8초 쉼).
  - 직원: 아래쪽 바닥을 사각형으로 돌며 걸레질(걸레가 걸음에 맞춰 흔들림).
  - 모두 같은 노란 조끼 유니폼. 내 캐릭터가 1.3칸 안에 오거나 말하는 중이면 멈춰서 쳐다본다.
  - NPC 를 누르면 내 캐릭터가 그 옆 칸으로 걸어가고 NPC 가 말한다(`onNpcTalk`). 회원처럼 길을 막지는 않는다.
- [gymMap/GymMap.tsx](../frontend/src/components/gymMap/GymMap.tsx): 역할 이름표(노란 테두리, 닉네임·레벨 없음), 화이트보드색 말풍선 3.4초.
  - 대사는 내 **실제 기록**으로: 관장님 = 오늘 출석 여부 · 연속 일수, 코치 = 이번 주 남은 날(7 − 운동한 날) 또는 운동 팁, 직원 = 안내 문구. 지어낸 숫자 없음.
  - 15초마다 코치나 직원이 혼잣말(탭이 숨겨졌거나 누가 말하는 중이면 쉼, 동작 줄이기 설정이면 끔).
- `gymMap.css`: `.gm-npc`, `.gm-bubble`.

**확인한 방법**
- 타입 검사 0, 린트 증가 없음.
- 미리보기(로그인 전)에서 세 명의 이름표가 지도 위에 뜨는 것, 코치를 누르면 "코치 세트 사이 휴식은 1~2분이면 충분해요." 말풍선이 생기는 것을 확인.
- **아직 못 한 것**: 미리보기 창이 가려져 애니메이션이 멈춘 상태라 실제로 걸어 다니는 모습은 화면으로 못 봤다. 로그인 상태 대사(연속 일수 · 남은 날), 휴대폰 터치.

---

## 2026-10-11 · 앱 전체 점검 후 일괄 수정 — 보안 · 막힘 · 가짜 숫자 · 문구 · 성능

**불편**
사용자가 "앱 전체에서 바꿔야 할 것을 다 말해 달라"고 했고, 점검 결과(보안 11 · 버그/막힘 13 · 구조 7 · 가짜 숫자/문구 6 · 문구/디자인 6 · 성능 7)를 모두 고치기로 했다.

**원인**
화면 확인(로그인 상태 크롬) + 코드 점검(프론트 40건, 백엔드·실시간 30건). 항목별 근거(`파일:줄`)는 세부 기록에 있다.

**고친 방법**
- 영역별 세부 기록(어떤 코드를 어떻게 바꿨는지): [docs/fixes/](fixes/README.md)
- 공용 부품 추가: `frontend/src/lib/toast.ts`(alert 대신 토스트), `frontend/src/lib/httpError.ts`("HTTP 500"·서버 원문·영어 오류 → 한국어 문장).
- `hooks/useCountUp.ts`: 탭이 숨겨져 있으면 requestAnimationFrame 이 멈춰 숫자가 0 에 머물렀다(운동 모임 화면 위쪽 "내 모임 0 · 전체 0"의 원인, 백엔드 점검에서 확인). 숨겨진 탭이면 바로 목표 값, 그 밖에도 `duration+150ms` 뒤 목표 값으로 맞추는 안전장치.
- 영역 사이 마무리(메인 세션):
  - 리프레시 토큰이 httpOnly 쿠키로만 오가게 바뀌어, `Login.tsx`(`storeSession`), `ProtectedRoute.tsx`, `Header.tsx` 에 남아 있던 `refreshToken` 저장·복사 줄을 지웠다.
  - `JwtUtil.java`: 코드는 `jwt.access-expiration-ms` 를, 설정 파일은 `jwt.access.expiration-ms` 를 써서 설정값이 무시되고 코드 기본값이 쓰였다 → 두 이름 모두 읽게(`${jwt.access.expiration-ms:${jwt.access-expiration-ms:900000}}`, refresh 도 같음). 운영 값은 기본값과 같아 동작 변화 없음, 로컬은 리프레시 14일로 바뀜.
  - `Home.tsx`: 실시간 서버 주소를 `lib/realtime.ts` 의 `REALTIME_URL` 로 통일, 배포에 없으면 라운지 인원 조회를 건너뜀. "운동모임" → "운동 모임".
- 이름 통일(제품 결정): 운동 모임 · 공동구매 · 응원. 홈 지도(`gymMap/GymMap.tsx`, `engine.ts`)의 "운동모임/크루" 문구를 "운동 모임/모임"으로.
- 사용자 결정: 안 쓰는 파일 삭제 허용, 멤버 명단은 로그인한 사람만, 갤러리 "촬영 문의" 버튼 제거.

**확인한 방법**
- 영역 여섯 개 모두 완료. 각 기록에 항목별 diff 와 확인 결과가 있다:
  [backend-security](fixes/2026-10-11-backend-security.md) · [backend-data](fixes/2026-10-11-backend-data.md) · [realtime-lounge](fixes/2026-10-11-realtime-lounge.md) · [frontend-shell](fixes/2026-10-11-frontend-shell.md) · [frontend-pages](fixes/2026-10-11-frontend-pages.md) · [frontend-community](fixes/2026-10-11-frontend-community.md)
- `bash scripts/verify.sh`: 타입 0 오류, 바뀐 파일 린트 증가 없음, 빌드 통과.
- 백엔드 `test`(local 프로필) 7개 통과(새 `RefreshTokenServiceTest` 5개 포함). 실시간 서버 `tsc` · `build` 통과.
- 새 코드로 서버 재시작 후 직접 호출: 입장권 발급 로그인 없이 401, `/actuator/health` 401, 허용 안 된 출처 CORS 403, 로비 지표 200.
- 로그인 상태(사용자 크롬):
  - 출석 화면에서 "오늘의 운동 체크"가 맨 위.
  - 베타 안내 "닫기" 뒤 다른 화면에서 다시 안 뜸.
  - 운동 모임 위쪽 숫자가 목록과 일치(내 모임 2 · 전체 2 · 참여 3).
  - 캐릭터 응답에 경험치(`exp 20 / 다음 레벨까지 80 · 진행 0.2`).
  - 라운지가 입장권으로 접속(실시간 서버 로그 `join p09cb… level=88 tier=MASTER` — 이메일 대신 공개 id, 레벨은 서버가 보증), 게임 화면이 맨 위, 캐릭터 머리 위 "다시 시작해요".
- **아직 못 한 것**:
  - Google 로그인 직후부터 15분 넘게 지나서 자동 갱신(쿠키 회전)되는지.
  - 두 계정으로 친구 검색 · 1:1 채팅.
  - 관리자 화면.
  - 카카오톡 인앱 브라우저 안내(실기기).
  - 공동구매 영수증 권한.
  - 휴대폰 실기기.
- **사용자가 직접 할 일**:
  - Gmail 앱 비밀번호 재발급.
  - DB 비밀번호 · 운영 `JWT_SECRET` 교체(예전 값이 git 기록에 있음).
  - 배포 환경변수: 백엔드+실시간 `REALTIME_TICKET_SECRET`(같은 값, 32자 이상), 실시간 `NODE_ENV=production` · `ORIGIN`, 프론트 `VITE_API_BASE` · `VITE_REALTIME_URL`(없으면 배포 빌드가 멈춤), `CORS_ALLOWED_ORIGINS` 는 정확한 주소만.
  - 운영 서버 시간대 확인(UTC 였다면 저장 시각이 9시간 어긋남).
  - 예전 공동구매 영수증 파일(공개 갤러리 폴더) 처리.
  - git 기록 정리는 따로 결정.

---

## 2026-10-11 · 메인 화면이 "카드 쌓인 웹페이지"라 게임 느낌이 겉모습에서 멈춘다 → 헬스장 지도

**불편**
짐 플로어(v2)로 질감과 색은 바뀌었지만 첫 화면은 여전히 카드가 위아래로 쌓인 페이지였다. 출석을 해도 게임처럼 터지는 순간이 없고, 로그인 전에는 캐릭터 자리가 빈 박스로 보였다. 사용자가 시안(claude.ai 아티팩트 "득근 헬스장 지도")을 보고 이 방향을 골랐다.

**원인(디자인 판단)**
- 앱의 핵심 루프(출석 → 캐릭터 → 라운지)가 화면 구조에 드러나지 않고 링크 목록으로만 있었다.
- 출석 완료 반응(`showReaction`)이 체크 표시가 잠깐 튀는 정도였다.

**고친 방법**
- 홈 첫 화면 오른쪽(모바일은 제목 아래)의 "이번 주 바벨" 자리를 **위에서 내려다본 픽셀 헬스장**으로 바꿨다.
  - [components/gymMap/engine.ts](../frontend/src/components/gymMap/engine.ts): 캔버스 256×416(16×26칸) 그림, 칸 단위 길찾기(BFS), 걷기, 출석 연출. React 와 분리.
  - [components/gymMap/GymMap.tsx](../frontend/src/components/gymMap/GymMap.tsx) + `gymMap.css`: HUD(레벨 · 이번 주 원판 7칸 · 연속 출석), 장소 이름표, 기구 앞에 서면 올라오는 창, 바로 가기 4개.
- 장소 → 기존 화면(라우트는 그대로): 출석 체크기 `/attendance` · 파워랙 `/mypage` · 거울 `/mypage`(내 캐릭터 그대로 표시) · 화이트보드 `/events`(진행 중 이벤트 3개) · 라운지 `/lounge` · 러닝머신 `/crew` · 게시판 `/brag` 등.
- **지도에 그리는 건 실제 데이터만**: 바벨 원판 = 이번 주 운동한 날(기존 `weekStats.workoutDays`, 색 순서 `gym/plates.ts`), 출석 체크기 화면 = 오늘 출석 여부, 라운지 벤치에 앉은 사람 = 실시간 라운지 인원(최대 3명, 이름 없음), 내 캐릭터 색 = MBTI 계열(AvatarRenderer 규칙과 같음). 시안의 가짜 이름·말풍선·경험치는 넣지 않았다(API 에 경험치가 없어서 HUD 는 "이번 주 원판"으로 바꿈).
- 출석하고 홈으로 돌아오면(기존 `attendanceCompletedAt` 신호) 출석 체크기 앞에서 원판이 날아가 바벨에 꽂히고, 화면이 흔들리고, 캐릭터가 바벨을 머리 위로 든다. `prefers-reduced-motion` 이면 흔들림 · 가루 없음.
- 닫힌 아래 창이 내용 없이 지도 바닥에 얇은 띠로 비칠 수 있어(로그인 상태 크롬에서 발견) 닫혀 있을 땐 `visibility: hidden` 으로 완전히 숨김.
- 노트북 화면(높이 731px)에서 지도 위쪽이 잘려 보여, 데스크톱에서는 화면 높이에 맞춰 지도 폭을 줄인다(`.hero-map .gm-app`, 최소 300px).
- 걷는 속도: 처음 1초에 7칸 → 사용자가 "더 빠르게"를 요청해 **13칸**으로(`WALK_SPEED`, 다리 움직임도 같이 빠르게). 입구에서 출석 체크기까지 약 0.3초, 지도 끝에서 끝까지 약 2초.
- 걷는 게 느리다는 단점은 아래 **바로 가기**(걷지 않고 0.5초 안에 이동해 창 열기)로 메웠다. 모바일 하단 고정 버튼(출석하기 · 운동모임)도 그대로 둔다.
- 모바일에서는 히어로 설명문과 버튼을 숨겨 지도가 첫 화면에 바로 보이게 했다(같은 버튼이 바로 가기와 하단 고정 버튼에 있다).

**확인한 방법**
- `bash scripts/verify.sh`: 타입 0 오류, 바뀐 파일 린트 증가 없음, 빌드 통과.
- 로그인 없이 브라우저(데스크톱 1280px · 모바일 375px)에서: 지도 그리기, 장소 이름표 누르기 → 캐릭터가 길을 따라 걸어가 노란 테두리 + 아래 창 열림(출석 체크기 · 라운지), 모바일 가로 스크롤 없음(문서 폭 375).
- **아직 못 한 것**
  - 로그인 상태(사용자 크롬): HUD 에 실제 레벨(LV 88) · 이번 주 0/7 · 연속 0일이 나오는 것은 확인. 크롬 창이 뒤에 가려져(`visibilityState: hidden`) 애니메이션이 멈춰 있어서 **걷기 · 거울 속 캐릭터 · 출석 후 원판 연출**은 아직 못 봤다.
  - 실제 휴대폰에서 터치 · 진동.
  - 실시간 서버가 꺼져 있어 라운지 벤치에 사람이 앉는 모습은 못 봤다(인원 0 → 빈 벤치).

---

## 2026-10-11 · 하네스 구성 — 수정할 때마다 기록·검증이 빠지지 않게

**불편** 고친 내용이 대화에만 남고 저장소에는 "무엇이 왜 바뀌었는지"가 남지 않았다. 검증도 그때그때 손으로 해서 빠뜨리기 쉬웠다.

**고친 방법**
- [CLAUDE.md](../CLAUDE.md): 작업 루프(원인 증명 → 수정 → 검증 → 화면 확인 → 기록), 로컬 실행법, 디자인 시스템 규칙, 알려진 함정.
- [scripts/verify.sh](../scripts/verify.sh): 타입 검사 + 바뀐 파일 린트를 원본(HEAD)과 비교([frontend/scripts/lint-diff.mjs](../frontend/scripts/lint-diff.mjs), ESLint API 로 한 프로세스에서) + 빌드. 처음엔 파일마다 eslint 를 따로 띄워 10분을 넘겨서 바꿨다.
- [.claude/hooks/require-fix-log.sh](../.claude/hooks/require-fix-log.sh) + [.claude/settings.json](../.claude/settings.json): Stop 훅. `frontend/src`·`backend/src` 파일이 이 기록보다 새것이면 Claude 가 작업을 끝내지 못하고 기록을 먼저 쓰게 한다(한 번 이어 쓴 뒤엔 다시 막지 않음).
- `.claude/launch.json`: 프론트·백엔드(local 프로필)·실시간 서버 실행 설정. `.claude/settings.local.json`(개인 설정)은 `.gitignore` 에 추가.

**확인한 방법**
- 훅을 표준입력으로 시험: 기록이 최신 → 통과(0), 코드가 더 새것 → 차단(2)과 파일 목록 안내, 이어 쓰는 중(`stop_hook_active`) → 통과(0).
- `bash scripts/verify.sh --quick` 42초, 바뀐 파일 62개 전부 "늘어난 파일 없음", ✅ 통과. 빌드 포함 약 1분 15초.
- **아직 못 한 것**: 훅은 새 설정을 읽는 다음 세션부터 동작할 수 있다.

---

## 2026-10-11 · 출석 인증 카드 공유가 매번 "차단되었거나 취소되었습니다"로 실패

**불편**
출석하고 사진을 찍은 뒤 "원클릭 공유"를 누르면 `자동 공유가 차단되었거나 취소되었습니다` 알림이 계속 떴다. 다시 눌러도 또 떴다. 사용자가 많이 빠져나간 지점으로 본다.

**원인**
브라우저는 사용자가 **방금** 버튼을 누른 직후에만 공유 창(`navigator.share`)을 열어 준다(transient user activation). 기존 흐름은 이 조건을 세 번 깼다.

1. 출석 화면 `quickShare`([Attendance.tsx](../frontend/src/pages/Attendance.tsx))가 서버에서 공유 링크를 받은 **뒤에**(`await ensureShareSlug()`) `window.open` 으로 새 탭을 열었다. 이미 기다린 뒤라 모바일에서는 팝업 차단에 걸리기 쉬웠다.
2. 새 탭은 `?auto=share` 로 열렸고, 페이지가 로드되고 사진이 준비되면 **아무도 누르지 않았는데** `quickShare()` 를 불렀다. Web Share 규칙상 항상 `NotAllowedError` → 그 알림.
3. 사용자가 직접 다시 눌러도, 공유 창을 열기 전에 1080×1350 카드를 html2canvas 로 2.5~3배 해상도로 렌더링했다. 측정값(PC): 렌더 850ms + PNG 600ms = **1.45초**, 2700×3375. 폰에서는 몇 배 더 걸려 활성화 인정이 만료됐다.
4. 사용자가 공유 창을 그냥 닫아도(`AbortError`) 같은 알림이 떴다. 취소와 차단을 구분하지 않았다.

**고친 방법** — [AttendanceShareView.tsx](../frontend/src/pages/AttendanceShareView.tsx), [Attendance.tsx](../frontend/src/pages/Attendance.tsx)
- **카드 이미지를 미리 만든다.** 카드 모양(`cardSignature`)이 바뀌면 400ms 뒤 백그라운드에서 렌더링해 `preparedFile` 에 보관한다.
- **공유 버튼은 기다리지 않는다.** `quickShare` 안에서 `navigator.share` 를 호출하기 전에 `await` 가 하나도 없다. 준비 중일 때는 버튼이 "카드 준비 중..."으로 잠긴다.
- **자동 공유를 없앴다.** `?auto=share` 로 들어오면 공유를 시도하지 않고, 카드가 준비되면 "카드가 준비됐어요. 공유하기를 눌러 주세요" 안내와 함께 버튼을 노란 테두리로 깜빡인다. (`?auto=save` 는 다운로드라 사용자 조작이 필요 없어서 준비되는 대로 저장)
- **새 탭 대신 같은 탭으로 이동**한다(`window.location.assign`).
- **오류를 구분한다.** `AbortError`(사용자가 닫음)는 조용히 넘어가고, `NotAllowedError` 는 "한 번 더 눌러 주세요", 그 외 실패는 카드를 대신 저장해 준다. 공유 창이 없는 브라우저(대부분의 PC)는 카드 저장 + 링크 복사. `alert` 대신 화면 안 안내 문구(`.share-notice`)로 보여 준다.
- **저장 해상도를 낮췄다.** 공유용은 1080 기준 1배(1080×1350). 저장 배율은 최대 2배(`CAPTURE_SCALE`). 같은 조건 측정값: 렌더 277ms + PNG 91ms = **0.37초**, 191KB.
- **사진을 끝내 못 불러와도 공유할 수 있게** 했다. 예전엔 `mediaLoadFailed` 면 버튼이 "이미지 반영 실패"로 영영 잠겼다. 이제 사진 없는 카드로 만들고 안내만 띄운다.

**확인한 방법**
- 로컬(프론트 5173 · 백엔드 8080, `local` 프로필)에서 실제 공유 데이터(`/attendance/share/<slug>?auto=share&from=attendance`)로 열어 버튼 상태 변화를 시간순으로 측정: `사진 불러오는 중...`(1.1s) → `카드 준비 중...`(1.5s) → `공유하기`(5.2s, 이후 대기 단축 700→400ms). 자동 공유 시도 없음, 안내 문구 정상.
- `tsc` 통과. `eslint` 문제 수: 원본 대비 감소(any 3→2, deps 2→1).
- **아직 못 한 것**: 실제 휴대폰(iOS 사파리·안드로이드 크롬)에서 공유 창이 뜨는지. 브라우저 패널에는 `navigator.share` 가 없어 재현 불가. 다음 배포 후 폰으로 확인 필요.

---

## 2026-10-11 · 출석 카드 미리보기와 저장 이미지의 크기가 다르다

**불편**
미리보기에서는 로고가 사진을 반 넘게 가리는데, 저장한 이미지에서는 로고·문구가 작게 나왔다. 미리보기와 결과물이 다른 카드였다.

**원인**
카드 위 요소 크기가 전부 고정 px 였다(로고 188~224px, 문구 34~38px, 라벨 24~28px). 미리보기 카드 폭은 기기마다 다르고(폰 311px, PC 566px), 저장할 때는 카드를 1080px 로 다시 그린다. 측정값:

| | 카드 폭 | 로고 / 카드 폭 | 문구 크기 / 카드 폭 |
|---|---|---|---|
| 폰 미리보기 | 311px | 0.60 | 0.11 |
| PC 미리보기 | 566px | 0.33 | 0.06 |
| 저장 이미지 | 1080px | 0.17 | 0.03 |

**고친 방법** — [attendanceShare.css](../frontend/src/styles/attendanceShare.css) 맨 아래 블록
- `.share-preview { container-type: inline-size }` 로 카드를 컨테이너로 만들고, 카드 안 모든 크기(로고, 스티커, 장식, 제목, 캐릭터 칩, 스토리 안전 영역, 본문, 배지, 문구, 메타)를 `cqw`(카드 폭의 1%)로 바꿨다. 기준 폭 560px 에서 보이던 크기를 비율로 옮겼다(로고는 카드 폭의 26%).
- px 로 그려지는 아바타(`size` prop)는 칸 크기에 맞춰 늘어나게 했다.

**확인한 방법**
- 폰 폭(375px 화면, 카드 311px)과 1080px 복제본에서 같은 요소를 측정: 로고 0.258 / 0.260, 문구 0.060 / 0.060. 미리보기 = 저장본.

---

## 2026-10-11 · 사진 필터(밝기·대비·따뜻함·블러)가 저장 이미지에 안 들어간다

**불편**
미리보기에서 사진 필터를 조절해도 저장·공유한 이미지는 원본 사진이었다.

**원인**
저장 경로인 `html2canvas` 는 CSS `filter` 를 그리지 않는다. 실험: 빨간 박스에 `filter: grayscale(1)` 을 걸고 캡처 → 결과 픽셀 `(255, 0, 0)` 그대로. 반면 실패 시 대체 경로(`utils/attendanceShareCard.ts`)는 캔버스 `ctx.filter` 로 필터를 넣고 있어서, 어느 경로로 저장되느냐에 따라 결과가 달랐다.

**고친 방법** — `bakeMediaFilter()` ([AttendanceShareView.tsx](../frontend/src/pages/AttendanceShareView.tsx))
- 캡처 직전에 사진을 캔버스에 필터와 함께 그려 새 이미지로 만들고(긴 변 최대 2160px, JPEG 0.92), 캡처용 복제본의 배경을 그 이미지로 바꿔 끼운 뒤 CSS filter 는 끈다. 캔버스 filter 를 지원하지 않는 옛 브라우저는 원본 그대로.
- 캡처할 때 화면의 미리보기에 `exporting` 클래스를 붙였다 떼던 동작을 없앴다(백그라운드 준비 중에 미리보기 애니메이션이 멈추는 것을 막기 위해). 복제본에만 붙인다.

**확인한 방법**
- 3072×912 사진 기준 필터 입히기 16~72ms. `tsc` 통과.
- **아직 못 한 것**: 저장된 파일을 열어 필터 적용을 눈으로 확인(브라우저 패널에서 파일 다운로드는 사용자 승인이 필요해서 생략).

---

## 2026-10-11 · 마이페이지가 "캐릭터 정보를 불러오는 중입니다"에서 멈춘다

**불편**
마이페이지에 들어가면 캐릭터를 불러온다는 문구만 계속 떴다.

**원인**
- 직접 원인: 로컬 백엔드(8080)와 실시간 서버(4001)가 꺼져 있었다. 프론트만 떠 있어 API 요청이 전부 실패.
- 숨은 문제: 마이페이지는 캐릭터가 없으면 로딩 실패든 아니든 "불러오는 중"만 보여 줬다. 실패해도 사용자는 알 수 없고 다시 시도할 방법도 없었다(원래부터 있던 동작).

**고친 방법** — [MyPage.tsx](../frontend/src/pages/MyPage.tsx)
- 불러오기를 `loadAll()` 로 묶어 처음 진입과 "다시 시도"가 같은 순서로 불러오게 했다.
- 서버가 꺼졌거나 네트워크가 끊긴 경우(`TypeError`/`Failed to fetch`)는 "서버에 연결하지 못했어요. 잠시 후 다시 시도해 주세요." + **다시 시도** 버튼.
- 캐릭터 영역은 불러오는 동안만 로딩 표시, 실패하면 "캐릭터 정보를 불러오지 못했어요." + 다시 시도.

**확인한 방법**
- `tsc` 통과, `eslint` 문제 수 원본과 같음.
- **아직 못 한 것**: 실패 화면을 실제로 띄워 보기(로그인 상태에서 백엔드를 꺼야 함).

---

## 2026-10-10 · 캐릭터가 디자인과 따로 논다 → 픽셀 리프터로 다시 그림

**불편**
캐릭터 카드에서 아바타 주변에 네모난 노란 안개가 끼고, "탈락위기" 배지가 얼굴을 가리고, 발이 플랫폼 속에 묻혔다. 그림체 자체도 새 디자인(짐 플로어)과 맞지 않았다.

**원인**
- 아바타 `<g>` 에 걸린 네온 글로우 `drop-shadow(0 0 최대 80px 안팎)` 와, SVG 영역(144×192)보다 큰 오라 링·스킬 배경 타원이 가장자리에서 잘리며 사각형 안개처럼 보였다.
- 티어별로 채도·밝기를 올리는 필터(MASTER 는 `saturate(1.7) brightness(1.2)`)가 색을 노랗게 날렸다.
- 위험 배지는 예전 네온 그라데이션 알약이고 머리 위치(`top:-10px`)에 겹쳤다.

**고친 방법**
- [pixelAvatar.ts](../frontend/src/components/avatar/pixelAvatar.ts) 새로 작성: 24×32 그리드에 리프터를 그리고 1px 검정 외곽선을 자동으로 두른다. 데이터 → 그림 규칙:
  - 근육 성장치 → 4단계 체형(어깨·팔·다리 두께), 체지방 → 허리
  - 진화 단계 → 자세: 1~2 서기, 3~5 양팔 알통, 6~8 바벨 오버헤드(원판 빨강→파랑→노랑 순으로 증가)
  - 티어 → 장비: 손목 랩 → 벨트 → 무릎 보호대 → 헤어밴드 → 금 버클·초크 손 → 챔피언 벨트 → 금 신발
  - 진화 갈래 → 민소매 색(TITAN 빨강, BLAZE 노랑, PHANTOM 파랑), 없으면 MBTI
  - 휴식 → 수건·감은 눈·Zz, 출석 위험 → 땀방울·처진 입, 스킬 → 초크 가루·충격파·가슴 마크·반짝임
- [AvatarRenderer.tsx](../frontend/src/components/avatar/AvatarRenderer.tsx) 는 props 를 그대로 두고 그리는 부분만 교체 → 아바타를 쓰는 모든 화면이 함께 바뀜.
- [avatar.css](../frontend/src/components/avatar/avatar.css): 티어 색 필터 제거, 배지를 v2 칩(탈락위기 빨강·경고 노랑·휴식 파랑)으로, 머리 위로 이동. 픽셀 효과 애니메이션 추가.
- [CharacterCard.tsx](../frontend/src/components/CharacterCard.tsx): 발이 플랫폼 윗면에 닿게, 종합 점수 게이지를 초록→노랑→빨강(높을수록 위험처럼 보임)에서 노랑 하나로.
- 확인용 개발 전용 페이지 `/dev/avatars` ([DevAvatars.tsx](../frontend/src/pages/DevAvatars.tsx), `import.meta.env.DEV` 일 때만 라우트).

**확인한 방법**
- `/dev/avatars` 에서 단계 1~8, 티어 8종, 근육 4단계, 성별, 휴식·경고·탈락위기, 갈래별 스킬 변형을 눈으로 확인. 배포 빌드에 갤러리가 포함되지 않음을 확인.
- **아직 못 한 것**: 로그인 상태의 마이페이지 캐릭터 카드 안에서의 모습. 예전 아바타 부품(`Arms`·`Head`·`Legs`·`Torso`·`Effects`.tsx)은 더 이상 쓰이지 않음 — 삭제 여부 결정 필요.

---

## 2026-10-09 ~ 10 · UI 전면 리디자인 "짐 플로어(v2)"

**불편(디자인 평가에서 나온 것)**
반투명 유리 카드·핑크→보라 그라데이션·네온 글로우의 흔한 AI 랜딩 스타일. 페이지마다 다른 레퍼런스를 쓴 것처럼 톤이 다름(코드에 서로 다른 hex 색 150개, 서체 6종). 한글이 단어 중간에서 줄바꿈, 넓은 자간의 작은 라벨 남용, 카드 안 카드 안 카드, 이모지 아이콘, 개발자용 문구(`/api/...`, `ROLE_ADMIN`) 노출, 핵심 기능(출석·라운지)이 메뉴에서 보이지 않음.

**고친 방법** (디자인 시안: claude.ai 아티팩트 "득근득근 게임 UI 시안" v2)
- 콘셉트: 헬스장 소재 — 고무 매트 바닥, 볼트 박힌 철판, 화이트보드, 메이플 플랫폼, 국제 규격 원판 색. 대표 요소는 "바벨이 곧 진행 바".
- 전역: [tailwind.config.js](../frontend/tailwind.config.js) 에서 색 계열을 다시 정의(회색→철판, 핑크·보라→원판 빨강, 시안·주황→원판 노랑, 초록→원판 초록, 파랑→원판 파랑)해서 40여 개 페이지가 클래스 수정 없이 한 번에 바뀌게 함. 모서리 각지게, 그림자는 블러 없는 오프셋, `backdrop-blur` 0. 서체 Black Han Sans(제목)·Big Shoulders(숫자)·IBM Plex Sans KR(본문)·Nanum Pen Script(화이트보드).
- [index.css](../frontend/src/index.css): 공통 부품 `.dg-steel` `.dg-well` `.dg-rubber` `.dg-whiteboard` `.dg-platform` `.dg-btn(-primary|-steel)` `.dg-chip`, 인터랙션 `.dg-rise` `.dg-pop` `.dg-lift` `.dg-plate-in` `.dg-loading-plates`, `word-break: keep-all`, 노란 포커스 외곽선, 움직임 줄이기 설정 존중.
- 장식용 블러 원(blur-3xl) 40개 삭제.
- 헤더·로고(25kg 원판), 홈(이번 주 운동 일수만큼 원판이 끼워지는 바벨, 화이트보드 할 일, 누르면 들어 올리는 바벨), 그 외 페이지는 화면별로 나눠 적용(출석·라운지·AI/인바디·커뮤니티 23개·마이페이지/관리자/공통 위젯).
- 공통 인터랙션 도구: `useCountUp`, `useInView`(callback ref 로 늦게 그려지는 요소도 관찰), `CountUp`, `Barbell`, 초크 가루(`lib/chalkBurst.ts`).

**확인한 방법**
- `npm run build` 통과, `tsc` 0 오류, 바꾼 파일들 `eslint` 문제 수가 원본보다 늘지 않음.
- 홈·소개·프로그램·로그인·403·공유 페이지를 데스크톱과 모바일(375px)에서 직접 확인, 가로 넘침 없음.

---

## 2026-10-10 · 로컬 백엔드가 "DataSource url 없음"으로 안 뜬다

**불편** `./gradlew bootRun` 이 `Failed to configure a DataSource` 로 실패.

**원인** PC 환경변수 `SPRING_PROFILES_ACTIVE=mysql` 이 걸려 있어 `application.properties` 의 기본값(`local`)을 덮어썼고, `mysql` 프로필 설정 파일은 없다.

**고친 방법** 실행할 때만 `SPRING_PROFILES_ACTIVE=local` 로 덮어쓴다. `.claude/launch.json` 의 `backend` 설정에 넣어 둠. (환경변수 자체는 다른 프로젝트에서 쓸 수 있어 건드리지 않음)

---

## 남은 문제

할 일은 GitHub 이슈에 있다: https://github.com/toadsam/Ajou_MuscleUp/issues (급한 순서는 라벨 `P1` · `P2` · `P3`).
여기 있던 표는 2026-12-28 에 이슈로 옮겼다. 위 기록들이 말하는 "남은 문제 표"는 이제 이슈를 가리킨다.

- 이슈로 올리지 않은 것 하나: 식단 사진의 양 추정 정확도(`OpenAiFoodPhotoRecognizer` 프롬프트). 끝나는 조건이 없는 지켜보는 항목이라, 자꾸 틀리는 음식이 보이면 그 사례로 이슈를 올린다.

---

## 기록 양식

```markdown
## YYYY-MM-DD · 한 줄 제목 (사용자가 겪은 증상으로)

**불편** 사용자가 실제로 겪은 것. 화면 문구가 있으면 그대로.

**원인** 왜 그랬는지. 추측이 아니라 근거(코드 위치, 측정값, 실험 결과).

**고친 방법** 무엇을 어떻게 바꿨는지와 파일 링크. 왜 그 방법을 골랐는지.

**확인한 방법** 어떻게 검증했는지(명령, 측정값, 확인한 화면).
**아직 못 한 것** 확인하지 못한 부분은 숨기지 말고 적는다.
```
