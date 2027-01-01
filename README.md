# AIOps Incident Intelligence Platform

[![AIOps CI/CD](https://github.com/ParikshithReddyK/aiops-incident-intelligence-platform/actions/workflows/ci-cd.yml/badge.svg)](https://github.com/ParikshithReddyK/aiops-incident-intelligence-platform/actions/workflows/ci-cd.yml)

A full-stack, local-first AIOps platform that turns application logs into actionable incident evidence. It combines configurable detection rules, statistical anomaly detection and Isolation Forest inference with incident lifecycle management, temporal correlation and explainable root-cause ranking.

Built as an independent engineering project exploring the intersection of backend systems, applied machine learning, observability and reproducible software delivery.

**Status:** Release candidate for the first stable portfolio demonstration (January 2027). The latest CI status is shown by the workflow badge. This is a local demonstration, not a production-ready managed AIOps service.

## What it does

| Capability | Implemented behavior |
| --- | --- |
| Log ingestion and exploration | Validated REST ingestion, persistent PostgreSQL records, service/level/time filters, sorting and pagination |
| Rule-based detection | Configurable error and warning frequency rules; independent execution and database-level duplicate prevention |
| Anomaly detection | Historical-window statistical baselines and trained Isolation Forest inference; configurable hybrid assessment and shadow mode |
| Incident management | Persistent incident evidence, severity, filtering, acknowledge/resolve actions and transactional lifecycle history |
| Investigation | Same-service temporal correlation and evidence-based root-cause candidate ranking |
| Web application | Responsive React/TypeScript operations dashboard, log explorer, incident investigation, anomaly and RCA views |
| Observability | Micrometer metrics, Prometheus scraping and a provisioned Grafana operations dashboard |
| Engineering quality | Java, Python and frontend tests, real-service integration verification, local security checks, Docker builds and GitHub Actions |

## Architecture

```mermaid
flowchart LR
    Logs["Applications / synthetic log generator"] --> API["Spring Boot REST API"]
    User["Operator"] --> UI["React + nginx"]
    UI -->|"Same-origin REST proxy"| API
    API --> DB[(PostgreSQL)]
    DB --> Rules["Frequency rules"]
    DB --> Hybrid["Historical log collection / hybrid assessment"]
    Hybrid <-->|"Features and inference over HTTP"| ML["FastAPI / Isolation Forest"]
    Rules --> Incidents["Incident persistence"]
    Hybrid --> Incidents
    Incidents --> DB
    DB --> RCA["Correlation and evidence ranking"]
    RCA --> API
    API -->|"Micrometer metrics"| Prom["Prometheus"]
    Prom --> Graf["Grafana"]
```

The Java backend owns persistence, detection orchestration and incident management. The Python service owns feature extraction, statistical analysis and model inference. PostgreSQL is the system of record; Prometheus and Grafana form a separate operational monitoring layer.

See [System architecture](docs/architecture.md) for deployment boundaries, data flow and design trade-offs.

## Technology stack

| Layer | Technologies |
| --- | --- |
| Backend | Java 21, Spring Boot 4.2, Spring MVC, Spring Data JPA, Gradle |
| ML and data processing | Python 3.14, FastAPI, scikit-learn, NumPy, SciPy, joblib |
| Persistence | PostgreSQL 17, Flyway |
| Frontend | React, TypeScript, Vite, TanStack Query, nginx |
| Monitoring | Spring Boot Actuator, Micrometer, Prometheus, Grafana |
| Verification | JUnit, Mockito, Testcontainers, pytest, unittest, Vitest |
| Packaging and delivery | Docker, Docker Compose, GitHub Actions, GitHub Container Registry (version-tag workflow) |

## Quick start: local full-stack deployment

Requirements: Git, Docker Engine/Desktop with Compose, OpenSSL, a shell and sufficient disk space to build the images. For host-side test and replay commands, install Java 21 and Python 3.14. Node 24 is needed only for host-side frontend development.

Use this procedure on a trusted local machine. The application does not implement authentication or TLS; do not expose its ports publicly.

### 1. Clone and configure

```bash
git clone https://github.com/ParikshithReddyK/aiops-incident-intelligence-platform.git
cd aiops-incident-intelligence-platform

# Create local credentials only when the corresponding file is absent.
(
  umask 077
  if [ ! -e .env ]; then
    printf 'POSTGRES_DB=aiops_db\nPOSTGRES_USER=aiops_user\nPOSTGRES_PASSWORD=%s\nPOSTGRES_PORT=5433\n' \
      "$(openssl rand -hex 24)" > .env
  fi
  if [ ! -e .env.monitoring ]; then
    printf 'GF_SECURITY_ADMIN_PASSWORD=%s\n' \
      "$(openssl rand -hex 24)" > .env.monitoring
  fi
)

git check-ignore -v .env .env.monitoring
```

Preserve existing environment files and database credentials. See [.env.example](.env.example) and the [deployment guide](docs/compose-deployment.md) for configurable settings.

### 2. Build images and provision a compatible model

The serialized estimator and generated datasets are deliberately excluded from Git and the application images. Train a model in the same runtime used for inference:

```bash
(
  for service in backend ml-service frontend; do
    docker build -t "aiops-$service:local" "./$service" || exit 1
  done
)
```

Continue only after all three builds succeed. For a fresh checkout without a model, run the following from the repository root. Do not overwrite or mix existing model files; if a trusted compatible model is already present, reuse it instead.

```bash
docker run --rm \
  --user "$(id -u):$(id -g)" \
  --mount "type=bind,source=$PWD/ml-service,target=/workspace" \
  --workdir /workspace \
  -e HOME=/tmp \
  -e AIOPS_MODEL_DIR=/workspace/models/isolation_forest \
  aiops-ml-service:local sh -ec '
    umask 022
    python -m app.synthetic_dataset --seed 42
    python -m app.publish_model --seed 42 --trees 200
  '

chmod a+rx ml-service/models/isolation_forest
chmod a+r ml-service/models/isolation_forest/estimator.joblib \
  ml-service/models/isolation_forest/metadata.json

test -s ml-service/models/isolation_forest/estimator.joblib
test -s ml-service/models/isolation_forest/metadata.json
```

The model output directory shown here is the default local model mount. See [Model inference and artifacts](docs/ml-model-inference.md). Load only artifacts from a trusted training process: joblib deserialization is not safe for untrusted files.

### 3. Start and verify all six services

Stop any host development processes occupying the same ports first.

```bash
export AIOPS_DETECTION_SCHEDULING_ENABLED=false
export AIOPS_ML_ANALYSIS_SCHEDULING_ENABLED=false

docker compose -f docker-compose.yml -f docker-compose.app.yml \
  -f docker-compose.monitoring.yml -f docker-compose.app-monitoring.yml \
  up -d --no-build --wait --wait-timeout 240

bash scripts/verify-compose-deployment.sh --monitoring
python3 scripts/verify_local_security.py
```

| Service | Local address |
| --- | --- |
| AIOps web application | http://127.0.0.1:5173 |
| Backend health | http://127.0.0.1:8080/actuator/health |
| ML health | http://127.0.0.1:8000/health |
| Model metadata | http://127.0.0.1:8000/api/v1/ml/model |
| Prometheus targets | http://127.0.0.1:9090/targets |
| Grafana operations dashboard | http://127.0.0.1:3000/d/aiops-operations/ |

PostgreSQL is available on the configured loopback port (5433 by default). Grafana uses its locally configured administrator credentials. The frontend serves the SPA and forwards API requests to the backend. The model mounts read-only.

To stop the containers while retaining persistent volumes:

```bash
docker compose -f docker-compose.yml -f docker-compose.app.yml \
  -f docker-compose.monitoring.yml -f docker-compose.app-monitoring.yml stop
```

Avoid `down --volumes` on a stack containing data you want to keep.

## Demonstration: from logs to root-cause evidence

Follow the [end-to-end demo walkthrough](docs/demo-walkthrough.md) for a reproducible, synthetic payment-service failure scenario. The walkthrough generates logs, validates and ingests them, invokes controlled hybrid detection, verifies stored evidence and opens the investigation views.

A recorded local run on December 29, 2026 demonstrated:

- 597 synthetic log events ingested and verified against persisted counts.
- An anomalous payment-service window with 80 logs, 65 errors and 10 warnings.
- Both the statistical detector and the Isolation Forest flagged that window.
- Model anomaly score 0.6929 exceeded the calibrated threshold 0.5476.
- A persisted incident with hybrid trigger `BOTH`; investigation returned a database-connectivity root-cause candidate with ranking score 100.

The score of 100 is a heuristic evidence ranking, not a probability or proof of causation. Results describe that synthetic demonstration, not an operational production incident.

## Machine learning evaluation

The Isolation Forest model uses four window-level features:

- `error_rate`
- `warning_rate`
- `logs_per_minute`
- `unique_template_ratio`

The model is trained on normal synthetic samples, the anomaly threshold is calibrated on a separate labeled validation set, and the final metrics are measured on a held-out synthetic test set.

| Experiment configuration | Value |
| --- | ---: |
| Random seed / trees | 42 / 200 |
| Training / validation / test rows | 2,000 / 300 / 400 |
| Model / feature schema version | 1.0 / 1.0 |
| Calibrated threshold | 0.547552 |

| Held-out synthetic test metric | Result |
| --- | ---: |
| Accuracy | 94.50% |
| Precision | 85.37% |
| Recall | 87.50% |
| F1 score | 0.8642 |
| ROC AUC | 0.9843 |
| Average precision | 0.9256 |

The recorded test-set confusion matrix was TP = 70, TN = 308, FP = 12 and FN = 10. These results are from the version 1.0 artifact inspected locally. They do not establish accuracy on real telemetry or guarantee that a retrained model will produce identical scores on every platform.

See [training data](docs/ml-training-dataset.md), [training and calibration](docs/ml-model-training.md), [model evaluation and inference](docs/ml-model-inference.md) and [hybrid detection](docs/ml-hybrid-detection.md).

## REST API overview

| Method | Path | Purpose |
| --- | --- | --- |
| POST | `/api/v1/logs` | Ingest a validated log event |
| GET | `/api/v1/logs/page` | Paginated, filtered logs |
| GET | `/api/v1/logs/{id}` | Retrieve a log |
| GET | `/api/v1/incidents` | Paginated, filtered incidents |
| GET | `/api/v1/incidents/{id}` | Inspect an incident |
| PATCH | `/api/v1/incidents/{id}/acknowledge` | Acknowledge an incident |
| PATCH | `/api/v1/incidents/{id}/resolve` | Resolve an incident |
| GET | `/api/v1/incidents/{id}/history` | Lifecycle audit timeline |
| GET | `/api/v1/incidents/{id}/related` | Temporally related incidents |
| GET | `/actuator/health` | Backend health |
| GET | `/api/v1/ml/model` (ML service) | Active model metadata |

Anomaly evidence and root-cause results are available in the incident investigation interface. See the [API reference](docs/api-reference.md), [hybrid incident evidence](docs/ml-hybrid-incident-persistence.md) and [RCA API design](docs/root-cause-analysis.md) for details.

Example read-only query:

```bash
curl -fsS 'http://127.0.0.1:8080/api/v1/logs/page?level=ERROR&page=0&size=5' \
  | python3 -m json.tool
```

## Testing and release gates

From the repository root, with Docker available and the correct host runtimes:

```bash
(cd backend && ./gradlew clean build)

(cd ml-service && python3.14 -m venv .venv && \
  .venv/bin/python -m pip install -r requirements-dev.txt \
    -r requirements-ml.txt -c model-runtime-constraints.txt && \
  .venv/bin/python -m pytest -q)

(cd frontend && npm ci && npm run typecheck && npm test && npm run build)

ml-service/.venv/bin/python -m pytest -q scripts/tests
python3 scripts/verify_local_security.py --repository-only
```

Run real-service checks with the full Compose stack running:

```bash
bash scripts/verify-compose-deployment.sh --monitoring
python3 scripts/verify_local_security.py
AIOPS_ML_URL=http://127.0.0.1:8000 bash scripts/verify-live-hybrid.sh
```

GitHub Actions runs independent component tests, builds the three application images, trains a synthetic model in the inference runtime and exercises a disposable full stack. It checks container safeguards, gateway routing, monitoring and all three opt-in live hybrid tests. Version tags enable delivery of the verified images to GHCR only after the upstream gates succeed.

See [CI/CD](docs/ci-cd.md) and [release validation](docs/release-validation.md). The workflow publishes container images, not a deployment to a cloud account.

## Repository layout

```text
backend/       Java REST API, incident engine, persistence, RCA and tests
ml-service/    Python feature extraction, anomaly detection, training and inference
frontend/      React/TypeScript application and tests
monitoring/    Prometheus and Grafana configuration
scripts/       Synthetic demo, verification and tooling
docs/          Architecture, API, operations, ML and deployment guides
.github/       Automated CI/CD workflow
```

## Documentation

| Topic | Guide |
| --- | --- |
| Architecture and requirements | [Architecture](docs/architecture.md) · [Original requirements](docs/requirements.md) |
| APIs and data | [API reference](docs/api-reference.md) · [Database setup](docs/database-setup.md) |
| Development | [Backend](backend/README.md) · [ML service](ml-service/README.md) · [Frontend](frontend/README.md) |
| Detection and investigation | [ML orchestration](docs/ml-anomaly-orchestration.md) · [Hybrid detection](docs/ml-hybrid-detection.md) · [Root cause](docs/root-cause-analysis.md) |
| Interface | [Intelligence views](docs/frontend-intelligence.md) · [Operations analytics](docs/frontend-operations-analytics.md) |
| Operations | [Containerization](docs/application-containerization.md) · [Compose deployment](docs/compose-deployment.md) · [Monitoring](docs/monitoring-stack.md) |
| Reproducible walkthrough | [Demo](docs/demo-walkthrough.md) · [Live replay](docs/demo-ml-replay.md) |
| Delivery | [CI/CD](docs/ci-cd.md) · [Release validation](docs/release-validation.md) · [Changelog](CHANGELOG.md) |

## Limits and future work

- The platform uses synthetic datasets. Representative real-world evaluation, drift monitoring and performance/load benchmarking remain future work.
- Correlation is limited to same-service temporal proximity. Distributed tracing, dependency graphs and cross-service correlation are not implemented.
- Root-cause analysis ranks deterministic evidence; it is not an LLM/RAG assistant, causal proof or automated remediation system.
- Fixed-window scheduling has no guaranteed historical-window recovery or late-event handling across missed windows.
- This is a single-host local deployment. Authentication, role-based authorization, TLS, tenant isolation, secure production secret management, log retention/redaction, backups and comprehensive vulnerability scanning are not implemented.
- AWS deployment, vector search and retrieval-augmented generation are possible future extensions, not delivered capabilities.

No proprietary customer data, confidential production logs, credentials, generated datasets or trained model binaries are required in the repository. Use synthetic data for portfolio demonstrations. The security verifier covers selected checks, not a comprehensive audit.

## Author

**Kumbam Parikshith Reddy**

Independent portfolio project initiated December 2026.
