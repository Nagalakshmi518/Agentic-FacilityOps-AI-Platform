# Agentic FacilityOps AI Platform — Data Quality & Provenance Report

**Generated At (UTC):** `2026-12-12T00:22:43.114171+00:00`  
**Models Trained:** `False` (dataset preparation & validation stage only)

## 1. Summary Inventory

| Agent | Source / Provenance | License | Download Status | Raw Shape | Cleaned Shape | Splits (Train / Val / Test) |
| :--- | :--- | :--- | :--- | :---: | :---: | :---: |
| **ENERGY** | Individual Household Electric Power Consumption (UCI ID 235) | CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/legalcode) | `SUCCESS` | 2075259 × 9 | 34157 × 14 | 23885 / 5100 / 5100 |
| **MAINTENANCE** | AI4I 2020 Predictive Maintenance Dataset (UCI ID 601) | CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/legalcode) | `SUCCESS` | 10000 × 14 | 10000 × 10 | 7000 / 1500 / 1500 |
| **OCCUPANCY** | Occupancy Detection (UCI ID 357) | CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/legalcode) | `SUCCESS` | 20562 × 8 | 20560 × 11 | 14391 / 3085 / 3084 |
| **SECURITY** | Synthetic Facility Access-Control Event Dataset (Generated) | Project-owned synthetic dataset (MIT / internal project use) | `SYNTHETIC_GENERATED` | 12000 × 15 | 12000 × 16 | 8400 / 1800 / 1800 |
| **COST** | Synthetic Facility Operational Expenditure Dataset (Generated) | Project-owned synthetic dataset (MIT / internal project use) | `SYNTHETIC_GENERATED` | 1460 × 16 | 1460 × 18 | 1020 / 220 / 220 |

## 2. Domain Suitability & Leakage-Prevention Audit

### ENERGY Agent — Individual Household Electric Power Consumption (UCI ID 235)
- **Source URL:** https://archive.ics.uci.edu/dataset/235/individual+household+electric+power+consumption
- **License:** CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/legalcode)
- **Raw Path:** `ml-service/data/energy/raw/household_power_consumption_raw.csv`
- **Cleaned Path:** `ml-service/data/energy/cleaned/energy_hourly_cleaned.csv`
- **Split Strategy:** Chronological 70/15/15 split; lag/rolling features computed strictly within each split.
- **Domain Suitability Assessment:** PARTIAL / PROXY BENCHMARK ONLY: This dataset measures a single residential household in Sceaux, France (kitchen, laundry, water heater/AC), NOT commercial whole-building HVAC consumption. It is valid for benchmarking univariate/calendar time-series load forecasting and anomaly detection, but commercial HVAC deployment requires building-level chiller/AHU telemetry or domain adaptation.
- **Raw Data Quality Findings:**
  - `question_mark_missing_per_column`: `{'Date': 0, 'Time': 0, 'Global_active_power': 25979, 'Global_reactive_power': 25979, 'Voltage': 25979, 'Global_intensity': 25979, 'Sub_metering_1': 25979, 'Sub_metering_2': 25979, 'Sub_metering_3': 0}`
  - `nan_per_column`: `{'Date': 0, 'Time': 0, 'Global_active_power': 0, 'Global_reactive_power': 0, 'Voltage': 0, 'Global_intensity': 0, 'Sub_metering_1': 0, 'Sub_metering_2': 0, 'Sub_metering_3': 25979}`
  - `exact_duplicate_rows`: `0`
  - `type_issues`: `6 numeric columns loaded as str/object because UCI encodes missing measurements as '?'.`
  - `rows_dropped_missing_values`: `25979`
  - `sparse_or_empty_hours_dropped`: `432`
- **Leakage Prevention Measures:**
  - Chronological split prevents future timestamps from appearing in training.
  - Lags (1h, 24h) and 3h rolling means computed independently inside train, val, and test after splitting.
  - Target active_energy_kwh excluded from lag/rolling windows via .shift(1).
