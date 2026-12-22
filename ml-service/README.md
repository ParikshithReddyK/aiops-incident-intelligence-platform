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
- Pydantic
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
| POST | /api/v1/features/extract | Extract numerical log features |
| GET | /docs | Interactive API documentation |
| GET | /openapi.json | OpenAPI specification |

## Log Preprocessing

Log messages are normalized by:

- Converting text to lowercase
- Replacing UUIDs with a placeholder
- Replacing numeric sequences with a placeholder
- Normalizing whitespace

This is heuristic template normalization, not full
semantic parsing or sensitive-data anonymization.

## Feature Extraction

The feature extraction endpoint processes logs for
one service within a bounded time window.

Extracted numerical features include:

- Total log count
- Error count and warning count
- Error rate and warning rate
- Logs per minute
- Unique normalized message template count
- Log severity distribution

Error and warning rates are represented as ratios
between zero and one.

## Request Validation

- Maximum batch size: 5000 events
- Maximum window duration: one hour
- Timezone-aware timestamps
- Inclusive window start and exclusive window end
- All events must belong to the requested service
- Duplicate event IDs are rejected when supplied
- Empty log windows are supported

Successful responses contain derived features rather
than raw log messages. Validation errors do not echo
the submitted log payload.

## Automated Testing

    python -m pytest -v

## Architecture

The Spring Boot backend manages log ingestion, persistent
storage, incident detection, and incident lifecycle operations.

The Python service provides independent analytical capabilities.

Feature extraction is deterministic and stateless.
Backend integration will be implemented in a subsequent phase.

## Implementation Status

- [x] FastAPI application foundation
- [x] Health endpoint
- [x] Automated API tests
- [x] Log preprocessing
- [x] Feature extraction
- [ ] Statistical anomaly detection
- [ ] Machine learning inference
- [ ] Spring Boot integration
- [ ] Containerization
