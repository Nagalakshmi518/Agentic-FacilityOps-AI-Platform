from fastapi import APIRouter, Depends

from app.core.security import verify_service_key
from app.schemas.domain_agents_contracts import (
    CostAnalyzeRequest,
    CostAnalyzeResponse,
    OccupancyAnalyzeRequest,
    OccupancyAnalyzeResponse,
    SecurityAnalyzeRequest,
    SecurityAnalyzeResponse,
)
from app.services.domain_agents_service import domain_agents_service

domain_agents_router = APIRouter(tags=["Occupancy, Security & Cost Agents"])


@domain_agents_router.post("/occupancy/analyze", response_model=OccupancyAnalyzeResponse, dependencies=[Depends(verify_service_key)])
def analyze_occupancy(request: OccupancyAnalyzeRequest) -> OccupancyAnalyzeResponse:
    return domain_agents_service.analyze_occupancy(request)


@domain_agents_router.post("/security/analyze", response_model=SecurityAnalyzeResponse, dependencies=[Depends(verify_service_key)])
def analyze_security(request: SecurityAnalyzeRequest) -> SecurityAnalyzeResponse:
    return domain_agents_service.analyze_security(request)


@domain_agents_router.post("/cost/analyze", response_model=CostAnalyzeResponse, dependencies=[Depends(verify_service_key)])
def analyze_cost(request: CostAnalyzeRequest) -> CostAnalyzeResponse:
    return domain_agents_service.analyze_cost(request)


@domain_agents_router.get("/agents/metrics", dependencies=[Depends(verify_service_key)])
def get_domain_metrics() -> dict:
    if not domain_agents_service.is_ready:
        domain_agents_service.load_or_train()
    return domain_agents_service.metrics
