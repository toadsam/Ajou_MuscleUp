# 인바디 하루 열량 · 영양 계산의 근거 (#102)

`backend/.../service/inbody/InbodyPlanRules.java` 의 계수가 어디서 왔는지 적는다. 2027-01-02 조사.
모두 건강한 성인 기준이다. 값을 바꿀 때는 이 표와 코드 주석을 같이 고친다.

## 값과 출처

| 항목 | 값 | 출처 | 확인한 방법 |
|---|---|---|---|
| 활동 계수 | 1.5 | 2020 한국인 에너지필요추정량(J Nutr Health 2021;54(6):573-583, doi 10.4163/jnh.2021.54.6.573) 표 3: 이중표식수법으로 잰 한국 성인(20~49세) 남 1.55 · 여 1.46, "대부분 1.40~1.60 사이의 저활동적". FAO/WHO/UNU Human Energy Requirements(2001) 표 5.3: 앉아서 생활하거나 가벼운 활동 1.40~1.69 | 원문 |
| 감량 시 줄이는 열량 | 하루 500kcal | NHLBI Managing Overweight and Obesity in Adults: Systematic Evidence Review(2013) ES1: 500 또는 750kcal 줄이기. 대한비만학회 2020 진료지침: 500~1,000kcal 줄이면 주 0.5~1.0kg | NHLBI 는 원문. 대한비만학회 지침은 이를 인용한 종설(Arch Obes Metab 2023;2(1):11-16)로 확인 — 학회 사이트의 지침 PDF 는 열리지 않았다 |
| 보수적 강도 · 재구성 유형 | 하루 300kcal | 근거 범위(500~)보다 작게 잡은 판단 | |
| 열량 하한 | 여 1,200 · 남 1,500kcal, 그리고 기초대사량 이상 | NHLBI(2013) ES1: 보통 여 1,200~1,500 · 남 1,500~1,800kcal 처방. 800kcal 미만은 의학적 감시가 필요 | 원문 |
| 감량 속도 | 주 0.5kg 이하 | 위 지침(500kcal 에 주 0.5kg)에서 따라 나온다 | |
| 단백질 | 체중 1kg 당 1.6g | ISSN Position Stand: protein and exercise(J Int Soc Sports Nutr 2017;14:20, doi 10.1186/s12970-017-0177-8): 1.4~2.0g/kg. Morton 등(Br J Sports Med 2018;52(6):376-384, doi 10.1136/bjsports-2017-097608): 약 1.6g/kg 을 넘으면 더 보탬이 되지 않는다 | 초록 원문(PubMed) |
| 단백질 하한 | 체중 1kg 당 0.91g | 2020 한국인 영양소 섭취기준 권장섭취량(J Nutr Health 2022;55(1):10-20, doi 10.4163/jnh.2022.55.1.10) | 원문 |
| 단백질 상한 | 열량의 25% | 판단. 한국인 영양소 섭취기준의 일반인 범위는 7~20% 지만 운동하는 사람 기준과 맞지 않아 25% 까지 둔다. 위 국내 종설이 고단백식을 25~30% 로 정의한다 | 사용자 결정 2027-01-02 |
| 지방 | 열량의 25%(탄수화물 55% 를 지키려면 20% 까지) | 2020 한국인 영양소 섭취기준 15~30% | 인용한 자료로만 확인 |
| 탄수화물 | 남은 열량 | 같은 기준 55~65%(J Nutr Health 2021;54(6):584-593) | 원문 |
| 기초대사량 추정 | Mifflin-St Jeor 공식 | 위 국내 종설에 실린 식. 결과지에 기초대사량이 없을 때만 쓴다 | 원문(종설) |

## 근거가 없어 넣지 않은 것

- **증량할 때 더 먹을 열량**: Slater 등(Front Nutr 2019;6:131, doi 10.3389/fnut.2019.00131) 초록 — 근육 증가에 필요한 구체적인 잉여 열량은 알려져 있지 않다. 줄이지 않는 것까지만 계산한다.
- **근육량 목표**: 지금 값 유지로만 둔다.
- **활동량 입력**: 화면이 묻지 않아 가벼운 활동으로 고정했다. 입력을 받게 되면 위 에너지 논문의 단계(비활동적 · 저활동적 · 활동적 · 매우 활동적)를 쓴다.

## 자료끼리 맞지 않는 곳

한국인 영양소 섭취기준의 단백질 범위(7~20%)는 일반인 기준이라, 체중이 많이 나가고 열량을 줄이는 사람에게 1.6g/kg 을 주면 20% 를 넘는다.
예: 83.7kg, 하루 1,980kcal → 1.6g/kg 이면 134g(27%). 25% 에서 잘라 124g 이 된다. 이때 탄수화물 55% 를 지키려고 지방은 20% 로 내려간다.

## 링크

- https://koreascience.kr/article/JAKO202108360693676.pdf
- https://www.fao.org/4/y5686e/y5686e07.htm
- https://www.nhlbi.nih.gov/sites/default/files/media/docs/obesity-evidence-review.pdf
- https://koreascience.or.kr/article/JAKO202318136537059.pdf
- https://pubmed.ncbi.nlm.nih.gov/28642676/
- https://pubmed.ncbi.nlm.nih.gov/28698222/
- https://koreascience.kr/article/JAKO202210242857035.pdf
- https://koreascience.or.kr/article/JAKO202108360690675.pdf
- https://pubmed.ncbi.nlm.nih.gov/31482093/
