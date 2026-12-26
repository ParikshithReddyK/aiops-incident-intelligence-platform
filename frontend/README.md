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
- Running PostgreSQL database for persistent log retrieval

## Install Dependencies

    npm ci

The package-lock.json file provides reproducible dependency
installation.

## Start the Development Server

    npm run dev

Open:

    http://127.0.0.1:5173/

The server listens on the local loopback interface.

## Backend Integration

The frontend makes same-origin requests using relative paths.

Vite forwards API requests to:

    http://127.0.0.1:8080

Supported proxy paths:

- /api/*
- /actuator/health

The development and preview proxies avoid requiring additional
backend CORS configuration for this local setup.

Production deployment requires a separately configured reverse
proxy, appropriate authentication and SPA route fallback.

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

## Live Log Explorer

The log explorer uses:

    GET /api/v1/logs/page

Supported features:

- Exact service name filtering
- Log level filtering
- Time-range filtering
- Server-side pagination
- Timestamp sorting
- Configurable page size
- Manual refresh
- Loading, empty and error states

Date and time filters are entered in the browser's local time
zone and converted to UTC before transmission.

The start timestamp is inclusive. The end timestamp is exclusive.

Log timestamps are displayed in UTC.

Supported log levels:

- TRACE
- DEBUG
- INFO
- WARN
- ERROR

## Backend Health Monitoring

The health indicator retrieves:

    GET /actuator/health

Health is refreshed periodically while the application is active.

Backend health does not independently verify the health of every
external intelligence or monitoring service.

## API Client

The HTTP client handles network failures, HTTP errors and invalid
JSON responses.

Successful log page responses are validated at runtime.

TanStack Query provides request caching, asynchronous query
management and cancellation when queries become inactive.

## Quality Checks

    npm run typecheck
    npm test
    npm run build

Frontend tests use mocked API responses and do not require
a running backend, database or Docker containers.

Preview the production build locally:

    npm run preview

## Local Monitoring

Grafana:

    http://127.0.0.1:3000/d/aiops-operations/

Prometheus:

    http://127.0.0.1:9090/targets

These links require the monitoring containers to be running.

## Implementation Status

- [x] React and TypeScript application foundation
- [x] Responsive application layout
- [x] Client-side routing
- [x] Reusable UI components
- [x] Monitoring tool navigation
- [x] Type-safe REST API client
- [x] Runtime response validation
- [x] TanStack Query integration
- [x] Live backend health indicator
- [x] Live total log count
- [x] Log exploration and filtering
- [x] Server-side log pagination and sorting
- [x] Automated frontend tests
- [ ] Live incident and anomaly metrics
- [ ] Incident lifecycle management
- [ ] Anomaly evidence visualization
- [ ] Root cause analysis visualization
- [ ] Authentication and authorization

Remaining dashboard metrics are displayed as unavailable until
their corresponding backend integrations are implemented.

This application is currently intended for local development.

Generated dependencies and build artifacts are excluded from
version control.
