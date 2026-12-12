# Deployment Guide — Agentic FacilityOps AI Platform

This guide covers containerized deployment with **Docker Compose** as well as standalone local execution for **PostgreSQL 16**, **Python FastAPI ML Service**, **Java Spring Boot Backend**, and **React + Vite Frontend**.

---

## 1. Environment Variables Setup

Copy `.env.example` to `.env` in the repository root and update secrets before starting any service:

```bash
cp .env.example .env
```

### Required & Configurable Environment Variables

| Variable | Default / Example | Purpose |
| :--- | :--- | :--- |
| `POSTGRES_DB` | `facilityops` | PostgreSQL database name |
| `POSTGRES_USER` | `facilityops_user` | PostgreSQL username |
| `POSTGRES_PASSWORD` | `change_me_strong_db_password` | PostgreSQL password (change before production) |
| `POSTGRES_HOST` / `POSTGRES_PORT` | `localhost` / `5432` | PostgreSQL host and port (`postgres` inside Compose) |
| `SERVER_PORT` | `8080` | Spring Boot HTTP port |
| `SPRING_PROFILES_ACTIVE` | `dev` (`prod` in Compose) | Active Spring Boot profile |
| `JWT_SECRET` | `>= 32 chars random key` | HS256 JWT signing secret |
| `JWT_EXPIRATION_MS` | `86400000` | JWT token TTL (24h) |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173,http://localhost:3000` | Allowed frontend origins |
| `ML_SERVICE_URL` | `http://localhost:8000` | Base URL for FastAPI (`http://ml-service:8000` in Compose) |
| `ML_SERVICE_API_KEY` | `change_me_internal_ml_service_key` | Shared key for `/ml/v1/*` protected ML endpoints |
| `VITE_API_BASE_URL` | `http://localhost:8080/api/v1` | Backend API URL injected into React build |
| `INTELLIGENCE_SCHEDULE_ENABLED` | `false` | Enables `@Scheduled` 5-agent orchestration in `AgentExecutionService` |
| `INTELLIGENCE_SCHEDULE_INTERVAL_MS` | `60000` | Interval between scheduled orchestration cycles |
| `INTELLIGENCE_RETRY_MAX_ATTEMPTS` | `3` | Retry count per agent REST call (`RetryExecutor`) |
| `INTELLIGENCE_RETRY_BACKOFF_MS` | `150` | Linear backoff step between retries |
| `DEFAULT_BUDGET_THRESHOLD_USD` | `1800.0` | Cost Agent budget threshold alert trigger |
| `ALERT_EMAIL_ENABLED` | `false` | Enables SMTP dispatch for `HIGH` and `CRITICAL` alerts |
| `ALERT_EMAIL_FROM` | `alerts@facilityops.local` | Sender address for SMTP alerts |
| `ALERT_EMAIL_RECIPIENTS` | _(empty)_ | Comma-separated recipient emails |
| `SPRING_MAIL_HOST` / `PORT` / `USERNAME` / `PASSWORD` | _(empty)_ | External SMTP relay settings (`AlertEmailNotificationService`) |

> **Security Note:** Never hardcode real database passwords, JWT keys, or SMTP credentials in `application.yml`, `docker-compose.yml`, or source files.

---

## 2. Docker & Docker Compose Architecture

The repository includes container builds for every layer:

- **PostgreSQL 16 (`postgres:16-alpine`)**: Persists data in named volume `postgres_data` and mounts `database/init/` (`01_create_extensions.sql` enabling `pgcrypto`).
- **Python ML Service (`ml-service/Dockerfile`)**: Uses `python:3.11-slim`, installs `requirements.txt`, copies `app/`, `tests/`, pre-trained `.joblib` & metrics JSON files from `models/`, and exposes port `8000`. Note `.dockerignore` excludes large raw UCI `.csv` files (`data/*/raw/`) to keep images lean.
- **Java Spring Boot Backend (`backend/Dockerfile`)**: Two-stage build (`eclipse-temurin:21-jdk-alpine` builds the fat JAR, `eclipse-temurin:21-jre-alpine` executes `app.jar` on port `8080`). On startup, Flyway automatically executes `V1__init_schema.sql` through `V4__add_ai4i_fields_to_maintenance.sql` against PostgreSQL and `DataInitializer` seeds default RBAC accounts (`admin`, `manager`, `viewer`, default password `Password@123`).
- **React Frontend (`frontend/Dockerfile` + `frontend/nginx.conf`)**: Two-stage build (`node:22-alpine` compiles `npm run build` with `VITE_API_BASE_URL`, `nginx:alpine` serves `dist/` on container port `80` / host port `3000` with SPA routing fallback and `/healthz`).

