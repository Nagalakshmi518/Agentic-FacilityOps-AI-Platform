-- ============================================================================
-- Agentic FacilityOps AI Platform - Sample Synthetic Seed Data (Flyway V2)
-- ============================================================================

INSERT INTO facilities (id, code, name, facility_type, city, address, total_area_sqft, floors, max_occupancy, status)
VALUES
    ('11111111-1111-1111-1111-111111111101', 'TOWER-A', 'Infosys Innovation Tower A', 'OFFICE_TOWER', 'Bengaluru', '44 Electronics City Phase 1', 145000.0, 8, 950, 'ACTIVE'),
    ('11111111-1111-1111-1111-111111111102', 'DC-WEST', 'Campus Core Data Center', 'DATA_CENTER', 'Pune', 'Hinjewadi Phase 2 Block C', 48000.0, 3, 120, 'ACTIVE')
ON CONFLICT (code) DO NOTHING;

INSERT INTO assets (id, facility_id, asset_tag, name, asset_type, zone_name, manufacturer, rated_power_kw, status, installed_at)
VALUES
    ('22222222-2222-2222-2222-222222222201', '11111111-1111-1111-1111-111111111101', 'CHILLER-01', 'Centrifugal Chiller Unit 1', 'HVAC_CHILLER', 'Central HVAC Plant', 'Trane', 210.0, 'WARNING', NOW() - INTERVAL '700 days'),
    ('22222222-2222-2222-2222-222222222202', '11111111-1111-1111-1111-111111111101', 'AHU-F3-01', 'Air Handling Unit Floor 3', 'AHU', 'Engineering Bay Floor 3', 'Carrier', 45.0, 'OPERATIONAL', NOW() - INTERVAL '520 days'),
    ('22222222-2222-2222-2222-222222222203', '11111111-1111-1111-1111-111111111101', 'PANEL-LOBBY-01', 'Main Atrium Access Panel', 'ACCESS_PANEL', 'Main Lobby', 'Honeywell', 2.5, 'OPERATIONAL', NOW() - INTERVAL '400 days'),
    ('22222222-2222-2222-2222-222222222204', '11111111-1111-1111-1111-111111111102', 'CRAC-DC-01', 'Precision Cooling Unit 1', 'HVAC_CHILLER', 'Server Hall A', 'Vertiv', 85.0, 'OPERATIONAL', NOW() - INTERVAL '350 days')
ON CONFLICT (asset_tag) DO NOTHING;

INSERT INTO energy_usage (id, facility_id, asset_id, zone_name, recorded_at, consumption_kwh, predicted_kwh, peak_demand_kw, power_factor, outdoor_temp_c, anomaly_detected, data_source)
VALUES
    ('33333333-3333-3333-3333-333333333301', '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222201', 'Central HVAC Plant', NOW() - INTERVAL '2 hours', 178.4, 165.0, 192.0, 0.94, 31.2, FALSE, 'SYNTHETIC_IOT'),
    ('33333333-3333-3333-3333-333333333302', '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222201', 'Central HVAC Plant', NOW() - INTERVAL '1 hour', 246.9, 168.5, 258.0, 0.89, 32.0, TRUE, 'SYNTHETIC_IOT'),
    ('33333333-3333-3333-3333-333333333303', '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222202', 'Engineering Bay Floor 3', NOW() - INTERVAL '1 hour', 41.2, 43.0, 46.5, 0.96, 32.0, FALSE, 'SYNTHETIC_IOT'),
    ('33333333-3333-3333-3333-333333333304', '11111111-1111-1111-1111-111111111102', '22222222-2222-2222-2222-222222222204', 'Server Hall A', NOW() - INTERVAL '1 hour', 81.5, 80.2, 86.0, 0.97, 29.4, FALSE, 'SYNTHETIC_IOT')
ON CONFLICT (id) DO NOTHING;

INSERT INTO occupancy_records (id, facility_id, zone_name, recorded_at, occupied_count, capacity, utilization_pct, co2_ppm, temperature_c, humidity_pct, light_lux, predicted_occupied_count, data_source)
VALUES
    ('44444444-4444-4444-4444-444444444401', '11111111-1111-1111-1111-111111111101', 'Engineering Bay Floor 3', NOW() - INTERVAL '1 hour', 142, 220, 64.5, 810.0, 22.8, 46.5, 450.0, 148, 'SYNTHETIC_IOT'),
    ('44444444-4444-4444-4444-444444444402', '11111111-1111-1111-1111-111111111101', 'Main Lobby', NOW() - INTERVAL '1 hour', 24, 140, 17.1, 495.0, 23.1, 48.0, 390.0, 20, 'SYNTHETIC_IOT'),
    ('44444444-4444-4444-4444-444444444403', '11111111-1111-1111-1111-111111111102', 'Server Hall A', NOW() - INTERVAL '1 hour', 3, 25, 12.0, 430.0, 19.5, 42.0, 300.0, 3, 'SYNTHETIC_IOT')
ON CONFLICT (id) DO NOTHING;

