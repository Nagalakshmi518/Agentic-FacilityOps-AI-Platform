"""Prepare, clean, split, and audit all 5 datasets for Agentic FacilityOps AI Platform.

Does NOT train models. Strictly separates raw/, cleaned/, and splits/ per agent,
prevents data leakage, and writes DATA_QUALITY_REPORT.md + data_quality_report.json.
"""

from datetime import datetime, timezone
import json
from pathlib import Path
import numpy as np
import pandas as pd
from sklearn.model_selection import train_test_split

BASE_DATA_DIR = Path(__file__).resolve().parents[2] / "data"


def _ensure_agent_dirs(agent: str) -> dict[str, Path]:
    root = BASE_DATA_DIR / agent
    paths = {
        "root": root,
        "raw": root / "raw",
        "cleaned": root / "cleaned",
        "splits": root / "splits",
    }
    for p in paths.values():
        p.mkdir(parents=True, exist_ok=True)
    return paths


def _chronological_split(df: pd.DataFrame, train_frac: float = 0.70, val_frac: float = 0.15) -> tuple[pd.DataFrame, pd.DataFrame, pd.DataFrame]:
    n = len(df)
    i1 = int(n * train_frac)
    i2 = int(n * (train_frac + val_frac))
    return df.iloc[:i1].copy(), df.iloc[i1:i2].copy(), df.iloc[i2:].copy()


def _add_energy_lags_within_split(df: pd.DataFrame) -> pd.DataFrame:
    out = df.copy()
    out["lag_1h_kwh"] = out["active_energy_kwh"].shift(1)
    out["lag_24h_kwh"] = out["active_energy_kwh"].shift(24)
    out["rolling_3h_mean_kwh"] = out["active_energy_kwh"].shift(1).rolling(3).mean()
    return out.dropna().reset_index(drop=True)


