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
- Python statistics module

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
| POST | /api/v1/anomalies/detect | Detect statistical anomalies |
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

Rates are represented as ratios between zero and one.

## Feature Request Validation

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

## Statistical Anomaly Detection

The anomaly detection endpoint compares a current feature
window against historical feature windows.

Supported metrics:

- Error rate
- Warning rate
- Logs per minute

The detector calculates historical means, sample standard
deviations, absolute deviations, and Z-scores.

### Initial Detection Parameters

| Parameter | Value |
|-----------|-------|
| Z-score threshold | 3.0 |
| Minimum historical windows | 5 |
| Maximum historical windows | 100 |
| Minimum logs for rate analysis | 10 |
| Minimum error rate increase | 0.05 |
| Minimum warning rate increase | 0.05 |
| Minimum logs per minute increase | 1.0 |

### Baseline Validation

- Historical and current windows must belong to one service
- All observation windows must have equal duration
- Historical windows must not overlap
- Historical windows must precede the current window
- Feature counts and rates must be internally consistent

### Special Cases

Constant historical baselines are evaluated using the
minimum meaningful increase because their Z-score is undefined.

Rate metrics with insufficient observations are explicitly
marked as INSUFFICIENT_DATA.

Only upward deviations are currently detected.

### Explainability

Each metric assessment contains its current observation,
historical mean, historical standard deviation, delta,
Z-score, outcome, and explanation.

A missing Z-score represents an undefined or unavailable
statistical score, rather than a score of zero.

## Current Limitations

The statistical detector is an initial heuristic baseline.

It does not yet account for seasonal patterns, long-term
behavior changes, historical anomalies, or trained models.

Detection thresholds require evaluation against realistic
application workloads.

The service does not yet persist anomalies or automatically
create incidents in the Spring Boot backend.

## Automated Testing

    python -m pytest -v

## Architecture

The Spring Boot backend manages log ingestion, persistent
storage, incident detection, and incident lifecycle operations.

The Python service provides independent analytical capabilities.

Feature extraction and anomaly detection are deterministic
and stateless. Backend integration will be implemented
in a subsequent phase.

## Implementation Status

- [x] FastAPI application foundation
- [x] Health endpoint
- [x] Automated API tests
- [x] Log preprocessing
- [x] Feature extraction
- [x] Statistical anomaly detection
- [ ] Machine learning inference
- [ ] Spring Boot integration
- [ ] Containerization
