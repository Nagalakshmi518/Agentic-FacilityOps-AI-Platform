from pydantic import BaseModel, Field


class OccupancyAnalyzeRequest(BaseModel):
    facility_id: str
    zone_name: str = Field(default="Engineering Bay Floor 3")
    occupied_count: int = Field(ge=0)
    capacity: int = Field(ge=1)
    temperature_c: float = Field(default=22.5)
    humidity_pct: float = Field(default=46.0, ge=0.0, le=100.0)
    light_lux: float = Field(default=420.0, ge=0.0)
    co2_ppm: float = Field(default=620.0, ge=250.0)
    hour_of_day: int = Field(default=12, ge=0, le=23)
    day_of_week: int = Field(default=2, ge=0, le=6)
    is_weekend: bool = False


class OccupancyAnalyzeResponse(BaseModel):
    facility_id: str
    zone_name: str
    utilization_pct: float
    occupied_probability: float
    overcrowding_detected: bool
    underutilized_detected: bool
    iaq_warning: bool
    status: str
    alert_recommended: bool
    alert_severity: str
    findings: list[str]
    recommendation_title: str
    recommendation_text: str
    model_version: str


class SecurityAnalyzeRequest(BaseModel):
    facility_id: str
    zone_name: str = Field(default="Server Hall A")
    zone_sensitivity: int = Field(default=4, ge=1, le=5)
    hour_of_day: int = Field(default=2, ge=0, le=23)
    day_of_week: int = Field(default=2, ge=0, le=6)
    is_after_hours: bool = False
    failed_attempts_15m: int = Field(default=0, ge=0)
    door_held_seconds: float = Field(default=4.0, ge=0.0)
    door_forced: bool = False
    events_last_hour: int = Field(default=6, ge=0)


class SecurityAnalyzeResponse(BaseModel):
    facility_id: str
    zone_name: str
    anomaly_score: float
    unusual_access_detected: bool
    severity: str
    alert_recommended: bool
    risk_factors: list[str]
    recommendation_title: str
    recommendation_text: str
    model_version: str


class CostAnalyzeRequest(BaseModel):
    facility_id: str
    zone_code_id: int = Field(default=0, ge=0, le=3)
    day_of_week: int = Field(default=2, ge=0, le=6)
    is_weekend: bool = False
    occupancy_rate_pct: float = Field(default=55.0, ge=0.0, le=100.0)
    tariff_tier: str = Field(default="MID_PEAK")
    tariff_rate_usd_kwh: float = Field(default=0.135, ge=0.0)
    electricity_kwh: float = Field(default=1500.0, ge=0.0)
    water_m3: float = Field(default=45.0, ge=0.0)
    actual_total_cost_usd: float = Field(default=1200.0, ge=0.0)
    budget_threshold_usd: float = Field(default=1800.0, gt=0.0)


class CostAnalyzeResponse(BaseModel):
    facility_id: str
    predicted_baseline_opex_usd: float
    actual_total_cost_usd: float
    budget_threshold_usd: float
    budget_violation_detected: bool
    budget_variance_usd: float
    estimated_savings_usd: float
    priority: str
    alert_recommended: bool
    findings: list[str]
    recommendation_title: str
    recommendation_text: str
    model_version: str
