# Agentic FacilityOps AI Platform — Comprehensive Technical Documentation

**Subtitle:** AI-Powered Building Operations & Facility Intelligence System

---

## 1. Project Abstract

Modern commercial buildings and enterprise campuses operate siloed Building Management Systems (BMS), computerized maintenance trackers, physical access-control logs, and utility billing spreadsheets. **Agentic FacilityOps AI Platform** unifies these operational streams into a modular multi-agent software platform. Five specialized domain agents (**Energy**, **Maintenance**, **Occupancy**, **Security**, and **Cost Optimization**) run real Scikit-learn machine learning pipelines behind FastAPI REST APIs and report to a **Central Facility Analytics & Intelligence Engine** orchestrated by Java Spring Boot. Persistent operational telemetry, agent execution logs, alerts, work orders, and cross-agent recommendations are stored in PostgreSQL and visualized in a role-based React enterprise dashboard supporting date-filtered CSV and PDF reporting.

---

## 2. Problem Statement

Facility operations teams routinely struggle with four operational blind spots:
1. **Delayed Fault & Wastage Detection:** Energy spikes, HVAC efficiency degradation, and water overuse are typically discovered weeks later on monthly utility invoices.
2. **Reactive Equipment Maintenance:** Chillers and air handling units fail unexpectedly when mechanical wear and thermal anomalies are not scored continuously.
3. **Disconnected Space & Access Context:** Heating/cooling runs in under-occupied zones while security teams investigate after-hours door-forced or credential anomalies without cross-referencing power spikes.
4. **Lack of Cross-Domain Prioritization:** Individual point alerts flood operators without explaining overlapping root causes or quantifying financial impact.

---

## 3. Objectives

- Monitor electricity, water, and HVAC load patterns, forecast near-term demand, and flag wastage anomalies via an ML-backed **Energy Agent**.
- Score equipment health transparently alongside **Predictive Maintenance** failure-risk probability and trigger maintenance work orders.
- Track indoor zone occupancy (`CO2`, temperature, humidity, illuminance) to detect overcrowding and idle HVAC zones via the **Occupancy Agent**.
- Score badge access patterns and after-hours door events for unusual access anomalies via the **Security Agent**.
- Combine Time-of-Use (TOU) tariff tiers and operational spend to forecast OPEX and generate cost-saving actions via the **Cost Optimization Agent**.
- Integrate all 5 agents over live REST APIs through a **Central Facility Intelligence Engine** with retry policies, failure isolation, execution logs, cross-agent overlap detection, documented facility health scoring, automated 5-domain alerting, optional SMTP notifications, and interactive React dashboards with CSV/PDF exports.

---

## 4. Technology Stack

| Layer | Technologies |
| :--- | :--- |
| **Frontend** | React 18, JavaScript, Vite 6, Tailwind CSS, Axios, Recharts, Lucide React |
| **Backend & Orchestration** | Java 21, Spring Boot 3.4.1, Spring Data JPA, Spring Security, JJWT 0.12.6, Spring Mail, Flyway, Springdoc OpenAPI |
| **ML Services** | Python 3.11, FastAPI, Uvicorn, Scikit-learn, Pandas, NumPy, Joblib, Pydantic v2 |
| **Database** | PostgreSQL 16 (production / Docker), H2 in `MODE=PostgreSQL` (automated JUnit integration test runner) |
| **Testing & QA** | JUnit 5, Spring MockMvc, Pytest, `httpx` ASGI & live HTTP runner, Postman Collection v2.1 |
| **Containerization** | Docker, Docker Compose, Nginx Alpine, Eclipse Temurin 21, Python 3.11-slim |

---

## 5. System Architecture

```mermaid
flowchart TB
    UI["React + Tailwind + Recharts UI (Vite / Nginx)"] -->|REST + JWT| SB["Java Spring Boot Backend & Central Intelligence Engine"]
    SB -->|JPA / Flyway V1-V4| PG[("PostgreSQL 16 Database - 12 Tables")]
    SB -->|SMTP Optional| MAIL["External SMTP Relay"]

    subgraph Engine["Central Orchestration Layer (AgentExecutionService + RetryExecutor)"]
        SB -->|POST /energy/analyze| EA["Energy Agent (FastAPI + IsolationForest/HGB)"]
        SB -->|POST /maintenance/analyze| MA["Maintenance Agent (FastAPI + HGB + Rule Health)"]
        SB -->|POST /occupancy/analyze| OA["Occupancy Agent (FastAPI + HGB Classifier)"]
        SB -->|POST /security/analyze| SA["Security Agent (FastAPI + IsolationForest)"]
        SB -->|POST /cost/analyze| CA["Cost Optimization Agent (FastAPI + HGB Regressor)"]
    end

    EA --> AGG["AgentResultService: Health Score + Cross-Agent Overlaps + Alerts + Recommendations"]
    MA --> AGG
    OA --> AGG
    SA --> AGG
    CA --> AGG
    AGG --> PG
```

