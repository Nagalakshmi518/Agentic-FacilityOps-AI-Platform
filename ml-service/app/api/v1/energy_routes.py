from fastapi import APIRouter, Depends

from app.core.security import verify_service_key
from app.schemas.energy_contracts import (
    EnergyAnalyzeRequest,
    EnergyAnalyzeResponse,
    EnergyAnomaliesResponse,
    EnergyPredictRequest,
    EnergyPredictResponse,
    EnergyRecommendationsResponse,
)
from app.services.energy_agent_service import energy_agent_service

energy_router = APIRouter(prefix="/energy", tags=["Energy Agent"])


@energy_router.post("/analyze", response_model=EnergyAnalyzeResponse, dependencies=[Depends(verify_service_key)])
def analyze_energy(request: EnergyAnalyzeRequest) -> EnergyAnalyzeResponse:
    return energy_agent_service.analyze(request)


@energy_router.post("/predict", response_model=EnergyPredictResponse, dependencies=[Depends(verify_service_key)])
def predict_energy(request: EnergyPredictRequest) -> EnergyPredictResponse:
    return energy_agent_service.predict(request)


@energy_router.get("/anomalies", response_model=EnergyAnomaliesResponse, dependencies=[Depends(verify_service_key)])
def get_energy_anomalies() -> EnergyAnomaliesResponse:
    return EnergyAnomaliesResponse(
        total_anomalies=len(energy_agent_service.anomaly_history),
        anomalies=energy_agent_service.anomaly_history,
    )


@energy_router.get("/recommendations", response_model=EnergyRecommendationsResponse, dependencies=[Depends(verify_service_key)])
def get_energy_recommendations() -> EnergyRecommendationsResponse:
    return EnergyRecommendationsResponse(
        total_recommendations=len(energy_agent_service.recommendation_history),
        recommendations=energy_agent_service.recommendation_history,
    )


@energy_router.get("/metrics", dependencies=[Depends(verify_service_key)])
def get_energy_metrics() -> dict:
    if not energy_agent_service.is_ready:
        energy_agent_service.load_or_train()
    return energy_agent_service.metrics
