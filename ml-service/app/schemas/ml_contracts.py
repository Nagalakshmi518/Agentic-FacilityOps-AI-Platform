from typing import Any
from pydantic import BaseModel, Field


class EnergyForecastRequest(BaseModel):
    zone_id: str
    zone_type: str = Field(default="OFFICE")
    hour_of_day: int = Field(ge=0, le=23)
    day_of_week: int = Field(ge=0, le=6)
    outdoor_temp_c: float = Field(ge=-30.0, le=60.0)
    occupancy_count: int = Field(ge=0, le=5000)
    recent_kwh_1h: float = Field(ge=0.0)
    recent_kwh_3h_avg: float = Field(ge=0.0)
    current_kwh: float | None = Field(default=None, ge=0.0)


class EnergyForecastResponse(BaseModel):
    zone_id: str
    predicted_kwh: float
    anomaly_detected: bool
    anomaly_score: float
    confidence_score: float
    model_name: str
    model_version: str
    recommendation: str


class MaintenancePredictRequest(BaseModel):
    equipment_id: str
    equipment_type: str = Field(default="CHILLER")
    air_temp_c: float = Field(ge=-20.0, le=80.0)
    process_temp_c: float = Field(ge=-20.0, le=150.0)
    vibration_mm_s: float = Field(ge=0.0, le=100.0)
    pressure_bar: float = Field(ge=0.0, le=100.0)
    runtime_hours: float = Field(ge=0.0)
    power_kw: float = Field(ge=0.0)


class MaintenancePredictResponse(BaseModel):
    equipment_id: str
    failure_probability: float
    estimated_rul_hours: float
    risk_tier: str
    confidence_score: float
    model_name: str
    model_version: str
    recommendation: str


class OccupancyPredictRequest(BaseModel):
    zone_id: str
    zone_type: str = Field(default="OFFICE")
    max_occupancy: int = Field(ge=1)
    temperature_c: float = Field(ge=-10.0, le=50.0)
    humidity_pct: float = Field(ge=0.0, le=100.0)
    light_lux: float = Field(ge=0.0, le=5000.0)
    co2_ppm: float = Field(ge=250.0, le=10000.0)
    hour_of_day: int = Field(ge=0, le=23)
    day_of_week: int = Field(ge=0, le=6)
    recent_badge_ins: int = Field(ge=0)


class OccupancyPredictResponse(BaseModel):
    zone_id: str
    predicted_occupancy: int
    utilization_pct: float
    occupied_probability: float
    confidence_score: float
    model_name: str
    model_version: str
    recommendation: str


class SecurityScoreRequest(BaseModel):
    zone_id: str
    zone_sensitivity: int = Field(ge=1, le=5, default=2)
    hour_of_day: int = Field(ge=0, le=23)
    is_after_hours: bool = False
    failed_attempts_15m: int = Field(ge=0)
    door_held_seconds: float = Field(ge=0.0)
    door_forced: bool = False
    events_last_hour: int = Field(ge=0)


class SecurityScoreResponse(BaseModel):
    zone_id: str
    anomaly_score: float
    is_anomalous: bool
    risk_level: str
    risk_factors: list[str]
    confidence_score: float
    model_name: str
    model_version: str
    recommendation: str


class CostOptimizeRequest(BaseModel):
    building_id: str
    predicted_kwh: float = Field(ge=0.0)
    current_tariff_rate: float = Field(ge=0.0)
    off_peak_tariff_rate: float = Field(ge=0.0)
    tariff_period: str = Field(default="MID_PEAK")
    avg_utilization_pct: float = Field(ge=0.0, le=100.0)
    high_risk_equipment_count: int = Field(ge=0)


class CostActionItem(BaseModel):
    action_code: str
    description: str
    estimated_kwh_saved: float
    estimated_cost_saved: float
    priority: str


class CostOptimizeResponse(BaseModel):
    building_id: str
    baseline_hourly_cost: float
    projected_optimized_cost: float
    estimated_hourly_savings: float
    savings_pct: float
    actions: list[CostActionItem]
    confidence_score: float
    model_name: str
    model_version: str


class ModelHealthResponse(BaseModel):
    status: str
    models_loaded: bool
    model_metadata: dict[str, Any]
