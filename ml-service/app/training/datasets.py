"""Dataset loaders and reproducible benchmark generators for FacilityOps ML models.

Supports loading public UCI CSVs from `ml-service/data/` when present, and falls back
to deterministic physics-informed synthetic benchmark datasets matching those public
schemas so training and CI tests work reliably offline.
"""

from pathlib import Path
import numpy as np
import pandas as pd


def load_or_build_energy_dataset(data_dir: Path, n_samples: int = 3000, seed: int = 42) -> tuple[pd.DataFrame, str]:
    """Load public Appliances Energy CSV if present, otherwise generate benchmark data."""
    public_csv = data_dir / "energydata_complete.csv"
    if public_csv.exists():
        raw = pd.read_csv(public_csv)
        if {"Appliances", "T_out", "date"}.issubset(raw.columns):
            dt = pd.to_datetime(raw["date"])
            df = pd.DataFrame({
                "zone_type_code": 0,
                "hour_of_day": dt.dt.hour,
                "day_of_week": dt.dt.dayofweek,
                "outdoor_temp_c": raw["T_out"].astype(float),
                "occupancy_count": np.where((dt.dt.hour >= 8) & (dt.dt.hour <= 19), 65, 8),
                "recent_kwh_1h": (raw["Appliances"].shift(1).bfill() / 100.0).astype(float),
                "recent_kwh_3h_avg": (raw["Appliances"].rolling(3, min_periods=1).mean().shift(1).bfill() / 100.0).astype(float),
                "target_kwh": (raw["Appliances"] / 100.0).astype(float),
            })
            return df.dropna(), "uci_appliances_energy_public"

    rng = np.random.default_rng(seed)
    zone_type_code = rng.integers(0, 4, size=n_samples)  # 0:OFFICE, 1:SERVER_ROOM, 2:HVAC_PLANT, 3:LOBBY
    hour = rng.integers(0, 24, size=n_samples)
    dow = rng.integers(0, 7, size=n_samples)
    outdoor_temp = rng.normal(27.0, 6.0, size=n_samples).clip(5.0, 45.0)
    is_work_hour = ((hour >= 8) & (hour <= 19) & (dow < 5)).astype(float)

    occupancy = np.where(
        zone_type_code == 1,
        rng.integers(1, 12, size=n_samples),
        (is_work_hour * rng.integers(25, 160, size=n_samples) + (1 - is_work_hour) * rng.integers(0, 12, size=n_samples)),
    )

    base_load = np.select(
        [zone_type_code == 0, zone_type_code == 1, zone_type_code == 2, zone_type_code == 3],
        [18.0, 68.0, 95.0, 12.0],
        default=20.0,
    )
    hvac_factor = np.maximum(0.0, outdoor_temp - 20.0) * 1.45
    target_kwh = base_load + 0.32 * occupancy + hvac_factor + rng.normal(0.0, 3.5, size=n_samples)
    target_kwh = np.maximum(4.0, target_kwh)

    recent_1h = np.maximum(3.5, target_kwh * rng.normal(0.98, 0.05, size=n_samples))
    recent_3h = np.maximum(3.5, target_kwh * rng.normal(0.96, 0.07, size=n_samples))

    df = pd.DataFrame({
        "zone_type_code": zone_type_code,
        "hour_of_day": hour,
        "day_of_week": dow,
        "outdoor_temp_c": np.round(outdoor_temp, 2),
        "occupancy_count": occupancy.astype(int),
        "recent_kwh_1h": np.round(recent_1h, 2),
        "recent_kwh_3h_avg": np.round(recent_3h, 2),
        "target_kwh": np.round(target_kwh, 2),
    })
    return df, "synthetic_ashrae_benchmark"


