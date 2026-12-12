import asyncio
import httpx

from app.main import app
from app.services.maintenance_agent_service import maintenance_agent_service


async def _req(method: str, path: str, body: dict | None = None) -> httpx.Response:
    transport = httpx.ASGITransport(app=app)
    async with httpx.AsyncClient(transport=transport, base_url="http://testserver") as client:
        return await client.request(method, path, json=body)


def test_maintenance_normal_warning_and_high_risk_cases() -> None:
    maintenance_agent_service.load_or_train()
    maintenance_agent_service.health_registry.clear()
    maintenance_agent_service.recommendation_history.clear()

    # 1. Normal equipment case
    normal_resp = asyncio.run(_req("POST", "/maintenance/analyze", {
        "equipment_id": "22222222-2222-2222-2222-222222222202",
        "asset_tag": "AHU-F3-01",
        "equipment_type": "AHU",
        "product_quality_tier": 1,
        "air_temp_c": 24.5,
        "process_temp_c": 35.2,
        "rotational_speed_rpm": 1550,
        "torque_nm": 38.0,
        "tool_wear_min": 40,
    }))
    assert normal_resp.status_code == 200
    normal = normal_resp.json()
    assert normal["risk_level"] == "LOW"
    assert normal["rule_health_score"] >= 85.0
    assert normal["ml_failure_probability"] < 0.25
    assert normal["work_order_recommended"] is False

    # 2. Warning / medium-degraded equipment case
    warn_resp = asyncio.run(_req("POST", "/maintenance/analyze", {
        "equipment_id": "22222222-2222-2222-2222-222222222204",
        "asset_tag": "CRAC-DC-01",
        "equipment_type": "HVAC_CHILLER",
        "product_quality_tier": 1,
        "air_temp_c": 26.0,
        "process_temp_c": 36.8,
        "rotational_speed_rpm": 1460,
        "torque_nm": 52.0,
        "tool_wear_min": 188,
    }))
    assert warn_resp.status_code == 200
    warn = warn_resp.json()
    assert warn["rule_health_score"] < normal["rule_health_score"]
    assert warn["risk_level"] in {"MEDIUM", "HIGH"}
    assert len(warn["explainable_reasons"]) >= 1

    # 3. High-risk / critical failure-risk case (heat dissipation + high wear + torque)
    crit_resp = asyncio.run(_req("POST", "/maintenance/analyze", {
        "equipment_id": "22222222-2222-2222-2222-222222222201",
        "asset_tag": "CHILLER-01",
        "equipment_type": "HVAC_CHILLER",
        "product_quality_tier": 0,
        "air_temp_c": 30.2,
        "process_temp_c": 38.1,
        "rotational_speed_rpm": 1290,
        "torque_nm": 66.5,
        "tool_wear_min": 230,
    }))
    assert crit_resp.status_code == 200
    crit = crit_resp.json()
    assert crit["risk_level"] in {"HIGH", "CRITICAL"}
    assert crit["rule_health_score"] < 55.0
    assert crit["work_order_recommended"] is True
    assert crit["alert_recommended"] is True
    assert "does not guarantee" in crit["disclaimer"]

    # Predict-only, health, recommendations, and metrics endpoints
    pred_resp = asyncio.run(_req("POST", "/maintenance/predict", {
        "equipment_id": "22222222-2222-2222-2222-222222222201",
        "product_quality_tier": 0,
        "air_temp_c": 30.2,
        "process_temp_c": 38.1,
        "rotational_speed_rpm": 1290,
        "torque_nm": 66.5,
        "tool_wear_min": 230,
    }))
    assert pred_resp.status_code == 200
    assert pred_resp.json()["ml_failure_probability"] > 0.5

    health_resp = asyncio.run(_req("GET", "/maintenance/health"))
    assert health_resp.status_code == 200
    assert health_resp.json()["total_equipment"] == 3

    recs_resp = asyncio.run(_req("GET", "/maintenance/recommendations"))
    assert recs_resp.status_code == 200
    assert recs_resp.json()["total_recommendations"] >= 3

    metrics_resp = asyncio.run(_req("GET", "/maintenance/metrics"))
    assert metrics_resp.status_code == 200
    m = metrics_resp.json()
    assert m["agent"] == "MAINTENANCE_AGENT"
    assert "random_forest_balanced" in m["model_comparison"]
    assert "hist_gradient_boosting_balanced" in m["model_comparison"]
