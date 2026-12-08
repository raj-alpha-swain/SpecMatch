from pathlib import Path

import pytest

from app.ml.registry import ModelNotLoadedError, ModelRegistry
from tests.test_health import save_model


def test_highest_version_wins_with_natural_sort(tmp_path: Path):
    save_model(tmp_path, "standard_ranker", "v2")
    save_model(tmp_path, "standard_ranker", "v10")

    registry = ModelRegistry(tmp_path)
    registry.load_all()

    assert registry.get("standard_ranker").version == "v10"


def test_active_file_pins_the_served_version(tmp_path: Path):
    save_model(tmp_path, "standard_ranker", "v1")
    save_model(tmp_path, "standard_ranker", "v2")
    (tmp_path / "standard_ranker" / "ACTIVE").write_text("v1\n", encoding="utf-8")

    registry = ModelRegistry(tmp_path)
    registry.load_all()

    assert registry.get("standard_ranker").version == "v1"


def test_broken_model_is_reported_without_blocking_others(tmp_path: Path):
    save_model(tmp_path, "group_classifier", "v1")
    (tmp_path / "standard_ranker" / "v1").mkdir(parents=True)
    (tmp_path / "standard_ranker" / "v1" / "model.joblib").write_bytes(b"not a pickle")

    registry = ModelRegistry(tmp_path)
    registry.load_all()

    assert registry.get("group_classifier").version == "v1"
    assert "standard_ranker" in registry.errors()
    with pytest.raises(ModelNotLoadedError):
        registry.get("standard_ranker")


def test_missing_directory_loads_nothing(tmp_path: Path):
    registry = ModelRegistry(tmp_path / "does-not-exist")
    registry.load_all()

    assert registry.loaded() == []
