# System architecture

**Implementation baseline:** January 2027, first release candidate. This document describes the implemented local demonstration; see the final section for unimplemented design goals.

## 1. Design goals

- Separate durable backend workflows from numerical ML workloads.
- Validate and persist incoming structured log events before analysis.
- Support deterministic detection and explainable ML evidence.
- Keep incident state changes and supporting history consistent.
- Expose useful operational telemetry and reproducible test paths.
- Preserve human control: an investigation proposes candidates, not automatic remediation.

## 2. Logical components

```mermaid
flowchart TD
    App["Application logs / synthetic generator"] --> Ingest["Validated log ingestion"]
    Ingest --> Logs[("PostgreSQL: log_events")]
    Logs --> Freq["Error / warning frequency rules"]
    Logs --> Collector["Bounded historical and target window collection"]
    Collector --> ML["FastAPI feature extraction and statistical analysis"]
    Collector --> Model["FastAPI Isolation Forest inference"]
    ML --> Decision["Hybrid assessment / configured mode"]
    Model --> Decision
    Freq --> Store["Incident creation and deduplication"]
    Decision --> Store
    Store --> DB[("Incidents and ML evidence")]
    DB --> Correlation["Same-service temporal correlation"]
    Logs --> RCA["Root-cause evidence ranking"]
    Correlation --> RCA
    DB --> RCA
    DB --> History["Transactional acknowledge / resolve"]
    History --> Audit[("incident_history")]
    RCA --> Web["REST API / React investigation"]
    Audit --> Web
    DB --> Web
```

| Component | Responsibility |
| --- | --- |
| Spring MVC controllers | Request validation, pagination, structured errors and REST contracts |
| JPA repositories and PostgreSQL | Durable records, database filtering/aggregation, transactions and uniqueness constraints |
| Detection rules | Independent error/warning frequency execution with configurable thresholds and windows |
| ML orchestration | Bounded window collection, typed HTTP requests, hybrid decision logic and scheduled incident/evidence persistence |
| Python intelligence service | Log preprocessing, windowed features, statistical baselines, training, calibration, evaluation and model inference |
| Investigation services | Lifecycle history, related incident queries and ranked root-cause hypotheses |
| React frontend | Operations overview, log exploration, incidents, intelligence and observability navigation |
| Monitoring | Micrometer instrumentation, Prometheus scrape and Grafana visualization |

## 3. Deployment topology

The base Compose files start PostgreSQL plus three application containers. The monitoring overlays introduce Prometheus and Grafana and enable backend monitoring configuration.

```mermaid
flowchart LR
    Browser["Local browser"]
    Client["Local REST client"]
    subgraph Host["Single Docker host"]
      subgraph Application["Application network"]
        Frontend["nginx / React"]
        Backend["Spring Boot :8080"]
        Python["FastAPI :8000"]
        DB[("PostgreSQL :5432")]
        Frontend -->|"API proxy"| Backend
        Backend -->|"HTTP / container DNS"| Python
        Backend -->|"JDBC"| DB
      end
      subgraph Monitoring["Monitoring network"]
        Prometheus["Prometheus :9090"]
        Grafana["Grafana :3000"]
        Grafana --> Prometheus
      end
      Model[("Locally generated model files")]
      Model -->|"Read-only mount"| Python
      DB --> PgVolume[("Persistent DB volume")]
      Prometheus --> PromVolume[("Persistent metrics volume")]
      Grafana --> GrafVolume[("Persistent Grafana volume")]
      Prometheus -->|"Scrape via backend's monitoring network attachment"| Backend
    end
    Browser -->|"127.0.0.1:5173"| Frontend
    Browser -->|"127.0.0.1:3000"| Grafana
    Client -->|"127.0.0.1:8080"| Backend
```

The backend is attached to both networks; frontend, ML and PostgreSQL share the application network; Prometheus and Grafana use the monitoring network. The documented default host ports are loopback-bound: frontend 5173, backend 8080, ML 8000, PostgreSQL 5433, Prometheus 9090 and Grafana 3000. The frontend does not proxy Prometheus metrics.

The three application containers use non-root runtime users, dropped Linux capabilities and no-new-privileges. The selected runtime security checks verify their configuration and network placement. They do not replace authentication, TLS, dependency scanning or production hardening.

