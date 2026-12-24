"""REST endpoints for trained anomaly detection models."""

import logging
import os

from functools import lru_cache
from pathlib import Path

from fastapi import APIRouter, HTTPException

from pydantic import AwareDatetime

from app.anomaly_schemas import validate_feature_vector

from app.ml_features import (
    FEATURE_NAMES,
    FEATURE_SCHEMA_VERSION,
    feature_values,
)

from app.schemas import (
    ApiModel,
    FeatureVector,
    ServiceName,
)


logger = logging.getLogger(__name__)

DEFAULT_MODEL_DIR = (
    Path(__file__).resolve().parents[1]
    / "models"
    / "isolation_forest"
)

router = APIRouter(
    prefix="/api/v1/ml",
    tags=["Machine Learning"],
)


class ModelInformationResponse(ApiModel):

    algorithm: str
    model_version: str

    feature_schema_version: str
    feature_names: list[str]

    threshold: float

    training_rows: int
    validation_rows: int
    test_rows: int

    test_metrics: dict[str, int | float]


class ModelPredictionResponse(ApiModel):

    service_name: ServiceName

    window_start: AwareDatetime
    window_end: AwareDatetime

    algorithm: str
    model_version: str
    feature_schema_version: str

    anomaly_score: float
    threshold: float

    is_anomaly: bool

    features: dict[str, float]


@lru_cache(maxsize=1)
def _load_cached_bundle(model_path: str):

    # Lazy import keeps existing statistical endpoints
    # available even when optional ML packages are absent.
    from app.model_artifacts import load_model_bundle

    return load_model_bundle(
        Path(model_path)
    )


def get_model_bundle():

    model_dir = os.environ.get(
        "AIOPS_MODEL_DIR",
        str(DEFAULT_MODEL_DIR),
    )

    try:
        return _load_cached_bundle(
            str(Path(model_dir).resolve())
        )

    except Exception:
        logger.exception(
            "Unable to load the configured ML model"
        )

        raise HTTPException(
            status_code=503,
            detail="Machine learning model is unavailable",
        ) from None


@router.get(
    "/model",
    response_model=ModelInformationResponse,
    summary="Retrieve trained model information",
)
def get_model_information() -> ModelInformationResponse:

    bundle = get_model_bundle()

    metadata = bundle.metadata

    return ModelInformationResponse(
        algorithm=metadata["algorithm"],
        model_version=metadata["model_version"],
        feature_schema_version=(
            metadata["feature_schema_version"]
        ),
        feature_names=metadata["feature_names"],
        threshold=bundle.model.threshold,
        training_rows=metadata["training_rows"],
        validation_rows=metadata["validation_rows"],
        test_rows=metadata["test_rows"],
        test_metrics=metadata["test_metrics"],
    )


@router.post(
    "/predict",
    response_model=ModelPredictionResponse,
    summary="Predict anomalies using Isolation Forest",
)
def predict_anomaly(
    vector: FeatureVector,
) -> ModelPredictionResponse:

    try:
        validate_feature_vector(vector)

        values = feature_values(vector)

    except ValueError as exc:
        raise HTTPException(
            status_code=422,
            detail=str(exc),
        ) from None

    bundle = get_model_bundle()

    import numpy as np

    matrix = np.asarray(
        [values],
        dtype=np.float64,
    )

    score = float(
        bundle.model.score(matrix)[0]
    )

    return ModelPredictionResponse(
        service_name=vector.service_name,
        window_start=vector.window_start,
        window_end=vector.window_end,
        algorithm=bundle.metadata["algorithm"],
        model_version=bundle.metadata["model_version"],
        feature_schema_version=(
            FEATURE_SCHEMA_VERSION
        ),
        anomaly_score=score,
        threshold=bundle.model.threshold,
        is_anomaly=score >= bundle.model.threshold,
        features=dict(
            zip(
                FEATURE_NAMES,
                values,
                strict=True,
            )
        ),
    )
