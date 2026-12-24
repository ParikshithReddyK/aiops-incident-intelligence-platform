import json
import shutil

import numpy as np
import pytest

from datetime import datetime, timezone, timedelta

from fastapi.testclient import TestClient

from app.main import app

from app.ml_features import feature_values

from app.model_artifacts import load_model_bundle

from app.publish_model import publish_model

from app.schemas import FeatureVector, LogLevel

from app.synthetic_dataset import write_dataset

from app.train_model import (
    load_dataset_split,
    train_from_dataset,
)


@pytest.fixture(scope="module")
def published_bundle(tmp_path_factory):

    directory = tmp_path_factory.mktemp(
        "published_model"
    )

    data_dir = directory / "dataset"
    model_dir = directory / "model"

    write_dataset(
        output_dir=data_dir,
        seed=42,
    )

    metadata = publish_model(
        data_dir=data_dir,
        output_dir=model_dir,
        seed=42,
        n_estimators=40,
    )

    return data_dir, model_dir, metadata


@pytest.fixture
def normal_vector():

    start = datetime(
        2026, 1, 1,
        tzinfo=timezone.utc,
    )

    return FeatureVector(
        service_name="payment-service",
        window_start=start,
        window_end=start + timedelta(minutes=5),
        duration_seconds=300,
        total_logs=100,
        error_count=1,
        warning_count=4,
        error_rate=0.01,
        warning_rate=0.04,
        logs_per_minute=20,
        unique_message_templates=8,
        severity_counts={
            LogLevel.TRACE: 0,
            LogLevel.DEBUG: 5,
            LogLevel.INFO: 90,
            LogLevel.WARN: 4,
            LogLevel.ERROR: 1,
        },
    )


@pytest.fixture
def client(
    published_bundle,
    monkeypatch,
):

    _, model_dir, _ = published_bundle

    monkeypatch.setenv(
        "AIOPS_MODEL_DIR",
        str(model_dir),
    )

    with TestClient(app) as test_client:
        yield test_client


def test_held_out_test_evaluation(
    published_bundle,
):

    _, _, metadata = published_bundle

    metrics = metadata["test_metrics"]

    assert metadata["training_rows"] == 2000
    assert metadata["validation_rows"] == 300
    assert metadata["test_rows"] == 400

    assert metrics["rows"] == 400

    assert (
        metrics["true_positives"]
        + metrics["false_negatives"]
    ) == 80

    assert (
        metrics["true_negatives"]
        + metrics["false_positives"]
    ) == 320

    for metric in (
        "accuracy",
        "precision",
        "recall",
        "f1_score",
        "roc_auc",
        "average_precision",
    ):
        assert 0 <= metrics[metric] <= 1

    assert metrics["threshold"] == (
        metadata["threshold"]
    )


def test_model_persistence_roundtrip(
    published_bundle,
):

    data_dir, model_dir, _ = published_bundle

    original = train_from_dataset(
        data_dir,
        seed=42,
        n_estimators=40,
    )

    loaded = load_model_bundle(model_dir)

    validation = load_dataset_split(
        data_dir,
        "validation",
    )

    np.testing.assert_allclose(
        original.model.score(validation.features),
        loaded.model.score(validation.features),
        rtol=0,
        atol=1e-12,
    )

    np.testing.assert_array_equal(
        original.model.predict(validation.features),
        loaded.model.predict(validation.features),
    )

    assert original.model.threshold == (
        loaded.model.threshold
    )


def test_corrupted_model_artifact_is_rejected(
    published_bundle,
    tmp_path,
):

    _, model_dir, _ = published_bundle

    shutil.copytree(
        model_dir,
        tmp_path,
        dirs_exist_ok=True,
    )

    with (
        tmp_path / "estimator.joblib"
    ).open("ab") as handle:

        handle.write(b"corrupted")

    with pytest.raises(
        ValueError,
        match="checksum mismatch",
    ):
        load_model_bundle(tmp_path)


def test_incompatible_runtime_is_rejected(
    published_bundle,
    tmp_path,
):

    _, model_dir, _ = published_bundle

    shutil.copytree(
        model_dir,
        tmp_path,
        dirs_exist_ok=True,
    )

    path = tmp_path / "metadata.json"

    metadata = json.loads(
        path.read_text(encoding="utf-8")
    )

    metadata["environment"]["scikit-learn"] = "0.0.0"

    path.write_text(
        json.dumps(metadata),
        encoding="utf-8",
    )

    with pytest.raises(
        ValueError,
        match="runtime environment",
    ):
        load_model_bundle(tmp_path)