def prepare_energy() -> dict:
    dirs = _ensure_agent_dirs("energy")
    raw_path = dirs["raw"] / "household_power_consumption_raw.csv"
    if not raw_path.exists():
        raise FileNotFoundError(f"Missing raw energy dataset at {raw_path}")

    # Inspect raw before cleaning
    raw_inspect = pd.read_csv(raw_path, low_memory=False)
    raw_rows, raw_cols = raw_inspect.shape
    raw_dups = int(raw_inspect.duplicated().sum())
    question_mark_counts = {c: int((raw_inspect[c].astype(str) == "?").sum()) for c in raw_inspect.columns}
    raw_null_counts = {c: int(raw_inspect[c].isna().sum()) for c in raw_inspect.columns}
    raw_dtypes = raw_inspect.dtypes.astype(str).to_dict()
    del raw_inspect

    # Load cleanly with '?' mapped to NaN
    df = pd.read_csv(raw_path, low_memory=False, na_values=["?"])
    df["timestamp"] = pd.to_datetime(df["Date"] + " " + df["Time"], format="%d/%m/%Y %H:%M:%S")
    df = df.drop(columns=["Date", "Time"])

    numeric_cols = [
        "Global_active_power",
        "Global_reactive_power",
        "Voltage",
        "Global_intensity",
        "Sub_metering_1",
        "Sub_metering_2",
        "Sub_metering_3",
    ]
    for col in numeric_cols:
        df[col] = pd.to_numeric(df[col], errors="coerce")

    rows_with_any_nan = int(df[numeric_cols].isna().any(axis=1).sum())
    df = df.dropna(subset=numeric_cols).sort_values("timestamp").reset_index(drop=True)

    # Aggregate 1-minute readings to hourly intervals (mean power in kW == kWh over 1h; sub-metering summed in Wh)
    df = df.set_index("timestamp")
    hourly = pd.DataFrame({
        "active_energy_kwh": df["Global_active_power"].resample("1h").mean(),
        "reactive_power_kvar": df["Global_reactive_power"].resample("1h").mean(),
        "avg_voltage_v": df["Voltage"].resample("1h").mean(),
        "avg_intensity_a": df["Global_intensity"].resample("1h").mean(),
        "sub_metering_1_wh": df["Sub_metering_1"].resample("1h").sum(),
        "sub_metering_2_wh": df["Sub_metering_2"].resample("1h").sum(),
        "sub_metering_3_wh": df["Sub_metering_3"].resample("1h").sum(),
        "minute_samples_count": df["Global_active_power"].resample("1h").count(),
    })
    # Keep only hours with >= 30 valid minute readings to avoid distorted partial-hour sums
    empty_or_sparse_hours = int((hourly["minute_samples_count"] < 30).sum())
    hourly = hourly[hourly["minute_samples_count"] >= 30].dropna().reset_index()

    hourly["hour_of_day"] = hourly["timestamp"].dt.hour.astype(int)
    hourly["day_of_week"] = hourly["timestamp"].dt.dayofweek.astype(int)
    hourly["month"] = hourly["timestamp"].dt.month.astype(int)
    hourly["is_weekend"] = (hourly["day_of_week"] >= 5).astype(int)
    hourly["data_origin"] = "UCI_PUBLIC_HOUSEHOLD"

    cleaned_path = dirs["cleaned"] / "energy_hourly_cleaned.csv"
    hourly.to_csv(cleaned_path, index=False)

    # Chronological 70/15/15 split BEFORE computing lag features so splits never cross boundaries
    tr_raw, va_raw, te_raw = _chronological_split(hourly)
    train_df = _add_energy_lags_within_split(tr_raw)
    val_df = _add_energy_lags_within_split(va_raw)
    test_df = _add_energy_lags_within_split(te_raw)

    train_df.to_csv(dirs["splits"] / "train.csv", index=False)
    val_df.to_csv(dirs["splits"] / "val.csv", index=False)
    test_df.to_csv(dirs["splits"] / "test.csv", index=False)

    columns_doc = {
        "timestamp": "UTC-naive hourly timestamp resampled from original minute-level Date + Time.",
        "active_energy_kwh": "Target: Hourly mean active power (kW) equivalent to kWh consumed over 1 hour by the household.",
        "reactive_power_kvar": "Hourly mean global reactive power (kVAR).",
        "avg_voltage_v": "Hourly mean voltage (V).",
        "avg_intensity_a": "Hourly mean global current intensity (A).",
        "sub_metering_1_wh": "Hourly sum of kitchen sub-meter energy (Wh).",
        "sub_metering_2_wh": "Hourly sum of laundry room sub-meter energy (Wh).",
        "sub_metering_3_wh": "Hourly sum of electric water-heater & air-conditioner sub-meter energy (Wh).",
        "minute_samples_count": "Number of valid 1-minute samples contributing to the hour (>=30 retained).",
        "hour_of_day": "Hour of day (0-23).",
        "day_of_week": "Day of week (0=Monday .. 6=Sunday).",
        "month": "Calendar month (1-12).",
        "is_weekend": "Binary indicator (1 for Saturday/Sunday, else 0).",
        "data_origin": "Provenance tag (UCI_PUBLIC_HOUSEHOLD).",
        "lag_1h_kwh": "Split-isolated 1-hour lagged active_energy_kwh (in train/val/test splits).",
        "lag_24h_kwh": "Split-isolated 24-hour lagged active_energy_kwh (in train/val/test splits).",
        "rolling_3h_mean_kwh": "Split-isolated trailing 3-hour mean kWh excluding current hour.",
    }

    report = {
        "agent": "energy",
        "source_name": "Individual Household Electric Power Consumption (UCI ID 235)",
        "source_url": "https://archive.ics.uci.edu/dataset/235/individual+household+electric+power+consumption",
        "download_url": "https://archive.ics.uci.edu/static/public/235/data.csv",
        "license": "CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/legalcode)",
        "download_status": "SUCCESS",
        "raw_file": str(raw_path.relative_to(BASE_DATA_DIR)),
        "cleaned_file": str(cleaned_path.relative_to(BASE_DATA_DIR)),
        "raw_shape": [raw_rows, raw_cols],
        "raw_dtypes": raw_dtypes,
        "raw_issues": {
            "question_mark_missing_per_column": question_mark_counts,
            "nan_per_column": raw_null_counts,
            "exact_duplicate_rows": raw_dups,
            "type_issues": "6 numeric columns loaded as str/object because UCI encodes missing measurements as '?'.",
            "rows_dropped_missing_values": rows_with_any_nan,
            "sparse_or_empty_hours_dropped": empty_or_sparse_hours,
        },
        "cleaned_shape": [int(hourly.shape[0]), int(hourly.shape[1])],
        "time_range": [str(hourly["timestamp"].min()), str(hourly["timestamp"].max())],
        "split_strategy": "Chronological 70/15/15 split; lag/rolling features computed strictly within each split.",
        "splits": {
            "train_rows": int(len(train_df)),
            "val_rows": int(len(val_df)),
            "test_rows": int(len(test_df)),
            "train_range": [str(train_df["timestamp"].min()), str(train_df["timestamp"].max())],
            "val_range": [str(val_df["timestamp"].min()), str(val_df["timestamp"].max())],
            "test_range": [str(test_df["timestamp"].min()), str(test_df["timestamp"].max())],
        },
        "leakage_prevention": [
            "Chronological split prevents future timestamps from appearing in training.",
            "Lags (1h, 24h) and 3h rolling means computed independently inside train, val, and test after splitting.",
            "Target active_energy_kwh excluded from lag/rolling windows via .shift(1).",
        ],
        "domain_suitability": (
            "PARTIAL / PROXY BENCHMARK ONLY: This dataset measures a single residential household in Sceaux, France "
            "(kitchen, laundry, water heater/AC), NOT commercial whole-building HVAC consumption. "
            "It is valid for benchmarking univariate/calendar time-series load forecasting and anomaly detection, "
            "but commercial HVAC deployment requires building-level chiller/AHU telemetry or domain adaptation."
        ),
        "columns": columns_doc,
    }
    (dirs["root"] / "metadata.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    return report


def prepare_maintenance() -> dict:
    dirs = _ensure_agent_dirs("maintenance")
    raw_path = dirs["raw"] / "ai4i2020_raw.csv"
    if not raw_path.exists():
        raise FileNotFoundError(f"Missing raw maintenance dataset at {raw_path}")

    df = pd.read_csv(raw_path)
    raw_rows, raw_cols = df.shape
    raw_dups = int(df.duplicated().sum())
    raw_nulls = {c: int(df[c].isna().sum()) for c in df.columns}
    raw_dtypes = df.dtypes.astype(str).to_dict()

    # Clean & engineer domain-aligned non-leaking features
    type_map = {"L": 0, "M": 1, "H": 2}
    cleaned = pd.DataFrame({
        "product_quality_tier": df["Type"].map(type_map).astype(int),
        "air_temp_c": np.round(df["Air temperature"].astype(float) - 273.15, 2),
        "process_temp_c": np.round(df["Process temperature"].astype(float) - 273.15, 2),
        "temp_delta_c": np.round(df["Process temperature"].astype(float) - df["Air temperature"].astype(float), 2),
        "rotational_speed_rpm": df["Rotational speed"].astype(int),
        "torque_nm": df["Torque"].astype(float),
        "tool_wear_min": df["Tool wear"].astype(int),
        "mechanical_power_w": np.round(df["Torque"].astype(float) * df["Rotational speed"].astype(float) * 2.0 * np.pi / 60.0, 2),
        "machine_failure": df["Machine failure"].astype(int),
        "data_origin": "UCI_PUBLIC_AI4I2020",
    })

    cleaned_path = dirs["cleaned"] / "ai4i2020_cleaned.csv"
    cleaned.to_csv(cleaned_path, index=False)

    # Stratified 70/15/15 split preserving 3.39% failure class balance
    train_df, temp_df = train_test_split(
        cleaned, test_size=0.30, random_state=42, stratify=cleaned["machine_failure"]
    )
    val_df, test_df = train_test_split(
        temp_df, test_size=0.50, random_state=42, stratify=temp_df["machine_failure"]
    )

    train_df.to_csv(dirs["splits"] / "train.csv", index=False)
    val_df.to_csv(dirs["splits"] / "val.csv", index=False)
    test_df.to_csv(dirs["splits"] / "test.csv", index=False)

    columns_doc = {
        "product_quality_tier": "Encoded asset quality variant (L=0, M=1, H=2).",
        "air_temp_c": "Ambient air temperature converted from Kelvin to Celsius.",
        "process_temp_c": "Process temperature converted from Kelvin to Celsius.",
        "temp_delta_c": "Thermal gradient (process_temp_c - air_temp_c).",
        "rotational_speed_rpm": "Shaft rotational speed (rpm).",
        "torque_nm": "Mechanical torque (Nm).",
        "tool_wear_min": "Cumulative wear minutes (proxy for runtime degradation).",
        "mechanical_power_w": "Derived mechanical power = torque * angular velocity (W).",
        "machine_failure": "Target binary label (1 = failure, 0 = normal).",
        "data_origin": "Provenance tag (UCI_PUBLIC_AI4I2020).",
    }

    report = {
        "agent": "maintenance",
        "source_name": "AI4I 2020 Predictive Maintenance Dataset (UCI ID 601)",
        "source_url": "https://archive.ics.uci.edu/dataset/601/ai4i+2020+predictive+maintenance+dataset",
        "download_url": "https://archive.ics.uci.edu/static/public/601/data.csv",
        "license": "CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/legalcode)",
        "download_status": "SUCCESS",
        "raw_file": str(raw_path.relative_to(BASE_DATA_DIR)),
        "cleaned_file": str(cleaned_path.relative_to(BASE_DATA_DIR)),
        "raw_shape": [raw_rows, raw_cols],
        "raw_dtypes": raw_dtypes,
        "raw_issues": {
            "nan_per_column": raw_nulls,
            "exact_duplicate_rows": raw_dups,
            "leakage_columns_removed": ["TWF", "HDF", "PWF", "OSF", "RNF"],
            "identifier_columns_removed": ["UID", "Product ID"],
            "note": "Removed 5 binary failure-mode sub-flags (TWF/HDF/PWF/OSF/RNF) that directly encode Machine failure, plus UID/Product ID.",
        },
        "cleaned_shape": [int(cleaned.shape[0]), int(cleaned.shape[1])],
        "class_distribution": cleaned["machine_failure"].value_counts().to_dict(),
        "split_strategy": "Stratified 70/15/15 split on machine_failure (random_state=42).",
        "splits": {
            "train_rows": int(len(train_df)),
            "val_rows": int(len(val_df)),
            "test_rows": int(len(test_df)),
            "train_positive_rate": round(float(train_df["machine_failure"].mean()), 4),
            "val_positive_rate": round(float(val_df["machine_failure"].mean()), 4),
            "test_positive_rate": round(float(test_df["machine_failure"].mean()), 4),
        },
        "leakage_prevention": [
            "Dropped TWF, HDF, PWF, OSF, RNF failure sub-flags that directly reveal the target.",
            "Dropped UID and Product ID identifiers to prevent row-ID memorization.",
            "No global scaling or resampling performed prior to train/val/test split.",
        ],
        "domain_suitability": (
            "PARTIAL / BENCHMARK PROXY: AI4I 2020 is a synthetic industrial milling dataset (rotational speed, torque, tool wear) "
            "without vibration (mm/s), refrigerant pressure, or explicit Remaining Useful Life (RUL) labels. "
            "It is valid for tabular binary failure classification and thermal/wear anomaly learning, "
            "but HVAC chiller vibration/RUL predictions require facility equipment telemetry."
        ),
        "columns": columns_doc,
    }
    (dirs["root"] / "metadata.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    return report


def prepare_occupancy() -> dict:
    dirs = _ensure_agent_dirs("occupancy")
    raw_path = dirs["raw"] / "occupancy_detection_raw.csv"
    if not raw_path.exists():
        raise FileNotFoundError(f"Missing raw occupancy dataset at {raw_path}")

    raw_df = pd.read_csv(raw_path, low_memory=False)
    raw_rows, raw_cols = raw_df.shape
    raw_dups = int(raw_df.duplicated().sum())
    raw_nulls = {c: int(raw_df[c].isna().sum()) for c in raw_df.columns}
    raw_dtypes = raw_df.dtypes.astype(str).to_dict()

    # Remove concatenated CSV header artifacts (rows where date == 'Temperature')
    malformed_mask = raw_df["date"].astype(str).str.strip().eq("Temperature")
    malformed_count = int(malformed_mask.sum())
    df = raw_df[~malformed_mask].copy()

    df["timestamp"] = pd.to_datetime(df["date"], format="%Y-%m-%d %H:%M:%S", errors="coerce")
    for col in ["Temperature", "Humidity", "Light", "CO2", "HumidityRatio", "Occupancy"]:
        df[col] = pd.to_numeric(df[col], errors="coerce")

    df = df.dropna(subset=["timestamp", "Temperature", "Humidity", "Light", "CO2", "HumidityRatio", "Occupancy"])
    ts_dups = int(df["timestamp"].duplicated().sum())
    df = df.drop_duplicates(subset=["timestamp"]).sort_values("timestamp").reset_index(drop=True)

    cleaned = pd.DataFrame({
        "timestamp": df["timestamp"],
        "temperature_c": df["Temperature"].astype(float),
        "humidity_pct": df["Humidity"].astype(float),
        "light_lux": df["Light"].astype(float),
        "co2_ppm": df["CO2"].astype(float),
        "humidity_ratio": df["HumidityRatio"].astype(float),
        "hour_of_day": df["timestamp"].dt.hour.astype(int),
        "day_of_week": df["timestamp"].dt.dayofweek.astype(int),
        "is_weekend": (df["timestamp"].dt.dayofweek >= 5).astype(int),
        "occupied": df["Occupancy"].astype(int),
        "data_origin": "UCI_PUBLIC_OCCUPANCY",
    })

    cleaned_path = dirs["cleaned"] / "occupancy_cleaned.csv"
    cleaned.to_csv(cleaned_path, index=False)

    # Chronological 70/15/15 split AFTER sorting timestamps (raw UCI file was non-monotonic!)
    train_df, val_df, test_df = _chronological_split(cleaned)
    train_df.to_csv(dirs["splits"] / "train.csv", index=False)
    val_df.to_csv(dirs["splits"] / "val.csv", index=False)
    test_df.to_csv(dirs["splits"] / "test.csv", index=False)

    columns_doc = {
        "timestamp": "Chronologically sorted 1-minute timestamp.",
        "temperature_c": "Indoor room temperature (°C).",
        "humidity_pct": "Relative humidity (%).",
        "light_lux": "Ambient illuminance (Lux).",
        "co2_ppm": "Indoor CO2 concentration (ppm).",
        "humidity_ratio": "Derived humidity ratio (kg water vapor / kg dry air).",
        "hour_of_day": "Hour of day (0-23).",
        "day_of_week": "Day of week (0=Monday .. 6=Sunday).",
        "is_weekend": "Binary indicator (1 for Saturday/Sunday, else 0).",
        "occupied": "Target binary label (1 = occupied, 0 = unoccupied).",
        "data_origin": "Provenance tag (UCI_PUBLIC_OCCUPANCY).",
    }

    report = {
        "agent": "occupancy",
        "source_name": "Occupancy Detection (UCI ID 357)",
        "source_url": "https://archive.ics.uci.edu/dataset/357/occupancy+detection",
        "download_url": "https://archive.ics.uci.edu/static/public/357/data.csv",
        "license": "CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/legalcode)",
        "download_status": "SUCCESS",
        "raw_file": str(raw_path.relative_to(BASE_DATA_DIR)),
        "cleaned_file": str(cleaned_path.relative_to(BASE_DATA_DIR)),
        "raw_shape": [raw_rows, raw_cols],
        "raw_dtypes": raw_dtypes,
        "raw_issues": {
            "nan_per_column": raw_nulls,
            "exact_duplicate_rows": raw_dups,
            "malformed_embedded_header_rows_removed": malformed_count,
            "duplicate_timestamps_removed": ts_dups,
            "type_issues": "All numeric columns parsed as str/object due to 2 embedded CSV header rows at indices 8143 and 10809.",
            "ordering_issue": "Raw concatenated file was NOT chronologically ordered (Feb 4-10, then Feb 2-4, then Feb 11-18). Sorted chronologically before splitting.",
            "identifier_removed": "Dropped raw 'id' column (resets across sub-files and leaks split membership).",
        },
        "cleaned_shape": [int(cleaned.shape[0]), int(cleaned.shape[1])],
        "class_distribution": cleaned["occupied"].value_counts().to_dict(),
        "time_range": [str(cleaned["timestamp"].min()), str(cleaned["timestamp"].max())],
        "split_strategy": "Chronological 70/15/15 split AFTER sorting timestamps.",
        "splits": {
            "train_rows": int(len(train_df)),
            "val_rows": int(len(val_df)),
            "test_rows": int(len(test_df)),
            "train_range": [str(train_df["timestamp"].min()), str(train_df["timestamp"].max())],
            "val_range": [str(val_df["timestamp"].min()), str(val_df["timestamp"].max())],
            "test_range": [str(test_df["timestamp"].min()), str(test_df["timestamp"].max())],
        },
        "leakage_prevention": [
            "Sorted chronologically before splitting so Feb 2-4 test rows do not appear after Feb 4-10 training rows.",
            "Chronological split avoids random 1-minute sample leakage where adjacent minutes share identical labels.",
            "Dropped raw 'id' column that reset between UCI's concatenated training/test splits.",
        ],
        "domain_suitability": (
            "STRONG FIT FOR BINARY OCCUPANCY DETECTION: Direct indoor office environmental sensors (CO2, Light, Temp, Humidity) "
            "measuring room occupancy. Note: provides binary occupied/unoccupied labels rather than exact headcount."
        ),
        "columns": columns_doc,
    }
    (dirs["root"] / "metadata.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    return report


def prepare_security_synthetic(n_events: int = 12000, seed: int = 101) -> dict:
    dirs = _ensure_agent_dirs("security")
    rng = np.random.default_rng(seed)

    start_ts = pd.Timestamp("2026-01-01 00:00:00", tz="UTC")
    zones = [
        ("ZONE-LOBBY", 2),
        ("ZONE-ENG-BAY", 2),
        ("ZONE-HVAC-PLANT", 4),
        ("ZONE-DATA-CENTER", 5),
    ]

    rows = []
    current_ts = start_ts
    for i in range(n_events):
        current_ts = current_ts + pd.Timedelta(seconds=int(rng.integers(120, 720)))
        hour = current_ts.hour
        dow = current_ts.dayofweek
        is_work_hour = (7 <= hour <= 19) and (dow < 5)

        zone_code, sensitivity = zones[int(rng.choice(len(zones), p=[0.35, 0.40, 0.15, 0.10]))]
        is_anom = int(rng.random() < (0.025 if is_work_hour else 0.14))

        if is_anom == 0:
            event_type = "ENTRY_GRANTED" if rng.random() < 0.96 else "ENTRY_DENIED"
            failed_15m = 1 if event_type == "ENTRY_DENIED" else 0
            door_held_s = round(float(rng.uniform(1.5, 10.5)), 2)
            door_forced = 0
            events_1h = int(rng.integers(1, 24))
            after_hours = int(not is_work_hour)
            badge_id = f"EMP-{int(rng.integers(1000, 1450))}"
        else:
            event_type = str(rng.choice(["DOOR_FORCED", "DOOR_HELD_OPEN", "ENTRY_DENIED"], p=[0.35, 0.30, 0.35]))
            failed_15m = int(rng.integers(2, 8)) if event_type == "ENTRY_DENIED" else int(rng.integers(0, 3))
            door_held_s = round(float(rng.uniform(22.0, 95.0)), 2) if event_type in {"DOOR_HELD_OPEN", "DOOR_FORCED"} else round(float(rng.uniform(4.0, 14.0)), 2)
            door_forced = 1 if event_type == "DOOR_FORCED" else 0
            events_1h = int(rng.integers(12, 55))
            after_hours = int((not is_work_hour) or (sensitivity >= 4 and rng.random() < 0.6))
            badge_id = "UNKNOWN" if door_forced else f"EMP-{int(rng.integers(1000, 1450))}"

        rows.append({
            "event_id": f"SEC-{i + 1:06d}",
            "event_timestamp": current_ts.isoformat(),
            "zone_code": zone_code,
            "zone_sensitivity": sensitivity,
            "badge_id": badge_id,
            "event_type": event_type,
            "hour_of_day": hour,
            "day_of_week": dow,
            "is_after_hours": after_hours,
            "failed_attempts_15m": failed_15m,
            "door_held_seconds": door_held_s,
            "door_forced": door_forced,
            "events_last_hour": events_1h,
            "is_anomaly_label": is_anom,
            "data_origin": "SYNTHETIC_GENERATED",
        })

    raw_df = pd.DataFrame(rows)
    raw_path = dirs["raw"] / "security_access_events_synthetic_raw.csv"
    raw_df.to_csv(raw_path, index=False)

    # Clean: parse timestamps, drop raw event_id from ML-ready table, validate ranges
    cleaned = raw_df.drop(columns=["event_id"]).copy()
    cleaned["event_timestamp"] = pd.to_datetime(cleaned["event_timestamp"], utc=True)
    zone_map = {z[0]: idx for idx, z in enumerate(zones)}
    event_map = {"ENTRY_GRANTED": 0, "ENTRY_DENIED": 1, "DOOR_HELD_OPEN": 2, "DOOR_FORCED": 3}
    cleaned["zone_code_id"] = cleaned["zone_code"].map(zone_map).astype(int)
    cleaned["event_type_id"] = cleaned["event_type"].map(event_map).astype(int)
    cleaned = cleaned.sort_values("event_timestamp").reset_index(drop=True)

    cleaned_path = dirs["cleaned"] / "security_access_events_cleaned.csv"
    cleaned.to_csv(cleaned_path, index=False)

    train_df, val_df, test_df = _chronological_split(cleaned)
    train_df.to_csv(dirs["splits"] / "train.csv", index=False)
    val_df.to_csv(dirs["splits"] / "val.csv", index=False)
    test_df.to_csv(dirs["splits"] / "test.csv", index=False)

    columns_doc = {
        "event_timestamp": "UTC event timestamp (chronologically ordered).",
        "zone_code": "Facility zone identifier (ZONE-LOBBY, ZONE-ENG-BAY, ZONE-HVAC-PLANT, ZONE-DATA-CENTER).",
        "zone_code_id": "Integer encoding of zone_code (0-3).",
        "zone_sensitivity": "Security sensitivity tier (1=Public .. 5=Restricted Data Center).",
        "badge_id": "Employee badge identifier or UNKNOWN for unbadged forced entry.",
        "event_type": "Access event category (ENTRY_GRANTED, ENTRY_DENIED, DOOR_HELD_OPEN, DOOR_FORCED).",
        "event_type_id": "Integer encoding of event_type (0-3).",
        "hour_of_day": "UTC hour (0-23).",
        "day_of_week": "Day of week (0-6).",
        "is_after_hours": "Binary indicator for outside normal 07:00-19:00 weekday hours.",
        "failed_attempts_15m": "Count of failed badge attempts in trailing 15 minutes.",
        "door_held_seconds": "Duration door remained open (seconds).",
        "door_forced": "Binary indicator for forced door alarm.",
        "events_last_hour": "Zone access event count over trailing hour.",
        "is_anomaly_label": "Synthetic ground-truth anomaly label (for validation/test evaluation only; not exposed to unsupervised IsolationForest fit).",
        "data_origin": "Explicit synthetic provenance label (SYNTHETIC_GENERATED).",
    }

    report = {
        "agent": "security",
        "source_name": "Synthetic Facility Access-Control Event Dataset (Generated)",
        "source_url": "N/A (Synthetically generated in-repo via prepare_datasets.py)",
        "license": "Project-owned synthetic dataset (MIT / internal project use)",
        "download_status": "SYNTHETIC_GENERATED",
        "raw_file": str(raw_path.relative_to(BASE_DATA_DIR)),
        "cleaned_file": str(cleaned_path.relative_to(BASE_DATA_DIR)),
        "raw_shape": [int(raw_df.shape[0]), int(raw_df.shape[1])],
        "raw_issues": {
            "nan_per_column": {c: int(raw_df[c].isna().sum()) for c in raw_df.columns},
            "exact_duplicate_rows": int(raw_df.duplicated().sum()),
            "identifier_removed": "Dropped event_id from cleaned/splits to prevent ID leakage.",
        },
        "cleaned_shape": [int(cleaned.shape[0]), int(cleaned.shape[1])],
        "class_distribution": cleaned["is_anomaly_label"].value_counts().to_dict(),
        "time_range": [str(cleaned["event_timestamp"].min()), str(cleaned["event_timestamp"].max())],
        "split_strategy": "Chronological 70/15/15 split by event_timestamp.",
        "splits": {
            "train_rows": int(len(train_df)),
            "val_rows": int(len(val_df)),
            "test_rows": int(len(test_df)),
        },
        "leakage_prevention": [
            "Chronological split preserves realistic temporal shift.",
            "is_anomaly_label reserved strictly for evaluation/supervised baseline; unsupervised detectors must drop is_anomaly_label during fit.",
            "badge_id and event_id excluded from numeric feature vectors.",
        ],
        "domain_suitability": (
            "SYNTHETIC DOMAIN-MATCHED: Explicitly labelled synthetic access-control events simulating badge reads, "
            "after-hours sensitive zone access, repeated badge failures, and forced/held doors."
        ),
        "columns": columns_doc,
    }
    (dirs["root"] / "metadata.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    return report


def prepare_cost_synthetic(n_days: int = 365, seed: int = 202) -> dict:
    dirs = _ensure_agent_dirs("cost")
    rng = np.random.default_rng(seed)

    dates = pd.date_range("2025-01-01", periods=n_days, freq="D")
    zones = [
        ("ZONE-LOBBY", 380.0, 18.0, 120.0),
        ("ZONE-ENG-BAY", 1450.0, 42.0, 260.0),
        ("ZONE-DATA-CENTER", 1720.0, 25.0, 420.0),
        ("ZONE-HVAC-PLANT", 2400.0, 85.0, 510.0),
    ]

    rows = []
    for dt in dates:
        dow = dt.dayofweek
        is_weekend = int(dow >= 5)
        seasonal_factor = 1.0 + 0.18 * np.sin((dt.dayofyear / 365.0) * 2.0 * np.pi)
        for zone_code, base_kwh, base_water_m3, base_maint_usd in zones:
            occ_rate = round(float(rng.uniform(5.0, 18.0) if is_weekend else rng.uniform(52.0, 88.0)), 1)
            if zone_code in {"ZONE-DATA-CENTER", "ZONE-HVAC-PLANT"}:
                occ_rate = round(float(rng.uniform(10.0, 40.0)), 1)

            elec_kwh = round(float(base_kwh * seasonal_factor * (0.72 if is_weekend and zone_code == "ZONE-ENG-BAY" else 1.0) * rng.normal(1.0, 0.06)), 2)
            tariff_tier = str(rng.choice(["OFF_PEAK", "MID_PEAK", "ON_PEAK"], p=[0.25, 0.45, 0.30]))
            rate_map = {"OFF_PEAK": 0.085, "MID_PEAK": 0.135, "ON_PEAK": 0.220}
            elec_cost = round(elec_kwh * rate_map[tariff_tier], 2)

            water_m3 = round(float(max(1.0, base_water_m3 * (0.55 if is_weekend else 1.0) * seasonal_factor * rng.normal(1.0, 0.08))), 2)
            water_cost = round(water_m3 * 2.15, 2)

            spike_maint = rng.random() < 0.06
            maint_cost = round(float(base_maint_usd * (3.2 if spike_maint else rng.uniform(0.6, 1.3))), 2)
            sec_staff_cost = round(float((340.0 if zone_code == "ZONE-LOBBY" else 190.0) * (1.15 if is_weekend else 1.0)), 2)
            other_opex = round(float(rng.uniform(45.0, 130.0)), 2)
            total_opex = round(elec_cost + water_cost + maint_cost + sec_staff_cost + other_opex, 2)

            rows.append({
                "record_date": dt.strftime("%Y-%m-%d"),
                "zone_code": zone_code,
                "day_of_week": dow,
                "is_weekend": is_weekend,
                "occupancy_rate_pct": occ_rate,
                "tariff_tier": tariff_tier,
                "tariff_rate_usd_kwh": rate_map[tariff_tier],
                "electricity_kwh": elec_kwh,
                "electricity_cost_usd": elec_cost,
                "water_m3": water_m3,
                "water_cost_usd": water_cost,
                "maintenance_cost_usd": maint_cost,
                "security_staffing_cost_usd": sec_staff_cost,
                "other_opex_usd": other_opex,
                "total_opex_usd": total_opex,
                "data_origin": "SYNTHETIC_GENERATED",
            })

    raw_df = pd.DataFrame(rows)
    raw_path = dirs["raw"] / "facility_opex_synthetic_raw.csv"
    raw_df.to_csv(raw_path, index=False)

    cleaned = raw_df.copy()
    cleaned["record_date"] = pd.to_datetime(cleaned["record_date"])
    zone_map = {z[0]: idx for idx, z in enumerate(zones)}
    tariff_map = {"OFF_PEAK": 0, "MID_PEAK": 1, "ON_PEAK": 2}
    cleaned["zone_code_id"] = cleaned["zone_code"].map(zone_map).astype(int)
    cleaned["tariff_tier_id"] = cleaned["tariff_tier"].map(tariff_map).astype(int)
    cleaned = cleaned.sort_values(["record_date", "zone_code"]).reset_index(drop=True)

    cleaned_path = dirs["cleaned"] / "facility_opex_cleaned.csv"
    cleaned.to_csv(cleaned_path, index=False)

    # Chronological split by unique date (not mid-day across zones!)
    unique_dates = cleaned["record_date"].sort_values().unique()
    d1 = unique_dates[int(len(unique_dates) * 0.70)]
    d2 = unique_dates[int(len(unique_dates) * 0.85)]
    train_df = cleaned[cleaned["record_date"] < d1].copy()
    val_df = cleaned[(cleaned["record_date"] >= d1) & (cleaned["record_date"] < d2)].copy()
    test_df = cleaned[cleaned["record_date"] >= d2].copy()

    train_df.to_csv(dirs["splits"] / "train.csv", index=False)
    val_df.to_csv(dirs["splits"] / "val.csv", index=False)
    test_df.to_csv(dirs["splits"] / "test.csv", index=False)

    columns_doc = {
        "record_date": "Calendar date (YYYY-MM-DD).",
        "zone_code": "Facility zone identifier.",
        "zone_code_id": "Integer encoding of zone_code (0-3).",
        "day_of_week": "Day of week (0-6).",
        "is_weekend": "Binary weekend indicator.",
        "occupancy_rate_pct": "Daily average zone occupancy percentage (0-100).",
        "tariff_tier": "Utility Time-of-Use tier (OFF_PEAK, MID_PEAK, ON_PEAK).",
        "tariff_tier_id": "Integer encoding of tariff_tier (0-2).",
        "tariff_rate_usd_kwh": "Applied electricity rate ($/kWh).",
        "electricity_kwh": "Daily electricity consumption (kWh).",
        "electricity_cost_usd": "Daily electricity expenditure (USD).",
        "water_m3": "Daily water usage (cubic meters).",
        "water_cost_usd": "Daily water expenditure (USD).",
        "maintenance_cost_usd": "Daily preventive/corrective maintenance expenditure (USD).",
        "security_staffing_cost_usd": "Daily physical security & monitoring staffing cost (USD).",
        "other_opex_usd": "Daily miscellaneous facility operational expenses (USD).",
        "total_opex_usd": "Target/summary total daily expenditure = sum of all 5 cost components (USD).",
        "data_origin": "Explicit synthetic provenance label (SYNTHETIC_GENERATED).",
    }

    report = {
        "agent": "cost",
        "source_name": "Synthetic Facility Operational Expenditure Dataset (Generated)",
        "source_url": "N/A (Synthetically generated in-repo via prepare_datasets.py)",
        "license": "Project-owned synthetic dataset (MIT / internal project use)",
        "download_status": "SYNTHETIC_GENERATED",
        "raw_file": str(raw_path.relative_to(BASE_DATA_DIR)),
        "cleaned_file": str(cleaned_path.relative_to(BASE_DATA_DIR)),
        "raw_shape": [int(raw_df.shape[0]), int(raw_df.shape[1])],
        "raw_issues": {
            "nan_per_column": {c: int(raw_df[c].isna().sum()) for c in raw_df.columns},
            "exact_duplicate_rows": int(raw_df.duplicated().sum()),
        },
        "cleaned_shape": [int(cleaned.shape[0]), int(cleaned.shape[1])],
        "time_range": [str(cleaned["record_date"].min().date()), str(cleaned["record_date"].max().date())],
        "split_strategy": "Date-grouped chronological 70/15/15 split so all zones on a given day stay in the same split.",
        "splits": {
            "train_rows": int(len(train_df)),
            "val_rows": int(len(val_df)),
            "test_rows": int(len(test_df)),
        },
        "leakage_prevention": [
            "Date-grouped chronological split ensures zones on the same date are never split across train and test.",
            "Note for future modeling: when predicting total_opex_usd, exclude component cost columns (electricity_cost_usd, water_cost_usd, etc.) or predict individual components separately to avoid trivial sum leakage.",
        ],
        "domain_suitability": (
            "SYNTHETIC DOMAIN-MATCHED: Explicitly labelled synthetic daily electricity, water, maintenance, "
            "security staffing, and miscellaneous OPEX records aligned with facility zone topology."
        ),
        "columns": columns_doc,
    }
    (dirs["root"] / "metadata.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    return report


def write_master_report(reports: list[dict]) -> None:
    master = {
        "generated_at": datetime.now(timezone.utc).isoformat(),
        "models_trained": False,
        "datasets": reports,
    }
    (BASE_DATA_DIR / "data_quality_report.json").write_text(json.dumps(master, indent=2), encoding="utf-8")

    lines = [
        "# Agentic FacilityOps AI Platform — Data Quality & Provenance Report",
        "",
        f"**Generated At (UTC):** `{master['generated_at']}`  ",
        "**Models Trained:** `False` (dataset preparation & validation stage only)",
        "",
        "## 1. Summary Inventory",
        "",
        "| Agent | Source / Provenance | License | Download Status | Raw Shape | Cleaned Shape | Splits (Train / Val / Test) |",
        "| :--- | :--- | :--- | :--- | :---: | :---: | :---: |",
    ]
    for r in reports:
        s = r["splits"]
        lines.append(
            f"| **{r['agent'].upper()}** | {r['source_name']} | {r['license']} | `{r['download_status']}` | "
            f"{r['raw_shape'][0]} × {r['raw_shape'][1]} | {r['cleaned_shape'][0]} × {r['cleaned_shape'][1]} | "
            f"{s['train_rows']} / {s['val_rows']} / {s['test_rows']} |"
        )

    lines.append("")
    lines.append("## 2. Domain Suitability & Leakage-Prevention Audit")
    lines.append("")
    for r in reports:
        lines.append(f"### {r['agent'].upper()} Agent — {r['source_name']}")
        lines.append(f"- **Source URL:** {r['source_url']}")
        lines.append(f"- **License:** {r['license']}")
        lines.append(f"- **Raw Path:** `ml-service/data/{r['raw_file'].replace(chr(92), '/')}`")
        lines.append(f"- **Cleaned Path:** `ml-service/data/{r['cleaned_file'].replace(chr(92), '/')}`")
        lines.append(f"- **Split Strategy:** {r['split_strategy']}")
        lines.append(f"- **Domain Suitability Assessment:** {r['domain_suitability']}")
        lines.append("- **Raw Data Quality Findings:**")
        for k, v in r["raw_issues"].items():
            lines.append(f"  - `{k}`: `{v}`")
        lines.append("- **Leakage Prevention Measures:**")
        for item in r["leakage_prevention"]:
            lines.append(f"  - {item}")
        lines.append("- **Column Documentation:**")
        for col, desc in r["columns"].items():
            lines.append(f"  - `{col}`: {desc}")
        lines.append("")

    (BASE_DATA_DIR / "DATA_QUALITY_REPORT.md").write_text("\n".join(lines), encoding="utf-8")


def main() -> None:
    reports = [
        prepare_energy(),
        prepare_maintenance(),
        prepare_occupancy(),
        prepare_security_synthetic(),
        prepare_cost_synthetic(),
    ]
    write_master_report(reports)
    print(f"Prepared {len(reports)} agent datasets. Report saved to {BASE_DATA_DIR / 'DATA_QUALITY_REPORT.md'}")


if __name__ == "__main__":
    main()
