import json
from pathlib import Path
import joblib
import numpy as np
import pandas as pd

from app.core.config import settings
from app.core.logging import logger
from app.schemas.ml_contracts import (
    CostActionItem,
    CostOptimizeRequest,
    CostOptimizeResponse,
    EnergyForecastRequest,
    EnergyForecastResponse,
    MaintenancePredictRequest,
    MaintenancePredictResponse,
    OccupancyPredictRequest,
    OccupancyPredictResponse,
    SecurityScoreRequest,
    SecurityScoreResponse,
)
from app.training.evaluate_models import MODEL_VERSION, train_and_save_all

ZONE_TYPE_MAP = {
    "OFFICE": 0,
    "SERVER_ROOM": 1,
    "HVAC_PLANT": 2,
    "LOBBY": 3,
    "PARKING": 3,
}


class InferenceService:
    """Loads Scikit-learn artifacts and serves predictions for all 5 facility agents."""

    def __init__(self, model_dir: Path | None = None, data_dir: Path | None = None) -> None:
        self.model_dir = Path(model_dir or settings.ml_model_dir)
        self.data_dir = Path(data_dir or settings.ml_data_dir)
        self.energy_bundle: dict | None = None
        self.maintenance_bundle: dict | None = None
        self.occupancy_bundle: dict | None = None
        self.security_bundle: dict | None = None
        self.metadata: dict = {}

    @property
    def is_ready(self) -> bool:
        return all([
            self.energy_bundle is not None,
            self.maintenance_bundle is not None,
            self.occupancy_bundle is not None,
            self.security_bundle is not None,
        ])

    def load_or_train(self) -> None:
        required_files = [
            self.model_dir / "energy_model.joblib",
            self.model_dir / "maintenance_model.joblib",
            self.model_dir / "occupancy_model.joblib",
            self.model_dir / "security_model.joblib",
            self.model_dir / "model_metadata.json",
        ]
        if not all(f.exists() for f in required_files):
            logger.info("Model artifacts missing in %s; training models now...", self.model_dir)
            train_and_save_all(model_dir=self.model_dir, data_dir=self.data_dir)

        self.energy_bundle = joblib.load(self.model_dir / "energy_model.joblib")
        self.maintenance_bundle = joblib.load(self.model_dir / "maintenance_model.joblib")
        self.occupancy_bundle = joblib.load(self.model_dir / "occupancy_model.joblib")
        self.security_bundle = joblib.load(self.model_dir / "security_model.joblib")
        with open(self.model_dir / "model_metadata.json", "r", encoding="utf-8") as f:
            self.metadata = json.load(f)
        logger.info("Loaded ML model artifacts (version=%s)", self.metadata.get("model_version", MODEL_VERSION))

    def predict_energy(self, req: EnergyForecastRequest) -> EnergyForecastResponse:
        assert self.energy_bundle is not None
        zone_code = ZONE_TYPE_MAP.get(req.zone_type.upper(), 0)
        row = pd.DataFrame([{
            "zone_type_code": zone_code,
            "hour_of_day": req.hour_of_day,
            "day_of_week": req.day_of_week,
            "outdoor_temp_c": req.outdoor_temp_c,
            "occupancy_count": req.occupancy_count,
            "recent_kwh_1h": req.recent_kwh_1h,
            "recent_kwh_3h_avg": req.recent_kwh_3h_avg,
        }])
        predicted_kwh = float(self.energy_bundle["regressor"].predict(row[self.energy_bundle["features"]])[0])

        iso_input = pd.DataFrame([{
            "hour_of_day": req.hour_of_day,
            "occupancy_count": req.occupancy_count,
            "recent_kwh_1h": req.current_kwh if req.current_kwh is not None else req.recent_kwh_1h,
            "recent_kwh_3h_avg": req.recent_kwh_3h_avg,
        }])
        raw_decision = float(self.energy_bundle["anomaly_detector"].decision_function(iso_input)[0])
        iso_pred = int(self.energy_bundle["anomaly_detector"].predict(iso_input)[0])

        spike_ratio = (req.current_kwh / max(predicted_kwh, 1.0)) if req.current_kwh is not None else 1.0
        anomaly_detected = (iso_pred == -1) or (spike_ratio > 1.35)
        anomaly_score = round(float(np.clip(0.5 - raw_decision + max(0.0, spike_ratio - 1.0) * 0.4, 0.0, 1.0)), 3)

        r2 = float(self.metadata.get("models", {}).get("energy", {}).get("metrics", {}).get("r2", 0.85))
        confidence = round(float(np.clip(r2, 0.5, 0.99)), 3)

        if anomaly_detected:
            rec = f"Consumption anomaly detected (score {anomaly_score}); inspect HVAC/plug loads in zone."
        elif predicted_kwh > req.recent_kwh_3h_avg * 1.15:
            rec = "Projected load increase ahead; consider pre-cooling before peak tariff window."
        else:
            rec = "Energy load forecast within normal operating band."

        return EnergyForecastResponse(
            zone_id=req.zone_id,
            predicted_kwh=round(max(0.0, predicted_kwh), 2),
            anomaly_detected=anomaly_detected,
            anomaly_score=anomaly_score,
            confidence_score=confidence,
            model_name="RandomForestRegressor+IsolationForest",
            model_version=self.metadata.get("model_version", MODEL_VERSION),
            recommendation=rec,
        )

    def predict_maintenance(self, req: MaintenancePredictRequest) -> MaintenancePredictResponse:
        assert self.maintenance_bundle is not None
        row = pd.DataFrame([{
            "air_temp_c": req.air_temp_c,
            "process_temp_c": req.process_temp_c,
            "vibration_mm_s": req.vibration_mm_s,
            "pressure_bar": req.pressure_bar,
            "runtime_hours": req.runtime_hours,
            "power_kw": req.power_kw,
        }])
        features = self.maintenance_bundle["features"]
        failure_prob = float(self.maintenance_bundle["classifier"].predict_proba(row[features])[0][1])
        rul_hours = float(max(0.0, self.maintenance_bundle["rul_regressor"].predict(row[features])[0]))

        if failure_prob >= 0.70 or rul_hours < 150:
            risk_tier = "CRITICAL"
            rec = f"Schedule urgent preventive inspection for {req.equipment_type}; estimated RUL {rul_hours:.0f}h."
        elif failure_prob >= 0.40 or rul_hours < 500:
            risk_tier = "HIGH"
            rec = "Elevated wear/vibration detected; queue maintenance work order in next window."
        elif failure_prob >= 0.20:
            risk_tier = "MEDIUM"
            rec = "Monitor bearing temperature and vibration trend closely."
        else:
            risk_tier = "LOW"
            rec = "Asset operating within healthy mechanical parameters."

        confidence = round(float(max(failure_prob, 1.0 - failure_prob)), 3)
        return MaintenancePredictResponse(
            equipment_id=req.equipment_id,
            failure_probability=round(failure_prob, 3),
            estimated_rul_hours=round(rul_hours, 1),
            risk_tier=risk_tier,
            confidence_score=confidence,
            model_name="RandomForestClassifier+GradientBoostingRegressor",
            model_version=self.metadata.get("model_version", MODEL_VERSION),
            recommendation=rec,
        )

    def predict_occupancy(self, req: OccupancyPredictRequest) -> OccupancyPredictResponse:
        assert self.occupancy_bundle is not None
        row = pd.DataFrame([{
            "temperature_c": req.temperature_c,
            "humidity_pct": req.humidity_pct,
            "light_lux": req.light_lux,
            "co2_ppm": req.co2_ppm,
            "hour_of_day": req.hour_of_day,
            "day_of_week": req.day_of_week,
            "recent_badge_ins": req.recent_badge_ins,
        }])
        features = self.occupancy_bundle["features"]
        occ_prob = float(self.occupancy_bundle["classifier"].predict_proba(row[features])[0][1])
        pred_count = int(round(max(0.0, float(self.occupancy_bundle["regressor"].predict(row[features])[0]))))
        pred_count = min(pred_count, req.max_occupancy)
        utilization_pct = round((pred_count / max(req.max_occupancy, 1)) * 100.0, 1)

        if utilization_pct < 15.0:
            rec = "Low zone utilization; eligible for HVAC setback and lighting dimming."
        elif utilization_pct > 85.0:
            rec = "High occupancy density; ensure fresh-air ventilation and cooling capacity."
        else:
            rec = "Moderate zone occupancy; maintain standard comfort setpoint."

        return OccupancyPredictResponse(
            zone_id=req.zone_id,
            predicted_occupancy=pred_count,
            utilization_pct=utilization_pct,
            occupied_probability=round(occ_prob, 3),
            confidence_score=round(float(max(occ_prob, 1.0 - occ_prob)), 3),
            model_name="GradientBoostingClassifier+RandomForestRegressor",
            model_version=self.metadata.get("model_version", MODEL_VERSION),
            recommendation=rec,
        )

    def score_security(self, req: SecurityScoreRequest) -> SecurityScoreResponse:
        assert self.security_bundle is not None
        row = pd.DataFrame([{
            "zone_sensitivity": req.zone_sensitivity,
            "hour_of_day": req.hour_of_day,
            "is_after_hours": int(req.is_after_hours),
            "failed_attempts_15m": req.failed_attempts_15m,
            "door_held_seconds": req.door_held_seconds,
            "door_forced": int(req.door_forced),
            "events_last_hour": req.events_last_hour,
        }])
        features = self.security_bundle["features"]
        raw_decision = float(self.security_bundle["detector"].decision_function(row[features])[0])
        iso_pred = int(self.security_bundle["detector"].predict(row[features])[0])

        risk_factors: list[str] = []
        if req.door_forced:
            risk_factors.append("DOOR_FORCED_OPEN")
        if req.is_after_hours and req.zone_sensitivity >= 3:
            risk_factors.append("AFTER_HOURS_SENSITIVE_ZONE_ACCESS")
        if req.failed_attempts_15m >= 3:
            risk_factors.append("REPEATED_BADGE_FAILURES")
        if req.door_held_seconds >= 20.0:
            risk_factors.append("DOOR_HELD_OPEN_PROLONGED")

        rule_boost = 0.22 * len(risk_factors) + (0.30 if req.door_forced else 0.0)
        anomaly_score = round(float(np.clip(0.45 - raw_decision + rule_boost, 0.0, 1.0)), 3)
        is_anomalous = (iso_pred == -1) or (anomaly_score >= 0.65) or req.door_forced

        if anomaly_score >= 0.80 or req.door_forced:
            risk_level = "CRITICAL"
            rec = "Immediate security verification required; consider locking zone access."
        elif anomaly_score >= 0.60:
            risk_level = "HIGH"
            rec = "Review badge access logs and verify authorized personnel on site."
        elif anomaly_score >= 0.35:
            risk_level = "MEDIUM"
            rec = "Monitor zone door sensors for repeat anomalies."
        else:
            risk_level = "LOW"
            rec = "Access pattern consistent with normal building security baseline."

        return SecurityScoreResponse(
            zone_id=req.zone_id,
            anomaly_score=anomaly_score,
            is_anomalous=is_anomalous,
            risk_level=risk_level,
            risk_factors=risk_factors,
            confidence_score=round(float(np.clip(0.65 + abs(anomaly_score - 0.5) * 0.6, 0.5, 0.99)), 3),
            model_name="StandardScaler+IsolationForest",
            model_version=self.metadata.get("model_version", MODEL_VERSION),
            recommendation=rec,
        )

    def optimize_cost(self, req: CostOptimizeRequest) -> CostOptimizeResponse:
        baseline_cost = req.predicted_kwh * req.current_tariff_rate
        actions: list[CostActionItem] = []
        total_kwh_saved = 0.0
        total_cost_saved = 0.0

        if req.avg_utilization_pct < 25.0 and req.predicted_kwh > 10.0:
            kwh_saved = round(req.predicted_kwh * 0.18, 2)
            cost_saved = round(kwh_saved * req.current_tariff_rate, 2)
            total_kwh_saved += kwh_saved
            total_cost_saved += cost_saved
            actions.append(CostActionItem(
                action_code="HVAC_LIGHTING_SETBACK",
                description="Apply HVAC +2C setback and dim non-essential lighting in low-occupancy zones.",
                estimated_kwh_saved=kwh_saved,
                estimated_cost_saved=cost_saved,
                priority="HIGH",
            ))

        if req.tariff_period.upper() == "ON_PEAK" and req.current_tariff_rate > req.off_peak_tariff_rate:
            shiftable_kwh = round(req.predicted_kwh * 0.12, 2)
            rate_spread = req.current_tariff_rate - req.off_peak_tariff_rate
            cost_saved = round(shiftable_kwh * rate_spread, 2)
            total_kwh_saved += shiftable_kwh * 0.15
            total_cost_saved += cost_saved
            actions.append(CostActionItem(
                action_code="TOU_PEAK_LOAD_SHIFT",
                description="Shift flexible chiller pre-cooling and batch equipment cycles to off-peak tariff window.",
                estimated_kwh_saved=round(shiftable_kwh * 0.15, 2),
                estimated_cost_saved=cost_saved,
                priority="HIGH",
            ))

        if req.high_risk_equipment_count > 0:
            est_kwh = round(req.predicted_kwh * 0.05 * req.high_risk_equipment_count, 2)
            cost_saved = round(est_kwh * req.current_tariff_rate, 2)
            total_kwh_saved += est_kwh
            total_cost_saved += cost_saved
            actions.append(CostActionItem(
                action_code="PREVENTIVE_EFFICIENCY_TUNE",
                description=f"Service {req.high_risk_equipment_count} high-risk asset(s) to eliminate efficiency degradation penalty.",
                estimated_kwh_saved=est_kwh,
                estimated_cost_saved=cost_saved,
                priority="MEDIUM",
            ))

        if not actions:
            actions.append(CostActionItem(
                action_code="BASELINE_MONITOR",
                description="Current tariff and utilization are well-aligned; continue automated monitoring.",
                estimated_kwh_saved=0.0,
                estimated_cost_saved=0.0,
                priority="LOW",
            ))

        projected_cost = max(0.0, baseline_cost - total_cost_saved)
        savings_pct = (total_cost_saved / baseline_cost * 100.0) if baseline_cost > 0 else 0.0

        return CostOptimizeResponse(
            building_id=req.building_id,
            baseline_hourly_cost=round(baseline_cost, 2),
            projected_optimized_cost=round(projected_cost, 2),
            estimated_hourly_savings=round(total_cost_saved, 2),
            savings_pct=round(savings_pct, 1),
            actions=actions,
            confidence_score=0.88,
            model_name="TOU_CostOptimizer",
            model_version=self.metadata.get("model_version", MODEL_VERSION),
        )


inference_service = InferenceService()
