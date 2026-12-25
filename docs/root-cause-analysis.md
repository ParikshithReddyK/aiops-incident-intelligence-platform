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

## Analysis Input

The engine accepts:

- Incident identifier
- Incident service name
- Observation window
- Explicitly related services
- Application log observations

The analysis window uses inclusive start and exclusive end
semantics.

Only ERROR and WARN records from the incident service or
explicitly related services are eligible.

## Signal Classification

Log messages are normalized using locale-independent
lowercase conversion.

Recognized indicators are evaluated using an ordered rule
list.

Specific indicators take precedence over generic
indicators. For example, database connection refused
is classified as a database connectivity failure rather
than a generic network connectivity failure.

Each log contributes to at most one candidate.

Unrecognized errors are counted as unmatched observations
without manufacturing root cause hypotheses.

## Candidate Grouping

Supporting signals are grouped by:

- Root cause category
- Service name

Failures occurring in different services remain separate
candidates.

## Scoring

Each candidate receives a bounded heuristic score.

Maximum contributions:

- Supporting log count: 40 points
- Signal specificity: 30 points
- Relative log severity: 20 points
- Incident service relevance: 10 points

Supporting log count contributes eight points per
recognized log, capped at 40 points.

Severity is calculated as:

    (20 * errorCount + 10 * warningCount) / supportingCount

The severity contribution is rounded to the nearest integer.

Specificity depends on the category:

| Category | Points |
|----------|-------:|
| Database connectivity | 30 |
| Resource exhaustion | 30 |
| Authentication and authorization | 30 |
| Network connectivity | 25 |
| Dependency timeout | 15 |
| Application failure | 10 |

Candidates associated with the incident service receive
ten relevance points.

Related-service candidates do not receive these points.

The maximum possible score is 100.

The scoring weights are initial engineering heuristics,
not parameters learned from labeled root cause data.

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

Log identifiers can be used to retrieve the original
records through authorized application interfaces.

## Limits

- Maximum input log observations: 5000
- Maximum related services: 20
- Maximum returned candidates: 10
- Maximum evidence references per candidate: 5

Duplicate log identifiers are rejected.

The result reports the total number of candidates before
the returned candidate limit is applied.

## Insufficient Evidence

When no eligible log matches a known indicator, the engine
returns INSUFFICIENT_EVIDENCE.

Unknown errors are not automatically assigned a root cause.

## Integration

The ranking engine is implemented as an independently
testable Spring component.

Incident context retrieval, correlation integration and
the root cause REST API will be introduced separately.

## Limitations

The score does not represent a calibrated probability or
statistical confidence.

Temporal association and recurring log messages do not
establish causation.

Keyword matching may produce false positives, miss
unfamiliar error messages, or misclassify ambiguous logs.

Repeated messages may reflect the same underlying failure.

Recommended investigation steps are advisory and do not
automatically execute remediation.

The final root cause requires validation by an operator
or other independent evidence.