- **Column Documentation:**
  - `timestamp`: UTC-naive hourly timestamp resampled from original minute-level Date + Time.
  - `active_energy_kwh`: Target: Hourly mean active power (kW) equivalent to kWh consumed over 1 hour by the household.
  - `reactive_power_kvar`: Hourly mean global reactive power (kVAR).
  - `avg_voltage_v`: Hourly mean voltage (V).
  - `avg_intensity_a`: Hourly mean global current intensity (A).
  - `sub_metering_1_wh`: Hourly sum of kitchen sub-meter energy (Wh).
  - `sub_metering_2_wh`: Hourly sum of laundry room sub-meter energy (Wh).
  - `sub_metering_3_wh`: Hourly sum of electric water-heater & air-conditioner sub-meter energy (Wh).
  - `minute_samples_count`: Number of valid 1-minute samples contributing to the hour (>=30 retained).
  - `hour_of_day`: Hour of day (0-23).
  - `day_of_week`: Day of week (0=Monday .. 6=Sunday).
  - `month`: Calendar month (1-12).
  - `is_weekend`: Binary indicator (1 for Saturday/Sunday, else 0).
  - `data_origin`: Provenance tag (UCI_PUBLIC_HOUSEHOLD).
  - `lag_1h_kwh`: Split-isolated 1-hour lagged active_energy_kwh (in train/val/test splits).
  - `lag_24h_kwh`: Split-isolated 24-hour lagged active_energy_kwh (in train/val/test splits).
  - `rolling_3h_mean_kwh`: Split-isolated trailing 3-hour mean kWh excluding current hour.

### MAINTENANCE Agent — AI4I 2020 Predictive Maintenance Dataset (UCI ID 601)
- **Source URL:** https://archive.ics.uci.edu/dataset/601/ai4i+2020+predictive+maintenance+dataset
- **License:** CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/legalcode)
- **Raw Path:** `ml-service/data/maintenance/raw/ai4i2020_raw.csv`
- **Cleaned Path:** `ml-service/data/maintenance/cleaned/ai4i2020_cleaned.csv`
- **Split Strategy:** Stratified 70/15/15 split on machine_failure (random_state=42).
- **Domain Suitability Assessment:** PARTIAL / BENCHMARK PROXY: AI4I 2020 is a synthetic industrial milling dataset (rotational speed, torque, tool wear) without vibration (mm/s), refrigerant pressure, or explicit Remaining Useful Life (RUL) labels. It is valid for tabular binary failure classification and thermal/wear anomaly learning, but HVAC chiller vibration/RUL predictions require facility equipment telemetry.
- **Raw Data Quality Findings:**
  - `nan_per_column`: `{'UID': 0, 'Product ID': 0, 'Type': 0, 'Air temperature': 0, 'Process temperature': 0, 'Rotational speed': 0, 'Torque': 0, 'Tool wear': 0, 'Machine failure': 0, 'TWF': 0, 'HDF': 0, 'PWF': 0, 'OSF': 0, 'RNF': 0}`
  - `exact_duplicate_rows`: `0`
  - `leakage_columns_removed`: `['TWF', 'HDF', 'PWF', 'OSF', 'RNF']`
  - `identifier_columns_removed`: `['UID', 'Product ID']`
  - `note`: `Removed 5 binary failure-mode sub-flags (TWF/HDF/PWF/OSF/RNF) that directly encode Machine failure, plus UID/Product ID.`
- **Leakage Prevention Measures:**
  - Dropped TWF, HDF, PWF, OSF, RNF failure sub-flags that directly reveal the target.
  - Dropped UID and Product ID identifiers to prevent row-ID memorization.
  - No global scaling or resampling performed prior to train/val/test split.
- **Column Documentation:**
  - `product_quality_tier`: Encoded asset quality variant (L=0, M=1, H=2).
  - `air_temp_c`: Ambient air temperature converted from Kelvin to Celsius.
  - `process_temp_c`: Process temperature converted from Kelvin to Celsius.
  - `temp_delta_c`: Thermal gradient (process_temp_c - air_temp_c).
  - `rotational_speed_rpm`: Shaft rotational speed (rpm).
  - `torque_nm`: Mechanical torque (Nm).
  - `tool_wear_min`: Cumulative wear minutes (proxy for runtime degradation).
  - `mechanical_power_w`: Derived mechanical power = torque * angular velocity (W).
  - `machine_failure`: Target binary label (1 = failure, 0 = normal).
  - `data_origin`: Provenance tag (UCI_PUBLIC_AI4I2020).

