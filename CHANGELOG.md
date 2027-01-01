# Changelog

## Unreleased — v1.0.0 candidate

The first release candidate consolidates the local AIOps demonstration built from December 2026 through January 2027. Version publication remains conditional on the release gates in [release validation](docs/release-validation.md) and the [CI/CD guide](docs/ci-cd.md).

### Backend and persistence

- Spring Boot REST API, validated log ingestion, structured errors and PostgreSQL persistence.
- Indexed log retrieval with pagination, filtering, sorting and half-open timestamp ranges.
- Flyway-managed schema, configurable error/warning detection rules and atomic incident deduplication.
- Incident filtering, lifecycle transitions, audit history and same-service temporal correlation.

### Machine learning and investigation

- FastAPI intelligence service, time-windowed preprocessing and versioned feature contract.
- Statistical historical baselines and reproducible synthetic training data.
- Isolation Forest training, independent threshold calibration, held-out evaluation, artifact publication and inference API.
- Typed Java/ML REST integration, bounded historical collection, hybrid modes and failure isolation.
- Persistent anomaly/model evidence, scheduled detection and explainable root-cause candidate ranking.

### Frontend and observability

- React/TypeScript operations dashboard, live log explorer, incident lifecycle management, investigation and intelligence views.
- Live operations charts, Micrometer application metrics and provisioned Prometheus/Grafana monitoring.

### Demonstration, delivery and verification

- Reproducible synthetic log generation, validated ingestion and controlled live hybrid replay.
- Multi-stage Docker images, persistent Compose deployment and monitored service discovery.
- Automated Java, Python and frontend tests; isolated smoke and real-service integration tests.
- GitHub Actions quality gates and version-tag-only delivery workflow for verified container images.
- Selected repository and runtime security controls, documentation and reproducible demonstration walkthrough.

### Known limits

Local demonstration only; no authentication, authorization, TLS, real production-data evaluation, comprehensive security audit, cloud deployment, LLM/RAG integration or cross-service dependency correlation. See [system architecture](docs/architecture.md) for the full scope and trade-offs.