---

## 6. Database Schema (12 PostgreSQL Tables)

Managed via Flyway migrations (`V1__init_schema.sql` .. `V4__add_ai4i_fields_to_maintenance.sql`):

```mermaid
erDiagram
    facilities ||--o{ assets : owns
    facilities ||--o{ energy_usage : logs
    facilities ||--o{ occupancy_records : tracks
    facilities ||--o{ maintenance_records : inspects
    facilities ||--o{ security_events : audits
    facilities ||--o{ cost_reports : summarizes
    facilities ||--o{ alerts : raises
    facilities ||--o{ work_orders : schedules
    facilities ||--o{ agent_execution_logs : runs
    facilities ||--o{ agent_recommendations : receives
    assets ||--o{ energy_usage : meters
    assets ||--o{ maintenance_records : monitored_by
    assets ||--o{ work_orders : serviced_by
    alerts ||--o{ work_orders : triggers
    agent_execution_logs ||--o{ agent_recommendations : produces
    users ||--o{ alerts : acknowledges
    users ||--o{ work_orders : assigned
    users ||--o{ agent_execution_logs : triggers
    users ||--o{ agent_recommendations : reviews
```

| # | Table | Key Columns & Purpose |
| :-: | :--- | :--- |
| 1 | `users` | `id (PK)`, `username`, `email`, `password_hash`, `role` (`ADMIN`, `FACILITY_MANAGER`, `VIEWER`), `active` |
| 2 | `facilities` | `id (PK)`, `code`, `name`, `facility_type`, `city`, `total_area_sqft`, `floors`, `max_occupancy`, `status` |
| 3 | `assets` | `id (PK)`, `facility_id (FK)`, `asset_tag`, `asset_type`, `zone_name`, `rated_power_kw`, `status` |
| 4 | `energy_usage` | `id (PK)`, `facility_id (FK)`, `asset_id (FK)`, `consumption_kwh`, `predicted_kwh`, `water_m3` (V3), `hvac_kwh` (V3), `anomaly_detected`, `data_source` |
| 5 | `occupancy_records` | `id (PK)`, `facility_id (FK)`, `zone_name`, `occupied_count`, `capacity`, `utilization_pct`, `co2_ppm`, `temperature_c`, `humidity_pct`, `light_lux` |
| 6 | `maintenance_records` | `id (PK)`, `facility_id (FK)`, `asset_id (FK)`, `vibration_mm_s`, `air_temp_c` (V4), `temperature_c`, `rotational_speed_rpm` (V4), `torque_nm` (V4), `tool_wear_min` (V4), `rule_health_score` (V4), `failure_probability`, `estimated_rul_hours`, `risk_level` |
| 7 | `security_events` | `id (PK)`, `facility_id (FK)`, `asset_id (FK)`, `badge_id`, `event_type`, `after_hours`, `door_held_seconds`, `anomaly_score`, `severity` |
| 8 | `cost_reports` | `id (PK)`, `facility_id (FK)`, `report_period_start`, `report_period_end`, `electricity_cost_usd`, `water_cost_usd`, `maintenance_cost_usd`, `operational_cost_usd`, `total_cost_usd`, `projected_savings_usd`, `tariff_tier` |
| 9 | `alerts` | `id (PK)`, `facility_id (FK)`, `asset_id (FK)`, `acknowledged_by (FK)`, `source_agent`, `severity`, `status` (`OPEN`, `ACKNOWLEDGED`, `RESOLVED`), `title`, `message` |
| 10 | `work_orders` | `id (PK)`, `facility_id (FK)`, `asset_id (FK)`, `alert_id (FK)`, `work_order_number`, `priority`, `status`, `source`, `estimated_cost_usd` |
| 11 | `agent_execution_logs` | `id (PK)`, `facility_id (FK)`, `triggered_by (FK)`, `agent_name`, `execution_status`, `correlation_id`, `input_records_processed`, `recommendations_generated`, `alerts_triggered`, `duration_ms` |
| 12 | `agent_recommendations` | `id (PK)`, `execution_log_id (FK)`, `facility_id (FK)`, `agent_name`, `category`, `priority`, `status`, `title`, `estimated_savings_usd`, `confidence_score` |