### OCCUPANCY Agent — Occupancy Detection (UCI ID 357)
- **Source URL:** https://archive.ics.uci.edu/dataset/357/occupancy+detection
- **License:** CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/legalcode)
- **Raw Path:** `ml-service/data/occupancy/raw/occupancy_detection_raw.csv`
- **Cleaned Path:** `ml-service/data/occupancy/cleaned/occupancy_cleaned.csv`
- **Split Strategy:** Chronological 70/15/15 split AFTER sorting timestamps.
- **Domain Suitability Assessment:** STRONG FIT FOR BINARY OCCUPANCY DETECTION: Direct indoor office environmental sensors (CO2, Light, Temp, Humidity) measuring room occupancy. Note: provides binary occupied/unoccupied labels rather than exact headcount.
- **Raw Data Quality Findings:**
  - `nan_per_column`: `{'id': 0, 'date': 0, 'Temperature': 0, 'Humidity': 0, 'Light': 0, 'CO2': 0, 'HumidityRatio': 0, 'Occupancy': 2}`
  - `exact_duplicate_rows`: `1`
  - `malformed_embedded_header_rows_removed`: `2`
  - `duplicate_timestamps_removed`: `0`
  - `type_issues`: `All numeric columns parsed as str/object due to 2 embedded CSV header rows at indices 8143 and 10809.`
  - `ordering_issue`: `Raw concatenated file was NOT chronologically ordered (Feb 4-10, then Feb 2-4, then Feb 11-18). Sorted chronologically before splitting.`
  - `identifier_removed`: `Dropped raw 'id' column (resets across sub-files and leaks split membership).`
- **Leakage Prevention Measures:**
  - Sorted chronologically before splitting so Feb 2-4 test rows do not appear after Feb 4-10 training rows.
  - Chronological split avoids random 1-minute sample leakage where adjacent minutes share identical labels.
  - Dropped raw 'id' column that reset between UCI's concatenated training/test splits.
- **Column Documentation:**
  - `timestamp`: Chronologically sorted 1-minute timestamp.
  - `temperature_c`: Indoor room temperature (°C).
  - `humidity_pct`: Relative humidity (%).
  - `light_lux`: Ambient illuminance (Lux).
  - `co2_ppm`: Indoor CO2 concentration (ppm).
  - `humidity_ratio`: Derived humidity ratio (kg water vapor / kg dry air).
  - `hour_of_day`: Hour of day (0-23).
  - `day_of_week`: Day of week (0=Monday .. 6=Sunday).
  - `is_weekend`: Binary indicator (1 for Saturday/Sunday, else 0).
  - `occupied`: Target binary label (1 = occupied, 0 = unoccupied).
  - `data_origin`: Provenance tag (UCI_PUBLIC_OCCUPANCY).

### SECURITY Agent — Synthetic Facility Access-Control Event Dataset (Generated)
- **Source URL:** N/A (Synthetically generated in-repo via prepare_datasets.py)
- **License:** Project-owned synthetic dataset (MIT / internal project use)
- **Raw Path:** `ml-service/data/security/raw/security_access_events_synthetic_raw.csv`
- **Cleaned Path:** `ml-service/data/security/cleaned/security_access_events_cleaned.csv`
- **Split Strategy:** Chronological 70/15/15 split by event_timestamp.
- **Domain Suitability Assessment:** SYNTHETIC DOMAIN-MATCHED: Explicitly labelled synthetic access-control events simulating badge reads, after-hours sensitive zone access, repeated badge failures, and forced/held doors.
- **Raw Data Quality Findings:**
  - `nan_per_column`: `{'event_id': 0, 'event_timestamp': 0, 'zone_code': 0, 'zone_sensitivity': 0, 'badge_id': 0, 'event_type': 0, 'hour_of_day': 0, 'day_of_week': 0, 'is_after_hours': 0, 'failed_attempts_15m': 0, 'door_held_seconds': 0, 'door_forced': 0, 'events_last_hour': 0, 'is_anomaly_label': 0, 'data_origin': 0}`
  - `exact_duplicate_rows`: `0`
  - `identifier_removed`: `Dropped event_id from cleaned/splits to prevent ID leakage.`
- **Leakage Prevention Measures:**
  - Chronological split preserves realistic temporal shift.
  - is_anomaly_label reserved strictly for evaluation/supervised baseline; unsupervised detectors must drop is_anomaly_label during fit.
  - badge_id and event_id excluded from numeric feature vectors.
