# ML Anomaly Detection Orchestration

## Overview

The Java backend coordinates historical log collection,
feature extraction and statistical anomaly detection.

## Processing Workflow

1. Calculate the last completed observation window.
2. Discover services containing current-window log events.
3. Collect historical and current log events.
4. Partition events into equal-duration windows.
5. Extract numerical features through the Python service.
6. Submit historical and current feature vectors.
7. Validate the returned anomaly assessment.
8. Return an independent result for each service.

## Configuration

| Property | Default |
|----------|---------|
| aiops.ml.analysis.window-minutes | 5 |
| aiops.ml.analysis.baseline-windows | 5 |
| aiops.ml.analysis.max-logs-per-window | 5000 |
| aiops.ml.analysis.max-logs-per-analysis | 10000 |
| aiops.ml.analysis.max-services-per-run | 25 |

## Data Consistency

Historical log collection uses a read-only repeatable-read
transaction.

Each service's required log events are collected through a
single bounded query and partitioned into time windows.

Database transactions are not held open during requests
to the Python service.

## Window Semantics

All observation windows are aligned to UTC epoch-based
boundaries.

Window start is inclusive and window end is exclusive.

The currently incomplete observation window is excluded.

Historical windows precede the current observation.

Empty historical windows are represented explicitly.
Services with no historical events across the entire
baseline are skipped.

## Failure Isolation

Service-level outcomes distinguish:

- Successful assessments
- Missing current logs
- Missing historical observations
- Collection limit violations
- Remote HTTP errors
- Network unavailability
- Protocol errors
- Unexpected analysis failures

One service's failure does not prevent other selected
services from being analyzed.

## Resource Limits

Collection queries retrieve at most the configured
maximum plus one row to identify overflow.

Oversized event batches are rejected rather than silently
truncated.

Service discovery processes a bounded, ordered set of
services and explicitly reports whether its limit was
exceeded.

## Current Limitations

- Analysis is currently invoked programmatically.
- Scheduled ML detection and incident persistence are
  planned for the next implementation stage.
- Event-count limits do not impose a hard memory-byte limit.
- Service discovery has no rotation or pagination beyond
  the configured per-run limit.
- Historical data availability is not equivalent to
  verified log collection completeness.
- Feature extraction is performed sequentially.
- Results are not yet persisted.

## Testing

Unit tests cover orchestration and failure isolation.

PostgreSQL integration tests cover time boundaries,
service discovery, historical partitioning and collection
limits.

The actual end-to-end Java-to-Python workflow will be
verified during the incident generation integration phase.
