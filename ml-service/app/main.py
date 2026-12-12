from contextlib import asynccontextmanager
from fastapi import FastAPI, Request
from fastapi.responses import JSONResponse

from app.api.v1.domain_agents_routes import domain_agents_router
from app.api.v1.energy_routes import energy_router
from app.api.v1.maintenance_routes import maintenance_router
from app.api.v1.routes import router as v1_router
from app.core.config import settings
from app.core.logging import logger
from app.services.domain_agents_service import domain_agents_service
from app.services.energy_agent_service import energy_agent_service
from app.services.inference_service import inference_service
from app.services.maintenance_agent_service import maintenance_agent_service


@asynccontextmanager
async def lifespan(_: FastAPI):
    logger.info("Starting %s v%s", settings.app_name, settings.app_version)
    inference_service.load_or_train()
    energy_agent_service.load_or_train()
    maintenance_agent_service.load_or_train()
    domain_agents_service.load_or_train()
    yield
    logger.info("Shutting down %s", settings.app_name)


app = FastAPI(
    title=settings.app_name,
    version=settings.app_version,
    description="Scikit-learn Energy Agent & FacilityOps ML Inference APIs.",
    lifespan=lifespan,
)


@app.exception_handler(Exception)
async def global_exception_handler(request: Request, exc: Exception) -> JSONResponse:
    logger.exception("Unhandled ML service error on %s %s", request.method, request.url.path)
    return JSONResponse(
        status_code=500,
        content={
            "error": "ML_INTERNAL_ERROR",
            "message": str(exc),
            "path": request.url.path,
        },
    )


app.include_router(energy_router)
app.include_router(maintenance_router)
app.include_router(domain_agents_router)
app.include_router(v1_router)