### Running Full Stack via Docker Compose

```bash
cp .env.example .env
docker compose up --build -d
```

Check container health:

```bash
docker compose ps
docker compose logs -f backend ml-service
```

---

## 3. Database Schema Migrations (Flyway + PostgreSQL)

Migrations under `backend/src/main/resources/db/migration/` run automatically on backend boot (`spring.flyway.enabled: true`, `spring.jpa.hibernate.ddl-auto: validate`):

1. `V1__init_schema.sql`: Creates all 12 normalized tables (`users`, `facilities`, `assets`, `energy_usage`, `occupancy_records`, `maintenance_records`, `security_events`, `cost_reports`, `alerts`, `work_orders`, `agent_execution_logs`, `agent_recommendations`) with `CHECK` constraints, foreign keys, and indexes.
2. `V2__seed_sample_data.sql`: Inserts 2 sample facilities (`TOWER-A`, `DC-WEST`), 4 assets (`CHILLER-01`, `AHU-F3-01`, `PANEL-LOBBY-01`, `CRAC-DC-01`), synthetic telemetry across all domains, open alerts, a sample work order, and an initial agent execution log + recommendation.
3. `V3__add_water_and_hvac_to_energy.sql`: Adds `water_m3` and `hvac_kwh` columns to `energy_usage`.
4. `V4__add_ai4i_fields_to_maintenance.sql`: Adds `air_temp_c`, `rotational_speed_rpm`, `torque_nm`, `tool_wear_min`, and `rule_health_score` to `maintenance_records`.

> Manual helper scripts in `database/init/01_create_extensions.sql` and `database/seeds/02_seed_reference_data.sql` match the 12-table PostgreSQL schema.

---

## 4. Exact Commands to Run Locally (Bare-Metal)

### Prerequisites
- PostgreSQL 16 running on `localhost:5432` with database `facilityops`, user `facilityops_user`, password matching `.env` (plus `CREATE EXTENSION IF NOT EXISTS pgcrypto;`)
- Java 21 (JDK 21), Python 3.11+, Node.js 20+ / 22+

### Terminal 1 — Python FastAPI ML Service (`http://127.0.0.1:8000`)

```powershell
cd d:\Agentic_AI_Platfrom_project\ml-service
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
uvicorn app.main:app --host 127.0.0.1 --port 8000
```

### Terminal 2 — Java Spring Boot Backend (`http://127.0.0.1:8080`)

```powershell
cd d:\Agentic_AI_Platfrom_project\backend
$env:POSTGRES_HOST="localhost"
$env:POSTGRES_PORT="5432"
$env:POSTGRES_DB="facilityops"
$env:POSTGRES_USER="facilityops_user"
$env:POSTGRES_PASSWORD="facilityops_dev_pass"
$env:ML_SERVICE_URL="http://127.0.0.1:8000"
.\mvnw.cmd spring-boot:run
```

### Terminal 3 — React Frontend (`http://127.0.0.1:5173`)

```powershell
cd d:\Agentic_AI_Platfrom_project\frontend
npm install
npm run dev
```

Access URLs once running:
- **Frontend UI:** `http://localhost:5173` (or `http://localhost:3000` in Docker Nginx)
- **Spring Boot Swagger UI:** `http://localhost:8080/swagger-ui.html`
- **FastAPI Swagger Docs:** `http://localhost:8000/docs`
- **Sample Preview Mode (UI-only without backend):** Open `/login` and click **Preview UI** with `ADMIN`, `FACILITY_MANAGER`, or `VIEWER`.
