# Isolation Forest Model Training

## Overview

The AIOps Incident Intelligence Platform implements an
Isolation Forest model to identify abnormal operational
log behavior.

This model complements the existing rule-based and
statistical incident detection mechanisms.

## Model Configuration

- Algorithm: Isolation Forest
- Model version: 1.0
- Feature schema version: 1.0
- Number of estimators: 200
- Random seed: 42
- Bootstrap sampling: Disabled
- Maximum samples: Automatic

## Input Features

1. Error rate
2. Warning rate
3. Logs per minute
4. Unique message-template ratio

The model uses the shared five-minute feature contract.

## Training Strategy

The model is fitted exclusively on 2000 normal
synthetic observations.

The validation dataset contains 240 normal and
60 anomalous observations.

Validation labels are used for threshold calibration,
not for fitting the Isolation Forest estimator.

## Anomaly Scoring

The scoring direction is reversed from the underlying
scikit-learn score_samples function.

Higher scores indicate greater abnormality.

These scores are not calibrated anomaly probabilities.

## Threshold Calibration

Candidate thresholds are evaluated against the
validation dataset.

The threshold that maximizes the validation F1-score
is selected.

When F1-scores are tied, the higher threshold is preferred.

The model classifies scores greater than or equal to
the selected threshold as anomalies.

## Dataset Integrity

The training pipeline verifies:

- Dataset version
- Feature schema version
- Feature ordering
- Window duration
- CSV headers
- SHA-256 checksums
- Feature value ranges
- Label validity
- Sample counts

## Reproducibility

A fixed random seed is used for deterministic model
training within a compatible numerical environment.

## Train the Model

From the ml-service directory:

    python -m app.train_model --seed 42 --trees 200

The training command prints validation calibration metrics
and model configuration.

## Test Data Isolation

The training pipeline does not read the held-out test dataset.

The test dataset is reserved for final model evaluation.

## Limitations

The initial model learns from synthetic pooled service
observations.

Validation metrics are not independent final test metrics.

Production performance requires evaluation using
representative real-world operational data.

## Next Steps

- Evaluate the model on held-out test data
- Persist trained model artifacts securely
- Record model evaluation metadata
- Implement FastAPI inference endpoints
