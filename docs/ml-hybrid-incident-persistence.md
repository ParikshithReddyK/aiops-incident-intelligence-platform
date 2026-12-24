# Persistent Hybrid Anomaly Incident Generation

## Overview

Hybrid anomaly assessments can generate persistent incidents
using statistical evidence, trained Isolation Forest evidence,
or both.

## Database Migration

V6 introduces the ml_hybrid_anomaly_evidence table.

The original ml_anomaly_evidence table remains unchanged.

Both evidence tables reference the incidents table with
cascading deletion.

## Detection Modes

STATISTICAL_ONLY remains the default.

SHADOW records trained-model predictions as observational
evidence when a statistical incident is generated.

HYBRID allows either detector to trigger an incident.

## Evidence

Hybrid incident evidence includes:

- Detection mode
- Observation feature vector
- Statistical detector status
- Statistical assessment, when available
- Statistical HTTP failure status, when applicable
- Trained-model prediction, when available
- Model version
- Feature schema version
- Anomaly score
- Decision threshold
- Final decision and trigger

Non-anomalous shadow observations are not persisted as
incident evidence.

## Transactional Persistence

Incident creation and hybrid evidence insertion are atomic.

When statistical detection independently identifies an
anomaly, the original statistical evidence is also inserted
within the same transaction.

The existing ML_STATISTICAL_ANOMALY rule code is retained
as a canonical ML incident family identifier.

The database unique constraint prevents duplicate incidents
for the same service, rule and observation window.

Existing incidents are not overwritten or retroactively
enriched when a subsequent assessment is deduplicated.

## Severity

Model-only incidents receive MEDIUM severity.

Statistical anomalies retain the existing severity policy.

A machine learning anomaly score is not a calibrated
probability or a measure of business impact.

## API

GET /api/v1/incidents/{incidentId}/anomaly-evidence

Returns the existing positive statistical evidence.

GET /api/v1/incidents/{incidentId}/hybrid-evidence

Returns persisted hybrid evidence.

The statistical evidence endpoint returns 404 when an
incident has no positive statistical assessment.

## Failure Handling

A positive statistical assessment remains actionable if
model inference fails.

In hybrid mode, a positive model prediction can generate
an incident without a positive statistical assessment.

Inconclusive results do not generate incidents.

## Testing

PostgreSQL Testcontainers integration tests verify incident
creation, evidence retrieval, shadow behavior, duplicate
prevention, database constraints and detection orchestration.

The persistence tests use mocked Python predictions.

## Configuration

Default:

    AIOPS_ML_HYBRID_MODE=STATISTICAL_ONLY

Observational predictions:

    AIOPS_ML_HYBRID_MODE=SHADOW

Opt-in trained-model incident generation:

    AIOPS_ML_HYBRID_MODE=HYBRID

The Python service must have a compatible trusted trained
model available for successful model inference.

## Limitations

The initial Isolation Forest model was evaluated using
synthetic data. Shadow-mode evaluation on representative
real-world workloads is recommended before enabling
hybrid incident generation in production.
