from datetime import datetime
from typing import Any, Literal

from app.schemas.base import CamelModel


class LivenessResponse(CamelModel):
    status: Literal["UP"] = "UP"


class ModelSummary(CamelModel):
    name: str
    version: str
    loaded_at: datetime
    metrics: dict[str, Any] = {}


class ReadinessResponse(CamelModel):
    status: Literal["UP", "DOWN"]
    models: list[ModelSummary]
    missing_models: list[str]
    errors: dict[str, str]
