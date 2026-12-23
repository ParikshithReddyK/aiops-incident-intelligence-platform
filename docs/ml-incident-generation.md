# Automated ML Incident Generation

## Overview

The Java backend converts explainable statistical anomaly
assessments into persistent incidents.

The detector uses historical log feature windows processed
by the independent Python intelligence service.

## Incident Identity

ML incidents use the rule code:

    ML_STATISTICAL_ANOMALY

The existing database uniqueness constraint prevents
duplicate incidents for the same service, rule code,
window start and window end.

Incident insertion and evidence insertion occur in one
atomic PostgreSQL statement.

## Severity Classification

- MEDIUM: Warning rate or log volume anomaly.
- HIGH: Error rate anomaly.
- CRITICAL: Error rate anomaly with at least 50 percent
  errors and at least 10 error events.

These are initial engineering heuristics rather than
validated business impact classifications.

For ML incidents, event_count represents the total
number of logs in the current observation window.

## Evidence Persistence

The ml_anomaly_evidence table stores:

- The associated incident ID
- Detector version identifier
- Statistical anomaly assessment
- Evidence recording timestamp

Evidence is stored as JSONB and contains derived
numerical features and metric assessments.

It does not contain the original raw log messages
or the complete historical baseline dataset.

## Evidence API

    GET /api/v1/incidents/{incidentId}/anomaly-evidence

Returns HTTP 200 with the associated evidence.

Returns HTTP 404 if no evidence exists.

## Incident Lifecycle

ML incidents are created in OPEN status.

The existing acknowledgement and resolution operations
are supported without modification.

The ML evidence records detection provenance.

The existing incident_history table remains responsible
for auditing status transitions.

## Scheduled Detection

Scheduling is disabled by default.

Enable through Spring Boot configuration:

    aiops.ml.analysis.scheduling-enabled=true

Default scheduler timing:

    aiops.ml.analysis.initial-delay-ms=5000
    aiops.ml.analysis.fixed-delay-ms=30000

Successful observation windows are not repeated within
the same running scheduler instance.

Failed runs may be retried until the next observation
window becomes available.

Database-level uniqueness protects against duplicate
insertion from repeated or concurrent processing.

## Live Integration Tests

Start the Python intelligence service on port 8000.

Run the opt-in integration test:

    AIOPS_ML_LIVE_TEST=true ./gradlew test \
      --tests "*MlLivePipelineIntegrationTest" \
      --rerun-tasks

The test verifies:

- Historical log collection from PostgreSQL
- Java-to-Python HTTP communication
- Statistical anomaly detection
- Incident and evidence persistence
- Duplicate prevention

## Limitations

The current scheduler does not provide durable progress
checkpoints, distributed scheduling locks, historical
backfill, or late-event reconciliation.

Service discovery is bounded and currently does not
rotate services beyond its configured limit.

Detection accuracy and severity thresholds require
evaluation with representative workloads.

The platform does not yet implement service-to-service
authentication or trained machine learning inference.
