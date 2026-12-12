import asyncio
import httpx

from app.main import app
from app.services.energy_agent_service import energy_agent_service


async def _req(method: str, path: str, body: dict | None = None) -> httpx.Response:
    transport = httpx.ASGITransport(app=app)
    async with httpx.AsyncClient(transport=transport, base_url="http://testserver") as client:
        return await client.request(method, path, json=body)


def test_energy_agent_analyze_and_anomaly_detection() -> None:
    energy_agent_service.load_or_train()
    energy_agent_service.anomaly_history.clear()
    energy_agent_service.recommendation_history.clear()

    # Normal commercial reading
    normal_resp = asyncio.run(_req("POST", "/energy/analyze", {
        "facility_id": "11111111-1111-1111-1111-111111111101",
        "zone_name": "Engineering Bay Floor 3",
        "consumption_kwh": 42.0,
        "expected_baseline_kwh": 41.5,
        "lag_1h_kwh": 41.0,
        "rolling_3h_mean_kwh": 41.5,
        "power_factor": 0.96,
        "hvac_kwh": 18.0,
        "water_m3": 4.2,
        "expected_water_m3": 4.5,
        "hour_of_day": 14,
        "occupancy_count": 120,
    }))
    assert normal_resp.status_code == 200
    normal_data = normal_resp.json()
    assert normal_data["anomaly_detected"] is False
    assert normal_data["normalization_applied"] is True

    # Significant anomaly + off-hours HVAC wastage + excess water flow
    anom_resp = asyncio.run(_req("POST", "/energy/analyze", {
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
    }))
    assert anom_resp.status_code == 200
    anom_data = anom_resp.json()
    assert anom_data["anomaly_detected"] is True
    assert anom_data["wastage_detected"] is True
    assert anom_data["alert_recommended"] is True
    assert anom_data["water_status"] == "EXCESS_WATER_FLOW"
    assert len(anom_data["recommendations"]) >= 3

    anomalies_get = asyncio.run(_req("GET", "/energy/anomalies"))
    assert anomalies_get.status_code == 200
    assert anomalies_get.json()["total_anomalies"] >= 1

    recs_get = asyncio.run(_req("GET", "/energy/recommendations"))
    assert recs_get.status_code == 200
    assert recs_get.json()["total_recommendations"] >= 3


def test_energy_agent_predict_and_metrics() -> None:
    energy_agent_service.load_or_train()

    pred_resp = asyncio.run(_req("POST", "/energy/predict", {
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
    }))
    assert pred_resp.status_code == 200
    pred_data = pred_resp.json()
    assert pred_data["predicted_kwh"] > 0
    assert pred_data["predicted_water_m3"] > 0
    assert pred_data["normalization_applied"] is True

    metrics_resp = asyncio.run(_req("GET", "/energy/metrics"))
    assert metrics_resp.status_code == 200
    m = metrics_resp.json()
    assert m["agent"] == "ENERGY_AGENT"
    assert "test" in m["forecasting"]
    assert m["anomaly_detection"]["test"]["accuracy"] >= 0.85