---

## 7. API Documentation

### A. Java Spring Boot Backend (`/api/v1`)

| Module | Endpoint(s) | Auth / Roles Allowed |
| :--- | :--- | :--- |
| **Auth & Users** | `POST /auth/login` (public), `GET /auth/me`, `POST /auth/register`, `GET /users`, `PATCH /users/{id}/role`, `PATCH /users/{id}/toggle-active` | `/auth/me`: any authenticated; `/auth/register`, `/users/**`: `ADMIN` only |
| **Facilities & Assets** | `GET /facilities`, `POST /facilities`, `PUT /facilities/{id}`, `GET /assets`, `POST /assets` | `GET`: any role; `POST`/`PUT`: `ADMIN`, `FACILITY_MANAGER` |
| **Energy** | `GET /energy`, `POST /energy`, `POST /energy/analyze`, `POST /energy/predict`, `GET /energy/anomalies`, `GET /energy/recommendations`, `GET /energy/metrics`, `GET /energy/report` | `POST /energy`, `/energy/analyze`: `ADMIN`, `FACILITY_MANAGER`; reads: any role |
| **Maintenance & Work Orders** | `GET /maintenance`, `POST /maintenance`, `POST /maintenance/analyze`, `POST /maintenance/predict`, `GET /maintenance/health`, `GET /maintenance/recommendations`, `GET /maintenance/metrics`, `GET /work-orders`, `POST /work-orders`, `PATCH /work-orders/{id}/status` | Mutations: `ADMIN`, `FACILITY_MANAGER`; reads: any role |
| **Occupancy / Security / Cost** | `GET/POST /occupancy`, `GET/POST /security`, `GET/POST /cost` | `POST`: `ADMIN`, `FACILITY_MANAGER`; `GET`: any role |
| **Alerts & Automation** | `GET /alerts`, `POST /alerts`, `PATCH /alerts/{id}/acknowledge`, `PATCH /alerts/{id}/resolve` | Mutations: `ADMIN`, `FACILITY_MANAGER`; `GET`: any role |
| **Reports** | `GET /reports/facility-summary`, `GET /reports/domain?reportType=ENERGY\|MAINTENANCE\|OCCUPANCY\|SECURITY\|COST\|INTELLIGENCE&facilityId=...&startDate=...&endDate=...`, `GET /reports/export/csv`, `GET /reports/export/pdf` | Any authenticated role |
| **Central Intelligence Engine** | `POST /intelligence/orchestrate`, `GET /intelligence/status`, `GET /intelligence/overview`, `POST /agents/orchestrate`, `GET /agents/logs`, `GET /agents/recommendations`, `PATCH /agents/recommendations/{id}/status` | Orchestrate & recommendation review: `ADMIN`, `FACILITY_MANAGER`; `GET`: any role |

Swagger UI is auto-generated at `/swagger-ui.html` (OpenAPI spec at `/v3/api-docs`).

### B. Python FastAPI ML Service (`http://localhost:8000`)

| Endpoint | Purpose |
| :--- | :--- |
| `POST /energy/analyze`, `POST /energy/predict`, `GET /energy/anomalies`, `GET /energy/recommendations`, `GET /energy/metrics` | Energy wastage/anomaly detection (`IsolationForest`), hourly kWh forecasting, water monitoring & recommendations |
| `POST /maintenance/analyze`, `POST /maintenance/predict`, `GET /maintenance/health`, `GET /maintenance/recommendations`, `GET /maintenance/metrics` | AI4I 2020 failure probability prediction (`HistGradientBoostingClassifier`), rule-based health score, explainable reasons |
| `POST /occupancy/analyze` | Room occupied probability, overcrowding (`>=85%`) & IAQ (`CO2 > 1000 ppm`) detection |
| `POST /security/analyze` | Access anomaly score (`IsolationForest`) + risk classification (`DOOR_FORCED`, after-hours bursts) |
| `POST /cost/analyze` | Daily OPEX cost prediction (`HistGradientBoostingRegressor`), budget breach check & TOU savings recommendations |
| `GET /agents/metrics` | Returns test metrics for Occupancy, Security, and Cost models |
| `GET /ml/v1/health`, `POST /ml/v1/energy/forecast`, `/maintenance/predict`, `/occupancy/predict`, `/security/score`, `/cost/optimize` | Legacy v1 ML contracts protected by optional `X-ML-API-Key` |

---

## 8. Agent Descriptions

