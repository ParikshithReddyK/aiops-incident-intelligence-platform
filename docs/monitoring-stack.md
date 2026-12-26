# Prometheus and Grafana Monitoring Stack

## Overview

The AIOps platform provides an optional local monitoring
stack based on Docker Compose.

Components:

- Prometheus 3.13.7 LTS
- Grafana OSS 13.4.1
- Spring Boot Micrometer instrumentation
- Version-controlled dashboard provisioning

## Architecture

The Spring Boot backend runs on the development host.

Prometheus scrapes the backend using host.docker.internal,
as supported by Docker Desktop.

Grafana communicates with Prometheus over a dedicated
Docker network.

PostgreSQL retains its original Compose configuration.

## Published Ports

| Service | Host port |
|---------|-----------|
| Backend | 8080 |
| Prometheus | 9090 |
| Grafana | 3000 |
| PostgreSQL | 5433 |

Monitoring interfaces are bound to the local loopback
address and are intended for local development.

## Administrator Credentials

Generate a local Grafana password:

    if [ ! -f .env.monitoring ]; then
      (
        umask 077
        printf 'GF_SECURITY_ADMIN_PASSWORD=%s\n' \
          "$(openssl rand -hex 24)" \
          > .env.monitoring
      )
    fi

    chmod 600 .env.monitoring

The environment file is excluded from version control.

The password is used when Grafana initializes its database.
Changing the file does not automatically reset an existing
Grafana administrator password.

Do not commit administrator credentials.

Docker environment variables may be visible to users with
Docker administrative access. Production deployments
should use a dedicated secret management mechanism.

## Dashboard Generation

From the repository root:

    python3 scripts/generate-monitoring-dashboard.py

Verify that the dashboard matches its generator:

    python3 scripts/generate-monitoring-dashboard.py --check

The generated JSON is version-controlled and automatically
provisioned into Grafana.

## Start the Monitoring Stack

    docker compose \
      -f docker-compose.yml \
      -f docker-compose.monitoring.yml \
      up -d postgres prometheus grafana

## Start the Backend

Load the existing development database configuration:

    set -a
    source .env
    set +a

    cd backend

    SPRING_PROFILES_ACTIVE=monitoring \
      SERVER_ADDRESS=127.0.0.1 \
      ./gradlew bootRun

The monitoring configuration targets Docker Desktop host
networking. Other host platforms may require a different
scrape target.

## Access Monitoring Interfaces

Prometheus:

    http://127.0.0.1:9090/targets

Grafana:

    http://127.0.0.1:3000

Dashboard:

    http://127.0.0.1:3000/d/aiops-operations/

## Provisioned Dashboard

The dashboard contains 18 panels covering:

- Backend scrape availability
- HTTP throughput and response latency
- Committed log ingestion
- Rule-based incident generation
- ML incident generation
- Python service request outcomes
- Isolation Forest prediction latency
- Hybrid detection decisions
- Root cause analysis results
- RCA execution latency
- JVM memory usage
- CPU utilization
- Database connection pools
- Incident detection execution time

Charts use operational measurements collected from the
running backend rather than generated placeholder values.

Custom application metrics are registered lazily.
Panels may remain empty until relevant operations execute.

Request latency percentiles are estimates calculated from
HTTP histogram buckets.

## Verification

Generate successful HTTP log ingestion requests before
running the verification script:

    python3 scripts/verify-monitoring.py

The script checks backend scrape availability, JVM metrics,
custom ingestion metrics, Grafana health, data source
connectivity, dashboard provisioning and PromQL execution.

A syntactically valid query may return no data when the
corresponding operation has not occurred.

## Data Persistence

Prometheus uses a named Docker volume to retain metrics.

Its configured retention is seven days, subject to the
configured storage retention size.

Grafana stores its application database in a named volume.

Normal container restarts preserve both volumes.

## Stop Monitoring

To stop the monitoring containers without interrupting
PostgreSQL:

    docker compose \
      -f docker-compose.yml \
      -f docker-compose.monitoring.yml \
      stop prometheus grafana

Do not use down -v unless you intentionally want to delete
persistent Docker volumes, including database data.

## Production Considerations

The monitoring stack is intended for local development.

Production deployment requires private monitoring
connectivity, authentication, encrypted communication,
secret management, appropriate retention configuration
and resource planning.

Prometheus scrape availability does not establish overall
application readiness.

Alerting and centralized log storage are future additions.
