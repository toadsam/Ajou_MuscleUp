-- 출석 기록의 강도 · 자랑 멘트 칸을 지운다 (#94 후속).
--
-- 출석 화면에서 두 입력란을 없앴고(#94), 코드도 이 칸을 읽거나 쓰지 않는다(PR #126, 2026-12-31 배포).
-- 메모(memo)는 러닝 · 운동 세션이 출석을 같이 남길 때 요약을 넣는 데 쓰므로 남긴다.
--
-- 되돌릴 수 없다: 예전에 적어 둔 강도 · 자랑 멘트 값이 사라진다.
-- 두 칸에는 인덱스 · 제약이 없다(V0 기준). 칸만 지운다.

ALTER TABLE attendance_logs
    DROP COLUMN IF EXISTS workout_intensity,
    DROP COLUMN IF EXISTS share_comment;
