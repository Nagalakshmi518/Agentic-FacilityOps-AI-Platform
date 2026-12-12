-- Extend energy_usage for water consumption monitoring & HVAC sub-metering analysis
ALTER TABLE energy_usage
    ADD COLUMN IF NOT EXISTS water_m3 DOUBLE PRECISION NOT NULL DEFAULT 0 CHECK (water_m3 >= 0),
    ADD COLUMN IF NOT EXISTS hvac_kwh DOUBLE PRECISION CHECK (hvac_kwh IS NULL OR hvac_kwh >= 0);

UPDATE energy_usage
SET water_m3 = 14.2, hvac_kwh = 132.0
WHERE id = '33333333-3333-3333-3333-333333333301';

UPDATE energy_usage
SET water_m3 = 26.5, hvac_kwh = 198.0
WHERE id = '33333333-3333-3333-3333-333333333302';

UPDATE energy_usage
SET water_m3 = 4.1, hvac_kwh = 22.0
WHERE id = '33333333-3333-3333-3333-333333333303';

UPDATE energy_usage
SET water_m3 = 9.4, hvac_kwh = 68.5
WHERE id = '33333333-3333-3333-3333-333333333304';
