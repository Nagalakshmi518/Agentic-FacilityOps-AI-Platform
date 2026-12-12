-- ============================================================================
-- Agentic FacilityOps AI Platform - PostgreSQL Schema (Flyway V1)
-- Exact 12-table normalized schema with constraints, indexes & audit timestamps
-- ============================================================================

-- 1. users
CREATE TABLE users (
    id UUID PRIMARY KEY,
    username VARCHAR(80) NOT NULL UNIQUE,
    email VARCHAR(150) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    role VARCHAR(32) NOT NULL CHECK (role IN ('ADMIN', 'FACILITY_MANAGER', 'VIEWER')),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_users_role_active ON users (role, active);

-- 2. facilities
CREATE TABLE facilities (
    id UUID PRIMARY KEY,
    code VARCHAR(40) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    facility_type VARCHAR(40) NOT NULL,
    city VARCHAR(100) NOT NULL,
    address VARCHAR(255) NOT NULL,
    total_area_sqft DOUBLE PRECISION NOT NULL CHECK (total_area_sqft > 0),
    floors INTEGER NOT NULL CHECK (floors > 0),
    max_occupancy INTEGER NOT NULL CHECK (max_occupancy > 0),
    status VARCHAR(32) NOT NULL CHECK (status IN ('ACTIVE', 'MAINTENANCE', 'INACTIVE')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_facilities_city_status ON facilities (city, status);

-- 3. assets
CREATE TABLE assets (
    id UUID PRIMARY KEY,
    facility_id UUID NOT NULL REFERENCES facilities(id) ON DELETE CASCADE,
    asset_tag VARCHAR(60) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    asset_type VARCHAR(40) NOT NULL,
    zone_name VARCHAR(100) NOT NULL,
    manufacturer VARCHAR(100),
    rated_power_kw DOUBLE PRECISION NOT NULL CHECK (rated_power_kw >= 0),
    status VARCHAR(32) NOT NULL CHECK (status IN ('OPERATIONAL', 'WARNING', 'FAULT', 'DECOMMISSIONED')),
    installed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_assets_facility_status ON assets (facility_id, status);
CREATE INDEX idx_assets_type ON assets (asset_type);

-- 4. energy_usage
CREATE TABLE energy_usage (
    id UUID PRIMARY KEY,
    facility_id UUID NOT NULL REFERENCES facilities(id) ON DELETE CASCADE,
    asset_id UUID REFERENCES assets(id) ON DELETE SET NULL,
    zone_name VARCHAR(100) NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    consumption_kwh DOUBLE PRECISION NOT NULL CHECK (consumption_kwh >= 0),
    predicted_kwh DOUBLE PRECISION CHECK (predicted_kwh IS NULL OR predicted_kwh >= 0),
    peak_demand_kw DOUBLE PRECISION NOT NULL CHECK (peak_demand_kw >= 0),
    power_factor DOUBLE PRECISION CHECK (power_factor IS NULL OR (power_factor >= 0 AND power_factor <= 1)),
    outdoor_temp_c DOUBLE PRECISION,
    anomaly_detected BOOLEAN NOT NULL DEFAULT FALSE,
    data_source VARCHAR(32) NOT NULL CHECK (data_source IN ('SYNTHETIC_IOT', 'UCI_DATASET_REPLAY', 'HARDWARE')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_energy_facility_time ON energy_usage (facility_id, recorded_at DESC);
CREATE INDEX idx_energy_anomaly ON energy_usage (anomaly_detected, recorded_at DESC);

-- 5. occupancy_records
CREATE TABLE occupancy_records (
    id UUID PRIMARY KEY,
    facility_id UUID NOT NULL REFERENCES facilities(id) ON DELETE CASCADE,
    zone_name VARCHAR(100) NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    occupied_count INTEGER NOT NULL CHECK (occupied_count >= 0),
    capacity INTEGER NOT NULL CHECK (capacity > 0),
    utilization_pct DOUBLE PRECISION NOT NULL CHECK (utilization_pct >= 0 AND utilization_pct <= 100),
    co2_ppm DOUBLE PRECISION CHECK (co2_ppm IS NULL OR co2_ppm >= 0),
    temperature_c DOUBLE PRECISION,
    humidity_pct DOUBLE PRECISION CHECK (humidity_pct IS NULL OR (humidity_pct >= 0 AND humidity_pct <= 100)),
    light_lux DOUBLE PRECISION CHECK (light_lux IS NULL OR light_lux >= 0),
    predicted_occupied_count INTEGER CHECK (predicted_occupied_count IS NULL OR predicted_occupied_count >= 0),
    data_source VARCHAR(32) NOT NULL CHECK (data_source IN ('SYNTHETIC_IOT', 'UCI_DATASET_REPLAY', 'HARDWARE')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_occupancy_facility_zone_time ON occupancy_records (facility_id, zone_name, recorded_at DESC);

-- 6. maintenance_records
CREATE TABLE maintenance_records (
    id UUID PRIMARY KEY,
    facility_id UUID NOT NULL REFERENCES facilities(id) ON DELETE CASCADE,
    asset_id UUID NOT NULL REFERENCES assets(id) ON DELETE CASCADE,
    recorded_at TIMESTAMPTZ NOT NULL,
    maintenance_type VARCHAR(32) NOT NULL CHECK (maintenance_type IN ('PREVENTIVE', 'CORRECTIVE', 'PREDICTIVE', 'INSPECTION')),
    vibration_mm_s DOUBLE PRECISION NOT NULL CHECK (vibration_mm_s >= 0),
    temperature_c DOUBLE PRECISION NOT NULL,
    pressure_bar DOUBLE PRECISION CHECK (pressure_bar IS NULL OR pressure_bar >= 0),
    runtime_hours DOUBLE PRECISION NOT NULL CHECK (runtime_hours >= 0),
    failure_probability DOUBLE PRECISION CHECK (failure_probability IS NULL OR (failure_probability >= 0 AND failure_probability <= 1)),
    estimated_rul_hours DOUBLE PRECISION CHECK (estimated_rul_hours IS NULL OR estimated_rul_hours >= 0),
    risk_level VARCHAR(24) NOT NULL CHECK (risk_level IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    notes TEXT,
    data_source VARCHAR(32) NOT NULL CHECK (data_source IN ('SYNTHETIC_IOT', 'UCI_DATASET_REPLAY', 'HARDWARE')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_maint_asset_time ON maintenance_records (asset_id, recorded_at DESC);
CREATE INDEX idx_maint_risk ON maintenance_records (facility_id, risk_level);

-- 7. security_events
CREATE TABLE security_events (
    id UUID PRIMARY KEY,
    facility_id UUID NOT NULL REFERENCES facilities(id) ON DELETE CASCADE,
    asset_id UUID REFERENCES assets(id) ON DELETE SET NULL,
    zone_name VARCHAR(100) NOT NULL,
    event_time TIMESTAMPTZ NOT NULL,
    badge_id VARCHAR(64),
    event_type VARCHAR(40) NOT NULL CHECK (event_type IN ('ENTRY_GRANTED', 'ENTRY_DENIED', 'DOOR_FORCED', 'DOOR_HELD_OPEN', 'AFTER_HOURS_ACCESS')),
    after_hours BOOLEAN NOT NULL DEFAULT FALSE,
    door_held_seconds DOUBLE PRECISION NOT NULL DEFAULT 0 CHECK (door_held_seconds >= 0),
    anomaly_score DOUBLE PRECISION CHECK (anomaly_score IS NULL OR (anomaly_score >= 0 AND anomaly_score <= 1)),
    severity VARCHAR(24) NOT NULL CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    description TEXT,
    data_source VARCHAR(32) NOT NULL CHECK (data_source IN ('SYNTHETIC_IOT', 'HARDWARE')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_security_facility_time ON security_events (facility_id, event_time DESC);
CREATE INDEX idx_security_severity ON security_events (severity, event_type);

-- 8. cost_reports
CREATE TABLE cost_reports (
    id UUID PRIMARY KEY,
    facility_id UUID NOT NULL REFERENCES facilities(id) ON DELETE CASCADE,
    report_period_start DATE NOT NULL,
    report_period_end DATE NOT NULL,
    period_type VARCHAR(24) NOT NULL CHECK (period_type IN ('DAILY', 'WEEKLY', 'MONTHLY')),
    electricity_kwh DOUBLE PRECISION NOT NULL CHECK (electricity_kwh >= 0),
    electricity_cost_usd DOUBLE PRECISION NOT NULL CHECK (electricity_cost_usd >= 0),
    water_m3 DOUBLE PRECISION NOT NULL CHECK (water_m3 >= 0),
    water_cost_usd DOUBLE PRECISION NOT NULL CHECK (water_cost_usd >= 0),
    maintenance_cost_usd DOUBLE PRECISION NOT NULL CHECK (maintenance_cost_usd >= 0),
    operational_cost_usd DOUBLE PRECISION NOT NULL CHECK (operational_cost_usd >= 0),
    total_cost_usd DOUBLE PRECISION NOT NULL CHECK (total_cost_usd >= 0),
    projected_savings_usd DOUBLE PRECISION NOT NULL DEFAULT 0 CHECK (projected_savings_usd >= 0),
    tariff_tier VARCHAR(24) NOT NULL CHECK (tariff_tier IN ('OFF_PEAK', 'MID_PEAK', 'ON_PEAK', 'BLENDED')),
    data_source VARCHAR(32) NOT NULL CHECK (data_source IN ('SYNTHETIC_GENERATED', 'UTILITY_BILL')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_cost_period_dates CHECK (report_period_end >= report_period_start)
);

CREATE INDEX idx_cost_facility_period ON cost_reports (facility_id, report_period_start DESC);

-- 9. alerts
CREATE TABLE alerts (
    id UUID PRIMARY KEY,
    facility_id UUID NOT NULL REFERENCES facilities(id) ON DELETE CASCADE,
    asset_id UUID REFERENCES assets(id) ON DELETE SET NULL,
    acknowledged_by UUID REFERENCES users(id) ON DELETE SET NULL,
    source_agent VARCHAR(32) NOT NULL,
    severity VARCHAR(24) NOT NULL CHECK (severity IN ('INFO', 'LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    status VARCHAR(24) NOT NULL CHECK (status IN ('OPEN', 'ACKNOWLEDGED', 'RESOLVED')),
    title VARCHAR(200) NOT NULL,
    message TEXT NOT NULL,
    triggered_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    acknowledged_at TIMESTAMPTZ,
    resolved_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_alerts_status_severity ON alerts (status, severity, triggered_at DESC);
CREATE INDEX idx_alerts_facility ON alerts (facility_id, status);

-- 10. work_orders
CREATE TABLE work_orders (
    id UUID PRIMARY KEY,
    facility_id UUID NOT NULL REFERENCES facilities(id) ON DELETE CASCADE,
    asset_id UUID NOT NULL REFERENCES assets(id) ON DELETE CASCADE,
    assigned_to UUID REFERENCES users(id) ON DELETE SET NULL,
    alert_id UUID REFERENCES alerts(id) ON DELETE SET NULL,
    work_order_number VARCHAR(40) NOT NULL UNIQUE,
    title VARCHAR(200) NOT NULL,
    description TEXT NOT NULL,
    priority VARCHAR(24) NOT NULL CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'URGENT')),
    status VARCHAR(24) NOT NULL CHECK (status IN ('OPEN', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    source VARCHAR(32) NOT NULL CHECK (source IN ('AGENT_PREDICTION', 'MANUAL', 'ALERT_RULE')),
    estimated_cost_usd DOUBLE PRECISION CHECK (estimated_cost_usd IS NULL OR estimated_cost_usd >= 0),
    due_date TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_work_orders_status_priority ON work_orders (status, priority, created_at DESC);
CREATE INDEX idx_work_orders_facility ON work_orders (facility_id, asset_id);

-- 11. agent_execution_logs
CREATE TABLE agent_execution_logs (
    id UUID PRIMARY KEY,
    facility_id UUID NOT NULL REFERENCES facilities(id) ON DELETE CASCADE,
    triggered_by UUID REFERENCES users(id) ON DELETE SET NULL,
    agent_name VARCHAR(40) NOT NULL,
    execution_status VARCHAR(24) NOT NULL CHECK (execution_status IN ('STARTED', 'COMPLETED', 'FAILED')),
    correlation_id VARCHAR(64) NOT NULL,
    input_records_processed INTEGER NOT NULL DEFAULT 0 CHECK (input_records_processed >= 0),
    recommendations_generated INTEGER NOT NULL DEFAULT 0 CHECK (recommendations_generated >= 0),
    alerts_triggered INTEGER NOT NULL DEFAULT 0 CHECK (alerts_triggered >= 0),
    duration_ms BIGINT NOT NULL DEFAULT 0 CHECK (duration_ms >= 0),
    summary TEXT,
    error_message TEXT,
    executed_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_agent_logs_facility_time ON agent_execution_logs (facility_id, executed_at DESC);
CREATE INDEX idx_agent_logs_agent ON agent_execution_logs (agent_name, execution_status);

-- 12. agent_recommendations
CREATE TABLE agent_recommendations (
    id UUID PRIMARY KEY,
    execution_log_id UUID NOT NULL REFERENCES agent_execution_logs(id) ON DELETE CASCADE,
    facility_id UUID NOT NULL REFERENCES facilities(id) ON DELETE CASCADE,
    asset_id UUID REFERENCES assets(id) ON DELETE SET NULL,
    agent_name VARCHAR(40) NOT NULL,
    category VARCHAR(40) NOT NULL,
    priority VARCHAR(24) NOT NULL CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    status VARCHAR(24) NOT NULL CHECK (status IN ('PENDING', 'ACCEPTED', 'APPLIED', 'DISMISSED')),
    title VARCHAR(200) NOT NULL,
    recommendation_text TEXT NOT NULL,
    estimated_savings_usd DOUBLE PRECISION NOT NULL DEFAULT 0 CHECK (estimated_savings_usd >= 0),
    confidence_score DOUBLE PRECISION CHECK (confidence_score IS NULL OR (confidence_score >= 0 AND confidence_score <= 1)),
    reviewed_by UUID REFERENCES users(id) ON DELETE SET NULL,
    reviewed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_agent_recs_facility_status ON agent_recommendations (facility_id, status, priority);
CREATE INDEX idx_agent_recs_log ON agent_recommendations (execution_log_id);
