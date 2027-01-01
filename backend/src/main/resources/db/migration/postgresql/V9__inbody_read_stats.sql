-- 인바디 숫자 읽기가 얼마나 틀리는지 보는 집계(#101).
-- 칸 이름과 횟수만 둔다. 누가 했는지 · 값 · 사진은 남기지 않는다(사용자를 가리키는 칸이 없다).
--   read_count      AI 가 그 칸에 값을 돌려준 횟수
--   corrected_count 그 값을 사용자가 다른 숫자로 고친 횟수
--   filled_count    AI 가 비워 둔 칸을 사용자가 직접 채운 횟수
CREATE TABLE IF NOT EXISTS inbody_read_stats (
    metric_key      VARCHAR(40) PRIMARY KEY,
    read_count      BIGINT NOT NULL DEFAULT 0,
    corrected_count BIGINT NOT NULL DEFAULT 0,
    filled_count    BIGINT NOT NULL DEFAULT 0
);

INSERT INTO inbody_read_stats (metric_key) VALUES
    ('height_cm'), ('weight_kg'), ('skeletal_muscle_kg'), ('body_fat_kg'), ('body_fat_percent'),
    ('bmi'), ('bmr_kcal'), ('visceral_fat_level'), ('inbody_score')
ON CONFLICT (metric_key) DO NOTHING;
