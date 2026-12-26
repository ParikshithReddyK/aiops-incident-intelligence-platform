# AIOps Operational Metrics

## Overview

The platform instruments log ingestion, rule-based
incident detection, Python intelligence service
communication, hybrid incident generation and root cause
analysis using Micrometer.

Metrics are accessible through the Prometheus endpoint
when the monitoring profile is active.

## Metric Reference

| Metric | Type | Labels |
|--------|------|--------|
| aiops.logs.ingested | Counter | level |
| aiops.incidents.detected | Counter | none |
| aiops.detection.rules | Counter | outcome |
| aiops.detection.duration | Timer | outcome |
| aiops.ml.requests | Counter | operation, outcome |
| aiops.ml.request.duration | Timer | operation, outcome |
| aiops.ml.inference.duration | Timer | outcome |
| aiops.ml.incidents | Counter | outcome |
| aiops.ml.assessments | Counter | mode, decision, trigger |
| aiops.ml.detection.duration | Timer | outcome |
| aiops.ml.collection.limits | Counter | scope |
| aiops.rca.requests | Counter | outcome |
| aiops.rca.duration | Timer | outcome |

The Prometheus registry converts Micrometer metric names
to Prometheus-compatible names.

Counters generally receive a _total suffix.

Timers publish execution counts and cumulative durations
in seconds.

## Transactional Semantics

The successful log ingestion counter is updated after
transaction commit.

Rolled-back ingestion operations do not increment the
counter.

Rule-based incident counters are updated using the number
of new committed incidents returned by rule execution.

Duplicate detections do not increase the created
incident count.

## Machine Learning Request Metrics

Supported operations:

- health
- feature_extraction
- statistical_detection
- model_information
- model_prediction

Supported request outcomes:

- success
- http_error
- unavailable
- protocol_error
- failed

Model prediction durations include HTTP communication,
response decoding and response validation.

An invalid prediction response is recorded as a protocol
failure, even when its HTTP status is 200.

## ML Incident Outcomes

The aiops.ml.incidents counter records service evaluation
outcomes:

- created
- duplicate
- not_flagged
- skipped
- limited
- failed

Only the created outcome represents newly generated
incidents.

Hybrid assessment metrics distinguish mode, decision
and trigger. Assessments are recorded before persistence
and are not equivalent to created incident counts.

## Root Cause Analysis

Supported RCA outcomes:

- candidates_found
- insufficient_evidence
- limit_exceeded
- not_found
- failed

The timer measures service-level execution time.

It does not represent independently verified root cause
accuracy.

## Metric Cardinality

Labels are restricted to bounded operational categories.

Incident identifiers, log identifiers, raw messages,
exception messages and arbitrary service names are not
included as custom metric labels.

## PromQL Examples

Successful log ingestion rate:

    sum(rate(aiops_logs_ingested_total[5m]))

Rule-based incident creation rate:

    sum(rate(aiops_incidents_detected_total[5m]))

ML request outcomes:

    sum by (operation, outcome) (
      rate(aiops_ml_requests_total[5m])
    )

Average successful model inference duration:

    sum(rate(aiops_ml_inference_duration_seconds_sum{outcome="success"}[5m]))
    /
    sum(rate(aiops_ml_inference_duration_seconds_count{outcome="success"}[5m]))

ML incident creation rate:

    sum(rate(aiops_ml_incidents_total{outcome="created"}[5m]))

RCA requests by outcome:

    sum by (outcome) (
      rate(aiops_rca_requests_total[5m])
    )

## Verification

Run the operational integration tests:

    cd backend

    ./gradlew test \
      --tests "com.aiops.incidentplatform.integration.AiopsOperationalMetricsIntegrationTest"

Run the ML client metric tests:

    ./gradlew test \
      --tests "com.aiops.incidentplatform.ml.client.MlServiceMetricsTest"

## Limitations

Metrics are maintained in the running application process.

Prometheus must scrape the application to retain
historical samples.

Counters may reset when the application restarts.

Metrics are registered lazily when the corresponding
operations occur.

The absence of a metric before its first operation does
not necessarily indicate an instrumentation failure.

After-commit metric recording is best-effort telemetry,
not an exactly-once durable audit mechanism.

A process failure immediately after a database commit
could prevent its corresponding metric update.

Historical monitoring and alerting will be provided
through Prometheus and Grafana.
