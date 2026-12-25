# Live Hybrid ML Pipeline Verification

## Overview

The platform provides opt-in live integration verification
of the Spring Boot backend, Python intelligence service,
trained Isolation Forest model, and PostgreSQL persistence.

Unlike mocked ML integration tests, these tests execute
actual HTTP requests against a running FastAPI service.

## Architecture

The verification exercises the following pipeline:

1. Synthetic application log generation
2. PostgreSQL log persistence
3. Historical log collection
4. Python feature extraction
5. Statistical anomaly detection
6. Isolation Forest inference
7. Hybrid anomaly decision
8. Transactional incident generation
9. Persistent anomaly evidence
10. Evidence REST API retrieval

## Scenarios

### Statistical-only detection

The original live integration test verifies an anomaly using
historical statistical baselines.

### Combined statistical and model detection

Five historical five-minute windows contain 67 logs each,
including one error per window.

The current window contains:

- 67 total logs
- 30 error logs
- 37 informational logs
- Nine distinct message templates
- Approximately 44.78 percent error rate

The expected hybrid decision is ANOMALY_DETECTED with
trigger BOTH.

Both statistical evidence and trained-model evidence must
be persisted and accessible through their respective APIs.

### Model-only detection

The current observation contains the same synthetic error
spike, but historical observations are unavailable.

The model can independently generate an incident.

The expected trigger is MODEL.

No artificial statistical evidence is created. The legacy
statistical evidence endpoint returns HTTP 404 for this
model-only incident.

## Duplicate Protection

Each hybrid scenario runs detection twice against the
same completed observation window.

The first execution must create one incident.

The second execution must report a duplicate without
creating another incident or overwriting the original
persisted evidence.

## Test Isolation

The integration tests use PostgreSQL Testcontainers.

Synthetic services receive unique identifiers.

Scheduling is disabled during verification, and detection
is explicitly invoked with a fixed observation time.

Test data is removed after each scenario.

The development PostgreSQL database is not used by these
integration tests.

## Prerequisites

- Java 21
- Docker running
- Python intelligence service dependencies installed
- Trusted local Isolation Forest model artifacts

## Preparing the Model

If a published model is not already available:

    cd ml-service
    source .venv/bin/activate
    python -m pip install -r requirements-ml.txt
    python -m app.synthetic_dataset --seed 42
    python -m app.publish_model --seed 42 --trees 200

Model publication intentionally refuses to overwrite an
existing artifact directory.

## Starting the Intelligence Service

From the ml-service directory:

    source .venv/bin/activate
    python -m uvicorn app.main:app --host 127.0.0.1 --port 8000

Keep this process running during verification.

## Running Verification

From the repository root:

    ./scripts/verify-live-hybrid.sh

The script checks Docker, service health, model availability,
feature compatibility and test execution results.

The three expected live tests must execute without skipped
tests, failures or errors.

## Configuration

AIOPS_ML_URL optionally specifies the intelligence service
base URL.

The default is:

    http://127.0.0.1:8000

The live tests require:

    AIOPS_ML_LIVE_TEST=true

The verification script sets this environment variable.

Normal Gradle regression tests do not require a running
Python intelligence service.

## Limitations

The model is trained and evaluated on synthetic data.

Live verification establishes functional integration for
the tested reference scenarios. It does not establish
real-world detection accuracy.

Model classifications may change after retraining or
changes to the feature extraction implementation.

These tests invoke detection directly and do not verify
wall-clock scheduler timing.

Isolation Forest anomaly scores are not calibrated
probabilities of an incident or its root cause.
