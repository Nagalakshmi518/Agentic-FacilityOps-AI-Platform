"""Train and evaluate the Energy Agent ML pipelines (Forecasting + IsolationForest Anomaly Detection).

Uses strictly prepared splits under ml-service/data/energy/splits/:
- Trains ONLY on train.csv
- Tunes contamination / hyperparameters on val.csv (never touching test.csv)
- Evaluates once on test.csv and labelled anomaly benchmark derived from test.csv
- Bundles preprocessing steps inside sklearn.pipeline.Pipeline and saves via joblib
"""

from datetime import datetime, timezone
import json
from pathlib import Path
import joblib
import numpy as np
import pandas as pd
from sklearn.ensemble import HistGradientBoostingRegressor, IsolationForest
from sklearn.impute import SimpleImputer
from sklearn.metrics import (
    accuracy_score,
    confusion_matrix,
    f1_score,
    mean_absolute_error,
    mean_squared_error,
    precision_score,
    r2_score,
    recall_score,
)
from sklearn.pipeline import Pipeline
from sklearn.preprocessing import StandardScaler

BASE_DIR = Path(__file__).resolve().parents[2]
DATA_SPLITS_DIR = BASE_DIR / "data" / "energy" / "splits"
MODEL_DIR = BASE_DIR / "models"

FORECAST_FEATURES = [
    "hour_of_day",
    "day_of_week",
    "month",
    "is_weekend",
    "lag_1h_kwh",
    "lag_24h_kwh",
    "rolling_3h_mean_kwh",
]

ANOMALY_FEATURES = [
    "active_energy_kwh",
    "reactive_power_kvar",
    "avg_voltage_v",
    "sub_metering_3_wh",
    "hour_of_day",
    "lag_1h_kwh",
    "rolling_3h_mean_kwh",
    "residual_vs_rolling_3h",
    "ratio_vs_rolling_3h",
]


def _add_anomaly_features(df: pd.DataFrame) -> pd.DataFrame:
    out = df.copy()
    rolling = np.maximum(out["rolling_3h_mean_kwh"].astype(float), 0.15)
    out["residual_vs_rolling_3h"] = out["active_energy_kwh"].astype(float) - out["rolling_3h_mean_kwh"].astype(float)
    out["ratio_vs_rolling_3h"] = out["active_energy_kwh"].astype(float) / rolling
    return out


def _build_labelled_anomaly_benchmark(df: pd.DataFrame, anomaly_fraction: float = 0.15, seed: int = 77) -> pd.DataFrame:
    """Create a clearly labelled anomaly evaluation set from a held-out split by injecting realistic wastage/fault spikes."""
    rng = np.random.default_rng(seed)
    bench = df.copy().reset_index(drop=True)
    bench["is_anomaly_label"] = 0
    bench["anomaly_type"] = "NORMAL"

    n_anom = int(len(bench) * anomaly_fraction)
    anom_indices = rng.choice(len(bench), size=n_anom, replace=False)

    for idx in anom_indices:
        kind = rng.choice(["HVAC_SURGE", "OFF_HOURS_WASTE", "REACTIVE_POWER_FAULT"])
        bench.loc[idx, "is_anomaly_label"] = 1
        bench.loc[idx, "anomaly_type"] = str(kind)
        if kind == "HVAC_SURGE":
            bench.loc[idx, "active_energy_kwh"] = round(float(bench.loc[idx, "active_energy_kwh"] * rng.uniform(2.6, 3.8) + 1.8), 4)
            bench.loc[idx, "sub_metering_3_wh"] = round(float(bench.loc[idx, "sub_metering_3_wh"] * rng.uniform(2.2, 3.2) + 900.0), 2)
        elif kind == "OFF_HOURS_WASTE":
            bench.loc[idx, "hour_of_day"] = int(rng.choice([1, 2, 3, 4, 23]))
            bench.loc[idx, "active_energy_kwh"] = round(float(max(3.2, bench.loc[idx, "rolling_3h_mean_kwh"] * rng.uniform(2.8, 4.2))), 4)
        else:
            bench.loc[idx, "reactive_power_kvar"] = round(float(bench.loc[idx, "reactive_power_kvar"] * 3.5 + 0.65), 4)
            bench.loc[idx, "avg_voltage_v"] = round(float(bench.loc[idx, "avg_voltage_v"] - rng.uniform(14.0, 24.0)), 2)
            bench.loc[idx, "active_energy_kwh"] = round(float(bench.loc[idx, "active_energy_kwh"] * 2.4 + 1.5), 4)

    bench = _add_anomaly_features(bench)
    return bench


