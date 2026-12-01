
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
