# Evidence-Based Root Cause Analysis

## Overview

The root cause analysis engine produces ranked hypotheses
for application incidents using recognized failure
indicators in operational logs.

The implementation is deterministic and explainable.

It does not require an external language model.

## Supported Categories

- Database connectivity
- Resource exhaustion
- Authentication and authorization
- Network connectivity
- Dependency timeout
- Application execution failure

## Architecture

1. Retrieve the reference incident.
2. Retrieve nearby incidents through the correlation service.
3. Collect bounded ERROR and WARN logs.
4. Classify recognized failure indicators.
5. Group supporting evidence by service and cause.
6. Calculate evidence scores.
7. Rank candidates.
8. Return hypotheses, evidence and investigation steps.

## Analysis Scope

The integrated API analyzes logs from the reference
incident service within its original observation window.

The window uses inclusive start and exclusive end semantics.

Only ERROR and WARN records are collected.

Related incidents are included as contextual information.

The current correlation implementation supports
same-service temporal proximity, not established
cross-service dependency relationships.

The ranking engine supports explicitly related services,
but the REST integration does not infer dependencies
without a trusted source of dependency information.

## Signal Classification

Log messages are normalized using locale-independent
lowercase conversion.

Recognized indicators are evaluated using an ordered rule
list.

Specific indicators take precedence over generic
indicators.

Each log contributes to at most one candidate.

Unrecognized errors are counted as unmatched observations
without manufacturing root cause hypotheses.

## Candidate Grouping

Supporting signals are grouped by:

- Root cause category
- Service name

Failures occurring in different explicitly related
services remain separate candidates when such input is
provided to the ranking engine.

## Scoring

Each candidate receives a bounded heuristic score.

Maximum contributions:

- Supporting log count: 40 points
- Signal specificity: 30 points
- Relative log severity: 20 points
- Incident service relevance: 10 points

Supporting log count contributes eight points per
recognized log, capped at 40 points.

Severity contribution:

    (20 * errorCount + 10 * warningCount) / supportingCount

The severity contribution is rounded to the nearest integer.

| Category | Specificity points |
|----------|-------------------:|
| Database connectivity | 30 |
| Resource exhaustion | 30 |
| Authentication and authorization | 30 |
| Network connectivity | 25 |
| Dependency timeout | 15 |
| Application failure | 10 |

Candidates associated with the incident service receive
ten relevance points.

The maximum possible score is 100.

The weights are engineering heuristics, not parameters
learned from labeled root cause data.

## Ranking

Candidates are ordered by:

1. Descending evidence score
2. Service name
3. Category name

This ordering provides deterministic tie resolution.

## Evidence

Each candidate includes:

- Supporting log count
- Error and warning counts
- First and last observed timestamps
- Up to five chronological supporting log references
- Recognized failure indicators
- Recommended investigation steps

Raw log messages are not included in candidate evidence.

## REST API

    GET /api/v1/incidents/{incidentId}/root-cause-analysis

Example:

    curl -fsS \
      "http://localhost:8080/api/v1/incidents/INCIDENT_ID/root-cause-analysis" \
      | python3 -m json.tool

Replace INCIDENT_ID with an existing incident UUID.

The response contains:

- Incident identifier and service name
- Observation window
- Analysis scope
- Log collection status
- Collected log count
- Maximum permitted log count
- Incident correlation context
- Root cause analysis result

### Successful Analysis

HTTP 200 with logCollectionStatus COMPLETE.

The analysis status is either CANDIDATES_FOUND or
INSUFFICIENT_EVIDENCE.

### Log Collection Limit Exceeded

HTTP 200 with logCollectionStatus LIMIT_EXCEEDED.

The analysis field is null because ranking incomplete
evidence could produce misleading hypotheses.

The database query collects at most 5001 records.

A collected count of 5001 indicates at least 5001
relevant observations, not an exact count of all
matching observations.

### Unknown Incident

HTTP 404 using the existing incident-not-found error
handling contract.

### Invalid Incident Identifier

HTTP 400 using the existing request validation contract.

## Limits

- Maximum input log observations: 5000
- Maximum related services supported by the engine: 20
- Maximum returned candidates: 10
- Maximum evidence references per candidate: 5
- Correlation context page size: 20
- Correlation temporal gap: 10 minutes

Duplicate log identifiers are rejected.

The analysis reports the total number of candidates
before the returned candidate limit is applied.

## Transactional Behavior

Root cause analysis is executed through a read-only
Spring transaction.

The API does not change incident status, create incidents,
execute remediation or persist additional analysis records.

Results are computed using the logs available at request
time and may change when late-arriving logs are ingested.

## Verification

Run the RCA engine unit tests:

    cd backend
    ./gradlew test \
      --tests "com.aiops.incidentplatform.incidents.rca.RootCauseRankingEngineTest"

Run the PostgreSQL integration tests:

    ./gradlew test \
      --tests "com.aiops.incidentplatform.incidents.integration.RootCauseAnalysisIntegrationTest"

Integration tests require Docker for PostgreSQL Testcontainers.

The tests do not require the Python intelligence service.

## Limitations

The score does not represent a calibrated probability or
statistical confidence.

Temporal association and recurring log messages do not
establish causation.

Keyword matching may produce false positives, miss
unfamiliar error messages, or misclassify ambiguous logs.

Repeated messages may reflect the same underlying failure.

The API does not perform cross-service dependency tracing.

Recommended investigation steps are advisory and do not
automatically execute remediation.

Isolation Forest predictions identify unusual behavior,
but anomaly scores do not establish the underlying cause.

Final root cause confirmation requires independent
operational evidence.
