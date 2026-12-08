"""Loads versioned model artifacts from disk once at startup and keeps them in memory.

Layout (written by the Day 3 training script):

    models/
      group_classifier/
        ACTIVE              <- optional, contains e.g. "v2"; otherwise the highest version wins
        v1/model.joblib
        v1/metadata.json    <- training date, dataset hash, metrics, feature list
      standard_ranker/      <- retrieval index (TF-IDF matrix + standard ids) + learned re-ranker
        v1/...

Security note: joblib/pickle files execute code when loaded. Only load artifacts produced by our
own training pipeline; never accept model files from users or the network.
"""

from __future__ import annotations

import json
import logging
import re
from dataclasses import dataclass, field
from datetime import UTC, datetime
from pathlib import Path
from typing import Any

import joblib

logger = logging.getLogger(__name__)

MODEL_FILE = "model.joblib"
METADATA_FILE = "metadata.json"
ACTIVE_FILE = "ACTIVE"


class ModelNotLoadedError(LookupError):
    """Raised when inference asks for a model that is not available."""


@dataclass(frozen=True)
class LoadedModel:
    name: str
    version: str
    estimator: Any
    metadata: dict[str, Any]
    loaded_at: datetime


@dataclass
class ModelRegistry:
    model_dir: Path
    _models: dict[str, LoadedModel] = field(default_factory=dict)
    _errors: dict[str, str] = field(default_factory=dict)

    def load_all(self) -> None:
        self._models.clear()
        self._errors.clear()
        if not self.model_dir.is_dir():
            logger.warning("Model directory %s does not exist; no models loaded", self.model_dir.resolve())
            return
        for model_path in sorted(p for p in self.model_dir.iterdir() if p.is_dir()):
            try:
                loaded = self._load(model_path)
                self._models[loaded.name] = loaded
                logger.info("Loaded model %s %s", loaded.name, loaded.version)
            except Exception as exc:  # one broken model must not take the others down
                self._errors[model_path.name] = str(exc)
                logger.error("Failed to load model %s: %s", model_path.name, exc)

    def get(self, name: str) -> LoadedModel:
        try:
            return self._models[name]
        except KeyError as exc:
            raise ModelNotLoadedError(f"Model '{name}' is not loaded") from exc

    def loaded(self) -> list[LoadedModel]:
        return list(self._models.values())

    def errors(self) -> dict[str, str]:
        return dict(self._errors)

    def missing(self, required: list[str]) -> list[str]:
        return [name for name in required if name not in self._models]

    def _load(self, model_path: Path) -> LoadedModel:
        version = self._active_version(model_path)
        version_path = model_path / version
        estimator = joblib.load(version_path / MODEL_FILE)
        metadata_path = version_path / METADATA_FILE
        metadata = json.loads(metadata_path.read_text(encoding="utf-8")) if metadata_path.exists() else {}
        return LoadedModel(
            name=model_path.name,
            version=version,
            estimator=estimator,
            metadata=metadata,
            loaded_at=datetime.now(UTC),
        )

    @staticmethod
    def _active_version(model_path: Path) -> str:
        active_file = model_path / ACTIVE_FILE
        if active_file.exists():
            version = active_file.read_text(encoding="utf-8").strip()
            if not (model_path / version / MODEL_FILE).exists():
                raise FileNotFoundError(f"ACTIVE points to '{version}' but {version}/{MODEL_FILE} is missing")
            return version
        versions = [p.name for p in model_path.iterdir() if (p / MODEL_FILE).exists()]
        if not versions:
            raise FileNotFoundError(f"No version directory with {MODEL_FILE} under {model_path}")
        return max(versions, key=_natural_key)


def _natural_key(version: str) -> list[int | str]:
    """Sort v2 before v10."""
    return [int(part) if part.isdigit() else part for part in re.split(r"(\d+)", version)]
