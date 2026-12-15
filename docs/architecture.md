
# System Architecture

## 1. Overview

The AIOps Incident Intelligence Platform is designed to detect,
classify, and assist in investigating operational incidents in
distributed software systems.

The architecture separates backend processing, machine learning,
data persistence, and AI-assisted incident investigation.

## 2. Design Principles

- Separation of concerns
- Modular architecture
- API-first development
- Independent component testing
- Scalability
- Observability
- Security and data privacy
- Reproducible experimentation

## 3. Logical Architecture

```mermaid
flowchart TD
    A[Distributed Applications] --> B[Log Ingestion API]
    B --> C[Validation and Normalization]
    C --> D[(PostgreSQL)]
    D --> E[Rule-Based Detection]
    D --> F[ML Anomaly Detection Service]
    E --> G[Incident Management]
    F --> G
    G --> H[AI Incident Assistant]
    I[(Incident Knowledge Base)] --> H
    H --> J[Investigation Recommendations]
```

## 4. Component Responsibilities

### 4.1 Backend Service

Technology: Java and Spring Boot

Responsibilities:

- Expose REST APIs for log ingestion.
- Validate incoming log events.
- Normalize structured and unstructured logs.
- Persist logs and incident records.
- Execute rule-based detection.
- Coordinate anomaly detection requests.
- Manage incident lifecycle and severity.

### 4.2 Machine Learning Service

Technology: Python, FastAPI, scikit-learn

Responsibilities:

- Extract meaningful features from logs.
- Train and evaluate anomaly detection models.
- Generate anomaly scores.
- Return detection results to the backend.
- Track model performance.

### 4.3 Data Persistence

Technology: PostgreSQL

Responsibilities:

- Store normalized log events.
- Store incident records.
- Maintain detection results.
- Preserve investigation history.

Vector-based knowledge retrieval using pgvector is planned
for a later development phase.

### 4.4 AI Incident Assistant

Technology: LLM and Retrieval-Augmented Generation

Responsibilities:

- Retrieve relevant historical incidents.
- Analyze incident evidence.
- Suggest possible root causes.
- Recommend troubleshooting actions.
- Provide supporting references for recommendations.

AI-generated recommendations require human verification.

### 4.5 Infrastructure and Observability

Planned technologies:

- Docker
- AWS
- GitHub Actions
- Prometheus
- Grafana

Responsibilities:

- Containerized deployment
- Automated build and testing
- Application health monitoring
- Performance measurement
- Infrastructure management

## 5. Data Processing Workflow

1. Receive application log events.
2. Validate mandatory fields.
3. Normalize log data.
4. Persist validated events.
5. Execute anomaly detection.
6. Identify potential incidents.
7. Classify incident severity.
8. Generate investigation recommendations.
9. Record incident evidence and investigation results.

## 6. Architecture Decisions

### ADR-001: Separate Backend and ML Services

Status: Proposed

Java will manage backend operations, while Python will handle
machine learning workloads.

This separation allows independent development, testing,
deployment, and scaling.

### ADR-002: PostgreSQL for Primary Storage

Status: Proposed

PostgreSQL will provide structured data persistence,
transaction management, indexing, and query capabilities.

### ADR-003: Incremental System Complexity

Status: Accepted

The initial implementation will use REST APIs and direct
database persistence.

Event streaming and distributed messaging will be introduced
only when justified by performance or scalability requirements.

### ADR-004: Human-in-the-Loop AI

Status: Accepted

AI-generated root-cause hypotheses and troubleshooting
recommendations will require human verification.

The platform will not automatically execute remediation actions
during the initial development phase.

## 7. Security Considerations

- Validate incoming requests.
- Protect credentials through environment variables.
- Prevent sensitive information from entering application logs.
- Use public or synthetic datasets.
- Introduce authentication and authorization before public deployment.
- Maintain incident evidence for investigation traceability.

## 8. Architecture Status

Version: 0.1

Status: Proposed architecture under active development.

Last updated: December 1, 2026

## Advanced Log Querying

The log retrieval layer supports database-level pagination,
configurable sorting and dynamic filtering.

JPA Specifications are used to construct queries based on
the supplied request parameters.

Supported filters include:

- Log level
- Service name
- Event timestamp range

The database executes filtering, sorting and pagination.

The application returns a dedicated pagination response
containing records and page metadata.

### Database Indexes

- Primary key on id
- Index on received_at
- Composite index on level and received_at
- Composite index on service_name and received_at
- Index on event_timestamp

Schema changes are managed using Flyway.

### Current Scalability Limitations

