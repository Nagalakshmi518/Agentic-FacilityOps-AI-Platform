import json
from pathlib import Path
import joblib
import numpy as np
import pandas as pd

from app.core.config import settings
from app.core.logging import logger
from app.schemas.domain_agents_contracts import (
    CostAnalyzeRequest,
    CostAnalyzeResponse,
    OccupancyAnalyzeRequest,
    OccupancyAnalyzeResponse,
    SecurityAnalyzeRequest,
    SecurityAnalyzeResponse,
)
from app.training.train_remaining_agents import train_and_evaluate_remaining

TARIFF_MAP = {"OFF_PEAK": 0, "MID_PEAK": 1, "ON_PEAK": 2, "BLENDED": 1}


class DomainAgentsService:
    """Real Scikit-learn inference for Occupancy, Security, and Cost Optimization agents."""

    def __init__(self, model_dir: Path | None = None, data_dir: Path | None = None) -> None:
        self.model_dir = Path(model_dir or settings.ml_model_dir)
        self.data_dir = Path(data_dir or settings.ml_data_dir)
        self.occ_bundle: dict | None = None
        self.sec_bundle: dict | None = None
        self.cost_bundle: dict | None = None
        self.metrics: dict = {}

    @property
    def is_ready(self) -> bool:
        return all([self.occ_bundle, self.sec_bundle, self.cost_bundle])

    def load_or_train(self) -> None:
        paths = [
            self.model_dir / "occupancy_classifier.joblib",
            self.model_dir / "security_detector.joblib",
            self.model_dir / "cost_regressor.joblib",
            self.model_dir / "domain_agents_metrics.json",
        ]
        if not all(p.exists() for p in paths):
            logger.info("Training Occupancy/Security/Cost models in %s...", self.model_dir)
            train_and_evaluate_remaining(data_dir=self.data_dir, model_dir=self.model_dir)

        self.occ_bundle = joblib.load(self.model_dir / "occupancy_classifier.joblib")
        self.sec_bundle = joblib.load(self.model_dir / "security_detector.joblib")
        self.cost_bundle = joblib.load(self.model_dir / "cost_regressor.joblib")
        self.metrics = json.loads((self.model_dir / "domain_agents_metrics.json").read_text(encoding="utf-8"))

    def analyze_occupancy(self, req: OccupancyAnalyzeRequest) -> OccupancyAnalyzeResponse:
        if not self.is_ready:
            self.load_or_train()
        assert self.occ_bundle is not None

        row = pd.DataFrame([{
            "temperature_c": req.temperature_c,
            "humidity_pct": req.humidity_pct,
            "light_lux": req.light_lux,
            "co2_ppm": req.co2_ppm,
            "hour_of_day": req.hour_of_day,
            "day_of_week": req.day_of_week,
            "is_weekend": int(req.is_weekend),
        }])
        occ_prob = float(self.occ_bundle["pipeline"].predict_proba(row[self.occ_bundle["features"]])[0][1])
        util_pct = round(min(150.0, (req.occupied_count / max(req.capacity, 1)) * 100.0), 1)
        overcrowding = util_pct >= 85.0 or req.occupied_count > req.capacity
        underutilized = util_pct <= 18.0 and (8 <= req.hour_of_day <= 18) and not req.is_weekend
        iaq_warning = req.co2_ppm >= 1000.0

        findings: list[str] = []
        if overcrowding:
            findings.append(f"Overcrowding detected in {req.zone_name}: {util_pct}% capacity ({req.occupied_count}/{req.capacity}).")
        if iaq_warning:
            findings.append(f"Elevated indoor CO2 ({req.co2_ppm:.0f} ppm >= 1000 ppm threshold).")
        if underutilized:
            findings.append(f"Low daytime zone utilization ({util_pct}%); HVAC/lighting setback opportunity.")
        if not findings:
            findings.append(f"Zone utilization ({util_pct}%) and indoor air quality within comfort limits.")

        if overcrowding and iaq_warning:
            severity = "CRITICAL"
            status = "OVERCROWDED"
        elif overcrowding or iaq_warning:
            severity = "HIGH"
            status = "OVERCROWDED" if overcrowding else "IAQ_WARNING"
        elif underutilized:
            severity = "LOW"
            status = "UNDERUTILIZED"
        else:
            severity = "LOW"
            status = "OPTIMAL"

        if overcrowding:
            rec_title = f"Mitigate Overcrowding in {req.zone_name}"
            rec_text = "Redistribute seating to adjacent zones and boost fresh-air AHU ventilation."
        elif underutilized:
            rec_title = f"Enable Occupancy-Driven HVAC Setback ({req.zone_name})"
            rec_text = "Zone below 18% utilization; apply +2C thermal deadband and dim lighting."
        else:
            rec_title = f"Occupancy Nominal ({req.zone_name})"
            rec_text = "Maintain standard ventilation and comfort setpoints."

        return OccupancyAnalyzeResponse(
            facility_id=req.facility_id,
            zone_name=req.zone_name,
            utilization_pct=util_pct,
            occupied_probability=round(occ_prob, 4),
            overcrowding_detected=overcrowding,
            underutilized_detected=underutilized,
            iaq_warning=iaq_warning,
            status=status,
            alert_recommended=overcrowding or iaq_warning,
            alert_severity=severity,
            findings=findings,
            recommendation_title=rec_title,
            recommendation_text=rec_text,
            model_version=str(self.occ_bundle.get("model_version", "occupancy-uci357-1.0.0")),
        )

    def analyze_security(self, req: SecurityAnalyzeRequest) -> SecurityAnalyzeResponse:
        if not self.is_ready:
            self.load_or_train()
        assert self.sec_bundle is not None

        row = pd.DataFrame([{
            "zone_sensitivity": req.zone_sensitivity,
            "hour_of_day": req.hour_of_day,
            "day_of_week": req.day_of_week,
            "is_after_hours": int(req.is_after_hours),
            "failed_attempts_15m": req.failed_attempts_15m,
            "door_held_seconds": req.door_held_seconds,
            "door_forced": int(req.door_forced),
            "events_last_hour": req.events_last_hour,
        }])
        iso_pred = int(self.sec_bundle["pipeline"].predict(row[self.sec_bundle["features"]])[0])
        dec = float(self.sec_bundle["pipeline"].decision_function(row[self.sec_bundle["features"]])[0])

        factors: list[str] = []
        if req.door_forced:
            factors.append("DOOR_FORCED_OPEN")
        if req.is_after_hours and req.zone_sensitivity >= 3:
            factors.append("AFTER_HOURS_SENSITIVE_ACCESS")
        if req.failed_attempts_15m >= 3:
            factors.append("REPEATED_BADGE_FAILURES")
        if req.door_held_seconds >= 20.0:
            factors.append("PROLONGED_DOOR_HELD_OPEN")
        if iso_pred == -1:
            factors.append("ISOLATION_FOREST_ACCESS_ANOMALY")

        boost = (0.30 if req.door_forced else 0.0) + 0.15 * len(factors)
        score = round(float(np.clip(0.45 - dec * 1.4 + boost, 0.0, 1.0)), 4)
        unusual = (iso_pred == -1) or req.door_forced or len(factors) >= 1

        if req.door_forced or score >= 0.80:
            severity = "CRITICAL"
            rec_title = f"Lockdown & Verify Forced Access in {req.zone_name}"
            rec_text = "Dispatch security patrol, review CCTV footage, and suspend unbadged access."
        elif unusual and score >= 0.55:
            severity = "HIGH"
            rec_title = f"Investigate Unusual Access Pattern ({req.zone_name})"
            rec_text = f"Review badge logs for {', '.join(factors)}."
        elif unusual:
            severity = "MEDIUM"
            rec_title = f"Monitor Door & Badge Activity ({req.zone_name})"
            rec_text = "Verify authorized after-hours clearance."
        else:
            severity = "LOW"
            rec_title = f"Security Access Baseline Normal ({req.zone_name})"
            rec_text = "No anomalous access patterns detected."

        return SecurityAnalyzeResponse(
            facility_id=req.facility_id,
            zone_name=req.zone_name,
            anomaly_score=score,
            unusual_access_detected=unusual,
            severity=severity,
            alert_recommended=severity in {"HIGH", "CRITICAL"} or unusual,
            risk_factors=factors,
            recommendation_title=rec_title,
            recommendation_text=rec_text,
            model_version=str(self.sec_bundle.get("model_version", "security-iso-1.0.0")),
        )

    def analyze_cost(self, req: CostAnalyzeRequest) -> CostAnalyzeResponse:
        if not self.is_ready:
            self.load_or_train()
        assert self.cost_bundle is not None

        tariff_id = TARIFF_MAP.get(req.tariff_tier.upper(), 1)
        row = pd.DataFrame([{
            "zone_code_id": req.zone_code_id,
            "day_of_week": req.day_of_week,
            "is_weekend": int(req.is_weekend),
            "occupancy_rate_pct": req.occupancy_rate_pct,
            "tariff_tier_id": tariff_id,
            "tariff_rate_usd_kwh": req.tariff_rate_usd_kwh,
            "electricity_kwh": req.electricity_kwh,
            "water_m3": req.water_m3,
        }])
        pred_opex = round(float(max(0.0, self.cost_bundle["pipeline"].predict(row[self.cost_bundle["features"]])[0])), 2)
        variance = round(req.actual_total_cost_usd - req.budget_threshold_usd, 2)
        budget_violation = req.actual_total_cost_usd > req.budget_threshold_usd

        savings = 0.0
        findings: list[str] = []
        if budget_violation:
            findings.append(f"Budget threshold exceeded by ${variance:.2f} (${req.actual_total_cost_usd:.2f} > ${req.budget_threshold_usd:.2f}).")
            savings += round(req.electricity_kwh * 0.12 * max(req.tariff_rate_usd_kwh, 0.12), 2)
        if req.tariff_tier.upper() == "ON_PEAK":
            shift_save = round(req.electricity_kwh * 0.15 * max(0.05, req.tariff_rate_usd_kwh - 0.085), 2)
            savings += shift_save
            findings.append(f"ON_PEAK tariff active (${req.tariff_rate_usd_kwh}/kWh); load shifting can save ~${shift_save:.2f}.")
        if req.occupancy_rate_pct < 25.0 and req.electricity_kwh > 500.0:
            setback_save = round(req.electricity_kwh * 0.16 * max(req.tariff_rate_usd_kwh, 0.10), 2)
            savings += setback_save
            findings.append("Low occupancy paired with high electricity draw; HVAC setback recommended.")

        if not findings:
            findings.append("Facility OPEX within budget threshold and tariff schedule.")

        priority = "CRITICAL" if (budget_violation and variance > req.budget_threshold_usd * 0.15) else ("HIGH" if budget_violation else ("MEDIUM" if savings > 50.0 else "LOW"))
        rec_title = "Mitigate Budget Threshold Overrun via TOU Load Shifting" if budget_violation else (
            "Optimize Peak Electricity Tariff Expenditure" if savings > 30.0 else "OPEX Budget On Track"
        )
        rec_text = " ".join(findings)

        return CostAnalyzeResponse(
            facility_id=req.facility_id,
            predicted_baseline_opex_usd=pred_opex,
            actual_total_cost_usd=round(req.actual_total_cost_usd, 2),
            budget_threshold_usd=round(req.budget_threshold_usd, 2),
            budget_violation_detected=budget_violation,
            budget_variance_usd=variance,
            estimated_savings_usd=round(savings, 2),
            priority=priority,
            alert_recommended=budget_violation,
            findings=findings,
            recommendation_title=rec_title,
            recommendation_text=rec_text,
            model_version=str(self.cost_bundle.get("model_version", "cost-opex-1.0.0")),
        )


domain_agents_service = DomainAgentsService()
