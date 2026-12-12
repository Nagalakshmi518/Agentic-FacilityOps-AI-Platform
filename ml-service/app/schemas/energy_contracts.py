from typing import Any
from pydantic import BaseModel, Field


class EnergyAnalyzeRequest(BaseModel):
    facility_id: str = Field(default="11111111-1111-1111-1111-111111111101")
    zone_name: str = Field(default="Central HVAC Plant")
    timestamp: str | None = None
    consumption_kwh: float = Field(ge=0.0)
    expected_baseline_kwh: float | None = Field(default=None, gt=0.0)
    lag_1h_kwh: float | None = Field(default=None, ge=0.0)
    rolling_3h_mean_kwh: float | None = Field(default=None, ge=0.0)
    reactive_power_kvar: float = Field(default=0.15, ge=0.0)
    avg_voltage_v: float = Field(default=235.0, ge=0.0)
    power_factor: float = Field(default=0.95, ge=0.0, le=1.0)
    hvac_kwh: float | None = Field(default=None, ge=0.0)
    water_m3: float = Field(default=0.0, ge=0.0)
    expected_water_m3: float | None = Field(default=None, ge=0.0)
    hour_of_day: int = Field(default=12, ge=0, le=23)
    occupancy_count: int = Field(default=25, ge=0)
    data_source: str = Field(default="SYNTHETIC_IOT")


class EnergyRecommendationItem(BaseModel):
    id: str
    category: str
    priority: str
    title: str
    description: str
    estimated_kwh_saved: float
    estimated_water_m3_saved: float = 0.0
    estimated_savings_usd: float


class EnergyAnalyzeResponse(BaseModel):
    facility_id: str
    zone_name: str
    anomaly_detected: bool
    anomaly_score: float
    wastage_detected: bool
    wastage_reasons: list[str]
    electricity_status: str
    water_status: str
    water_m3: float
    hvac_share_pct: float | None
    hvac_analysis: str
    normalization_applied: bool
    scale_factor: float
    alert_recommended: bool
    alert_severity: str
    model_version: str
    recommendations: list[EnergyRecommendationItem]


class EnergyPredictRequest(BaseModel):
    facility_id: str = Field(default="11111111-1111-1111-1111-111111111101")
    zone_name: str = Field(default="Central HVAC Plant")
    hour_of_day: int = Field(ge=0, le=23)
    day_of_week: int = Field(ge=0, le=6)
    month: int = Field(default=12, ge=1, le=12)
    is_weekend: bool = False
    lag_1h_kwh: float = Field(ge=0.0)
    lag_24h_kwh: float = Field(ge=0.0)
    rolling_3h_mean_kwh: float = Field(ge=0.0)
    expected_baseline_kwh: float | None = Field(default=None, gt=0.0)
    recent_water_m3: float = Field(default=4.5, ge=0.0)


class EnergyPredictResponse(BaseModel):
    facility_id: str
    zone_name: str
    predicted_kwh: float
    baseline_persistence_kwh: float
    predicted_water_m3: float
    normalization_applied: bool
    scale_factor: float
    confidence_r2_reference: float
    model_algorithm: str
    model_version: str


class EnergyAnomaliesResponse(BaseModel):
    total_anomalies: int
    anomalies: list[dict[str, Any]]


class EnergyRecommendationsResponse(BaseModel):
    total_recommendations: int
    recommendations: list[EnergyRecommendationItem]