1. **Energy Agent (`EnergyService` + `energy_agent_service.py`):** Evaluates normalized electricity consumption, water draw, HVAC load, power factor, and lag residuals using `IsolationForest` + `HistGradientBoostingRegressor`. Generates energy/water saving recommendations and anomaly alerts.
2. **Predictive Maintenance Agent (`MaintenanceService` + `maintenance_agent_service.py`):** Evaluates thermal delta (`process_temp_c - air_temp_c`), rotational speed, torque, tool wear, and vibration. Separates a transparent rule-based health score (`0–100`) from the ML failure-risk probability (`0–1`), attaches explainable factor reasons, and auto-triggers maintenance work orders/alerts on high risk.
3. **Occupancy Agent (`domain_agents_service.py`):** Classifies occupied state from indoor temperature, humidity, lux, CO2, and calendar features, flags overcrowding (`utilization >= 85%`) and IAQ alerts (`CO2 >= 1000 ppm`).
4. **Security Agent (`domain_agents_service.py`):** Combines `IsolationForest` behavioral scoring with hard rules (`door_forced`, after-hours activity, held door duration, failed attempts) to detect unusual access events.
5. **Cost Optimization Agent (`domain_agents_service.py`):** Predicts baseline daily OPEX from facility demand/occupancy/tariff signals, flags budget threshold violations (`DEFAULT_BUDGET_THRESHOLD_USD`), and estimates actionable savings.
6. **Central Facility Intelligence Engine (`AgentExecutionService`, `AgentResultService`, `AgentStatusTracker`, `RetryExecutor`, `AlertEmailNotificationService`):**
   - Executes all 5 agents over REST with configurable retries (`RetryExecutor`) and per-agent failure isolation.
   - Computes **Facility Health Score** transparently:
     $$\text{Score} = \text{clamp}\bigl(100 - \text{EnergyPenalty}(0..25) - \text{MaintenancePenalty}(0..25) - \text{OccupancyPenalty}(0..15) - \text{SecurityPenalty}(0..20) - \text{CostPenalty}(0..15) - \text{OverlapPenalty}(5 \text{ per overlap}),\, 0,\, 100\bigr)$$
   - Detects 4 cross-agent overlaps: `ENERGY_MAINTENANCE_OVERLAP`, `SECURITY_ENERGY_OVERLAP`, `OCCUPANCY_ENERGY_OVERLAP`, `MAINTENANCE_COST_OVERLAP`.
   - Raises database alerts across all 5 domains + overlaps and dispatches configurable SMTP emails for `HIGH`/`CRITICAL` alerts.

---

## 9. ML Methodology & Dataset Sources

### Datasets & Licenses (`ml-service/data/DATA_QUALITY_REPORT.md`)

| Agent | Dataset & URL | License | Raw / Cleaned Shape | Splits (Train / Val / Test) | Suitability Assessment |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Energy** | UCI Individual Household Electric Power Consumption (ID 235) — https://archive.ics.uci.edu/dataset/235/individual+household+electric+power+consumption | CC BY 4.0 | 2,075,259×9 → 34,157×14 hourly | Chronological 23,885 / 5,100 / 5,100 | **Proxy benchmark only:** residential household meter, not commercial whole-building HVAC; commercial readings are ratio-normalized against facility baseline. |
| **Maintenance** | AI4I 2020 Predictive Maintenance (UCI ID 601) — https://archive.ics.uci.edu/dataset/601/ai4i+2020+predictive+maintenance+dataset | CC BY 4.0 | 10,000×14 → 10,000×10 | Stratified 7,000 / 1,500 / 1,500 | **Proxy industrial milling dataset:** leakage flags (`TWF/HDF/PWF/OSF/RNF`) and IDs removed (`0%` leakage). Predictions are statistical risk estimates, not failure guarantees. |
| **Occupancy** | UCI Occupancy Detection (ID 357) — https://archive.ics.uci.edu/dataset/357/occupancy+detection | CC BY 4.0 | 20,562×8 → 20,560×11 | Chronological (sorted) 14,391 / 3,085 / 3,084 | **Strong fit:** direct indoor room sensors (Temp, Humidity, Light, CO2); 2 malformed header rows removed & chronologically sorted prior to split. |
| **Security** | Synthetically generated facility access-control events (`prepare_datasets.py`) | Project MIT / synthetic | 12,000×15 → 12,000×16 | Chronological 8,400 / 1,800 / 1,800 | Clearly labelled synthetic badge/door events (`4.92%` anomaly rate). |
| **Cost** | Synthetically generated facility OPEX records (`prepare_datasets.py`) | Project MIT / synthetic | 1,460×16 → 1,460×18 | Chronological 1,020 / 220 / 220 | Clearly labelled synthetic daily OPEX; component cost columns excluded from regression features (`0%` leakage). |

