import asyncio
import httpx

from app.main import app
from app.services.domain_agents_service import domain_agents_service


async def _req(method: str, path: str, body: dict | None = None) -> httpx.Response:
    transport = httpx.ASGITransport(app=app)
    async with httpx.AsyncClient(transport=transport, base_url="http://testserver") as client:
        return await client.request(method, path, json=body)


def test_occupancy_security_and_cost_endpoints() -> None:
    domain_agents_service.load_or_train()

    occ_resp = asyncio.run(_req("POST", "/occupancy/analyze", {
        "facility_id": "11111111-1111-1111-1111-111111111101",
        "zone_name": "Engineering Bay Floor 3",
        "occupied_count": 205,
        "capacity": 220,
        "temperature_c": 24.5,
        "humidity_pct": 52.0,
        "light_lux": 480.0,
        "co2_ppm": 1240.0,
        "hour_of_day": 14,
        "day_of_week": 2,
        "is_weekend": False,
    }))
    assert occ_resp.status_code == 200
    occ = occ_resp.json()
    assert occ["overcrowding_detected"] is True
    assert occ["iaq_warning"] is True
    assert occ["alert_recommended"] is True

    sec_resp = asyncio.run(_req("POST", "/security/analyze", {
        "facility_id": "11111111-1111-1111-1111-111111111102",
        "zone_name": "Server Hall A",
        "zone_sensitivity": 5,
        "hour_of_day": 2,
        "day_of_week": 2,
        "is_after_hours": True,
        "failed_attempts_15m": 4,
        "door_held_seconds": 40.0,
        "door_forced": True,
        "events_last_hour": 22,
    }))
    assert sec_resp.status_code == 200
    sec = sec_resp.json()
    assert sec["unusual_access_detected"] is True
    assert sec["severity"] == "CRITICAL"

    cost_resp = asyncio.run(_req("POST", "/cost/analyze", {
        "facility_id": "11111111-1111-1111-1111-111111111101",
        "zone_code_id": 1,
        "day_of_week": 2,
        "is_weekend": False,
        "occupancy_rate_pct": 18.0,
        "tariff_tier": "ON_PEAK",
        "tariff_rate_usd_kwh": 0.22,
        "electricity_kwh": 3200.0,
        "water_m3": 95.0,
        "actual_total_cost_usd": 2250.0,
        "budget_threshold_usd": 1800.0,
    }))
    assert cost_resp.status_code == 200
    cost = cost_resp.json()
    assert cost["budget_violation_detected"] is True
    assert cost["alert_recommended"] is True
    assert cost["estimated_savings_usd"] > 0


def test_domain_agents_normal_cases_and_metrics_endpoint() -> None:
    domain_agents_service.load_or_train()

    occ_normal = asyncio.run(_req("POST", "/occupancy/analyze", {
        "facility_id": "11111111-1111-1111-1111-111111111101",
        "zone_name": "Main Lobby",
        "occupied_count": 30,
        "capacity": 140,
        "temperature_c": 22.4,
        "humidity_pct": 45.0,
        "light_lux": 380.0,
        "co2_ppm": 520.0,
        "hour_of_day": 10,
        "day_of_week": 1,
        "is_weekend": False,
    }))
    assert occ_normal.status_code == 200
    assert occ_normal.json()["overcrowding_detected"] is False
    assert occ_normal.json()["alert_recommended"] is False

    sec_normal = asyncio.run(_req("POST", "/security/analyze", {
        "facility_id": "11111111-1111-1111-1111-111111111101",
        "zone_name": "Main Lobby",
        "zone_sensitivity": 1,
        "hour_of_day": 10,
        "day_of_week": 1,
        "is_after_hours": False,
        "failed_attempts_15m": 0,
        "door_held_seconds": 3.5,
        "door_forced": False,
        "events_last_hour": 6,
    }))
    assert sec_normal.status_code == 200
    assert sec_normal.json()["unusual_access_detected"] is False
    assert sec_normal.json()["severity"] in {"LOW", "MEDIUM"}

    cost_normal = asyncio.run(_req("POST", "/cost/analyze", {
        "facility_id": "11111111-1111-1111-1111-111111111102",
        "zone_code_id": 2,
        "day_of_week": 1,
        "is_weekend": False,
        "occupancy_rate_pct": 72.0,
        "tariff_tier": "OFF_PEAK",
        "tariff_rate_usd_kwh": 0.085,
        "electricity_kwh": 1400.0,
        "water_m3": 32.0,
        "actual_total_cost_usd": 920.0,
        "budget_threshold_usd": 1800.0,
    }))
    assert cost_normal.status_code == 200
    assert cost_normal.json()["budget_violation_detected"] is False

    metrics_resp = asyncio.run(_req("GET", "/agents/metrics"))
    assert metrics_resp.status_code == 200
    m = metrics_resp.json()
    assert "occupancy" in m and "security" in m and "cost" in m