## 4. Log ingestion and database design

1. A client posts a structured service name, log level, message and event timestamp.
2. The backend validates the request and records an identifier and receive time.
3. PostgreSQL persists the event.
4. The paginated retrieval API filters by service, level and optional event-time bounds and applies configurable sorting.
5. Rule-based and ML analysis consume stored records; raw message preprocessing for features happens in the Python intelligence service.

The paginated API uses a half-open event-time interval: `from` is inclusive and `to` is exclusive. JPA Specifications construct filters; supported indexes cover receive time, event time and combinations of service or level with receive time.

### Schema evolution

| Flyway migration | Purpose |
| --- | --- |
| V1 | Create log events |
| V2 | Event-timestamp index |
| V3 | Incident records and deduplication key |
| V4 | Incident lifecycle history |
| V5 | Statistical anomaly evidence |
| V6 | Hybrid anomaly/model evidence |

Hibernate validates the schema rather than creating it implicitly. Flyway manages migrations. PostgreSQL uniqueness constraints prevent duplicate incident creation for the intended service, rule and window identity. Transactional evidence persistence preserves consistency with its parent incident.

See [API reference](api-reference.md) and [database setup](database-setup.md).

## 5. Detection and evidence

### Frequency-rule strategy

Spring discovers implementations of `DetectionRule`. The error and warning strategies delegate aggregation and insertion to `FrequencyDetectionExecutor`; the orchestrator isolates failures between rules. Each frequency-rule execution has its own transaction.

- Error frequency: default threshold 50, five-minute window, HIGH severity.
- Warning frequency: independently enabled; default threshold 100, five-minute window, MEDIUM severity.
- The scheduler is opt-in. When enabled, it checks the latest completed window every 30 seconds.
- Atomic database insertion prevents repeated evaluations of the same rule, service and window from creating duplicate incidents.

The latest-window scheduler is not a complete replay engine. Late arrivals or missed historical windows may require a future recovery policy.

### ML analysis and hybrid decisions

```mermaid
sequenceDiagram
    participant S as Scheduler or controlled replay
    participant B as Java orchestration
    participant D as PostgreSQL
    participant P as Python service
    S->>B: Analyze a completed target window
    B->>D: Collect bounded target and baseline logs
    D-->>B: Window evidence
    B->>P: Extract features / assess statistical baseline
    P-->>B: Features and statistical evidence
    B->>P: Request trained model inference
    P-->>B: Anomaly result, score, threshold, model version
    B->>B: Apply configured hybrid mode and failure handling
    opt Decision warrants an incident
        B->>D: Persist incident and evidence transactionally
    end
```

The statistical detector compares target features to historical baselines. Isolation Forest is a separate detector using the versioned four-feature contract. The model is trained on normal synthetic observations; a labeled validation set calibrates a threshold and a separate test set is used for reported evaluation.

Typed client request/response structures enforce the API contract. The orchestration layer handles unavailable or failed detectors according to the configured hybrid policy; shadow mode permits comparative assessment without allowing the shadow detector alone to change incident decisions. A result can carry evidence from both detectors. Existing evidence and incident deduplication support inspectable, repeatable processing.

Model preprocessing, scores, trigger and version metadata are exposed through the investigation UI. A serialized estimator is generated locally or in the matching inference container rather than committed to Git. Never load untrusted joblib files.

References: [ML orchestration](ml-anomaly-orchestration.md), [hybrid modes](ml-hybrid-detection.md), [hybrid persistence](ml-hybrid-incident-persistence.md), [model training](ml-model-training.md) and [live verification](ml-live-hybrid-verification.md).

## 6. Incident lifecycle and investigation

Incidents expose severity, status, detection rule, service and time-window metadata. State management is transactional, with invalid transitions rejected and pessimistic locking used to serialize conflicting lifecycle updates.

```mermaid
flowchart LR
    Open["OPEN"] -->|"Acknowledge"| Ack["ACKNOWLEDGED"]
    Ack -->|"Resolve"| Closed["RESOLVED"]
```

The diagram illustrates the normal operator workflow. Consult the [API reference](api-reference.md) and lifecycle tests for valid transitions and idempotency behavior.

