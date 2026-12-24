# Machine Learning Training Dataset

## Overview

A reproducible synthetic dataset for developing and evaluating
machine learning anomaly detection models.

## Simulated Services

- Payment service
- Order service
- Inventory service
- Authentication service

## Feature Contract

Feature schema version: 1.0

1. error_rate
2. warning_rate
3. logs_per_minute
4. unique_template_ratio

Each observation represents a five-minute window containing
between 10 and 5000 logs.

## Anomaly Scenarios

- Error frequency spikes
- Warning frequency spikes
- Log volume spikes
- Abnormal message-template diversity

Label 0 represents normal behavior.
Label 1 represents an injected synthetic anomaly.

## Dataset Distribution

| Dataset | Normal | Anomalous | Total |
|---------|-------:|----------:|------:|
| Training | 2000 | 0 | 2000 |
| Validation | 240 | 60 | 300 |
| Test | 320 | 80 | 400 |
| Total | 2560 | 140 | 2700 |

## Evaluation Strategy

- Train Isolation Forest exclusively on normal samples.
- Calibrate the anomaly threshold using validation data.
- Reserve test data for final model evaluation.
- Use independent random streams and temporal splits.

## Reproducibility

The dataset manifest records:

- Dataset and feature schema versions
- Random seed
- NumPy version
- Feature ordering
- Dataset sizes
- Scenario distributions
- SHA-256 checksums

## Dataset Generation

From the ml-service directory:

    python -m pip install -r requirements-ml.txt
    python -m app.synthetic_dataset --seed 42

Generated datasets are excluded from version control.
Rerunning the generator replaces the generated artifacts.

## Limitations

The dataset contains synthetic aggregated log features,
not measured production workloads.

Synthetic evaluation results do not demonstrate production
accuracy.

## Next Steps

- Isolation Forest model training
- Anomaly threshold calibration
- Model evaluation and persistence
- FastAPI inference endpoint