def load_or_build_maintenance_dataset(data_dir: Path, n_samples: int = 3000, seed: int = 43) -> tuple[pd.DataFrame, str]:
    """Load public AI4I 2020 dataset if present, otherwise generate aligned benchmark data."""
    public_csv = data_dir / "ai4i2020.csv"
    if public_csv.exists():
        raw = pd.read_csv(public_csv)
        required = {"Air temperature [K]", "Process temperature [K]", "Rotational speed [rpm]", "Torque [Nm]", "Tool wear [min]", "Machine failure"}
        if required.issubset(raw.columns):
            air_c = raw["Air temperature [K]"] - 273.15
            proc_c = raw["Process temperature [K]"] - 273.15
            vib = 1.2 + (raw["Torque [Nm]"] / 25.0) + (raw["Tool wear [min]"] / 90.0)
            runtime = raw["Tool wear [min]"] * 25.0
            power_kw = (raw["Rotational speed [rpm]"] * raw["Torque [Nm]"]) / 9550.0
            rul = np.maximum(12.0, 6000.0 - runtime - raw["Machine failure"] * 2500.0)
            df = pd.DataFrame({
                "air_temp_c": air_c.astype(float),
                "process_temp_c": proc_c.astype(float),
                "vibration_mm_s": vib.astype(float),
                "pressure_bar": np.clip(4.0 + raw["Torque [Nm]"] / 20.0, 1.0, 15.0),
                "runtime_hours": runtime.astype(float),
                "power_kw": power_kw.astype(float),
                "failure_label": raw["Machine failure"].astype(int),
                "rul_hours": rul.astype(float),
            })
            return df, "uci_ai4i_2020_public"

    rng = np.random.default_rng(seed)
    air_temp = rng.normal(24.0, 4.0, size=n_samples).clip(10.0, 45.0)
    runtime = rng.uniform(100.0, 8000.0, size=n_samples)
    wear_factor = runtime / 8000.0
    vibration = 1.1 + 4.8 * (wear_factor ** 1.6) + rng.normal(0.0, 0.55, size=n_samples)
    vibration = np.clip(vibration, 0.3, 15.0)
    process_temp = air_temp + 14.0 + 18.0 * wear_factor + 1.6 * vibration + rng.normal(0.0, 2.2, size=n_samples)
    pressure = 5.5 + 0.35 * vibration + rng.normal(0.0, 0.6, size=n_samples)
    power_kw = rng.uniform(25.0, 220.0, size=n_samples) + 3.0 * vibration

    risk_logit = -5.2 + 0.72 * vibration + 0.065 * (process_temp - air_temp) + 0.00035 * runtime
    failure_prob = 1.0 / (1.0 + np.exp(-risk_logit))
    failure_label = (rng.random(n_samples) < failure_prob).astype(int)
    rul_hours = np.maximum(8.0, 7200.0 - 0.75 * runtime - 380.0 * vibration + rng.normal(0.0, 180.0, size=n_samples))

    df = pd.DataFrame({
        "air_temp_c": np.round(air_temp, 2),
        "process_temp_c": np.round(process_temp, 2),
        "vibration_mm_s": np.round(vibration, 2),
        "pressure_bar": np.round(np.clip(pressure, 1.0, 20.0), 2),
        "runtime_hours": np.round(runtime, 1),
        "power_kw": np.round(power_kw, 2),
        "failure_label": failure_label,
        "rul_hours": np.round(rul_hours, 1),
    })
    return df, "synthetic_ai4i_benchmark"


