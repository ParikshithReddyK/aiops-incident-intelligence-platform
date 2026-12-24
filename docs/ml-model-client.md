# Java Machine Learning Model Client

## Overview

The Spring Boot backend integrates trained Isolation Forest
models through the existing Python intelligence HTTP client.

The existing statistical anomaly detection API remains
available without modification.

## Endpoints

GET /api/v1/ml/model

Retrieves model configuration, feature schema, calibrated
threshold and held-out evaluation metrics.

POST /api/v1/ml/predict

Submits an existing feature vector and receives an anomaly
score, model version and classification.

## Typed Contracts

MlModelApi defines:

- ModelInformationResponse
- PredictionResponse
- EvaluationMetrics

The existing MlApi.FeatureVector is reused for prediction
requests.

## Response Validation

Prediction responses are validated for:

- Supported model algorithm
- Compatible feature schema
- Valid anomaly scores and thresholds
- Score and classification consistency
- Matching service name
- Matching observation window
- Matching numerical features

Model information responses are validated for feature
ordering and evaluation sample-count consistency.

## Failure Handling

The existing MlServiceException contract is reused:

- HTTP_ERROR for unsuccessful HTTP responses
- UNAVAILABLE for network and connection failures
- PROTOCOL_ERROR for malformed or inconsistent responses

No raw remote error response is exposed through exception
messages.

## Initial Model Evaluation

The model was fitted on 2000 normal synthetic observations
and calibrated on 300 validation observations.

Held-out test dataset: 400 synthetic observations.

| Metric | Result |
|--------|-------:|
| Accuracy | 94.50% |
| Precision | 85.37% |
| Recall | 87.50% |
| F1-score | 86.42% |
| ROC-AUC | 98.43% |
| Average precision | 92.56% |

Confusion matrix:

- True positives: 70
- True negatives: 308
- False positives: 12
- False negatives: 10

Calibrated threshold: 0.5475516268099264.

These results are obtained from synthetic data and do not
establish production accuracy.

## Next Steps

- Configurable hybrid anomaly assessment
- Shadow-mode predictions
- Independent detector failure isolation
- Persistent trained-model anomaly evidence
- End-to-end incident generation tests