def test_incompatible_feature_order_is_rejected(
    published_bundle,
    tmp_path,
):

    _, model_dir, _ = published_bundle

    shutil.copytree(
        model_dir,
        tmp_path,
        dirs_exist_ok=True,
    )

    path = tmp_path / "metadata.json"

    metadata = json.loads(
        path.read_text(encoding="utf-8")
    )

    metadata["feature_names"].reverse()

    path.write_text(
        json.dumps(metadata),
        encoding="utf-8",
    )

    with pytest.raises(
        ValueError,
        match="feature ordering",
    ):
        load_model_bundle(tmp_path)


def test_existing_model_is_not_overwritten(
    published_bundle,
):

    data_dir, model_dir, _ = published_bundle

    with pytest.raises(
        FileExistsError,
        match="already exists",
    ):
        publish_model(
            data_dir,
            model_dir,
        )


def test_model_information_endpoint(client):

    response = client.get(
        "/api/v1/ml/model"
    )

    assert response.status_code == 200

    payload = response.json()

    assert payload["algorithm"] == "IsolationForest"

    assert payload["modelVersion"] == "1.0"
    assert payload["featureSchemaVersion"] == "1.0"

    assert payload["trainingRows"] == 2000
    assert payload["validationRows"] == 300
    assert payload["testRows"] == 400


def test_prediction_matches_loaded_model(
    client,
    normal_vector,
    published_bundle,
):

    response = client.post(
        "/api/v1/ml/predict",
        json=normal_vector.model_dump(
            mode="json",
            by_alias=True,
        ),
    )

    assert response.status_code == 200

    payload = response.json()

    _, model_dir, _ = published_bundle

    bundle = load_model_bundle(model_dir)

    matrix = np.asarray([
        feature_values(normal_vector)
    ])

    expected_score = float(
        bundle.model.score(matrix)[0]
    )

    assert payload["serviceName"] == (
        "payment-service"
    )

    assert payload["anomalyScore"] == pytest.approx(
        expected_score
    )

    assert payload["threshold"] == (
        bundle.model.threshold
    )

    assert payload["isAnomaly"] == bool(
        expected_score >= bundle.model.threshold
    )

    assert len(payload["features"]) == 4


def test_rejects_inconsistent_feature_vector(
    client,
    normal_vector,
):

    invalid = normal_vector.model_copy(
        update={"error_rate": 0.99}
    )

    response = client.post(
        "/api/v1/ml/predict",
        json=invalid.model_dump(
            mode="json",
            by_alias=True,
        ),
    )

    assert response.status_code == 422


def test_rejects_unsupported_window_duration(
    client,
    normal_vector,
):

    invalid = normal_vector.model_copy(
        update={
            "window_end": (
                normal_vector.window_start
                + timedelta(minutes=1)
            ),
            "duration_seconds": 60,
            "logs_per_minute": 100,
        }
    )

    response = client.post(
        "/api/v1/ml/predict",
        json=invalid.model_dump(
            mode="json",
            by_alias=True,
        ),
    )

    assert response.status_code == 422

    assert "five-minute" in (
        response.json()["detail"]
    )


def test_missing_model_returns_service_unavailable(
    monkeypatch,
    tmp_path,
    normal_vector,
):

    monkeypatch.setenv(
        "AIOPS_MODEL_DIR",
        str(tmp_path / "missing-model"),
    )

    with TestClient(app) as test_client:

        info_response = test_client.get(
            "/api/v1/ml/model"
        )

        predict_response = test_client.post(
            "/api/v1/ml/predict",
            json=normal_vector.model_dump(
                mode="json",
                by_alias=True,
            ),
        )

        health_response = test_client.get(
            "/health"
        )

    assert info_response.status_code == 503
    assert predict_response.status_code == 503

    assert (
        predict_response.json()["detail"]
        == "Machine learning model is unavailable"
    )

    assert health_response.status_code == 200
    assert health_response.json()["status"] == "UP"


def test_corrupted_model_returns_service_unavailable(
    published_bundle,
    monkeypatch,
    tmp_path,
):

    _, model_dir, _ = published_bundle

    corrupted_dir = tmp_path / "corrupted"

    shutil.copytree(
        model_dir,
        corrupted_dir,
    )

    with (
        corrupted_dir / "estimator.joblib"
    ).open("ab") as handle:

        handle.write(b"invalid-model")

    monkeypatch.setenv(
        "AIOPS_MODEL_DIR",
        str(corrupted_dir),
    )

    with TestClient(app) as test_client:

        response = test_client.get(
            "/api/v1/ml/model"
        )

    assert response.status_code == 503

    assert response.json()["detail"] == (
        "Machine learning model is unavailable"
    )
