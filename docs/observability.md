# Application Observability

## Overview

The AIOps backend uses Spring Boot Actuator and Micrometer
to collect operational metrics.

The Prometheus registry exposes metrics in a format that
can be scraped by a Prometheus monitoring server.

## Architecture

The observability pipeline consists of:

1. Application instrumentation
2. Micrometer metric collection
3. Prometheus-compatible metric registry
4. Actuator scrape endpoint

Prometheus storage and Grafana visualization will be
integrated separately.

## Configuration

The default application configuration exposes health
endpoints only.

The optional monitoring profile enables the Prometheus
scrape endpoint.

To activate this profile:

    SPRING_PROFILES_ACTIVE=monitoring

The monitoring configuration is defined in:

    backend/src/main/resources/application-monitoring.properties

## Available Metrics

Standard application metrics include:

- JVM memory usage
- JVM thread utilization
- Garbage collection metrics
- Process and system CPU usage
- Process uptime
- HTTP request counts and durations
- HTTP latency histogram buckets
- HikariCP database connection pool metrics

All monitored application metrics include the application
identification tag.

## Local Development

From the repository root, start PostgreSQL:

    docker compose up -d postgres

Load the local database configuration:

    set -a
    source .env
    set +a

Start the backend using the monitoring profile:

    cd backend

    SPRING_PROFILES_ACTIVE=monitoring \
      SERVER_ADDRESS=127.0.0.1 \
      ./gradlew bootRun

## Health Verification

    curl -fsS http://127.0.0.1:8080/actuator/health

## Prometheus Verification

    curl -fsS http://127.0.0.1:8080/actuator/prometheus

Example metric names:

    jvm_memory_used_bytes
    jvm_threads_live_threads
    process_uptime_seconds
    hikaricp_connections
    http_server_requests_seconds_count
    http_server_requests_seconds_bucket

Metric availability can depend on runtime activity.
Make application requests before checking HTTP request
metrics.

## PromQL Examples

HTTP request rate:

    sum(rate(http_server_requests_seconds_count[5m]))

HTTP 5xx response rate:

    sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m]))

Approximate 95th percentile HTTP response latency:

    histogram_quantile(
      0.95,
      sum by (le) (
        rate(http_server_requests_seconds_bucket[5m])
      )
    )

These queries require a running Prometheus server that
has collected enough samples.

## Endpoint Exposure

Default configuration:

- Health
- Liveness
- Readiness

Monitoring profile:

- Health
- Liveness
- Readiness
- Prometheus

Sensitive diagnostic endpoints remain unexposed.

Actuator write operations are disabled in the monitoring
profile.

## Security Considerations

Prometheus metrics may reveal application internals.

The monitoring profile is intended for trusted monitoring
environments.

For local manual verification, the backend can be bound
to the loopback address.

Production deployments must restrict scraper access using
appropriate private networking, access controls or
authentication.

Endpoint exposure configuration is not a substitute for
network security.

## Metric Cardinality

Metric labels should represent bounded operational
dimensions.

Do not use unrestricted log messages, incident IDs,
request IDs or other high-cardinality identifiers as
metric labels.

HTTP latency histograms provide useful percentile
estimates but increase the number of time series.

Histogram configuration should be reviewed for larger
production deployments.

## Testing

Run the health and monitoring integration tests:

    cd backend

    ./gradlew test \
      --tests "com.aiops.incidentplatform.integration.HealthEndpointIntegrationTest" \
      --tests "com.aiops.incidentplatform.integration.PrometheusMetricsIntegrationTest"

PostgreSQL Testcontainers requires Docker.

The Prometheus integration tests use a real embedded
HTTP server and verify actual metric collection and
endpoint exposure.

An external Prometheus server is not required for these
tests.

## Future Improvements

- Custom log ingestion metrics
- Incident detection outcome metrics
- Machine learning inference latency and failures
- Hybrid detection outcome metrics
- Root cause analysis execution metrics
- Prometheus server configuration
- Grafana dashboards and operational alerting
