"""Train and evaluate all Scikit-learn models for FacilityOps ML Service.

Computes real validation metrics on held-out splits and persists .joblib artifacts
alongside model_metadata.json.
"""

from datetime import datetime, timezone
import json
from pathlib import Path
import joblib
import numpy as np
from sklearn.ensemble import (
    GradientBoostingClassifier,
    GradientBoostingRegressor,
    IsolationForest,
    RandomForestClassifier,
    RandomForestRegressor,
)
from sklearn.metrics import (
    accuracy_score,
    f1_score,
    mean_absolute_error,
    mean_squared_error,
    r2_score,
    roc_auc_score,
)
from sklearn.model_selection import train_test_split
from sklearn.pipeline import Pipeline
from sklearn.preprocessing import StandardScaler

from app.core.config import settings
from app.core.logging import logger
from app.training.datasets import (
    build_security_dataset,
    load_or_build_energy_dataset,
    load_or_build_maintenance_dataset,
    load_or_build_occupancy_dataset,
)

MODEL_VERSION = "1.0.0"


def train_and_save_all(model_dir: Path | None = None, data_dir: Path | None = None) -> dict:
    """Train all domain models, evaluate on held-out test splits, and save artifacts."""
    out_dir = Path(model_dir or settings.ml_model_dir)
    src_dir = Path(data_dir or settings.ml_data_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    src_dir.mkdir(parents=True, exist_ok=True)

    metadata: dict = {
        "model_version": MODEL_VERSION,
        "trained_at": datetime.now(timezone.utc).isoformat(),
        "models": {},
    }

    # 1. Energy Forecaster + Anomaly Detector
    energy_df, energy_src = load_or_build_energy_dataset(src_dir)
    e_features = [
        "zone_type_code",
        "hour_of_day",
        "day_of_week",
        "outdoor_temp_c",
        "occupancy_count",
        "recent_kwh_1h",
        "recent_kwh_3h_avg",
    ]
    X_e_train, X_e_test, y_e_train, y_e_test = train_test_split(
        energy_df[e_features], energy_df["target_kwh"], test_size=0.2, random_state=42
    )
    energy_reg = RandomForestRegressor(n_estimators=100, max_depth=12, random_state=42, n_jobs=1)
    energy_reg.fit(X_e_train, y_e_train)
    e_preds = energy_reg.predict(X_e_test)

    energy_iso = Pipeline([
        ("scaler", StandardScaler()),
        ("iso", IsolationForest(contamination=0.05, random_state=42)),
    ])
    energy_iso.fit(X_e_train[["hour_of_day", "occupancy_count", "recent_kwh_1h", "recent_kwh_3h_avg"]])

    joblib.dump({"regressor": energy_reg, "anomaly_detector": energy_iso, "features": e_features}, out_dir / "energy_model.joblib")
    metadata["models"]["energy"] = {
        "algorithm": "RandomForestRegressor + IsolationForest",
        "dataset_source": energy_src,
        "samples_train": int(len(X_e_train)),
        "samples_test": int(len(X_e_test)),
        "metrics": {
            "mae_kwh": round(float(mean_absolute_error(y_e_test, e_preds)), 4),
            "rmse_kwh": round(float(np.sqrt(mean_squared_error(y_e_test, e_preds))), 4),
            "r2": round(float(r2_score(y_e_test, e_preds)), 4),
        },
    }

    # 2. Maintenance Failure Classifier + RUL Regressor
    maint_df, maint_src = load_or_build_maintenance_dataset(src_dir)
    m_features = ["air_temp_c", "process_temp_c", "vibration_mm_s", "pressure_bar", "runtime_hours", "power_kw"]
    X_m_train, X_m_test, y_m_cls_train, y_m_cls_test, y_m_rul_train, y_m_rul_test = train_test_split(
        maint_df[m_features],
        maint_df["failure_label"],
        maint_df["rul_hours"],
        test_size=0.2,
        random_state=43,
        stratify=maint_df["failure_label"],
    )
    maint_clf = RandomForestClassifier(n_estimators=100, max_depth=10, class_weight="balanced", random_state=43, n_jobs=1)
    maint_clf.fit(X_m_train, y_m_cls_train)
    m_cls_preds = maint_clf.predict(X_m_test)
    m_cls_probs = maint_clf.predict_proba(X_m_test)[:, 1]

    maint_rul = GradientBoostingRegressor(n_estimators=120, max_depth=4, random_state=43)
    maint_rul.fit(X_m_train, y_m_rul_train)
    m_rul_preds = maint_rul.predict(X_m_test)

    joblib.dump({"classifier": maint_clf, "rul_regressor": maint_rul, "features": m_features}, out_dir / "maintenance_model.joblib")
    metadata["models"]["maintenance"] = {
        "algorithm": "RandomForestClassifier + GradientBoostingRegressor",
        "dataset_source": maint_src,
        "samples_train": int(len(X_m_train)),
        "samples_test": int(len(X_m_test)),
        "metrics": {
            "failure_f1": round(float(f1_score(y_m_cls_test, m_cls_preds, zero_division=0)), 4),
            "failure_roc_auc": round(float(roc_auc_score(y_m_cls_test, m_cls_probs)), 4),
            "rul_mae_hours": round(float(mean_absolute_error(y_m_rul_test, m_rul_preds)), 2),
        },
    }

    # 3. Occupancy Predictor (Count Regressor + Occupied Classifier)
    occ_df, occ_src = load_or_build_occupancy_dataset(src_dir)
    o_features = ["temperature_c", "humidity_pct", "light_lux", "co2_ppm", "hour_of_day", "day_of_week", "recent_badge_ins"]
    X_o_train, X_o_test, y_o_cls_train, y_o_cls_test, y_o_cnt_train, y_o_cnt_test = train_test_split(
        occ_df[o_features],
        occ_df["occupied"],
        occ_df["occupancy_count"],
        test_size=0.2,
        random_state=44,
        stratify=occ_df["occupied"],
    )
    occ_clf = GradientBoostingClassifier(n_estimators=100, random_state=44)
    occ_clf.fit(X_o_train, y_o_cls_train)
    o_cls_preds = occ_clf.predict(X_o_test)

    occ_reg = RandomForestRegressor(n_estimators=100, max_depth=12, random_state=44, n_jobs=1)
    occ_reg.fit(X_o_train, y_o_cnt_train)
    o_cnt_preds = occ_reg.predict(X_o_test)

    joblib.dump({"classifier": occ_clf, "regressor": occ_reg, "features": o_features}, out_dir / "occupancy_model.joblib")
    metadata["models"]["occupancy"] = {
        "algorithm": "GradientBoostingClassifier + RandomForestRegressor",
        "dataset_source": occ_src,
        "samples_train": int(len(X_o_train)),
        "samples_test": int(len(X_o_test)),
        "metrics": {
            "occupied_accuracy": round(float(accuracy_score(y_o_cls_test, o_cls_preds)), 4),
            "occupied_f1": round(float(f1_score(y_o_cls_test, o_cls_preds, zero_division=0)), 4),
            "count_mae": round(float(mean_absolute_error(y_o_cnt_test, o_cnt_preds)), 2),
        },
    }

    # 4. Security Access Anomaly Detector
    sec_df, sec_src = build_security_dataset()
    s_features = ["zone_sensitivity", "hour_of_day", "is_after_hours", "failed_attempts_15m", "door_held_seconds", "door_forced", "events_last_hour"]
    normal_df = sec_df[sec_df["is_anomaly"] == 0]
    sec_iso = Pipeline([
        ("scaler", StandardScaler()),
        ("iso", IsolationForest(contamination=0.05, random_state=45)),
    ])
    sec_iso.fit(normal_df[s_features])

    raw_preds = sec_iso.predict(sec_df[s_features])
    mapped_preds = (raw_preds == -1).astype(int)

    joblib.dump({"detector": sec_iso, "features": s_features}, out_dir / "security_model.joblib")
    metadata["models"]["security"] = {
        "algorithm": "StandardScaler + IsolationForest",
        "dataset_source": sec_src,
        "samples_fit_normal": int(len(normal_df)),
        "samples_evaluated": int(len(sec_df)),
        "metrics": {
            "anomaly_f1": round(float(f1_score(sec_df["is_anomaly"], mapped_preds, zero_division=0)), 4),
        },
    }

    # 5. Cost Optimization Engine Metadata (Analytical + Tariff Sensitivity Engine)
    metadata["models"]["cost_optimization"] = {
        "algorithm": "TOU Tariff & Multi-Agent Load-Shifting Optimizer",
        "dataset_source": "energy_model + tou_tariff_schedule",
        "metrics": {
            "deterministic_policy_engine": True,
        },
    }

    with open(out_dir / "model_metadata.json", "w", encoding="utf-8") as f:
        json.dump(metadata, f, indent=2)

    logger.info("Trained and saved all models to %s", out_dir)
    return metadata


if __name__ == "__main__":
    result = train_and_save_all()
    print(json.dumps(result, indent=2))
