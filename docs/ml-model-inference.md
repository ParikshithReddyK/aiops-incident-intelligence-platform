# Machine Learning Model Evaluation and Inference

## Overview

The platform implements an end-to-end Isolation Forest
machine learning lifecycle, including training, validation,
held-out evaluation, persistence and REST inference.

## Evaluation

The final model is evaluated on 400 held-out synthetic
observations containing 320 normal and 80 anomalous samples.

The evaluation threshold is determined exclusively from
the validation dataset.

Evaluation metrics include:

- Accuracy
- Precision
- Recall
- F1-score
- ROC-AUC
- Average precision
- Confusion matrix

The actual evaluation results are recorded in the generated
model metadata.

## Model Artifacts

Each published model contains:

- estimator.joblib
- metadata.json

The metadata records model configuration, dependency
versions, feature ordering, decision threshold, dataset
manifest checksum and evaluation results.

Generated artifacts are excluded from version control.

The publishing operation refuses to overwrite an
existing model directory.

## Security

Model files are loaded only from trusted local directories.

Artifact checksums are verified before deserialization.

Checksums detect corruption but do not provide cryptographic
authentication against a malicious artifact publisher.

Joblib artifacts must never be accepted from untrusted
sources or uploaded through public inference endpoints.

Runtime dependencies must match the published model
environment.

## Generate and Publish a Model

From the ml-service directory:

    python -m pip install -r requirements-ml.txt
    python -m app.synthetic_dataset --seed 42
    python -m app.publish_model --seed 42 --trees 200

## Start the Intelligence Service

    python -m uvicorn app.main:app --host 127.0.0.1 --port 8000

## Model Configuration

AIOPS_MODEL_DIR optionally identifies a trusted model
artifact directory.

The default directory is:

    ml-service/models/isolation_forest

The model is loaded lazily and cached for predictions.
Restart the service when intentionally deploying a
different model artifact at the same path.

## REST Endpoints

GET /api/v1/ml/model

Returns model metadata and held-out evaluation metrics.

POST /api/v1/ml/predict

Accepts the existing FeatureVector schema and returns
the anomaly score, threshold, classification and model
version.

The endpoint validates feature consistency and requires
a five-minute window containing 10 to 5000 logs.

## Failure Handling

Invalid feature vectors return HTTP 422.

Missing, incompatible or corrupted model artifacts
return HTTP 503.

Existing statistical detection endpoints remain
available independently of the trained ML model.

## Limitations

Anomaly scores indicate relative abnormality and are
not calibrated probabilities.

Synthetic evaluation metrics do not establish
production performance.

The trained model is currently exposed through FastAPI.
Integration into the Java incident generation pipeline
will be implemented separately.

## Future Improvements

- Service-specific anomaly models
- Real-world workload evaluation
- Concept drift monitoring
- Model comparison and retraining
- Java-based automated ML inference orchestration
