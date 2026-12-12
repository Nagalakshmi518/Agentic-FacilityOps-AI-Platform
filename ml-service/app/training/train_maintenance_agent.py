"""Train and benchmark Predictive Maintenance models on the prepared AI4I 2020 splits.

Compares Dummy, balanced LogisticRegression, balanced RandomForest, and balanced
HistGradientBoosting pipelines on val.csv, selects the best model by F1-score,
evaluates once on held-out test.csv, and saves the winning Pipeline via joblib.
"""

from datetime import datetime, timezone
import json
from pathlib import Path
import joblib
import numpy as np
import pandas as pd
from sklearn.dummy import DummyClassifier
from sklearn.ensemble import HistGradientBoostingClassifier, RandomForestClassifier
from sklearn.impute import SimpleImputer
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import (
    accuracy_score,
    average_precision_score,
    confusion_matrix,
    f1_score,
    precision_score,
    recall_score,
    roc_auc_score,
)
from sklearn.pipeline import Pipeline
from sklearn.preprocessing import StandardScaler

BASE_DIR = Path(__file__).resolve().parents[2]
DATA_SPLITS_DIR = BASE_DIR / "data" / "maintenance" / "splits"
MODEL_DIR = BASE_DIR / "models"

MAINT_FEATURES = [
    "product_quality_tier",
    "air_temp_c",
    "process_temp_c",
    "temp_delta_c",
    "rotational_speed_rpm",
    "torque_nm",
    "tool_wear_min",
    "mechanical_power_w",
]


def _evaluate_binary(y_true: pd.Series, y_prob: np.ndarray, threshold: float = 0.5) -> dict:
    y_pred = (y_prob >= threshold).astype(int)
    cm = confusion_matrix(y_true, y_pred)
    return {
        "accuracy": round(float(accuracy_score(y_true, y_pred)), 4),
        "precision": round(float(precision_score(y_true, y_pred, zero_division=0)), 4),
        "recall": round(float(recall_score(y_true, y_pred, zero_division=0)), 4),
        "f1": round(float(f1_score(y_true, y_pred, zero_division=0)), 4),
        "roc_auc": round(float(roc_auc_score(y_true, y_prob)), 4) if len(np.unique(y_prob)) > 1 else 0.5,
        "pr_auc": round(float(average_precision_score(y_true, y_prob)), 4),
        "confusion_matrix": {"tn": int(cm[0, 0]), "fp": int(cm[0, 1]), "fn": int(cm[1, 0]), "tp": int(cm[1, 1])},
    }


def _tune_threshold(y_val: pd.Series, val_probs: np.ndarray) -> float:
    best_th = 0.5
    best_f1 = -1.0
    for th in np.linspace(0.25, 0.85, 25):
        f1 = f1_score(y_val, (val_probs >= th).astype(int), zero_division=0)
        if f1 > best_f1:
            best_f1 = f1
            best_th = float(th)
    return round(best_th, 3)


def train_and_evaluate_maintenance(splits_dir: Path = DATA_SPLITS_DIR, model_dir: Path = MODEL_DIR) -> dict:
    model_dir.mkdir(parents=True, exist_ok=True)
    train_df = pd.read_csv(splits_dir / "train.csv")
    val_df = pd.read_csv(splits_dir / "val.csv")
    test_df = pd.read_csv(splits_dir / "test.csv")

    X_train, y_train = train_df[MAINT_FEATURES], train_df["machine_failure"]
    X_val, y_val = val_df[MAINT_FEATURES], val_df["machine_failure"]
    X_test, y_test = test_df[MAINT_FEATURES], test_df["machine_failure"]

    candidates = {
        "dummy_majority": Pipeline([
            ("imputer", SimpleImputer(strategy="median")),
            ("clf", DummyClassifier(strategy="most_frequent")),
        ]),
        "logistic_regression_balanced": Pipeline([
            ("imputer", SimpleImputer(strategy="median")),
            ("scaler", StandardScaler()),
            ("clf", LogisticRegression(class_weight="balanced", max_iter=1000, random_state=42)),
        ]),
        "random_forest_balanced": Pipeline([
            ("imputer", SimpleImputer(strategy="median")),
            ("scaler", StandardScaler()),
            ("clf", RandomForestClassifier(
                n_estimators=200, max_depth=12, min_samples_leaf=3,
                class_weight="balanced_subsample", random_state=42, n_jobs=1,
            )),
        ]),
        "hist_gradient_boosting_balanced": Pipeline([
            ("imputer", SimpleImputer(strategy="median")),
            ("scaler", StandardScaler()),
            ("clf", HistGradientBoostingClassifier(
                max_iter=200, max_depth=6, learning_rate=0.06,
                class_weight="balanced", random_state=42,
            )),
        ]),
    }

    comparison: dict = {}
    best_name = None
    best_val_f1 = -1.0
    best_threshold = 0.5
    fitted_models: dict[str, Pipeline] = {}

    for name, pipe in candidates.items():
        pipe.fit(X_train, y_train)
        fitted_models[name] = pipe
        val_probs = pipe.predict_proba(X_val)[:, 1]
        th = 0.5 if name == "dummy_majority" else _tune_threshold(y_val, val_probs)
        val_metrics = _evaluate_binary(y_val, val_probs, threshold=th)
        test_probs = pipe.predict_proba(X_test)[:, 1]
        test_metrics = _evaluate_binary(y_test, test_probs, threshold=th)

        comparison[name] = {
            "decision_threshold": th,
            "validation": val_metrics,
            "test": test_metrics,
        }

        if name != "dummy_majority" and val_metrics["f1"] > best_val_f1:
            best_val_f1 = val_metrics["f1"]
            best_name = name
            best_threshold = th

    assert best_name is not None
    selected_pipe = fitted_models[best_name]

    # Store training feature statistics for explainable z-score diagnostics
    feature_stats = {
        col: {
            "mean": round(float(X_train[col].mean()), 4),
            "std": round(float(max(X_train[col].std(), 1e-6)), 4),
        }
        for col in MAINT_FEATURES
    }

    bundle = {
        "pipeline": selected_pipe,
        "selected_model_name": best_name,
        "decision_threshold": best_threshold,
        "features": MAINT_FEATURES,
        "feature_stats": feature_stats,
        "model_version": "maintenance-ai4i-1.0.0",
    }
    joblib.dump(bundle, model_dir / "maintenance_classifier.joblib")

    report = {
        "agent": "MAINTENANCE_AGENT",
        "trained_at": datetime.now(timezone.utc).isoformat(),
        "dataset_source": "AI4I 2020 Predictive Maintenance Dataset (UCI ID 601) — stratified train/val/test splits",
        "class_imbalance_handling": "Balanced class weights (class_weight='balanced'/'balanced_subsample') + validation F1 threshold tuning; 0% leakage columns included.",
        "selected_model": best_name,
        "selected_threshold": best_threshold,
        "train_samples": int(len(train_df)),
        "val_samples": int(len(val_df)),
        "test_samples": int(len(test_df)),
        "positive_failure_rate": round(float(y_train.mean()), 4),
        "model_comparison": comparison,
        "disclaimer": "Failure-risk probability is a statistical estimate learned from AI4I 2020 parameters and does not guarantee actual equipment failure.",
    }
    (model_dir / "maintenance_metrics.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    return report


if __name__ == "__main__":
    out = train_and_evaluate_maintenance()
    print(json.dumps(out, indent=2))
