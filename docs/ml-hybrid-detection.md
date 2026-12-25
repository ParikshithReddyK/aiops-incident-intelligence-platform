# Hybrid Anomaly Detection Engine

## Overview

The backend supports combining historical statistical
anomaly detection and trained Isolation Forest predictions.

## Detection Modes

### STATISTICAL_ONLY

The default mode. Existing statistical analysis behavior
is preserved without trained-model inference.

### SHADOW

The trained model evaluates eligible current observations.

Its predictions are observational and do not influence
the final anomaly decision.

### HYBRID

An anomaly reported by either detector can produce a
positive hybrid assessment.

## Configuration

Property:

    aiops.ml.hybrid.mode=STATISTICAL_ONLY

Environment variable:

    AIOPS_ML_HYBRID_MODE

Supported values:

- STATISTICAL_ONLY
- SHADOW
- HYBRID

## Eligibility

Trained-model predictions require:

- Five-minute observation windows
- Between 10 and 5000 application logs
- Compatible feature vectors

## Decision Rules

These rules apply to HYBRID mode.

| Statistical | Model | Hybrid decision |
|-------------|-------|-----------------|
| Anomalous | Anomalous | Anomaly: both |
| Anomalous | Normal | Anomaly: statistical |
| Normal | Anomalous | Anomaly: model |
| Normal | Normal | No anomaly |
| Unavailable | Anomalous | Anomaly: model |
| Anomalous | Unavailable | Anomaly: statistical |
| Unavailable | Normal | Inconclusive |
| Normal | Unavailable | Inconclusive |
| Unavailable | Unavailable | Inconclusive |

## Failure Isolation

In shadow and hybrid modes, current features are extracted
before historical analysis.

Missing historical data or statistical detector failure
does not prevent an eligible trained-model prediction.

Model inference failures do not suppress positive
statistical assessments.

An unavailable detector is never treated as a normal
assessment.

Current feature extraction and database collection are
shared prerequisites for both detectors.

Collection limits remain enforced.

## Backward Compatibility

The default statistical-only mode preserves the original
analysis flow and HTTP call ordering.

The original statistical result remains available in
ServiceResult alongside the optional hybrid assessment.

## Persistence

Positive hybrid decisions can generate persistent incidents.

Hybrid anomaly evidence is stored in the
ml_hybrid_anomaly_evidence table introduced by Flyway V6.

Evidence includes:

- Detection mode
- Observation features
- Statistical assessment and detector status
- Model prediction and detector status
- Model version
- Anomaly score and threshold
- Final anomaly decision
- Incident trigger

Statistical evidence is independently preserved when a
positive statistical assessment is available.

Model-only incidents do not fabricate statistical evidence.

Shadow-mode model predictions cannot independently create
incidents. Shadow evidence is persisted for qualifying
statistically triggered incidents.

## Duplicate Protection

Statistical-only and hybrid detection share the existing
anomaly incident identity.

A repeated detection for the same service, rule and
observation window does not create a duplicate incident.

## Evidence Endpoints

    GET /api/v1/incidents/{incidentId}/anomaly-evidence

    GET /api/v1/incidents/{incidentId}/hybrid-evidence

The statistical endpoint is unchanged for compatibility.

The hybrid endpoint exposes persistent hybrid assessments.

## Live Verification

With the Python service running and a trusted trained
model available, execute:

    ./scripts/verify-live-hybrid.sh

See ml-live-hybrid-verification.md for prerequisites,
test scenarios and verification details.

## Model Limitations

The current Isolation Forest model was evaluated using
synthetic observations.

Its predictions are not guaranteed incident indicators.

Shadow mode is recommended when evaluating the model
against previously unseen operational workloads.

A model anomaly does not establish the actual root cause
of an incident.
