import json
from pathlib import Path

import joblib
from sklearn.dummy import DummyClassifier


def save_model(model_dir: Path, name: str, version: str) -> None:
    version_dir = model_dir / name / version
    version_dir.mkdir(parents=True)
    estimator = DummyClassifier(strategy="most_frequent").fit([[0], [1]], ["ELECTROTECHNICAL", "ELECTROTECHNICAL"])
    joblib.dump(estimator, version_dir / "model.joblib")
    (version_dir / "metadata.json").write_text(json.dumps({"metrics": {"macro_f1": 0.5}}), encoding="utf-8")


def test_liveness_is_always_up(client_factory):
    response = client_factory().get("/health/live")

    assert response.status_code == 200
    assert response.json() == {"status": "UP"}


def test_ready_without_required_models(client_factory):
    response = client_factory().get("/health/ready")

    assert response.status_code == 200
    assert response.json()["status"] == "UP"
    assert response.json()["models"] == []


def test_not_ready_while_a_required_model_is_missing(client_factory):
    response = client_factory(required_models=["group_classifier"]).get("/health/ready")

    assert response.status_code == 503
    body = response.json()
    assert body["status"] == "DOWN"
    assert body["missingModels"] == ["group_classifier"]


def test_ready_once_required_model_is_on_disk(client_factory, tmp_path):
    save_model(tmp_path, "group_classifier", "v1")

    response = client_factory(required_models=["group_classifier"]).get("/health/ready")

    assert response.status_code == 200
    model = response.json()["models"][0]
    assert model["name"] == "group_classifier"
    assert model["version"] == "v1"
    assert model["metrics"] == {"macro_f1": 0.5}
