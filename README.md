# Agentic FacilityOps AI Platform

**AI-Powered Building Operations & Facility Intelligence System**

An enterprise full-stack facility intelligence platform combining **React.js + Tailwind CSS + Recharts**, **Java 21 Spring Boot (Spring Security + JWT + Flyway)**, **Python 3.11 FastAPI + Scikit-learn**, and **PostgreSQL 16**. Five specialized domain AI agents monitor energy, predictive equipment maintenance, occupancy, physical security, and operational expenditure, feeding a **Central Facility Analytics & Intelligence Engine** with retry-resilient orchestration, cross-agent overlap detection, documented facility health scoring, automated alerting, and CSV/PDF reporting.

---

## Documentation Index

| Document | Contents |
| :--- | :--- |
| **[Technical Documentation](docs/TECHNICAL_DOCUMENTATION.md)** | Project Abstract, Problem Statement, Objectives, Technology Stack, System Architecture, 12-Table Database Schema & ER Diagram, Complete API Reference, Agent Descriptions, ML Methodology, Dataset Provenance, Model Evaluation Metrics, UI Screenshots, and Known Limitations |
| **[Deployment Guide](docs/DEPLOYMENT_GUIDE.md)** | Environment Variables, Dockerfiles, Docker Compose Setup, Flyway Migrations (`V1`–`V4`), and Local Bare-Metal Commands |
| **[Test Report & Final Validation](docs/TEST_REPORT.md)** | Verified Pytest (`11/11`), JUnit (`6/6`), Live FastAPI TCP HTTP (`10/10`), React Production Build, Chrome CDP Screenshots, and Final Validation Checklist (`Completed` / `Partially completed` / `Not completed`) |
| **[Data Quality & Suitability Report](ml-service/data/DATA_QUALITY_REPORT.md)** | UCI ID 235 (Energy), AI4I 2020 UCI ID 601 (Maintenance), UCI ID 357 (Occupancy), and Synthetic Security & Cost Dataset Audits |
| **[Postman Collection & Environment](postman/Agentic_FacilityOps_AI_Platform.postman_collection.json)** | Complete v2.1 API test suite + `postman/FacilityOps_Local.postman_environment.json` |

---

## Core Modules Implemented

1. **Energy Agent (`ml-service` + `EnergyService`)** — Electricity, water, and HVAC monitoring; `IsolationForest` anomaly detection (`97.78%` test accuracy) and `HistGradientBoostingRegressor` forecasting (`MAE = 0.3255 kWh`).
2. **Predictive Maintenance Agent (`MaintenanceService`)** — AI4I 2020 failure classification (`HistGradientBoostingClassifier`, `99.07%` accuracy, `F1 = 0.8542`), transparent rule-based health score (`0–100`) kept distinct from ML failure probability, explainable reasons, and work order generation.
3. **Occupancy Agent (`domain_agents_service.py`)** — UCI 357 room occupancy classification (`99.38%` test accuracy), overcrowding (`>= 85%`), and IAQ (`CO2 >= 1000 ppm`) detection.
4. **Security Agent (`domain_agents_service.py`)** — `IsolationForest` access anomaly scoring (`94.50%` accuracy) combined with after-hours / door-forced / held-door rules.
5. **Cost Optimization Agent (`domain_agents_service.py`)** — `HistGradientBoostingRegressor` OPEX prediction (`MAE = $111.69`), TOU savings calculation, and budget threshold enforcement.
6. **Central Facility Intelligence Engine (`AgentExecutionService`, `AgentResultService`)** — Live REST orchestration of all 5 agents with `RetryExecutor`, `AgentStatusTracker`, failure isolation, cross-agent overlap detection, documented Facility Health Score formula, and prioritized recommendations.
7. **Alert & Automation Module (`AlertService`, `AlertEmailNotificationService`)** — 5-domain alerting (`OPEN -> ACKNOWLEDGED -> RESOLVED`) with configurable SMTP email support for `HIGH`/`CRITICAL` alerts (no hardcoded credentials).
8. **Reporting & Dashboards (`ReportController`, `ReportService`, `PdfReportBuilder`, `ReportsPage.jsx`)** — Interactive React dashboards plus date- and facility-filtered **Energy, Maintenance, Occupancy, Security, Cost Optimization, and Executive Intelligence** reports exported as **CSV** or **PDF (`%PDF-1.4`)**.

---

## Exact Commands to Run Locally

### Option A — Docker Compose (Recommended when Docker is installed)

```bash
cp .env.example .env
docker compose up --build -d
```

### Option B — Local Services (Without Docker)

Ensure **PostgreSQL 16** is running on `localhost:5432` with database `facilityops`, user `facilityops_user`, and password `facilityops_dev_pass` (see [Deployment Guide](docs/DEPLOYMENT_GUIDE.md) for full `.env` options).

1. **Start Python FastAPI ML Service (`http://127.0.0.1:8000`)**
   ```powershell
   cd d:\Agentic_AI_Platfrom_project\ml-service
   .\.venv\Scripts\python.exe -m uvicorn app.main:app --host 127.0.0.1 --port 8000
   ```

2. **Start Java Spring Boot Backend (`http://127.0.0.1:8080`)**
   ```powershell
   cd d:\Agentic_AI_Platfrom_project\backend
   $env:ML_SERVICE_URL="http://127.0.0.1:8000"
   .\mvnw.cmd spring-boot:run
   ```
   *(Seeded login accounts from `DataInitializer`: `admin`, `manager`, `viewer` with password `Password@123`.)*

3. **Start React Frontend (`http://localhost:5173`)**
   ```powershell
   cd d:\Agentic_AI_Platfrom_project\frontend
   npm install
   npm run dev
   ```

### Run Automated Verification Suites

```powershell
# 1. Python ML Pytest Suite (11 tests)
cd d:\Agentic_AI_Platfrom_project\ml-service
.\.venv\Scripts\python.exe -m pytest -v

# 2. Spring Boot JUnit E2E Suite (6 test methods across 4 test classes)
cd d:\Agentic_AI_Platfrom_project\backend
.\mvnw.cmd test

# 3. Live FastAPI Cross-Process HTTP E2E Checks (10 checks)
cd d:\Agentic_AI_Platfrom_project
.\ml-service\.venv\Scripts\python.exe .\scripts\e2e_live_verification.py

# 4. Frontend Production Build
cd d:\Agentic_AI_Platfrom_project\frontend
npm run build
```

---

## Verified Snapshot & Known Host Caveats

- **Pytest:** `11 passed in 14.49s`
- **Spring Boot JUnit (`mvnw.cmd test`):** `Tests run: 6, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`, H2 `MODE=PostgreSQL` with mocked ML/SMTP clients)
- **Live FastAPI HTTP Runner:** `10 / 10` live endpoints returned `200 OK`
- **React Frontend Build:** `vite build` succeeded cleanly (`2090 modules`, `16.82s`)
- **Caveats:** Docker, local PostgreSQL 16 daemon (`psql`), and `newman` CLI were not installed on the verification host; therefore live PostgreSQL Flyway execution and Docker Compose container startup are documented and ready for execution in [docs/DEPLOYMENT_GUIDE.md](docs/DEPLOYMENT_GUIDE.md) and tracked honestly in [docs/TEST_REPORT.md](docs/TEST_REPORT.md).
