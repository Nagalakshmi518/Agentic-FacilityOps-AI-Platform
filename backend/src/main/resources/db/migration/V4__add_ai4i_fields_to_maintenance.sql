-- Extend maintenance_records for AI4I 2020 features & transparent rule-based health score
ALTER TABLE maintenance_records
    ADD COLUMN IF NOT EXISTS air_temp_c DOUBLE PRECISION,
    ADD COLUMN IF NOT EXISTS rotational_speed_rpm INTEGER,
    ADD COLUMN IF NOT EXISTS torque_nm DOUBLE PRECISION,
    ADD COLUMN IF NOT EXISTS tool_wear_min INTEGER,
    ADD COLUMN IF NOT EXISTS rule_health_score DOUBLE PRECISION CHECK (rule_health_score IS NULL OR (rule_health_score >= 0 AND rule_health_score <= 100));

UPDATE maintenance_records
SET air_temp_c = 27.5, rotational_speed_rpm = 1340, torque_nm = 62.0, tool_wear_min = 210, rule_health_score = 54.0
WHERE id = '55555555-5555-5555-5555-555555555501';

UPDATE maintenance_records
SET air_temp_c = 24.0, rotational_speed_rpm = 1540, torque_nm = 38.5, tool_wear_min = 42, rule_health_score = 94.3
WHERE id = '55555555-5555-5555-5555-555555555502';