Lifecycle history records acknowledge/resolve actions and prior/new status in the same transaction as the corresponding state change. Initial detection is represented by the incident itself; historical pre-migration transitions are not reconstructed. Actor identity is not authenticated or recorded.

The correlation API dynamically queries same-service incidents whose detection windows overlap, touch or are within an allowed gap. The reference incident is excluded, different rules and all statuses can be included, and results are paginated. The default gap is ten minutes, with supported values from zero to sixty minutes. Correlation suggests a relationship and does not prove one.

Root-cause analysis collects bounded log and incident evidence and ranks candidate categories using deterministic evidence signals. It produces explanations and candidate scores for human review. It is not an LLM, retrieval-augmented generator, distributed-tracing system or causal inference engine; no remediation is automatically executed.

## 7. Observability and frontend data

The frontend uses typed REST clients and query caching. The operations page retrieves live aggregate counts and displays operational charts. Incident actions request confirmation and invalidate affected queries. Investigation pages show lifecycle history, correlated incidents, anomaly evidence and root-cause rankings. Loading, error and empty states distinguish absent data from application or network failures.

Actuator exposes health and, under the monitoring profile, Prometheus metrics. The backend instruments ingestion, incident workflows, ML requests and RCA operations. Transaction-aware measurements distinguish successful database work from attempts. The monitoring stack includes a provisioned operations dashboard; it complements the React business-facing interface, rather than replacing it.

See [operational metrics](aiops-operational-metrics.md), [observability](observability.md), [monitoring stack](monitoring-stack.md) and [frontend intelligence](frontend-intelligence.md).

## 8. Delivery and validation

```mermaid
flowchart TD
    Push["Main push / PR / version tag"] --> J["Java build and tests"]
    Push --> Py["Python and script tests"]
    Push --> TS["TypeScript tests and build"]
    J --> Images["Build three application images"]
    Py --> Images
    TS --> Images
    Images --> Train["Generate model in inference runtime"]
    Train --> Check["Disposable Compose and real-service tests"]
    Check --> Security["Deployment, runtime security and hybrid verification"]
    Security --> Gate{"Version-tag push?"}
    Gate -->|No| Done["CI result"]
    Gate -->|Yes| Registry["Publish tested images to GHCR"]
```

The pipeline uses disposable database and model files. It checks component behavior, service discovery, actual inference, incident persistence and runtime configuration. Branch CI is separate from tagged image publication. No production cloud deployment is performed.

See [CI/CD](ci-cd.md) and [release validation](release-validation.md).

## 9. Architecture decisions

| Decision | Rationale and trade-off |
| --- | --- |
| Java/Python service boundary | Keeps domain and transaction logic in Java and model tooling in Python; adds an HTTP dependency that requires validation and failure handling. |
| PostgreSQL as system of record | Enables durable transactions and relational evidence; storage, indexes and query patterns must be benchmarked at scale. |
| Direct REST ingestion | Simpler reproducible deployment; no durable event broker/backpressure architecture or streaming guarantees. |
| Hybrid detection | Combines interpretable historical baselines and a learned detector; quality depends on features, calibration and representative data. |
| Evidence-first investigation | Makes hypotheses inspectable and preserves human judgment; correlations and ranking scores are not causal guarantees. |
| Local-first Compose delivery | Enables deterministic demonstrations without cloud services; does not provide production high availability, TLS or authentication. |

## 10. Limitations and extensions

- Legacy unpaginated log retrieval remains available; offset pagination and total-count queries can become expensive. No load/latency or large-scale throughput claims are made.
- Log retention, archival, automated backup/restore, sensitive-message redaction and tenant isolation need dedicated work.
- Scheduling does not guarantee historical backfill, late-event processing or clustered job coordination.
- Persistent incident groups, cross-service dependency correlation and distributed tracing are not implemented.
- The trained model is evaluated on synthetic data. Real-world validation, drift detection, retraining policy and operational alert tuning remain open.
- No LLM/RAG system, vector store, automated remediation, authentication, RBAC, TLS or AWS/cloud deployment is implemented.
- Local security and CI checks are bounded validation, not comprehensive security assurance.

The [original requirements](requirements.md) preserve the initial project vision; this implementation baseline supersedes the earlier proposed architecture.
