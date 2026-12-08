"""Application factory. Run locally with:  uvicorn app.main:app --reload --port 8000"""

from collections.abc import AsyncIterator
from contextlib import asynccontextmanager

from fastapi import FastAPI

from app.core.config import Settings, get_settings
from app.core.logging import configure_logging
from app.ml.registry import ModelRegistry
from app.routers import health


def create_app(settings: Settings | None = None) -> FastAPI:
    settings = settings or get_settings()
    configure_logging(settings.log_level)

    @asynccontextmanager
    async def lifespan(app: FastAPI) -> AsyncIterator[None]:
        # Load models ONCE at startup; requests only read from memory.
        registry = ModelRegistry(settings.model_dir)
        registry.load_all()
        app.state.registry = registry
        app.state.settings = settings
        yield

    app = FastAPI(
        title="SpecMatch ML Service",
        version="0.1.0",
        description="Indian Standard recommendations for procurement specs: retrieval + learned re-ranking (endpoints arrive on Day 3).",
        lifespan=lifespan,
    )
    app.include_router(health.router)
    return app


app = create_app()