- Offset-based pagination can become expensive for deep pages.
- Total record counts may become expensive for large datasets.
- Legacy unpaginated retrieval remains available.
- Log retention and archival policies are not implemented.
- Database performance benchmarks are pending.

These limitations will be evaluated during future
performance optimization milestones.


## Rule-Based Incident Detection Engine

The detection engine evaluates ERROR-level log events
within fixed, non-overlapping time windows.

### Detection Workflow

1. The scheduler initiates detection every 30 seconds.
2. The service calculates the last completed time window.
3. PostgreSQL aggregates ERROR events by service.
4. Services meeting the configured threshold are identified.
5. Incidents are inserted with OPEN status and configured severity.
6. The database unique constraint prevents duplicate incidents
   for the same service, rule and time window.

### Configuration

- Default error threshold: 50
- Default detection window: 5 minutes
- Default severity: HIGH
- Rule code: ERROR_FREQUENCY

### Duplicate Prevention

The engine uses PostgreSQL INSERT SELECT with ON CONFLICT
DO NOTHING to avoid duplicate incident creation.

### Current Limitations

- Scheduling must be explicitly enabled.
- Detection evaluates only the latest completed window.
- Historical window recovery is not implemented.
- Late events may be missed after a window is no longer evaluated.
- Incidents across different windows are not yet correlated.
- Existing incident event counts are not automatically updated.
- Detection currently uses deterministic rules, not ML models.


## Incident Lifecycle Audit History

Lifecycle transitions are persisted in the
incident_history table.

The table references the incidents table through a
foreign key and supports ordered history retrieval.

Incident status updates and history insertion occur
within the same database transaction.

Pessimistic row locking serializes conflicting
lifecycle requests.

Current limitations:

- Historical transitions before migration V4 are not
  reconstructed.
- Initial detection is recorded in the incident itself.
- Authentication and actor tracking are pending.
- History is retained for the lifetime of its parent
  incident.
- Tamper-resistant audit retention is not implemented.


## Warning Frequency Detection

The detection engine supports ERROR_FREQUENCY and
WARNING_FREQUENCY rules.

Both rules reuse a parameterized PostgreSQL aggregation
and incident insertion query.

Warning detection has independently configurable thresholds,
window durations, severity and activation settings.

The existing incident unique constraint includes rule_code,
allowing different rules to create incidents for the same
service and detection window.

Both rules currently execute within a shared transaction.

A fully extensible rule registry and independent execution
boundaries are planned for the next implementation phase.


## Extensible Detection Rule Architecture

The incident detection engine implements the Strategy
design pattern through a common DetectionRule interface.

Spring automatically discovers registered detection
rule components and injects them into
IncidentDetectionService.

### Current Detection Strategies

- ErrorFrequencyDetectionRule
- WarningFrequencyDetectionRule

### Shared Execution Component

FrequencyDetectionExecutor provides reusable time-window
calculation, database aggregation, threshold evaluation
and atomic incident insertion.

### Transaction Management

Each frequency-rule execution runs within an independent
database transaction using REQUIRES_NEW propagation.

A failed rule does not prevent subsequent rules from
executing. Failures are recorded in application logs.

### Extensibility

New detection strategies can be registered without
modifying the central orchestration service.

The architecture provides separation of responsibilities,
dependency inversion and adherence to the Open/Closed
principle.

Database-level incident duplicate prevention remains
unchanged.

### Current Limitations

- Persistent detection failure tracking is pending.
- Detection metrics and alerting are pending.
- Historical window recovery is not implemented.
- Incident correlation is not implemented.


## Incident Correlation Foundations

The platform supports deterministic incident correlation
using service identity and temporal proximity between
incident detection windows.

The correlation module consists of:

- IncidentCorrelationController
- IncidentCorrelationService
- IncidentCorrelationResponse

The service identifies potentially related incidents
using JPA Specifications and database-level pagination.

### Correlation Criteria

- Incidents must belong to the same service.
- Detection windows must overlap, touch, or fall
  within the configured maximum gap.
- The reference incident is excluded.
- Different detection rules may be correlated.
- All lifecycle statuses are eligible.
- The default maximum gap is 10 minutes.
- Supported gaps range from 0 to 60 minutes.

Correlation results are calculated dynamically without
modifying incident records.

### Current Limitations

- Correlation indicates a potential relationship,
  not a confirmed causal relationship.
- Cross-service dependency analysis is pending.
- Persistent incident groups are not implemented.
- Machine learning correlation is not implemented.
- Distributed tracing integration is pending.
- Automated root cause analysis is pending.




