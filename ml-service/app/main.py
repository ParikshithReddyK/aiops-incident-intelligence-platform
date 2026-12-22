from fastapi import FastAPI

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
