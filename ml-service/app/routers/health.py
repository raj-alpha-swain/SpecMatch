"""Liveness: is the process alive? Readiness: can it serve predictions (are required models loaded)?

core-service checks readiness before sending spec analyses here and falls back to plain
keyword search over the catalogue when it is DOWN (Day 3).
"""

from typing import Annotated

from fastapi import APIRouter, Depends
from fastapi.responses import JSONResponse

from app.core.config import Settings
from app.dependencies import get_app_settings, get_registry
from app.ml.registry import ModelRegistry
from app.schemas.health import LivenessResponse, ModelSummary, ReadinessResponse

router = APIRouter(prefix="/health", tags=["health"])


@router.get("/live", response_model=LivenessResponse)
def live() -> LivenessResponse:
    return LivenessResponse()


@router.get("/ready", response_model=ReadinessResponse, responses={503: {"model": ReadinessResponse}})
def ready(
    registry: Annotated[ModelRegistry, Depends(get_registry)],
    settings: Annotated[Settings, Depends(get_app_settings)],
) -> ReadinessResponse | JSONResponse:
    missing = registry.missing(settings.required_models)
    body = ReadinessResponse(
        status="UP" if not missing else "DOWN",
        models=[
            ModelSummary(
                name=model.name,
                version=model.version,
                loaded_at=model.loaded_at,
                metrics=model.metadata.get("metrics", {}),
            )
            for model in registry.loaded()
        ],
        missing_models=missing,
        errors=registry.errors(),
    )
    if missing:
        return JSONResponse(status_code=503, content=body.model_dump(mode="json", by_alias=True))
    return body
