
# AIOps Backend Service

The backend service provides the core application infrastructure
for the AIOps Incident Intelligence Platform.

It is responsible for log ingestion, validation, incident
management, anomaly detection coordination, and operational
monitoring.

## Technology Stack

| Technology | Version |
|---|---|
| Java | 21 LTS |
| Spring Boot | 4.2.0 |
| Gradle | 9.9.3 |
| Build Tool | Gradle Wrapper |
| Web Framework | Spring Web MVC |
| Monitoring | Spring Boot Actuator |
| Testing | JUnit 5, MockMvc |

## Prerequisites

- Java Development Kit (JDK) 21
- Git
- Internet access for initial dependency downloads

A global Gradle installation is not required.

## Local Development Setup

Clone the repository:

```bash
git clone https://github.com/ParikshithReddyK/aiops-incident-intelligence-platform.git

cd aiops-incident-intelligence-platform/backend
```

For macOS users with multiple Java versions:

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
export PATH="$JAVA_HOME/bin:$PATH"
```

Verify the Java and Gradle versions:

```bash
java -version
./gradlew --version
```

## Build the Application

```bash
./gradlew clean build
```

## Run the Application

```bash
./gradlew bootRun
```

The application runs on port 8080 by default.

# Run from the repository root
docker compose up -d

set -a
source .env
set +a

cd backend
./gradlew bootRun

## Available API Endpoints

| Method | Endpoint | Description |
|---|---|---|
| GET | /actuator/health | Overall application health |
| GET | /actuator/health/liveness | Application liveness |
| GET | /actuator/health/readiness | Application readiness |

Example request:

```bash
curl -i http://localhost:8080/actuator/health
```

Example response:

```json
{
  "groups": ["liveness", "readiness"],
  "status": "UP"
}
```

## Automated Testing

Execute all automated tests:

```bash
./gradlew clean test
```

The test report is generated at:

`build/reports/tests/test/index.html`

Current test coverage includes:

- Application context initialization
- Overall application health
- Liveness probe verification
- Readiness probe verification
- Internal health details protection

## Application Configuration

Application settings are maintained in:

`src/main/resources/application.properties`

The current configuration exposes only the Actuator health
endpoint and prevents disclosure of internal health details.

## Current Implementation

- [x] Spring Boot application initialization
- [x] Java 21 toolchain configuration
- [x] Gradle Wrapper configuration
- [x] Application health monitoring
- [x] Liveness and readiness probes
- [x] Automated health endpoint integration tests
- [x] Log ingestion API
- [x] Request validation and exception handling
- [x] Log retrieval by UUID
- [x] Log filtering by level and service name
- [x] Log ingestion unit and integration tests
- [x] Retrieval and exception handling integration tests
- [x] PostgreSQL database persistence
- [x] Spring Data JPA repositories
- [x] Flyway database migrations
- [x] Testcontainers integration testing
- [x] Incident retrieval REST APIs
- [x] Incident pagination and filtering
- [x] Transactional incident lifecycle management
- [x] Concurrent lifecycle update protection
- [x] Persistent incident lifecycle history
- [x] Incident history retrieval API

- [x] Spring Data JPA repositories
- [x] Flyway database migrations
- [x] Testcontainers integration testing
- [x] Log pagination and filtering
- [x] Configurable incident detection rules
- [x] Rule-based error-frequency detection
- [x] Scheduled incident detection
- [x] Database-level incident deduplication
- [x] Incident retrieval REST APIs
- [x] Incident pagination and filtering
- [x] Transactional incident lifecycle management
- [x] Concurrent lifecycle update protection
- [x] Persistent incident lifecycle history
- [x] Incident history retrieval API
- [ ] Log retention policies
- [ ] Multi-rule detection engine
- [ ] Incident correlation
- [ ] Machine learning anomaly detection
- [ ] Machine learning service integration
- [ ] AI-powered root cause analysis

- [x] Extensible multi-rule detection architecture
- [x] Independent detection rule transactions
- [x] Detection rule failure isolation
- [x] Same-service temporal incident correlation
- [x] Incident correlation REST API
- [x] Paginated related incident retrieval
- [ ] Persistent incident groups
- [ ] Cross-service dependency correlation

- [x] Configurable error-frequency detection
- [x] Configurable warning-frequency detection
- [x] Extensible multi-rule detection architecture
- [x] Strategy-based detection rule implementations
- [x] Shared frequency detection executor
- [x] Independent frequency-rule transactions
- [x] Detection rule failure isolation


- [ ] Log pagination and retention policies
- [ ] Rule-based incident detection
- [ ] AI-assisted incident investigation

## Development Status

Version: 0.0.1-SNAPSHOT

Status: Active development

Last updated: December 2, 2026


## API Documentation

See the [API Reference](../docs/api-reference.md)
for endpoint details, request fields and error responses.



## Incident Detection Configuration

The platform supports externally configurable incident
detection settings using Spring Boot configuration properties.

| Environment Variable | Default |
|---|---|
| AIOPS_DETECTION_ENABLED | true |
| AIOPS_ERROR_THRESHOLD | 50 |
| AIOPS_ERROR_WINDOW_MINUTES | 5 |
| AIOPS_ERROR_SEVERITY | HIGH |

Configuration values are validated during application startup.

Invalid thresholds, window sizes or severity values
prevent the application from starting.

The initial detection rule evaluates ERROR-level events
within configurable time windows.

Automatic incident creation is implemented separately
in the detection engine.


## Automatic Incident Detection

Enable the incident detection scheduler using:

    export AIOPS_DETECTION_SCHEDULING_ENABLED=true

Optional local testing configuration:

    export AIOPS_ERROR_THRESHOLD=3
    export AIOPS_ERROR_WINDOW_MINUTES=5

Start the backend after loading the database environment
variables.

The detector evaluates completed time windows every
30 seconds and creates incidents when a service reaches
the configured ERROR event threshold.

Duplicate incidents for the same service, rule and
window are prevented at the database level.

