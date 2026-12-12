"""Train Occupancy, Security, and Cost Optimization Scikit-learn pipelines on prepared splits."""

from datetime import datetime, timezone
import json
from pathlib import Path
import joblib
import numpy as np
import pandas as pd
from sklearn.ensemble import HistGradientBoostingClassifier, HistGradientBoostingRegressor, IsolationForest
from sklearn.impute import SimpleImputer
from sklearn.metrics import accuracy_score, f1_score, mean_absolute_error, precision_score, r2_score, recall_score
from sklearn.pipeline import Pipeline
from sklearn.preprocessing import StandardScaler

BASE_DIR = Path(__file__).resolve().parents[2]
DATA_DIR = BASE_DIR / "data"
MODEL_DIR = BASE_DIR / "models"

OCC_FEATURES = ["temperature_c", "humidity_pct", "light_lux", "co2_ppm", "hour_of_day", "day_of_week", "is_weekend"]
SEC_FEATURES = ["zone_sensitivity", "hour_of_day", "day_of_week", "is_after_hours", "failed_attempts_15m", "door_held_seconds", "door_forced", "events_last_hour"]
COST_FEATURES = ["zone_code_id", "day_of_week", "is_weekend", "occupancy_rate_pct", "tariff_tier_id", "tariff_rate_usd_kwh", "electricity_kwh", "water_m3"]


def train_and_evaluate_remaining(data_dir: Path = DATA_DIR, model_dir: Path = MODEL_DIR) -> dict:
    model_dir.mkdir(parents=True, exist_ok=True)
    metrics: dict = {"trained_at": datetime.now(timezone.utc).isoformat()}

    # 1. Occupancy Classifier (UCI ID 357)
    occ_train = pd.read_csv(data_dir / "occupancy" / "splits" / "train.csv")
    occ_test = pd.read_csv(data_dir / "occupancy" / "splits" / "test.csv")
    occ_pipe = Pipeline([
        ("imputer", SimpleImputer(strategy="median")),
        ("scaler", StandardScaler()),
        ("clf", HistGradientBoostingClassifier(max_iter=150, max_depth=5, random_state=42)),
    ])
    occ_pipe.fit(occ_train[OCC_FEATURES], occ_train["occupied"])
    occ_pred = occ_pipe.predict(occ_test[OCC_FEATURES])
    joblib.dump({"pipeline": occ_pipe, "features": OCC_FEATURES, "model_version": "occupancy-uci357-1.0.0"}, model_dir / "occupancy_classifier.joblib")
    metrics["occupancy"] = {
        "dataset": "UCI Occupancy Detection (ID 357)",
        "test_accuracy": round(float(accuracy_score(occ_test["occupied"], occ_pred)), 4),
        "test_f1": round(float(f1_score(occ_test["occupied"], occ_pred, zero_division=0)), 4),
    }

    # 2. Security Anomaly Detector (IsolationForest fit on normal train events)
    sec_train = pd.read_csv(data_dir / "security" / "splits" / "train.csv")
    sec_test = pd.read_csv(data_dir / "security" / "splits" / "test.csv")
    sec_normal = sec_train[sec_train["is_anomaly_label"] == 0]
    sec_pipe = Pipeline([
        ("imputer", SimpleImputer(strategy="median")),
        ("scaler", StandardScaler()),
        ("iso", IsolationForest(n_estimators=200, contamination=0.03, random_state=42, n_jobs=1)),
    ])
    sec_pipe.fit(sec_normal[SEC_FEATURES])
    sec_pred = (sec_pipe.predict(sec_test[SEC_FEATURES]) == -1).astype(int)
    joblib.dump({"pipeline": sec_pipe, "features": SEC_FEATURES, "model_version": "security-iso-1.0.0"}, model_dir / "security_detector.joblib")
    metrics["security"] = {
        "dataset": "Synthetic Facility Access Control",
        "test_accuracy": round(float(accuracy_score(sec_test["is_anomaly_label"], sec_pred)), 4),
        "test_precision": round(float(precision_score(sec_test["is_anomaly_label"], sec_pred, zero_division=0)), 4),
        "test_recall": round(float(recall_score(sec_test["is_anomaly_label"], sec_pred, zero_division=0)), 4),
        "test_f1": round(float(f1_score(sec_test["is_anomaly_label"], sec_pred, zero_division=0)), 4),
    }

    # 3. Cost OPEX Baseline Regressor (excluding component cost columns to avoid sum leakage)
    cost_train = pd.read_csv(data_dir / "cost" / "splits" / "train.csv")
    cost_test = pd.read_csv(data_dir / "cost" / "splits" / "test.csv")
    cost_pipe = Pipeline([
        ("imputer", SimpleImputer(strategy="median")),
        ("scaler", StandardScaler()),
        ("reg", HistGradientBoostingRegressor(max_iter=150, max_depth=5, random_state=42)),
    ])
    cost_pipe.fit(cost_train[COST_FEATURES], cost_train["total_opex_usd"])
    cost_pred = cost_pipe.predict(cost_test[COST_FEATURES])
    joblib.dump({"pipeline": cost_pipe, "features": COST_FEATURES, "model_version": "cost-opex-1.0.0"}, model_dir / "cost_regressor.joblib")
    metrics["cost"] = {
        "dataset": "Synthetic Facility OPEX",
        "test_mae_usd": round(float(mean_absolute_error(cost_test["total_opex_usd"], cost_pred)), 2),
        "test_r2": round(float(r2_score(cost_test["total_opex_usd"], cost_pred)), 4),
    }

    (model_dir / "domain_agents_metrics.json").write_text(json.dumps(metrics, indent=2), encoding="utf-8")
    return metrics


if __name__ == "__main__":
    print(json.dumps(train_and_evaluate_remaining(), indent=2))
