# Full-stack Docker Compose deployment

The application overlay adds the Spring Boot backend, the FastAPI intelligence
service and the React/nginx frontend to the existing PostgreSQL deployment.
The monitoring overlay connects the containerized backend to the existing
Prometheus and Grafana services. The original Compose and host-mode scrape
configuration remain unchanged.

## Topology

```mermaid
flowchart LR
    Browser["Browser on localhost:5173"] --> FE["nginx / React :8080"]
    FE -->|"same-origin API"| API["Spring Boot :8080"]
    API -->|"JDBC"| DB["PostgreSQL :5432"]
    API -->|"HTTP inference"| ML["FastAPI :8000"]
    ML -->|"read-only mount"| Model["Trusted trained model"]
    DB --> Volume[("Existing postgres_data")]
    P["Prometheus :9090"] -.->|"optional scrape"| API
    G["Grafana :3000"] -.-> P
```

All published ports bind to loopback. The application services use Docker DNS
on the default Compose network. When monitoring is selected, only the backend
also joins the existing monitoring network. Prometheus scrapes
`backend:8080/actuator/prometheus` directly instead of routing via the host.

## Prerequisites

- Docker Desktop and Docker Compose are running.
- The existing root `.env` contains the correct database credentials. Do not
  replace it with `.env.example` if the persistent database is initialized.
- The existing trusted model directory contains `estimator.joblib` and
  `metadata.json`. Generate the version-only numerical-library constraints as
  described in [application-containerization.md](application-containerization.md)
  if needed.
- Stop any host-run backend, ML service or Vite dev server occupying ports
  8080, 8000 or 5173, or use the optional AIOPS_*_PORT variables in `.env`.
- The optional monitoring configuration uses the existing `.env.monitoring`
  file with the locally configured Grafana credentials.

Do not set a different Compose project name or run from another directory
unless you intentionally want a separate deployment.

## Start the application

Run from the repository root:

```bash
docker compose -f docker-compose.yml -f docker-compose.app.yml config --quiet
docker compose -f docker-compose.yml -f docker-compose.app.yml up -d --build --wait --wait-timeout 240
bash scripts/verify-compose-deployment.sh
```

The application overlay does not redefine PostgreSQL, so it reuses the existing
`postgres_data` volume with the same project name. Flyway handles schema
validation and migration on backend startup. The model is mounted read-only;
a missing model directory causes startup to fail, rather than silently creating
an empty directory.

The default deployed hybrid mode is HYBRID; both the rule and ML schedulers
are disabled by default. This avoids unexpectedly generating incidents from
stored demonstration data. If desired, explicitly set
`AIOPS_DETECTION_SCHEDULING_ENABLED=true` and/or
`AIOPS_ML_ANALYSIS_SCHEDULING_ENABLED=true` in the local root `.env`, then
recreate the backend through the same Compose command. Other ML settings are
documented in `.env.example`.

Startup dependency checks wait for PostgreSQL and the ML model endpoint before
starting the backend, and then wait for backend health before starting nginx.
ML readiness verifies model loading instead of merely process liveness. Compose
startup ordering does not guarantee that dependencies stay healthy indefinitely.

## Start the application with monitoring

The following command uses all four Compose files in order. Prometheus keeps
its persistent data volume and uses the container-specific scrape configuration.
Grafana reuses the existing datasource, dashboards and data volume.

```bash
docker compose -f docker-compose.yml -f docker-compose.app.yml \
  -f docker-compose.monitoring.yml -f docker-compose.app-monitoring.yml config --quiet

docker compose -f docker-compose.yml -f docker-compose.app.yml \
  -f docker-compose.monitoring.yml -f docker-compose.app-monitoring.yml \
  up -d --build --wait --wait-timeout 240

bash scripts/verify-compose-deployment.sh --monitoring
```

The monitoring profile exposes backend metrics to Prometheus on its private
network. The frontend gateway continues to block all Actuator endpoints except
health. Backend inspection endpoints can also be accessed directly locally.

Default addresses:

| Service | URL |
| --- | --- |
| Operations dashboard | http://127.0.0.1:5173/ |
| Backend health | http://127.0.0.1:8080/actuator/health |
| ML model information | http://127.0.0.1:8000/api/v1/ml/model |
| Prometheus targets | http://127.0.0.1:9090/targets |
| Grafana | http://127.0.0.1:3000/ |

The verification script is read-only: it checks container health, inter-container
ML connectivity, model metadata, frontend routing, API proxying, persisted
log/incident counts and, optionally, the actual Prometheus scrape target/query
and Grafana health. It does not ingest logs, update incidents or clear data.
For an isolated write/read smoke test, use `scripts/smoke-container-images.sh`.

## Stop or return to the host-development workflow

Stop only the application containers, leaving the database and monitoring
volumes intact:

```bash
docker compose -f docker-compose.yml -f docker-compose.app.yml \
  -f docker-compose.monitoring.yml -f docker-compose.app-monitoring.yml \
  stop frontend backend ml-service
```

If the monitoring overlays were not used, omit the last two file arguments.
To restore the existing Prometheus scrape target for a host-run Spring Boot
process (after stopping the application containers), run:

```bash
docker compose -f docker-compose.yml -f docker-compose.monitoring.yml \
  up -d --force-recreate prometheus
```

Start the backend on the host with its monitoring profile as documented in the
existing monitoring guide. Do not use `down -v`, delete the named volumes, or
use `--remove-orphans` when switching overlay combinations; those operations can
remove valuable local data or unrelated services in the same Compose project.

## Local-only scope

The supplied configuration is a reproducible local demonstration deployment,
not an internet-facing production installation. It uses non-root application
images, drops application-container Linux capabilities, prevents additional
privileges, mounts the model read-only, constrains published ports to loopback,
and avoids embedding database or Grafana credentials in source files. It does
not add authentication, TLS, secret vault integration, high availability,
container digest pinning, or resource quotas. A production environment needs
those controls and an explicit backup/restore strategy.
