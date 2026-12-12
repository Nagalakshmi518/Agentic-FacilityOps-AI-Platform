from datetime import datetime, timezone
import json
import math
from pathlib import Path
import uuid
import joblib
import pandas as pd

from app.core.config import settings
from app.core.logging import logger
from app.schemas.maintenance_contracts import (
    MaintenanceAnalyzeRequest,
    MaintenanceAnalyzeResponse,
    MaintenancePredictOnlyResponse,
    MaintenanceRecommendationItem,
)
from app.training.train_maintenance_agent import train_and_evaluate_maintenance

HEALTH_METHODOLOGY = (
    "Rule-based Health Score starts at 100.0 and subtracts deterministic engineering penalties: "
    "Wear/Runtime penalty (up to 30 pts for tool_wear_min >= 200), "
    "Thermal gradient/overheat penalty (up to 25 pts for temp_delta_c <= 8.6C under load or process_temp_c >= 37C), "
    "Torque/Mechanical power overstrain penalty (up to 25 pts for torque_nm >= 55Nm or power >= 9500W), "
    "and Rotational speed deviation penalty (up to 20 pts outside 1250-2200 rpm). "
    "Computed independently from the ML failure-risk probability."
)

DISCLAIMER = (
    "ML failure-risk probability is a statistical estimate learned from AI4I 2020 parameters "
    "and does not guarantee actual equipment failure."
)