def load_or_build_occupancy_dataset(data_dir: Path, n_samples: int = 3000, seed: int = 44) -> tuple[pd.DataFrame, str]:
    """Load public UCI Occupancy Detection dataset if present, otherwise generate benchmark data."""
    public_txt = data_dir / "datatraining.txt"
    if public_txt.exists():
        raw = pd.read_csv(public_txt)
        if {"Temperature", "Humidity", "Light", "CO2", "Occupancy", "date"}.issubset(raw.columns):
            dt = pd.to_datetime(raw["date"])
            occ_count = np.where(raw["Occupancy"] == 1, np.clip((raw["CO2"] - 420.0) / 12.0, 5, 120), 0).astype(int)
            df = pd.DataFrame({
                "temperature_c": raw["Temperature"].astype(float),
                "humidity_pct": raw["Humidity"].astype(float),
                "light_lux": raw["Light"].astype(float),
                "co2_ppm": raw["CO2"].astype(float),
                "hour_of_day": dt.dt.hour,
                "day_of_week": dt.dt.dayofweek,
                "recent_badge_ins": np.maximum(0, occ_count + np.random.default_rng(seed).integers(-3, 4, size=len(raw))),
                "occupied": raw["Occupancy"].astype(int),
                "occupancy_count": occ_count,
            })
            return df, "uci_occupancy_detection_public"

    rng = np.random.default_rng(seed)
    hour = rng.integers(0, 24, size=n_samples)
    dow = rng.integers(0, 7, size=n_samples)
    work_mask = (hour >= 8) & (hour <= 19) & (dow < 5)

    occupied = np.where(work_mask, (rng.random(n_samples) < 0.88).astype(int), (rng.random(n_samples) < 0.10).astype(int))
    occ_count = np.where(occupied == 1, rng.integers(12, 165, size=n_samples), rng.integers(0, 4, size=n_samples))
    light_lux = np.where(occupied == 1, rng.normal(460.0, 70.0, size=n_samples), rng.normal(25.0, 15.0, size=n_samples)).clip(0.0, 1200.0)
    co2_ppm = 415.0 + 5.2 * occ_count + rng.normal(0.0, 25.0, size=n_samples)
    temp_c = 21.5 + 0.015 * occ_count + rng.normal(0.0, 0.8, size=n_samples)
    humidity_pct = 44.0 + 0.04 * occ_count + rng.normal(0.0, 3.5, size=n_samples)
    badge_ins = np.maximum(0, occ_count + rng.integers(-6, 7, size=n_samples))

    df = pd.DataFrame({
        "temperature_c": np.round(temp_c, 2),
        "humidity_pct": np.round(np.clip(humidity_pct, 20.0, 80.0), 2),
        "light_lux": np.round(light_lux, 1),
        "co2_ppm": np.round(np.clip(co2_ppm, 380.0, 2500.0), 1),
        "hour_of_day": hour,
        "day_of_week": dow,
        "recent_badge_ins": badge_ins,
        "occupied": occupied,
        "occupancy_count": occ_count,
    })
    return df, "synthetic_uci_occupancy_benchmark"


def build_security_dataset(n_samples: int = 2500, seed: int = 45) -> tuple[pd.DataFrame, str]:
    """Build normal facility badge access patterns + labeled anomaly validation split."""
    rng = np.random.default_rng(seed)
    n_norm = int(n_samples * 0.92)
    n_anom = n_samples - n_norm

    norm = pd.DataFrame({
        "zone_sensitivity": rng.integers(1, 4, size=n_norm),
        "hour_of_day": rng.integers(7, 20, size=n_norm),
        "is_after_hours": np.zeros(n_norm, dtype=int),
        "failed_attempts_15m": rng.choice([0, 1], size=n_norm, p=[0.93, 0.07]),
        "door_held_seconds": np.round(rng.uniform(2.0, 12.0, size=n_norm), 1),
        "door_forced": np.zeros(n_norm, dtype=int),
        "events_last_hour": rng.integers(1, 25, size=n_norm),
        "is_anomaly": np.zeros(n_norm, dtype=int),
    })

    anom = pd.DataFrame({
        "zone_sensitivity": rng.integers(3, 6, size=n_anom),
        "hour_of_day": rng.choice([0, 1, 2, 3, 4, 22, 23], size=n_anom),
        "is_after_hours": np.ones(n_anom, dtype=int),
        "failed_attempts_15m": rng.integers(2, 9, size=n_anom),
        "door_held_seconds": np.round(rng.uniform(20.0, 120.0, size=n_anom), 1),
        "door_forced": rng.choice([0, 1], size=n_anom, p=[0.4, 0.6]),
        "events_last_hour": rng.integers(15, 70, size=n_anom),
        "is_anomaly": np.ones(n_anom, dtype=int),
    })

    df = pd.concat([norm, anom], ignore_index=True).sample(frac=1.0, random_state=seed).reset_index(drop=True)
    return df, "synthetic_access_control_benchmark"