- **Column Documentation:**
  - `event_timestamp`: UTC event timestamp (chronologically ordered).
  - `zone_code`: Facility zone identifier (ZONE-LOBBY, ZONE-ENG-BAY, ZONE-HVAC-PLANT, ZONE-DATA-CENTER).
  - `zone_code_id`: Integer encoding of zone_code (0-3).
  - `zone_sensitivity`: Security sensitivity tier (1=Public .. 5=Restricted Data Center).
  - `badge_id`: Employee badge identifier or UNKNOWN for unbadged forced entry.
  - `event_type`: Access event category (ENTRY_GRANTED, ENTRY_DENIED, DOOR_HELD_OPEN, DOOR_FORCED).
  - `event_type_id`: Integer encoding of event_type (0-3).
  - `hour_of_day`: UTC hour (0-23).
  - `day_of_week`: Day of week (0-6).
  - `is_after_hours`: Binary indicator for outside normal 07:00-19:00 weekday hours.
  - `failed_attempts_15m`: Count of failed badge attempts in trailing 15 minutes.
  - `door_held_seconds`: Duration door remained open (seconds).
  - `door_forced`: Binary indicator for forced door alarm.
  - `events_last_hour`: Zone access event count over trailing hour.
  - `is_anomaly_label`: Synthetic ground-truth anomaly label (for validation/test evaluation only; not exposed to unsupervised IsolationForest fit).
  - `data_origin`: Explicit synthetic provenance label (SYNTHETIC_GENERATED).

### COST Agent — Synthetic Facility Operational Expenditure Dataset (Generated)
- **Source URL:** N/A (Synthetically generated in-repo via prepare_datasets.py)
- **License:** Project-owned synthetic dataset (MIT / internal project use)
- **Raw Path:** `ml-service/data/cost/raw/facility_opex_synthetic_raw.csv`
- **Cleaned Path:** `ml-service/data/cost/cleaned/facility_opex_cleaned.csv`
- **Split Strategy:** Date-grouped chronological 70/15/15 split so all zones on a given day stay in the same split.
- **Domain Suitability Assessment:** SYNTHETIC DOMAIN-MATCHED: Explicitly labelled synthetic daily electricity, water, maintenance, security staffing, and miscellaneous OPEX records aligned with facility zone topology.
- **Raw Data Quality Findings:**
  - `nan_per_column`: `{'record_date': 0, 'zone_code': 0, 'day_of_week': 0, 'is_weekend': 0, 'occupancy_rate_pct': 0, 'tariff_tier': 0, 'tariff_rate_usd_kwh': 0, 'electricity_kwh': 0, 'electricity_cost_usd': 0, 'water_m3': 0, 'water_cost_usd': 0, 'maintenance_cost_usd': 0, 'security_staffing_cost_usd': 0, 'other_opex_usd': 0, 'total_opex_usd': 0, 'data_origin': 0}`
  - `exact_duplicate_rows`: `0`
- **Leakage Prevention Measures:**
  - Date-grouped chronological split ensures zones on the same date are never split across train and test.
  - Note for future modeling: when predicting total_opex_usd, exclude component cost columns (electricity_cost_usd, water_cost_usd, etc.) or predict individual components separately to avoid trivial sum leakage.
- **Column Documentation:**
  - `record_date`: Calendar date (YYYY-MM-DD).
  - `zone_code`: Facility zone identifier.
  - `zone_code_id`: Integer encoding of zone_code (0-3).
  - `day_of_week`: Day of week (0-6).
  - `is_weekend`: Binary weekend indicator.
  - `occupancy_rate_pct`: Daily average zone occupancy percentage (0-100).
  - `tariff_tier`: Utility Time-of-Use tier (OFF_PEAK, MID_PEAK, ON_PEAK).
  - `tariff_tier_id`: Integer encoding of tariff_tier (0-2).
  - `tariff_rate_usd_kwh`: Applied electricity rate ($/kWh).
  - `electricity_kwh`: Daily electricity consumption (kWh).
  - `electricity_cost_usd`: Daily electricity expenditure (USD).
  - `water_m3`: Daily water usage (cubic meters).
  - `water_cost_usd`: Daily water expenditure (USD).
  - `maintenance_cost_usd`: Daily preventive/corrective maintenance expenditure (USD).
  - `security_staffing_cost_usd`: Daily physical security & monitoring staffing cost (USD).
  - `other_opex_usd`: Daily miscellaneous facility operational expenses (USD).
  - `total_opex_usd`: Target/summary total daily expenditure = sum of all 5 cost components (USD).
  - `data_origin`: Explicit synthetic provenance label (SYNTHETIC_GENERATED).
