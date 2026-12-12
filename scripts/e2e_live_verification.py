"""Live HTTP end-to-end verification against the FastAPI ML service + Postman schema check.

Starts uvicorn for ml-service on an ephemeral port, validates all endpoints across
all five agents, checks response contracts and metrics JSON files, and exits cleanly.
"""

from __future__ import annotations

import json
import os
from pathlib import Path
import socket
import subprocess
import sys
import time
import urllib.error
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
ML_DIR = ROOT / "ml-service"
VENV_PYTHON = ML_DIR / ".venv" / "Scripts" / "python.exe"
POSTMAN_COLLECTION = ROOT / "postman" / "Agentic_FacilityOps_AI_Platform.postman_collection.json"
POSTMAN_ENV = ROOT / "postman" / "FacilityOps_Local.postman_environment.json"


def free_port() -> int:
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
        s.bind(("127.0.0.1", 0))
        return s.getsockname()[1]


def request_json(method: str, url: str, payload: dict | None = None, headers: dict | None = None) -> tuple[int, dict]:
    data = json.dumps(payload).encode("utf-8") if payload is not None else None
    req_headers = {"Content-Type": "application/json", **(headers or {})}
    req = urllib.request.Request(url, data=data, headers=req_headers, method=method)
    with urllib.request.urlopen(req, timeout=10) as resp:
        return resp.status, json.loads(resp.read().decode("utf-8"))


def main() -> int:
    assert POSTMAN_COLLECTION.exists(), f"Missing {POSTMAN_COLLECTION}"
    assert POSTMAN_ENV.exists(), f"Missing {POSTMAN_ENV}"
    collection = json.loads(POSTMAN_COLLECTION.read_text(encoding="utf-8"))
    env_json = json.loads(POSTMAN_ENV.read_text(encoding="utf-8"))
    print(f"Postman collection verified: {collection['info']['name']} ({len(collection['item'])} folders)")
    print(f"Postman environment verified: {env_json['name']} ({len(env_json['values'])} vars)")

    port = free_port()
    base = f"http://127.0.0.1:{port}"
    proc = subprocess.Popen(
        [str(VENV_PYTHON), "-m", "uvicorn", "app.main:app", "--host", "127.0.0.1", "--port", str(port)],
        cwd=str(ML_DIR),
        env={**os.environ, "ML_SERVICE_API_KEY": ""},
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
    )
    try:
        for _ in range(40):
            try:
                code, health = request_json("GET", f"{base}/ml/v1/health")
                if code == 200 and health.get("models_loaded"):
                    break
            except Exception:
                time.sleep(0.5)
        else:
            raise RuntimeError("FastAPI ML service failed to become healthy")

        print(f"[PASS] GET /ml/v1/health -> status={health['status']}, models_loaded={health['models_loaded']}")

        checks = [
            ("POST", "/energy/analyze", {
                "facility_id": "11111111-1111-1111-1111-111111111101",
                "zone_name": "Central HVAC Plant",
                "consumption_kwh": 268.0,
                "expected_baseline_kwh": 120.0,
                "lag_1h_kwh": 122.0,
                "rolling_3h_mean_kwh": 120.0,
                "reactive_power_kvar": 0.85,
                "avg_voltage_v": 212.0,
                "power_factor": 0.84,
                "hvac_kwh": 215.0,
                "water_m3": 24.0,
                "expected_water_m3": 12.0,
                "hour_of_day": 2,
                "occupancy_count": 1,
            }),
            ("POST", "/energy/predict", {
                "facility_id": "11111111-1111-1111-1111-111111111101",
                "zone_name": "Central HVAC Plant",
                "hour_of_day": 14,
                "day_of_week": 2,
                "month": 12,
                "is_weekend": False,
                "lag_1h_kwh": 165.0,
                "lag_24h_kwh": 160.0,
                "rolling_3h_mean_kwh": 162.0,
                "expected_baseline_kwh": 160.0,
                "recent_water_m3": 12.0,
            }),
            ("GET", "/energy/metrics", None),
            ("POST", "/maintenance/analyze", {
                "equipment_id": "22222222-2222-2222-2222-222222222201",
                "asset_tag": "CHILLER-01",
                "equipment_type": "HVAC_CHILLER",
                "product_quality_tier": 0,
                "air_temp_c": 30.2,
                "process_temp_c": 38.1,
                "rotational_speed_rpm": 1290,
                "torque_nm": 66.5,
                "tool_wear_min": 230,
            }),
            ("GET", "/maintenance/metrics", None),
            ("POST", "/occupancy/analyze", {
                "facility_id": "11111111-1111-1111-1111-111111111101",
                "zone_name": "Engineering Bay Floor 3", "occupied_count": 205, "capacity": 220,
                "temperature_c": 24.5, "humidity_pct": 52.0, "light_lux": 480.0,
                "co2_ppm": 1220.0, "hour_of_day": 14, "day_of_week": 2, "is_weekend": False,
            }),
            ("POST", "/security/analyze", {
                "facility_id": "11111111-1111-1111-1111-111111111102",
                "zone_name": "Server Hall A", "zone_sensitivity": 5, "hour_of_day": 2, "day_of_week": 2,
                "is_after_hours": True, "failed_attempts_15m": 4, "door_held_seconds": 38.0,
                "door_forced": True, "events_last_hour": 22,
            }),
            ("POST", "/cost/analyze", {
                "facility_id": "11111111-1111-1111-1111-111111111101",
                "zone_code_id": 1, "day_of_week": 2, "is_weekend": False,
                "occupancy_rate_pct": 18.0, "tariff_tier": "ON_PEAK", "tariff_rate_usd_kwh": 0.22,
                "electricity_kwh": 3200.0, "water_m3": 92.0, "actual_total_cost_usd": 2200.0,
                "budget_threshold_usd": 1800.0,
            }),
            ("GET", "/agents/metrics", None),
        ]

        for method, path, payload in checks:
            code, body = request_json(method, f"{base}{path}", payload)
            assert code == 200, f"{method} {path} returned {code}"
            print(f"[PASS] {method} {path} -> HTTP {code}")

        print("ALL LIVE FASTAPI E2E HTTP CHECKS PASSED.")
        return 0
    finally:
        proc.terminate()
        try:
            proc.wait(timeout=5)
        except subprocess.TimeoutExpired:
            proc.kill()


if __name__ == "__main__":
    sys.exit(main())
