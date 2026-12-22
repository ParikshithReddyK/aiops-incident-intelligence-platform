from fastapi.testclient import TestClient

from app.main import app

client = TestClient(app)


def test_health_endpoint_returns_success():
    response = client.get("/health")

    assert response.status_code == 200


def test_health_endpoint_returns_service_details():
    response = client.get("/health")

    assert response.json() == {
        "status": "UP",
        "service": "aiops-ml-service",
        "version": "0.1.0",
    }


def test_openapi_schema_contains_health_endpoint():
    response = client.get("/openapi.json")

    assert response.status_code == 200

    schema = response.json()

    assert schema["info"]["title"] == (
        "AIOps Machine Learning Service"
    )
    assert "/health" in schema["paths"]
    assert "get" in schema["paths"]["/health"]


def test_unknown_endpoint_returns_not_found():
    response = client.get("/unknown-endpoint")

    assert response.status_code == 404
