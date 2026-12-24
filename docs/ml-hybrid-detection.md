# Hybrid Anomaly Detection Engine

## Overview

The backend supports combining historical statistical
anomaly detection and trained Isolation Forest predictions.

## Detection Modes

STATISTICAL_ONLY

The default mode. Existing statistical analysis behavior
is preserved without trained-model inference.

SHADOW

The trained model evaluates eligible current observations.
Its predictions are observational and do not influence
the final anomaly decision.

HYBRID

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

## Failure Isolation

In shadow and hybrid modes, current features are extracted
before historical analysis.

Missing historical data or statistical detector failure
does not prevent an eligible trained-model prediction.

Model inference failures do not suppress positive
statistical assessments.

An unavailable detector is never treated as a normal
assessment.

The current feature extraction operation and database
collection are shared prerequisites for both detectors.

Collection limits remain enforced.

## Backward Compatibility

The default statistical-only mode preserves the existing
analysis flow and HTTP call ordering.

The original statistical result remains available in
ServiceResult alongside the optional hybrid assessment.

## Persistence

This implementation produces hybrid assessment decisions.

Existing incident persistence remains statistical-only
until the hybrid persistence integration is implemented.

## Model Limitations

The current Isolation Forest model was evaluated using
synthetic observations.

Its predictions are not guaranteed incident indicators.

Shadow mode is recommended when evaluating the model
against previously unseen operational workloads.