---

## 10. Actual Model Evaluation Results

Measured exclusively on held-out test splits (`ml-service/models/energy_metrics.json`, `maintenance_metrics.json`, `domain_agents_metrics.json`):

| Agent / Task | Selected Model | Test Split Metrics (Observed) |
| :--- | :--- | :--- |
| **Energy Forecasting** | `HistGradientBoostingRegressor` (vs Persistence `lag_1h_kwh` baseline) | Test `MAE = 0.3255 kWh` (baseline `0.3862`), `RMSE = 0.4677 kWh` (baseline `0.5845`), `R² = 0.566` (baseline `0.322`) on `n = 5,100` |
| **Energy Anomaly Detection** | `IsolationForest` (`contamination=0.03`) | Test `Accuracy = 97.78%` (target `>=85%` met), `Precision = 95.15%`, `Recall = 89.80%`, `F1 = 92.40%` (`TN=4300, FP=35, FN=78, TP=687` on held-out test with 15% fault injections) |
| **Predictive Maintenance** | `HistGradientBoostingClassifier` (threshold `0.775`, compared vs Dummy / Logistic Regression / Random Forest) | Test `Accuracy = 99.07%`, `Precision = 91.11%`, `Recall = 80.39%`, `F1 = 85.42%`, `ROC-AUC = 0.9806`, `PR-AUC = 0.8841` (`TN=1445, FP=4, FN=10, TP=41`, `n = 1,500`) |
| **Occupancy Detection** | `HistGradientBoostingClassifier` | Test `Accuracy = 99.38%`, `F1 = 99.14%` |
| **Security Anomaly Detection** | `IsolationForest` | Test `Accuracy = 94.50%`, `Precision = 67.91%`, `Recall = 76.51%`, `F1 = 71.95%` |
| **Cost Optimization OPEX** | `HistGradientBoostingRegressor` | Test `MAE = $111.69`, `R² = 0.5857` |

---

## 11. Application Screenshots

Captured live from the Vite production bundle via headless Chrome CDP (`docs/screenshots/`):

### Login & Role-Based Sample Preview
![Login Page](screenshots/01_login.png)

### Main Facility Operations Dashboard (9 KPIs & Cross-Domain Charts)
![Main Facility Dashboard](screenshots/02_main_dashboard.png)

### Energy Monitoring Dashboard
![Energy Dashboard](screenshots/03_energy_dashboard.png)

### Predictive Maintenance & Work Orders Dashboard
![Maintenance Dashboard](screenshots/04_maintenance_dashboard.png)

### Central Facility Intelligence Engine (5-Agent Orchestration & Overlap Detection)
![Intelligence Dashboard](screenshots/05_intelligence_dashboard.png)

### Reports & Analytics (6 Domain Reports + Date Filter + CSV & PDF Export)
![Reports Dashboard](screenshots/06_reports_dashboard.png)

---

## 12. Known Limitations

1. **Public Dataset Domain Proxy Gaps:** UCI ID 235 represents a single residential home rather than commercial multi-zone chillers, and AI4I 2020 models industrial milling parameters rather than centrifugal chillers (`vibration_mm_s` / refrigerant pressure are handled by deterministic rule heuristics rather than learned directly from AI4I).
2. **Synthetic Data for Security, Cost, & Energy Anomaly Evaluation:** Security events, utility OPEX records, and injected faults in the Energy anomaly test set are synthetically generated because UCI ID 235 lacks native fault labels and commercial access-control/utility-bill datasets were not externally supplied.
3. **Current Workstation Environment Constraints:** Docker Desktop, PostgreSQL (`psql` / port `5432`), and Newman CLI are not installed on the current Windows development host; therefore, automated backend integration tests ran against H2 configured in `MODE=PostgreSQL` with `JavaMailSender` mocked, while Flyway PostgreSQL migrations (`V1`–`V4`) and Docker Compose orchestration are verified by schema inspection and ready for execution once Docker/PostgreSQL is installed.
4. **SMTP Relay Requirement:** Live email delivery (`AlertEmailNotificationService`) requires valid external SMTP credentials via `SPRING_MAIL_*` and `ALERT_EMAIL_ENABLED=true`.
5. **UI Screenshots Mode:** Screenshots in Section 11 were captured in the UI's explicitly labelled Sample Preview Mode against the live React production bundle because PostgreSQL/backend was not running as a standalone daemon during headless browser capture.