class MaintenanceAgentService:
    """Predictive Maintenance Agent combining transparent Rule-Based Health Scoring and AI4I 2020 ML."""

    def __init__(self, model_dir: Path | None = None, splits_dir: Path | None = None) -> None:
        self.model_dir = Path(model_dir or settings.ml_model_dir)
        self.splits_dir = Path(splits_dir or (Path(__file__).resolve().parents[2] / "data" / "maintenance" / "splits"))
        self.bundle: dict | None = None
        self.metrics: dict = {}
        self.health_registry: dict[str, dict] = {}
        self.recommendation_history: list[MaintenanceRecommendationItem] = []

    @property
    def is_ready(self) -> bool:
        return self.bundle is not None

    def load_or_train(self) -> None:
        clf_path = self.model_dir / "maintenance_classifier.joblib"
        met_path = self.model_dir / "maintenance_metrics.json"
        if not (clf_path.exists() and met_path.exists()):
            logger.info("Maintenance classifier missing in %s; training from AI4I 2020 splits...", self.model_dir)
            train_and_evaluate_maintenance(splits_dir=self.splits_dir, model_dir=self.model_dir)

        self.bundle = joblib.load(clf_path)
        self.metrics = json.loads(met_path.read_text(encoding="utf-8"))
        logger.info("Loaded Maintenance Agent model=%s (threshold=%.3f)",
                    self.bundle.get("selected_model_name"), self.bundle.get("decision_threshold", 0.5))

    def compute_rule_health_score(self, req: MaintenanceAnalyzeRequest) -> tuple[float, dict[str, float], list[str]]:
        """Transparent, documented rule-based health score (0-100) independent of ML failure probability."""
        temp_delta = req.process_temp_c - req.air_temp_c
        mech_power_w = req.torque_nm * req.rotational_speed_rpm * 2.0 * math.pi / 60.0
        abnormal: list[str] = []

        # 1. Tool wear penalty (0..30)
        wear_penalty = min(30.0, max(0.0, (req.tool_wear_min / 220.0) * 30.0))
        if req.tool_wear_min >= 180:
            abnormal.append(f"High tool/component wear ({req.tool_wear_min} min >= 180 threshold)")

        # 2. Thermal penalty (0..25)
        thermal_penalty = 0.0
        if req.process_temp_c >= 37.0:
            thermal_penalty += min(15.0, (req.process_temp_c - 37.0) * 2.5)
            abnormal.append(f"Elevated process temperature ({req.process_temp_c:.1f} C)")
        if temp_delta <= 8.6 and req.rotational_speed_rpm < 1400:
            thermal_penalty += 15.0
            abnormal.append(f"Heat dissipation risk (temp_delta={temp_delta:.1f} C at {req.rotational_speed_rpm} rpm)")
        thermal_penalty = min(25.0, thermal_penalty)

        # 3. Torque & mechanical power overstrain penalty (0..25)
        strain_penalty = 0.0
        if req.torque_nm >= 55.0:
            strain_penalty += min(15.0, (req.torque_nm - 55.0) * 0.9)
            abnormal.append(f"High mechanical torque load ({req.torque_nm:.1f} Nm)")
        if mech_power_w >= 9500.0 or (mech_power_w > 0 and mech_power_w <= 3500.0):
            strain_penalty += 12.0
            abnormal.append(f"Mechanical power outside nominal envelope ({mech_power_w:.0f} W)")
        strain_penalty = min(25.0, strain_penalty)

        # 4. Speed deviation penalty (0..20)
        speed_penalty = 0.0
        if req.rotational_speed_rpm < 1250 or req.rotational_speed_rpm > 2200:
            diff = max(1250 - req.rotational_speed_rpm, req.rotational_speed_rpm - 2200, 0)
            speed_penalty = min(20.0, 8.0 + diff * 0.03)
            abnormal.append(f"Rotational speed deviation ({req.rotational_speed_rpm} rpm)")

        total_penalty = wear_penalty + thermal_penalty + strain_penalty + speed_penalty
        score = round(max(0.0, min(100.0, 100.0 - total_penalty)), 1)
        breakdown = {
            "base_score": 100.0,
            "wear_penalty": round(wear_penalty, 1),
            "thermal_penalty": round(thermal_penalty, 1),
            "mechanical_strain_penalty": round(strain_penalty, 1),
            "speed_deviation_penalty": round(speed_penalty, 1),
            "final_rule_health_score": score,
        }
        return score, breakdown, abnormal

    def _ml_predict_raw(self, req: MaintenanceAnalyzeRequest) -> tuple[float, bool, list[str]]:
        if not self.is_ready:
            self.load_or_train()
        assert self.bundle is not None

        temp_delta = req.process_temp_c - req.air_temp_c
        mech_power_w = req.torque_nm * req.rotational_speed_rpm * 2.0 * math.pi / 60.0
        row = pd.DataFrame([{
            "product_quality_tier": req.product_quality_tier,
            "air_temp_c": req.air_temp_c,
            "process_temp_c": req.process_temp_c,
            "temp_delta_c": temp_delta,
            "rotational_speed_rpm": req.rotational_speed_rpm,
            "torque_nm": req.torque_nm,
            "tool_wear_min": req.tool_wear_min,
            "mechanical_power_w": mech_power_w,
        }])

        features = self.bundle["features"]
        threshold = float(self.bundle.get("decision_threshold", 0.5))
        prob = float(self.bundle["pipeline"].predict_proba(row[features])[0][1])
        flag = prob >= threshold

        # Compute standardized deviation explanations relative to AI4I 2020 training baseline
        stats = self.bundle.get("feature_stats", {})
        reasons: list[str] = []
        deviations: list[tuple[float, str]] = []
        for col in ["tool_wear_min", "torque_nm", "temp_delta_c", "rotational_speed_rpm", "mechanical_power_w", "process_temp_c"]:
            if col in stats:
                mean = stats[col]["mean"]
                std = stats[col]["std"]
                val = float(row[col].iloc[0])
                z = (val - mean) / std
                if abs(z) >= 1.25:
                    direction = "above" if z > 0 else "below"
                    deviations.append((abs(z), f"{col}={val:.1f} is {abs(z):.1f} std {direction} training mean ({mean:.1f})"))

        deviations.sort(reverse=True, key=lambda x: x[0])
        reasons.extend([msg for _, msg in deviations[:4]])
        if not reasons:
            reasons.append("All sensor parameters lie within normal AI4I 2020 operating ranges.")

        return round(prob, 4), flag, reasons

    def predict_only(self, req: MaintenanceAnalyzeRequest) -> MaintenancePredictOnlyResponse:
        prob, flag, reasons = self._ml_predict_raw(req)
        threshold = float(self.bundle.get("decision_threshold", 0.5))
        risk_level = self._risk_tier(prob, flag, 100.0)
        return MaintenancePredictOnlyResponse(
            equipment_id=req.equipment_id,
            ml_failure_probability=prob,
            ml_failure_flag=flag,
            decision_threshold=threshold,
            risk_level=risk_level,
            explainable_reasons=reasons,
            model_name=str(self.bundle.get("selected_model_name", "hist_gradient_boosting_balanced")),
            model_version=str(self.bundle.get("model_version", "maintenance-ai4i-1.0.0")),
            disclaimer=DISCLAIMER,
        )

    def analyze(self, req: MaintenanceAnalyzeRequest) -> MaintenanceAnalyzeResponse:
        rule_score, breakdown, abnormal = self.compute_rule_health_score(req)
        prob, flag, ml_reasons = self._ml_predict_raw(req)
        threshold = float(self.bundle.get("decision_threshold", 0.5))

        risk_level = self._risk_tier(prob, flag, rule_score)
        condition = "FAULT_RISK" if risk_level == "CRITICAL" else ("DEGRADED" if risk_level in {"HIGH", "MEDIUM"} else "HEALTHY")
        wo_recommended = risk_level in {"HIGH", "CRITICAL"}
        alert_recommended = risk_level in {"HIGH", "CRITICAL"} or len(abnormal) >= 2

        if risk_level == "CRITICAL":
            schedule_window = "IMMEDIATE_WITHIN_24H"
        elif risk_level == "HIGH":
            schedule_window = "SCHEDULE_WITHIN_72H"
        elif risk_level == "MEDIUM":
            schedule_window = "SCHEDULE_WITHIN_14D"
        else:
            schedule_window = "ROUTINE_30D"

        combined_reasons = list(dict.fromkeys(abnormal + ml_reasons))
        recs = self._build_recommendations(req, risk_level, schedule_window, wo_recommended, combined_reasons)

        snapshot = {
            "equipment_id": req.equipment_id,
            "asset_tag": req.asset_tag,
            "equipment_type": req.equipment_type,
            "equipment_condition": condition,
            "risk_level": risk_level,
            "rule_health_score": rule_score,
            "ml_failure_probability": prob,
            "schedule_window": schedule_window,
            "abnormal_conditions": abnormal,
            "updated_at": datetime.now(timezone.utc).isoformat(),
        }
        self.health_registry[req.equipment_id] = snapshot
        for r in recs:
            self.recommendation_history.insert(0, r)
        self.recommendation_history = self.recommendation_history[:100]

        return MaintenanceAnalyzeResponse(
            equipment_id=req.equipment_id,
            asset_tag=req.asset_tag,
            equipment_condition=condition,
            risk_level=risk_level,
            rule_health_score=rule_score,
            health_score_breakdown=breakdown,
            health_score_methodology=HEALTH_METHODOLOGY,
            ml_failure_probability=prob,
            ml_failure_flag=flag,
            decision_threshold=threshold,
            abnormal_conditions=abnormal,
            explainable_reasons=combined_reasons,
            schedule_window=schedule_window,
            work_order_recommended=wo_recommended,
            alert_recommended=alert_recommended,
            model_name=str(self.bundle.get("selected_model_name", "hist_gradient_boosting_balanced")),
            model_version=str(self.bundle.get("model_version", "maintenance-ai4i-1.0.0")),
            disclaimer=DISCLAIMER,
            recommendations=recs,
        )

    def _risk_tier(self, prob: float, flag: bool, rule_score: float) -> str:
        if flag or prob >= 0.75 or rule_score < 45.0:
            return "CRITICAL"
        if prob >= 0.40 or rule_score < 65.0:
            return "HIGH"
        if prob >= 0.15 or rule_score < 82.0:
            return "MEDIUM"
        return "LOW"

    def _build_recommendations(
        self,
        req: MaintenanceAnalyzeRequest,
        risk_level: str,
        schedule_window: str,
        wo_recommended: bool,
        reasons: list[str],
    ) -> list[MaintenanceRecommendationItem]:
        reason_summary = "; ".join(reasons[:3])
        if risk_level in {"CRITICAL", "HIGH"}:
            return [MaintenanceRecommendationItem(
                id=str(uuid.uuid4()),
                equipment_id=req.equipment_id,
                asset_tag=req.asset_tag,
                priority="URGENT" if risk_level == "CRITICAL" else "HIGH",
                schedule_window=schedule_window,
                title=f"Schedule Preventive Maintenance for {req.asset_tag}",
                description=f"Elevated risk ({risk_level}). Key factors: {reason_summary}.",
                work_order_recommended=wo_recommended,
            )]
        if risk_level == "MEDIUM":
            return [MaintenanceRecommendationItem(
                id=str(uuid.uuid4()),
                equipment_id=req.equipment_id,
                asset_tag=req.asset_tag,
                priority="MEDIUM",
                schedule_window=schedule_window,
                title=f"Inspect {req.asset_tag} During Next Maintenance Window",
                description=f"Moderate wear/load drift detected: {reason_summary}.",
                work_order_recommended=False,
            )]
        return [MaintenanceRecommendationItem(
            id=str(uuid.uuid4()),
            equipment_id=req.equipment_id,
            asset_tag=req.asset_tag,
            priority="LOW",
            schedule_window=schedule_window,
            title=f"{req.asset_tag} Nominal — Routine Inspection",
            description="Equipment operating within normal health thresholds.",
            work_order_recommended=False,
        )]


maintenance_agent_service = MaintenanceAgentService()
