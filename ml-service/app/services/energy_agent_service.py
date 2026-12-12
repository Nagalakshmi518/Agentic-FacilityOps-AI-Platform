from datetime import datetime, timezone
import json
from pathlib import Path
import uuid
import joblib
import numpy as np
import pandas as pd

from app.core.config import settings
from app.core.logging import logger
from app.schemas.energy_contracts import (
    EnergyAnalyzeRequest,
    EnergyAnalyzeResponse,
    EnergyPredictRequest,
    EnergyPredictResponse,
    EnergyRecommendationItem,
)
from app.training.train_energy_agent import train_and_evaluate_energy


class EnergyAgentService:
    """Dedicated Energy Agent ML & Analytics Engine backed by Scikit-learn Pipelines."""

    def __init__(self, model_dir: Path | None = None, splits_dir: Path | None = None) -> None:
        self.model_dir = Path(model_dir or settings.ml_model_dir)
        self.splits_dir = Path(splits_dir or (Path(__file__).resolve().parents[2] / "data" / "energy" / "splits"))
        self.forecaster_bundle: dict | None = None
        self.anomaly_bundle: dict | None = None
        self.metrics: dict = {}
        self.anomaly_history: list[dict] = []
        self.recommendation_history: list[EnergyRecommendationItem] = []

    @property
    def is_ready(self) -> bool:
        return self.forecaster_bundle is not None and self.anomaly_bundle is not None

    def load_or_train(self) -> None:
        f_path = self.model_dir / "energy_forecaster.joblib"
        a_path = self.model_dir / "energy_anomaly_detector.joblib"
        m_path = self.model_dir / "energy_metrics.json"

        if not (f_path.exists() and a_path.exists() and m_path.exists()):
            logger.info("Energy Agent models missing in %s; training from splits...", self.model_dir)
            train_and_evaluate_energy(splits_dir=self.splits_dir, model_dir=self.model_dir)

        self.forecaster_bundle = joblib.load(f_path)
        self.anomaly_bundle = joblib.load(a_path)
        self.metrics = json.loads(m_path.read_text(encoding="utf-8"))
        logger.info("Loaded Energy Agent models (forecast=%s, anomaly=%s)",
                    self.forecaster_bundle.get("model_version"),
                    self.anomaly_bundle.get("model_version"))

    def _compute_scale(self, reference_kwh: float | None, fallback_kwh: float) -> tuple[bool, float]:
        uci_mean = float(self.anomaly_bundle.get("uci_reference_mean_kwh", 1.085))
        baseline = reference_kwh if (reference_kwh is not None and reference_kwh > 0) else fallback_kwh
        if baseline > 12.0:
            # Commercial facility scale -> normalize relative to zone baseline into UCI feature distribution
            return True, round(baseline / uci_mean, 4)
        return False, 1.0

    def analyze(self, req: EnergyAnalyzeRequest) -> EnergyAnalyzeResponse:
        if not self.is_ready:
            self.load_or_train()

        lag_1h = req.lag_1h_kwh if req.lag_1h_kwh is not None else (req.expected_baseline_kwh or req.consumption_kwh)
        roll_3h = req.rolling_3h_mean_kwh if req.rolling_3h_mean_kwh is not None else lag_1h
        norm_applied, scale = self._compute_scale(req.expected_baseline_kwh, roll_3h)

        norm_kwh = req.consumption_kwh / scale
        norm_lag_1h = lag_1h / scale
        norm_roll_3h = max(roll_3h / scale, 0.15)
        hvac_kwh_val = req.hvac_kwh if req.hvac_kwh is not None else 0.0
        sub3_wh = (hvac_kwh_val / scale) * 1000.0 if req.hvac_kwh is not None else float(self.anomaly_bundle.get("uci_reference_sub3_mean_wh", 363.0))

        row = pd.DataFrame([{
            "active_energy_kwh": norm_kwh,
            "reactive_power_kvar": req.reactive_power_kvar,
            "avg_voltage_v": req.avg_voltage_v,
            "sub_metering_3_wh": sub3_wh,
            "hour_of_day": req.hour_of_day,
            "lag_1h_kwh": norm_lag_1h,
            "rolling_3h_mean_kwh": norm_roll_3h,
            "residual_vs_rolling_3h": norm_kwh - norm_roll_3h,
            "ratio_vs_rolling_3h": norm_kwh / norm_roll_3h,
        }])

        features = self.anomaly_bundle["features"]
        iso_pred = int(self.anomaly_bundle["pipeline"].predict(row[features])[0])
        decision_val = float(self.anomaly_bundle["pipeline"].decision_function(row[features])[0])
        anomaly_score = round(float(np.clip(0.5 - decision_val * 1.8, 0.0, 1.0)), 4)

        wastage_reasons: list[str] = []
        ratio = req.consumption_kwh / max(roll_3h, 0.1)
        is_off_hours = req.hour_of_day < 6 or req.hour_of_day >= 22

        if iso_pred == -1:
            wastage_reasons.append("IsolationForest flagged multivariate load deviation.")
        if ratio >= 1.35:
            wastage_reasons.append(f"Consumption is {(ratio - 1.0) * 100:.1f}% above trailing 3h baseline.")
        if is_off_hours and req.occupancy_count <= 5 and ratio >= 1.15:
            wastage_reasons.append("Off-hours energy wastage detected during near-zero occupancy.")
        if req.power_factor < 0.90:
            wastage_reasons.append(f"Low power factor ({req.power_factor:.2f} < 0.90) causing reactive power penalty.")

        water_status = "NORMAL"
        if req.expected_water_m3 and req.expected_water_m3 > 0 and req.water_m3 > req.expected_water_m3 * 1.35:
            water_status = "EXCESS_WATER_FLOW"
            wastage_reasons.append(
                f"Water usage ({req.water_m3:.2f} m3) exceeds expected baseline ({req.expected_water_m3:.2f} m3)."
            )

        hvac_share_pct = None
        hvac_analysis = "No separate HVAC sub-meter reading provided."
        if req.hvac_kwh is not None and req.consumption_kwh > 0:
            hvac_share_pct = round(min(100.0, (req.hvac_kwh / req.consumption_kwh) * 100.0), 1)
            if hvac_share_pct > 65.0:
                hvac_analysis = f"High HVAC load share ({hvac_share_pct}% of zone kWh); check chiller/AHU setpoints."
                wastage_reasons.append("Excessive HVAC consumption share (>65%).")
            else:
                hvac_analysis = f"HVAC load accounts for {hvac_share_pct}% of total zone consumption."

        anomaly_detected = (iso_pred == -1) or (ratio >= 1.40)
        wastage_detected = len(wastage_reasons) > 0
        alert_recommended = anomaly_detected or (len(wastage_reasons) >= 2)
        alert_severity = "CRITICAL" if (anomaly_score >= 0.78 or ratio >= 1.75) else ("HIGH" if alert_recommended else ("MEDIUM" if wastage_detected else "LOW"))

        recs = self._build_recommendations(req, roll_3h, hvac_share_pct, water_status, wastage_detected, is_off_hours)

        if anomaly_detected or wastage_detected:
            self.anomaly_history.insert(0, {
                "id": str(uuid.uuid4()),
                "timestamp": req.timestamp or datetime.now(timezone.utc).isoformat(),
                "facility_id": req.facility_id,
                "zone_name": req.zone_name,
                "consumption_kwh": req.consumption_kwh,
                "baseline_kwh": round(roll_3h, 2),
                "water_m3": req.water_m3,
                "anomaly_score": anomaly_score,
                "severity": alert_severity,
                "reasons": wastage_reasons,
                "data_source": req.data_source,
            })
            self.anomaly_history = self.anomaly_history[:100]

        for r in recs:
            self.recommendation_history.insert(0, r)
        self.recommendation_history = self.recommendation_history[:100]

        return EnergyAnalyzeResponse(
            facility_id=req.facility_id,
            zone_name=req.zone_name,
            anomaly_detected=anomaly_detected,
            anomaly_score=anomaly_score,
            wastage_detected=wastage_detected,
            wastage_reasons=wastage_reasons,
            electricity_status="ANOMALY" if anomaly_detected else ("WASTAGE_WARNING" if wastage_detected else "NORMAL"),
            water_status=water_status,
            water_m3=req.water_m3,
            hvac_share_pct=hvac_share_pct,
            hvac_analysis=hvac_analysis,
            normalization_applied=norm_applied,
            scale_factor=scale,
            alert_recommended=alert_recommended,
            alert_severity=alert_severity,
            model_version=str(self.anomaly_bundle.get("model_version", "energy-anomaly-1.0.0")),
            recommendations=recs,
        )

    def predict(self, req: EnergyPredictRequest) -> EnergyPredictResponse:
        if not self.is_ready:
            self.load_or_train()

        norm_applied, scale = self._compute_scale(req.expected_baseline_kwh, req.rolling_3h_mean_kwh)
        row = pd.DataFrame([{
            "hour_of_day": req.hour_of_day,
            "day_of_week": req.day_of_week,
            "month": req.month,
            "is_weekend": int(req.is_weekend),
            "lag_1h_kwh": req.lag_1h_kwh / scale,
            "lag_24h_kwh": req.lag_24h_kwh / scale,
            "rolling_3h_mean_kwh": req.rolling_3h_mean_kwh / scale,
        }])

        features = self.forecaster_bundle["features"]
        pred_norm = float(max(0.0, self.forecaster_bundle["pipeline"].predict(row[features])[0]))
        predicted_kwh = round(pred_norm * scale, 2)

        # Simulated water demand projection proportional to hour-of-day occupancy profile
        water_factor = 1.15 if (8 <= req.hour_of_day <= 18 and not req.is_weekend) else 0.75
        predicted_water = round(req.recent_water_m3 * water_factor, 2)
        test_r2 = float(self.metrics.get("forecasting", {}).get("test", {}).get("model_r2", 0.566))

        return EnergyPredictResponse(
            facility_id=req.facility_id,
            zone_name=req.zone_name,
            predicted_kwh=predicted_kwh,
            baseline_persistence_kwh=round(req.lag_1h_kwh, 2),
            predicted_water_m3=predicted_water,
            normalization_applied=norm_applied,
            scale_factor=scale,
            confidence_r2_reference=test_r2,
            model_algorithm=str(self.metrics.get("forecasting", {}).get("model_algorithm", "HistGradientBoostingRegressor")),
            model_version=str(self.forecaster_bundle.get("model_version", "energy-forecast-1.0.0")),
        )

    def _build_recommendations(
        self,
        req: EnergyAnalyzeRequest,
        baseline_kwh: float,
        hvac_share_pct: float | None,
        water_status: str,
        wastage_detected: bool,
        is_off_hours: bool,
    ) -> list[EnergyRecommendationItem]:
        items: list[EnergyRecommendationItem] = []
        excess_kwh = max(0.0, req.consumption_kwh - baseline_kwh)

        if is_off_hours and req.occupancy_count <= 5 and wastage_detected:
            saved_kwh = round(max(excess_kwh, req.consumption_kwh * 0.20), 2)
            items.append(EnergyRecommendationItem(
                id=str(uuid.uuid4()),
                category="OFF_HOURS_SETBACK",
                priority="HIGH",
                title=f"Enforce After-Hours HVAC & Lighting Setback ({req.zone_name})",
                description="Zone has near-zero occupancy during off-hours; apply +3C HVAC deadband and turn off non-essential lighting.",
                estimated_kwh_saved=saved_kwh,
                estimated_savings_usd=round(saved_kwh * 0.15, 2),
            ))

        if hvac_share_pct is not None and hvac_share_pct > 65.0:
            saved_kwh = round((req.hvac_kwh or 0.0) * 0.14, 2)
            items.append(EnergyRecommendationItem(
                id=str(uuid.uuid4()),
                category="HVAC_OPTIMIZATION",
                priority="HIGH",
                title=f"Optimize Chiller/AHU Cooling Load ({req.zone_name})",
                description=f"HVAC consumes {hvac_share_pct}% of zone electricity. Inspect damper scheduling and condenser water temperature.",
                estimated_kwh_saved=saved_kwh,
                estimated_savings_usd=round(saved_kwh * 0.15, 2),
            ))

        if req.power_factor < 0.90:
            items.append(EnergyRecommendationItem(
                id=str(uuid.uuid4()),
                category="POWER_FACTOR_CORRECTION",
                priority="MEDIUM",
                title=f"Correct Low Power Factor ({req.power_factor:.2f}) in {req.zone_name}",
                description="Engage capacitor bank / VFD harmonic filtering to raise power factor above 0.95 and avoid utility kVAR penalties.",
                estimated_kwh_saved=round(req.consumption_kwh * 0.04, 2),
                estimated_savings_usd=round(req.consumption_kwh * 0.04 * 0.15, 2),
            ))

        if water_status == "EXCESS_WATER_FLOW":
            saved_m3 = round(max(0.5, req.water_m3 - (req.expected_water_m3 or req.water_m3 * 0.75)), 2)
            items.append(EnergyRecommendationItem(
                id=str(uuid.uuid4()),
                category="WATER_CONSERVATION",
                priority="HIGH",
                title=f"Inspect Cooling Tower / Plumbing Leak ({req.zone_name})",
                description="Water flow exceeds expected baseline by >35%; check makeup water valve and cooling-tower blowdown.",
                estimated_kwh_saved=0.0,
                estimated_water_m3_saved=saved_m3,
                estimated_savings_usd=round(saved_m3 * 2.15, 2),
            ))

        if not items:
            items.append(EnergyRecommendationItem(
                id=str(uuid.uuid4()),
                category="BASELINE_MONITORING",
                priority="LOW",
                title=f"Energy Profile Nominal ({req.zone_name})",
                description="Electricity, HVAC, and water consumption remain within expected operational baselines.",
                estimated_kwh_saved=0.0,
                estimated_savings_usd=0.0,
            ))

        return items


energy_agent_service = EnergyAgentService()
