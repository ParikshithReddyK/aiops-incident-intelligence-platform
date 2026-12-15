
# AIOps Incident Intelligence Platform

An AI-powered incident intelligence platform designed to improve
incident detection, log analysis, and root-cause investigation
in distributed software systems.

## Problem Statement

Modern distributed systems generate large volumes of application
logs and operational events. Identifying anomalies and investigating
production incidents manually can be time-consuming and complex.

This project aims to combine backend engineering, machine learning,
and generative AI to assist engineers in detecting and investigating
system incidents efficiently.

## Project Objectives

- Build a scalable application log ingestion pipeline.
- Detect anomalous system behavior using machine learning.
- Automate incident classification and severity assessment.
- Enable AI-assisted root-cause investigation.
- Retrieve relevant historical incidents and troubleshooting knowledge.
- Evaluate detection accuracy, latency, and system performance.

## Planned Technology Stack

| Component | Technology |
|---|---|
| Backend | Java, Spring Boot |
| Machine Learning | Python, scikit-learn |
| ML Service | FastAPI |
| Database | PostgreSQL |
| Vector Search | pgvector |
| AI Integration | LLM, Retrieval-Augmented Generation |
| Containerization | Docker |
| Cloud Infrastructure | AWS |
| Observability | Prometheus, Grafana |
| CI/CD | GitHub Actions |
| Testing | JUnit, Mockito, Pytest |

## Research Objectives

The project will investigate the effectiveness of rule-based
and machine learning approaches for anomaly detection in
distributed software systems.

Planned evaluation metrics:

- Precision
- Recall
- F1-score
- False-positive rate
- Inference latency

## Development Roadmap

- [x] Project foundation and architecture
- [x] Backend service initialization
- [x] PostgreSQL database integration

- [x] Persistent PostgreSQL log storage
- [x] Database-level pagination
- [x] Configurable sorting
- [x] Dynamic JPA Specifications
- [x] Time-range filtering
- [x] Query parameter validation
- [x] PostgreSQL timestamp indexing
- [x] Automated integration testing
- [ ] Incident correlation engine
- [ ] Machine learning anomaly detection
- [ ] Log ingestion and processing

- [x] Configurable warning-frequency detection
- [x] Reusable parameterized incident detection query
- [ ] Extensible multi-rule detection architecture

- [x] Incident domain model and persistence
- [x] Incident severity and lifecycle
- [x] Configurable detection rules
- [x] Rule-based error-frequency detection
- [x] Scheduled incident detection
- [x] Database-level incident deduplication
- [ ] Incident management REST APIs
- [ ] Incident correlation
- [ ] Machine learning anomaly detection
- [ ] AI-powered root cause analysis


- [x] Configurable error-frequency detection
- [x] Configurable warning-frequency detection
- [x] Extensible multi-rule detection architecture
- [x] Strategy-based detection rule implementations
- [x] Shared frequency detection executor
- [x] Independent frequency-rule transactions
- [x] Detection rule failure isolation

- [x] Extensible multi-rule detection architecture
- [x] Independent detection rule transactions
- [x] Detection rule failure isolation
- [x] Same-service temporal incident correlation
- [x] Incident correlation REST API
- [x] Paginated related incident retrieval
- [ ] Persistent incident groups
- [ ] Cross-service dependency correlation
- [ ] Machine learning service integration



- [ ] Rule-based incident detection
- [ ] AI-assisted incident investigation
- [ ] Monitoring and observability
- [ ] Cloud deployment and CI/CD
- [ ] Experimental evaluation
- [ ] Documentation and stable release

## Data Privacy

This project uses publicly available or synthetically generated
datasets. No proprietary source code, confidential production logs,
customer information, or credentials will be included.


## Warning Frequency Detection

The platform supports configurable warning-frequency
detection in addition to error-frequency detection.

| Environment Variable | Default |
|---|---|
| AIOPS_WARNING_ENABLED | false |
| AIOPS_WARNING_THRESHOLD | 100 |
| AIOPS_WARNING_WINDOW_MINUTES | 5 |
| AIOPS_WARNING_SEVERITY | MEDIUM |

Enable warning detection using:

    export AIOPS_WARNING_ENABLED=true

Automatic execution additionally requires the global
detection switch and scheduler to be enabled.

Each detection rule evaluates its own time window and
creates incidents independently by rule code.

Database-level duplicate prevention applies to both rules.

## Project Modules

| Module | Description | Status |
|---|---|---|
| [Backend](backend/README.md) | Spring Boot application and REST APIs | In development |
| ML Service | Machine learning anomaly detection | Planned |
| Infrastructure | Containerization and cloud deployment | Planned |

## Documentation

- [System Architecture](docs/architecture.md)
- [Database Setup](docs/database-setup.md)
- [System Requirements](docs/requirements.md)
- [Backend Development Guide](backend/README.md)
- [API Reference](docs/api-reference.md)

## Project Status

Active development — December 2026.

## Author

Kumbam Parikshith Reddy