def train_and_evaluate_energy(splits_dir: Path = DATA_SPLITS_DIR, model_dir: Path = MODEL_DIR) -> dict:
    model_dir.mkdir(parents=True, exist_ok=True)
    train_df = pd.read_csv(splits_dir / "train.csv")
    val_df = pd.read_csv(splits_dir / "val.csv")
    test_df = pd.read_csv(splits_dir / "test.csv")

    # ------------------------------------------------------------------
    # 1. Energy Demand Forecasting Pipeline (Baseline vs HistGradientBoosting)
    # ------------------------------------------------------------------
    X_train, y_train = train_df[FORECAST_FEATURES], train_df["active_energy_kwh"]
    X_val, y_val = val_df[FORECAST_FEATURES], val_df["active_energy_kwh"]
    X_test, y_test = test_df[FORECAST_FEATURES], test_df["active_energy_kwh"]

    # Persistence baseline (lag_1h_kwh)
    val_base_preds = X_val["lag_1h_kwh"]
    test_base_preds = X_test["lag_1h_kwh"]

    forecast_pipeline = Pipeline([
        ("imputer", SimpleImputer(strategy="median")),
        ("scaler", StandardScaler()),
        ("regressor", HistGradientBoostingRegressor(
            max_iter=220,
            max_depth=6,
            learning_rate=0.06,
            min_samples_leaf=20,
            random_state=42,
        )),
    ])
    forecast_pipeline.fit(X_train, y_train)

    val_preds = np.clip(forecast_pipeline.predict(X_val), 0.0, None)
    test_preds = np.clip(forecast_pipeline.predict(X_test), 0.0, None)

    forecast_metrics = {
        "model_algorithm": "Pipeline(SimpleImputer -> StandardScaler -> HistGradientBoostingRegressor)",
        "baseline_algorithm": "Persistence (lag_1h_kwh)",
        "features": FORECAST_FEATURES,
        "train_samples": int(len(train_df)),
        "val_samples": int(len(val_df)),
        "test_samples": int(len(test_df)),
        "validation": {
            "model_mae_kwh": round(float(mean_absolute_error(y_val, val_preds)), 4),
            "model_rmse_kwh": round(float(np.sqrt(mean_squared_error(y_val, val_preds))), 4),
            "model_r2": round(float(r2_score(y_val, val_preds)), 4),
            "baseline_mae_kwh": round(float(mean_absolute_error(y_val, val_base_preds)), 4),
            "baseline_r2": round(float(r2_score(y_val, val_base_preds)), 4),
        },
        "test": {
            "model_mae_kwh": round(float(mean_absolute_error(y_test, test_preds)), 4),
            "model_rmse_kwh": round(float(np.sqrt(mean_squared_error(y_test, test_preds))), 4),
            "model_r2": round(float(r2_score(y_test, test_preds)), 4),
            "baseline_mae_kwh": round(float(mean_absolute_error(y_test, test_base_preds)), 4),
            "baseline_rmse_kwh": round(float(np.sqrt(mean_squared_error(y_test, test_base_preds))), 4),
            "baseline_r2": round(float(r2_score(y_test, test_base_preds)), 4),
        },
    }

    forecaster_bundle = {
        "pipeline": forecast_pipeline,
        "features": FORECAST_FEATURES,
        "uci_reference_mean_kwh": round(float(y_train.mean()), 4),
        "uci_reference_std_kwh": round(float(y_train.std()), 4),
        "model_version": "energy-forecast-1.0.0",
    }
    joblib.dump(forecaster_bundle, model_dir / "energy_forecaster.joblib")

    # ------------------------------------------------------------------
    # 2. Energy Anomaly Detection Pipeline (IsolationForest)
    # ------------------------------------------------------------------
    train_anom = _add_anomaly_features(train_df)
    val_eval_bench = _build_labelled_anomaly_benchmark(val_df, anomaly_fraction=0.15, seed=76)
    test_eval_bench = _build_labelled_anomaly_benchmark(test_df, anomaly_fraction=0.15, seed=77)
    test_eval_bench.to_csv(splits_dir / "energy_anomaly_eval_test.csv", index=False)

    # Tune contamination strictly using val_eval_bench (never test_eval_bench)
    best_contam = 0.03
    best_val_f1 = -1.0
    for contam in [0.02, 0.03, 0.04, 0.05]:
        cand = Pipeline([
            ("imputer", SimpleImputer(strategy="median")),
            ("scaler", StandardScaler()),
            ("iso", IsolationForest(n_estimators=200, contamination=contam, random_state=42, n_jobs=1)),
        ])
        cand.fit(train_anom[ANOMALY_FEATURES])
        val_pred = (cand.predict(val_eval_bench[ANOMALY_FEATURES]) == -1).astype(int)
        f1 = f1_score(val_eval_bench["is_anomaly_label"], val_pred, zero_division=0)
        if f1 > best_val_f1:
            best_val_f1 = f1
            best_contam = contam

    anomaly_pipeline = Pipeline([
        ("imputer", SimpleImputer(strategy="median")),
        ("scaler", StandardScaler()),
        ("iso", IsolationForest(n_estimators=200, contamination=best_contam, random_state=42, n_jobs=1)),
    ])
    anomaly_pipeline.fit(train_anom[ANOMALY_FEATURES])

    val_pred_labels = (anomaly_pipeline.predict(val_eval_bench[ANOMALY_FEATURES]) == -1).astype(int)
    test_pred_labels = (anomaly_pipeline.predict(test_eval_bench[ANOMALY_FEATURES]) == -1).astype(int)
    cm = confusion_matrix(test_eval_bench["is_anomaly_label"], test_pred_labels)

    test_acc = float(accuracy_score(test_eval_bench["is_anomaly_label"], test_pred_labels))
    anomaly_metrics = {
        "model_algorithm": "Pipeline(SimpleImputer -> StandardScaler -> IsolationForest)",
        "features": ANOMALY_FEATURES,
        "selected_contamination": best_contam,
        "target_accuracy": 0.85,
        "target_achieved": bool(test_acc >= 0.85),
        "evaluation_note": (
            "UCI ID 235 has no native anomaly labels; evaluated on held-out test.csv with 15% labelled synthetic "
            "wastage/fault injections saved at ml-service/data/energy/splits/energy_anomaly_eval_test.csv."
        ),
        "validation": {
            "accuracy": round(float(accuracy_score(val_eval_bench["is_anomaly_label"], val_pred_labels)), 4),
            "precision": round(float(precision_score(val_eval_bench["is_anomaly_label"], val_pred_labels, zero_division=0)), 4),
            "recall": round(float(recall_score(val_eval_bench["is_anomaly_label"], val_pred_labels, zero_division=0)), 4),
            "f1": round(float(f1_score(val_eval_bench["is_anomaly_label"], val_pred_labels, zero_division=0)), 4),
        },
        "test": {
            "samples": int(len(test_eval_bench)),
            "accuracy": round(test_acc, 4),
            "precision": round(float(precision_score(test_eval_bench["is_anomaly_label"], test_pred_labels, zero_division=0)), 4),
            "recall": round(float(recall_score(test_eval_bench["is_anomaly_label"], test_pred_labels, zero_division=0)), 4),
            "f1": round(float(f1_score(test_eval_bench["is_anomaly_label"], test_pred_labels, zero_division=0)), 4),
            "confusion_matrix": {"tn": int(cm[0, 0]), "fp": int(cm[0, 1]), "fn": int(cm[1, 0]), "tp": int(cm[1, 1])},
        },
    }

    anomaly_bundle = {
        "pipeline": anomaly_pipeline,
        "features": ANOMALY_FEATURES,
        "uci_reference_mean_kwh": round(float(train_df["active_energy_kwh"].mean()), 4),
        "uci_reference_sub3_mean_wh": round(float(train_df["sub_metering_3_wh"].mean()), 2),
        "model_version": "energy-anomaly-1.0.0",
    }
    joblib.dump(anomaly_bundle, model_dir / "energy_anomaly_detector.joblib")

    report = {
        "agent": "ENERGY_AGENT",
        "trained_at": datetime.now(timezone.utc).isoformat(),
        "dataset_source": "UCI Individual Household Electric Power Consumption (ID 235) — train/val/test splits",
        "forecasting": forecast_metrics,
        "anomaly_detection": anomaly_metrics,
    }
    (model_dir / "energy_metrics.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    return report


if __name__ == "__main__":
    result = train_and_evaluate_energy()
    print(json.dumps(result, indent=2))
