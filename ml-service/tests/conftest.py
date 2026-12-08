from collections.abc import Callable, Iterator
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from app.core.config import Settings
from app.main import create_app


@pytest.fixture
def client_factory(tmp_path: Path) -> Iterator[Callable[..., TestClient]]:
    """Builds an app against a temporary model directory; `with` runs the startup lifespan."""
    clients: list[TestClient] = []

    def build(required_models: list[str] | None = None, model_dir: Path | None = None) -> TestClient:
        settings = Settings(model_dir=model_dir or tmp_path, required_models=required_models or [])
        client = TestClient(create_app(settings))
        client.__enter__()
        clients.append(client)
        return client

    yield build
    for client in clients:
        client.__exit__(None, None, None)
