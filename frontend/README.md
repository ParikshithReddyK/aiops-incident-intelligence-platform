# AIOps Incident Intelligence Frontend

The web application for the AIOps Incident Intelligence Platform.

## Technology Stack

- React
- TypeScript
- Vite
- Tailwind CSS
- React Router
- TanStack Query
- Lucide React
- Vitest
- React Testing Library

## Prerequisites

- Node.js 24.x
- npm
- Running Spring Boot backend for live data
- Running PostgreSQL database

## Install Dependencies

    npm ci

The dependency lock file provides reproducible installation.

## Development Server

    npm run dev

Open:

    http://127.0.0.1:5173/

The development server listens on the loopback interface.

## Backend Integration

Vite forwards same-origin requests to:

    http://127.0.0.1:8080

Proxy paths:

- /api/*
- /actuator/health

Production deployment requires a separate reverse proxy,
authentication and SPA route fallback.

## Application Routes

| Route | Purpose |
| --- | --- |
| / | Operations overview |
| /logs | Log explorer |
| /incidents | Incident management |
| /incidents/:incidentId | Incident investigation |
| /anomalies | Anomaly detection |
| /root-cause | Root cause analysis |
| /observability | Monitoring tools |

Unknown routes render the application not-found page.

Malformed incident identifiers are rejected before an
incident API request is issued.

## Operations Overview

The overview displays:

- Total stored log events
- Incidents with OPEN status
- CRITICAL incidents with OPEN status
- Incident activity with links to investigation pages
- Links to monitoring tools

Counts come from backend pagination metadata.

ML anomaly totals remain unavailable pending evidence integration.

## Log Explorer

Endpoint:

    GET /api/v1/logs/page

Features:

- Exact service name filtering
- Log level filtering
- Time-range filtering
- Server-side pagination
- Timestamp sorting
- Configurable page size
- Loading, empty and error states
- Manual refresh

Time filters use browser-local time converted to UTC.
The start timestamp is inclusive and the end is exclusive.
Displayed timestamps use UTC.

## Incident Management

Endpoints:

    GET /api/v1/incidents
    PATCH /api/v1/incidents/{id}/acknowledge
    PATCH /api/v1/incidents/{id}/resolve

The interface supports:

- Status, severity and service name filtering
- Pagination
- Incident acknowledgment and resolution
- Confirmation before lifecycle changes
- Links to individual incident investigation pages

The sequential UI workflow is:

    OPEN -> ACKNOWLEDGED -> RESOLVED

The backend validates lifecycle transitions and persists
the incident state and audit history.

The frontend does not optimistically change incident statuses.
Related incident queries are invalidated after mutations settle,
including failed requests.

Mutations are not automatically retried.

## Incident Investigation

Endpoints:

    GET /api/v1/incidents/{id}
    GET /api/v1/incidents/{id}/history
    GET /api/v1/incidents/{id}/related

Investigation pages display:

- Incident title and description
- Severity and status
- Service and detection rule
- Event count
- Detection window boundaries
- Detection timestamp
- Incident identifier
- Persisted lifecycle history
- Related incidents

Lifecycle history is displayed chronologically.
Empty history responses do not generate simulated audit entries.

Related incidents use the backend default maximum window
gap of 10 minutes and server-side pagination.

Related incident navigation resets the pagination state.

Temporal and service-based correlation does not establish
root causation.

The detail, history and correlation queries have separate
loading and error handling.

Investigation pages are read-only. Lifecycle mutations remain
available through the incident management dashboard.

## Backend Health

    GET /actuator/health

The health indicator refreshes periodically while the
application is active.

Backend health does not independently establish the health
of every external intelligence or monitoring service.

## REST API Client

The client handles:

- Network failures
- HTTP errors
- Invalid JSON
- Runtime response validation
- Incident identifier validation
- Cancellation of inactive queries
- Query caching and invalidation

## Quality Checks

    npm run typecheck
    npm test
    npm run build

Frontend tests use mocked API responses and do not require
a running backend, database or Docker containers.

Preview the production build:

    npm run preview

## Local Monitoring

Grafana:

    http://127.0.0.1:3000/d/aiops-operations/

Prometheus:

    http://127.0.0.1:9090/targets

Monitoring containers must be running.

## Implementation Status

- [x] React and TypeScript application
- [x] Responsive dashboard layout
- [x] Client-side routing
- [x] Type-safe REST API integration
- [x] Runtime response validation
- [x] Query caching and invalidation
- [x] Live backend health monitoring
- [x] Live log exploration
- [x] Incident dashboard statistics
- [x] Incident filtering and pagination
- [x] Incident lifecycle management
- [x] Incident investigation pages
- [x] Persisted lifecycle history visualization
- [x] Related incident visualization and navigation
- [x] Automated frontend tests
- [ ] ML anomaly evidence visualization
- [ ] Root cause analysis visualization
- [ ] Authentication and authorization

The frontend is currently intended for local development.

Generated dependencies and build artifacts are excluded from
version control.
