from fastapi import FastAPI, Request

from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse

from app.anomalies import detect_anomalies

from app.anomaly_schemas import (
    AnomalyDetectionRequest,
    AnomalyDetectionResponse,
)

from app.features import extract_features

from app.model_api import router as model_router

from app.schemas import (
    FeatureExtractionRequest,
    FeatureVector,
)


SERVICE_NAME = "aiops-ml-service"
SERVICE_VERSION = "0.1.0"


app = FastAPI(
    title="AIOps Machine Learning Service",
    description=(
        "Intelligence service for log analytics, "
        "anomaly detection, and incident intelligence."
    ),
    version=SERVICE_VERSION,
)


@app.exception_handler(RequestValidationError)
async def validation_error_handler(
    request: Request,
    exc: RequestValidationError,
) -> JSONResponse:

    """Return validation errors without echoing input payloads."""

    errors = [
        {
            "loc": error["loc"],
            "msg": error["msg"],
            "type": error["type"],
        }
        for error in exc.errors()
    ]

    return JSONResponse(
        status_code=422,
        content={"detail": errors},
    )


@app.get(
    "/health",
    tags=["Health"],
    summary="Check service health",
)
def health_check() -> dict[str, str]:

    """Return the current availability of the service."""

    return {
        "status": "UP",
        "service": SERVICE_NAME,
        "version": SERVICE_VERSION,
    }


@app.post(
    "/api/v1/features/extract",
    response_model=FeatureVector,
    tags=["Feature Extraction"],
    summary="Extract numerical features from application logs",
)
def extract_log_features(
    request: FeatureExtractionRequest,
) -> FeatureVector:

    """Transform a service's log window into numerical features."""

    return extract_features(request)


@app.post(
    "/api/v1/anomalies/detect",
    response_model=AnomalyDetectionResponse,
    tags=["Anomaly Detection"],
    summary="Detect statistical anomalies in service behavior",
)
def detect_log_anomalies(
    request: AnomalyDetectionRequest,
) -> AnomalyDetectionResponse:

    """Compare a current feature window with historical observations."""

    return detect_anomalies(request)


app.include_router(model_router)
