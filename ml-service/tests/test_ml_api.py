import asyncio
from pathlib import Path
import httpx

from app.main import app
from app.services.inference_service import inference_service


def _ensure_models_loaded(tmp_path: Path | None = None) -> None:
    if not inference_service.is_ready:
        if tmp_path is not None:
            inference_service.model_dir = tmp_path / "models"
            inference_service.data_dir = tmp_path / "data"
        inference_service.load_or_train()


async def _request(method: str, path: str, json_body: dict | None = None) -> httpx.Response:
    transport = httpx.ASGITransport(app=app)
    async with httpx.AsyncClient(transport=transport, base_url="http://testserver") as client:
        return await client.request(method, path, json=json_body)


def test_health_endpoint(tmp_path: Path) -> None:
    _ensure_models_loaded(tmp_path)
    resp = asyncio.run(_request("GET", "/ml/v1/health"))
    assert resp.status_code == 200
    body = resp.json()
    assert body["status"] == "UP"
    assert body["models_loaded"] is True
    assert "energy" in body["model_metadata"]["models"]
    assert "maintenance" in body["model_metadata"]["models"]


def test_energy_forecast_endpoint(tmp_path: Path) -> None:
    _ensure_models_loaded(tmp_path)
    resp = asyncio.run(_request("POST", "/ml/v1/energy/forecast", {
        "zone_id": "22222222-2222-2222-2222-222222222202",
        "zone_type": "OFFICE",
        "hour_of_day": 14,
        "day_of_week": 2,
        "outdoor_temp_c": 31.5,
        "occupancy_count": 110,
        "recent_kwh_1h": 62.4,
        "recent_kwh_3h_avg": 59.8,
        "current_kwh": 64.1,
    }))
    assert resp.status_code == 200
    data = resp.json()
    assert data["predicted_kwh"] > 0
    assert 0.0 <= data["anomaly_score"] <= 1.0
    assert 0.0 <= data["confidence_score"] <= 1.0


def test_maintenance_predict_endpoint(tmp_path: Path) -> None:
    _ensure_models_loaded(tmp_path)
    resp = asyncio.run(_request("POST", "/ml/v1/maintenance/predict", {
        "equipment_id": "33333333-3333-3333-3333-333333333301",
        "equipment_type": "CHILLER",
        "air_temp_c": 26.0,
        "process_temp_c": 62.0,
        "vibration_mm_s": 8.4,
        "pressure_bar": 8.2,
        "runtime_hours": 6800.0,
        "power_kw": 215.0,
    }))
    assert resp.status_code == 200
    data = resp.json()
    assert 0.0 <= data["failure_probability"] <= 1.0
    assert data["estimated_rul_hours"] >= 0.0
    assert data["risk_tier"] in {"LOW", "MEDIUM", "HIGH", "CRITICAL"}


def test_occupancy_predict_endpoint(tmp_path: Path) -> None:
    _ensure_models_loaded(tmp_path)
    resp = asyncio.run(_request("POST", "/ml/v1/occupancy/predict", {
        "zone_id": "22222222-2222-2222-2222-222222222202",
        "zone_type": "OFFICE",
        "max_occupancy": 180,
        "temperature_c": 23.2,
        "humidity_pct": 48.0,
        "light_lux": 480.0,
        "co2_ppm": 920.0,
        "hour_of_day": 11,
        "day_of_week": 1,
        "recent_badge_ins": 95,
    }))
    assert resp.status_code == 200
    data = resp.json()
    assert 0 <= data["predicted_occupancy"] <= 180
    assert 0.0 <= data["utilization_pct"] <= 100.0


def test_security_score_endpoint(tmp_path: Path) -> None:
    _ensure_models_loaded(tmp_path)
    resp = asyncio.run(_request("POST", "/ml/v1/security/score", {
        "zone_id": "22222222-2222-2222-2222-222222222203",
        "zone_sensitivity": 5,
        "hour_of_day": 2,
        "is_after_hours": True,
        "failed_attempts_15m": 4,
        "door_held_seconds": 45.0,
        "door_forced": True,
        "events_last_hour": 22,
    }))
    assert resp.status_code == 200
    data = resp.json()
    assert data["is_anomalous"] is True
    assert data["risk_level"] == "CRITICAL"
    assert "DOOR_FORCED_OPEN" in data["risk_factors"]


def test_cost_optimize_endpoint(tmp_path: Path) -> None:
    _ensure_models_loaded(tmp_path)
    resp = asyncio.run(_request("POST", "/ml/v1/cost/optimize", {
        "building_id": "11111111-1111-1111-1111-111111111101",
        "predicted_kwh": 240.0,
        "current_tariff_rate": 0.22,
        "off_peak_tariff_rate": 0.085,
        "tariff_period": "ON_PEAK",
        "avg_utilization_pct": 18.0,
        "high_risk_equipment_count": 1,
    }))
    assert resp.status_code == 200
    data = resp.json()
    assert data["estimated_hourly_savings"] > 0
    assert len(data["actions"]) >= 2
