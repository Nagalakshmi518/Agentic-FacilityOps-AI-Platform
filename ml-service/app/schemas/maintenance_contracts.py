from typing import Any
from pydantic import BaseModel, Field


class MaintenanceAnalyzeRequest(BaseModel):
    equipment_id: str
    asset_tag: str = Field(default="ASSET-01")
    equipment_type: str = Field(default="HVAC_CHILLER")
    product_quality_tier: int = Field(default=1, ge=0, le=2, description="0=Low, 1=Medium, 2=High")
    air_temp_c: float = Field(ge=-20.0, le=80.0)
    process_temp_c: float = Field(ge=-20.0, le=150.0)
    rotational_speed_rpm: int = Field(ge=0, le=10000)
    torque_nm: float = Field(ge=0.0, le=500.0)
    tool_wear_min: int = Field(ge=0, le=1000)
    runtime_hours: float = Field(default=0.0, ge=0.0)


class MaintenanceRecommendationItem(BaseModel):
    id: str
    equipment_id: str
    asset_tag: str
    priority: str
    schedule_window: str
    title: str
    description: str
    work_order_recommended: bool


class MaintenanceAnalyzeResponse(BaseModel):
    equipment_id: str
    asset_tag: str
    equipment_condition: str
    risk_level: str
    # Transparently separated scores:
    rule_health_score: float
    health_score_breakdown: dict[str, float]
    health_score_methodology: str
    ml_failure_probability: float
    ml_failure_flag: bool
    decision_threshold: float
    abnormal_conditions: list[str]
    explainable_reasons: list[str]
    schedule_window: str
    work_order_recommended: bool
    alert_recommended: bool
    model_name: str
    model_version: str
    disclaimer: str
    recommendations: list[MaintenanceRecommendationItem]


class MaintenancePredictOnlyResponse(BaseModel):
    equipment_id: str
    ml_failure_probability: float
    ml_failure_flag: bool
    decision_threshold: float
    risk_level: str
    explainable_reasons: list[str]
    model_name: str
    model_version: str
    disclaimer: str


class MaintenanceHealthListResponse(BaseModel):
    total_equipment: int
    equipment_health: list[dict[str, Any]]


class MaintenanceRecommendationsResponse(BaseModel):
    total_recommendations: int
    recommendations: list[MaintenanceRecommendationItem]
