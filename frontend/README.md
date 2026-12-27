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

Production deployment requires a separately configured reverse
proxy, authentication and SPA route fallback.

## Application Routes

| Route | Purpose |
| --- | --- |
| / | Operations overview |
| /logs | Log explorer |
| /incidents | Incident management |
| /anomalies | Anomaly detection |
| /root-cause | Root cause analysis |
| /observability | Monitoring tools |

Unknown routes render the application not-found page.

## Operations Overview

The overview displays:

- Total stored log events
- Incidents with OPEN status
- CRITICAL incidents with OPEN status
- Incident activity
- Links to monitoring tools

Counts are retrieved from backend pagination metadata rather
than computed from the displayed rows.

ML anomaly totals remain unavailable pending evidence integration.

## Live Log Explorer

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

The start timestamp is inclusive and the end timestamp
is exclusive. Displayed log timestamps use UTC.

## Incident Management

Endpoints:

    GET /api/v1/incidents
    PATCH /api/v1/incidents/{id}/acknowledge
    PATCH /api/v1/incidents/{id}/resolve

Supported statuses:

- OPEN
- ACKNOWLEDGED
- RESOLVED

Supported severities:

- LOW
- MEDIUM
- HIGH
- CRITICAL

Incidents support service name, status and severity filtering,
pagination and manual refresh.

The interface exposes acknowledgment for OPEN incidents
and resolution for ACKNOWLEDGED incidents.

Each lifecycle action requires explicit confirmation.

Lifecycle changes are persisted by the backend, which validates
all transitions and maintains the audit history.

The frontend does not optimistically change incident statuses.
Related incident queries are invalidated after mutations settle,
including failed requests.

Mutations are not automatically retried.

## Backend Health

    GET /actuator/health

The health indicator refreshes periodically while the application
is active. It does not independently establish the health of all
external intelligence and monitoring services.

## API Client

The client handles:

- Network failures
- HTTP errors
- Invalid JSON
- Runtime response validation
- Request cancellation
- Query caching and invalidation

## Quality Checks

    npm run typecheck
    npm test
    npm run build

Frontend tests use mocked API responses and do not require
a running backend, database or Docker containers.

Preview the generated production build locally:

    npm run preview

## Local Monitoring

Grafana:

    http://127.0.0.1:3000/d/aiops-operations/

Prometheus:

    http://127.0.0.1:9090/targets

Monitoring containers must be running.

## Implementation Status

- [x] React and TypeScript frontend foundation
- [x] Responsive dashboard layout
- [x] Client-side routing
- [x] Reusable UI components
- [x] Typed REST API integration
- [x] Runtime response validation
- [x] TanStack Query caching
- [x] Backend health monitoring
- [x] Live log exploration
- [x] Server-side log filtering and pagination
- [x] Live incident dashboard statistics
- [x] Incident filtering and pagination
- [x] Incident lifecycle management
- [x] Lifecycle confirmation and query invalidation
- [x] Automated frontend tests
- [ ] Incident detail view
- [ ] Incident audit history visualization
- [ ] Incident correlation visualization
- [ ] ML anomaly evidence visualization
- [ ] Root cause analysis visualization
- [ ] Authentication and authorization

The frontend is currently intended for local development.

Generated dependencies and build artifacts are excluded from
version control.
