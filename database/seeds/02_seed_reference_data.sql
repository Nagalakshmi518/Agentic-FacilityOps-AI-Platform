-- Canonical PostgreSQL reference seed helper aligned with Flyway V1-V4 12-table schema.
-- Note: Flyway V2__seed_sample_data.sql runs automatically on Spring Boot startup against PostgreSQL.
-- Users are seeded automatically by DataInitializer with BCrypt password hashing.

INSERT INTO facilities (id, code, name, facility_type, city, address, total_area_sqft, floors, max_occupancy, status)
VALUES
    ('11111111-1111-1111-1111-111111111101', 'TOWER-A', 'Infosys Innovation Tower A', 'OFFICE_TOWER', 'Bengaluru', '44 Electronics City Phase 1', 145000.0, 8, 950, 'ACTIVE'),
    ('11111111-1111-1111-1111-111111111102', 'DC-WEST', 'Campus Core Data Center', 'DATA_CENTER', 'Pune', 'Hinjewadi Phase 2 Block C', 48000.0, 3, 120, 'ACTIVE')
ON CONFLICT (code) DO NOTHING;

INSERT INTO assets (id, facility_id, asset_tag, name, asset_type, zone_name, manufacturer, rated_power_kw, status, installed_at)
VALUES
    ('22222222-2222-2222-2222-222222222201', '11111111-1111-1111-1111-111111111101', 'CHILLER-01', 'Centrifugal Chiller Unit 1', 'HVAC_CHILLER', 'Central HVAC Plant', 'Trane', 210.0, 'WARNING', NOW() - INTERVAL '700 days'),
    ('22222222-2222-2222-2222-222222222202', '11111111-1111-1111-1111-111111111101', 'AHU-F3-01', 'Air Handling Unit Floor 3', 'AHU', 'Engineering Bay Floor 3', 'Carrier', 45.0, 'OPERATIONAL', NOW() - INTERVAL '520 days')
ON CONFLICT (asset_tag) DO NOTHING;
