from fastapi import APIRouter, Depends

from app.core.security import verify_service_key
from app.schemas.ml_contracts import (
    CostOptimizeRequest,
    CostOptimizeResponse,
    EnergyForecastRequest,
    EnergyForecastResponse,
    MaintenancePredictRequest,
    MaintenancePredictResponse,
    ModelHealthResponse,
    OccupancyPredictRequest,
    OccupancyPredictResponse,
    SecurityScoreRequest,
    SecurityScoreResponse,
)
from app.services.inference_service import inference_service

router = APIRouter(prefix="/ml/v1")


@router.get("/health", response_model=ModelHealthResponse, tags=["Health"])
def health_check() -> ModelHealthResponse:
    return ModelHealthResponse(
        status="UP" if inference_service.is_ready else "DEGRADED",
        models_loaded=inference_service.is_ready,
        model_metadata=inference_service.metadata,
    )


@router.post("/energy/forecast", response_model=EnergyForecastResponse, tags=["Energy Agent"], dependencies=[Depends(verify_service_key)])
def forecast_energy(request: EnergyForecastRequest) -> EnergyForecastResponse:
    return inference_service.predict_energy(request)


@router.post("/maintenance/predict", response_model=MaintenancePredictResponse, tags=["Maintenance Agent"], dependencies=[Depends(verify_service_key)])
def predict_maintenance(request: MaintenancePredictRequest) -> MaintenancePredictResponse:
    return inference_service.predict_maintenance(request)


@router.post("/occupancy/predict", response_model=OccupancyPredictResponse, tags=["Occupancy Agent"], dependencies=[Depends(verify_service_key)])
def predict_occupancy(request: OccupancyPredictRequest) -> OccupancyPredictResponse:
    return inference_service.predict_occupancy(request)


@router.post("/security/score", response_model=SecurityScoreResponse, tags=["Security Agent"], dependencies=[Depends(verify_service_key)])
def score_security(request: SecurityScoreRequest) -> SecurityScoreResponse:
    return inference_service.score_security(request)


@router.post("/cost/optimize", response_model=CostOptimizeResponse, tags=["Cost Optimization Agent"], dependencies=[Depends(verify_service_key)])
def optimize_cost(request: CostOptimizeRequest) -> CostOptimizeResponse:
    return inference_service.optimize_cost(request)
