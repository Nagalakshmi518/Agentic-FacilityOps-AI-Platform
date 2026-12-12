from fastapi import APIRouter, Depends

from app.core.security import verify_service_key
from app.schemas.maintenance_contracts import (
    MaintenanceAnalyzeRequest,
    MaintenanceAnalyzeResponse,
    MaintenanceHealthListResponse,
    MaintenancePredictOnlyResponse,
    MaintenanceRecommendationsResponse,
)
from app.services.maintenance_agent_service import maintenance_agent_service

maintenance_router = APIRouter(prefix="/maintenance", tags=["Predictive Maintenance Agent"])


@maintenance_router.post("/analyze", response_model=MaintenanceAnalyzeResponse, dependencies=[Depends(verify_service_key)])
def analyze_maintenance(request: MaintenanceAnalyzeRequest) -> MaintenanceAnalyzeResponse:
    return maintenance_agent_service.analyze(request)


@maintenance_router.post("/predict", response_model=MaintenancePredictOnlyResponse, dependencies=[Depends(verify_service_key)])
def predict_maintenance(request: MaintenanceAnalyzeRequest) -> MaintenancePredictOnlyResponse:
    return maintenance_agent_service.predict_only(request)


@maintenance_router.get("/health", response_model=MaintenanceHealthListResponse, dependencies=[Depends(verify_service_key)])
def get_maintenance_health() -> MaintenanceHealthListResponse:
    items = list(maintenance_agent_service.health_registry.values())
    return MaintenanceHealthListResponse(total_equipment=len(items), equipment_health=items)


@maintenance_router.get("/recommendations", response_model=MaintenanceRecommendationsResponse, dependencies=[Depends(verify_service_key)])
def get_maintenance_recommendations() -> MaintenanceRecommendationsResponse:
    return MaintenanceRecommendationsResponse(
        total_recommendations=len(maintenance_agent_service.recommendation_history),
        recommendations=maintenance_agent_service.recommendation_history,
    )


@maintenance_router.get("/metrics", dependencies=[Depends(verify_service_key)])
def get_maintenance_metrics() -> dict:
    if not maintenance_agent_service.is_ready:
        maintenance_agent_service.load_or_train()
    return maintenance_agent_service.metrics
