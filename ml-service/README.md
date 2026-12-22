# AIOps Machine Learning Service

Independent Python service for the analytical and machine
learning capabilities of the AIOps Incident Intelligence
Platform.

## Responsibilities

- Log preprocessing and feature extraction
- Statistical anomaly detection
- Future machine learning model inference
- Future incident intelligence and root cause recommendations

## Technology Stack

- Python 3.14
- FastAPI
- Uvicorn
- Pytest
- HTTPX

## Local Development

Create and activate a virtual environment:

    python3 -m venv .venv
    source .venv/bin/activate

Install development dependencies:

    python -m pip install -r requirements-dev.txt

Start the service:

    python -m uvicorn app.main:app --host 127.0.0.1 --port 8000

## API Endpoints

| Method | Endpoint | Description |
|--------|----------|-------------|
| GET | /health | Service availability |
| GET | /docs | Interactive API documentation |
| GET | /openapi.json | OpenAPI specification |

## Automated Testing

    python -m pytest -v

## Architecture

The Spring Boot backend manages log ingestion, persistent
storage, incident detection, and incident lifecycle operations.

The Python service provides independent analytical capabilities.
Backend integration will be implemented in a subsequent phase.

## Implementation Status

- [x] FastAPI application foundation
- [x] Health endpoint
- [x] Automated API tests
- [ ] Log preprocessing
- [ ] Feature extraction
- [ ] Statistical anomaly detection
- [ ] Machine learning inference
- [ ] Spring Boot integration
- [ ] Containerization