INSERT INTO maintenance_records (id, facility_id, asset_id, recorded_at, maintenance_type, vibration_mm_s, temperature_c, pressure_bar, runtime_hours, failure_probability, estimated_rul_hours, risk_level, notes, data_source)
VALUES
    ('55555555-5555-5555-5555-555555555501', '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222201', NOW() - INTERVAL '45 minutes', 'PREDICTIVE', 7.4, 61.5, 8.6, 6120.0, 0.68, 240.0, 'HIGH', 'Elevated bearing vibration and discharge temperature on Chiller-01.', 'SYNTHETIC_IOT'),
    ('55555555-5555-5555-5555-555555555502', '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222202', NOW() - INTERVAL '45 minutes', 'INSPECTION', 1.6, 37.2, 5.2, 3150.0, 0.08, 3800.0, 'LOW', 'AHU-F3-01 operating normally.', 'SYNTHETIC_IOT')
ON CONFLICT (id) DO NOTHING;

INSERT INTO security_events (id, facility_id, asset_id, zone_name, event_time, badge_id, event_type, after_hours, door_held_seconds, anomaly_score, severity, description, data_source)
VALUES
    ('66666666-6666-6666-6666-666666666601', '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222203', 'Main Lobby', NOW() - INTERVAL '30 minutes', 'EMP-1042', 'ENTRY_GRANTED', FALSE, 4.2, 0.09, 'LOW', 'Routine morning badge entry.', 'SYNTHETIC_IOT'),
    ('66666666-6666-6666-6666-666666666602', '11111111-1111-1111-1111-111111111102', NULL, 'Server Hall A', NOW() - INTERVAL '15 minutes', 'UNKNOWN', 'DOOR_FORCED', TRUE, 38.5, 0.91, 'CRITICAL', 'Unbadged door-forced event detected in Server Hall A.', 'SYNTHETIC_IOT')
ON CONFLICT (id) DO NOTHING;

INSERT INTO cost_reports (id, facility_id, report_period_start, report_period_end, period_type, electricity_kwh, electricity_cost_usd, water_m3, water_cost_usd, maintenance_cost_usd, operational_cost_usd, total_cost_usd, projected_savings_usd, tariff_tier, data_source)
VALUES
    ('77777777-7777-7777-7777-777777777701', '11111111-1111-1111-1111-111111111101', CURRENT_DATE - 1, CURRENT_DATE - 1, 'DAILY', 4620.5, 693.08, 134.0, 288.10, 410.00, 520.00, 1911.18, 215.40, 'BLENDED', 'SYNTHETIC_GENERATED'),
    ('77777777-7777-7777-7777-777777777702', '11111111-1111-1111-1111-111111111102', CURRENT_DATE - 1, CURRENT_DATE - 1, 'DAILY', 2180.0, 327.00, 42.0, 90.30, 350.00, 410.00, 1177.30, 96.50, 'MID_PEAK', 'SYNTHETIC_GENERATED')
ON CONFLICT (id) DO NOTHING;

INSERT INTO alerts (id, facility_id, asset_id, source_agent, severity, status, title, message, triggered_at)
VALUES
    ('88888888-8888-8888-8888-888888888801', '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222201', 'MAINTENANCE', 'HIGH', 'OPEN', 'High Failure Risk on CHILLER-01', 'Vibration 7.4 mm/s and RUL 240h detected.', NOW() - INTERVAL '40 minutes'),
    ('88888888-8888-8888-8888-888888888802', '11111111-1111-1111-1111-111111111102', NULL, 'SECURITY', 'CRITICAL', 'OPEN', 'Door Forced Open in Server Hall A', 'After-hours forced entry event triggered security escalation.', NOW() - INTERVAL '14 minutes')
ON CONFLICT (id) DO NOTHING;

INSERT INTO work_orders (id, facility_id, asset_id, alert_id, work_order_number, title, description, priority, status, source, estimated_cost_usd, due_date)
VALUES
    ('99999999-9999-9999-9999-999999999901', '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222201', '88888888-8888-8888-8888-888888888801', 'WO-2026-0001', 'Inspect CHILLER-01 Bearing & Condenser', 'Inspect rotor bearings and clean condenser coils due to elevated vibration and power spike.', 'HIGH', 'OPEN', 'AGENT_PREDICTION', 480.00, NOW() + INTERVAL '2 days')
ON CONFLICT (work_order_number) DO NOTHING;

INSERT INTO agent_execution_logs (id, facility_id, agent_name, execution_status, correlation_id, input_records_processed, recommendations_generated, alerts_triggered, duration_ms, summary, executed_at)
VALUES
    ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa1', '11111111-1111-1111-1111-111111111101', 'INTELLIGENCE_ENGINE', 'COMPLETED', 'seed-init-01', 12, 2, 1, 145, 'Initial seeded orchestration evaluation across Tower A.', NOW() - INTERVAL '30 minutes')
ON CONFLICT (id) DO NOTHING;

INSERT INTO agent_recommendations (id, execution_log_id, facility_id, asset_id, agent_name, category, priority, status, title, recommendation_text, estimated_savings_usd, confidence_score)
VALUES
    ('bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbb1', 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa1', '11111111-1111-1111-1111-111111111101', '22222222-2222-2222-2222-222222222201', 'COST_AGENT', 'PEAK_SHAVING', 'HIGH', 'PENDING', 'Shift Pre-Cooling & Service CHILLER-01', 'Pre-cool Engineering Bay during off-peak window and service CHILLER-01 to eliminate efficiency loss.', 145.00, 0.87)
ON CONFLICT (id) DO NOTHING;
