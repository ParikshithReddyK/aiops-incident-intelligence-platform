# AIOps Incident Intelligence Frontend

The web application for the AIOps Incident Intelligence Platform.

## Technology Stack

- React
- TypeScript
- Vite
- Tailwind CSS
- React Router
- Lucide React
- Vitest
- React Testing Library

## Prerequisites

- Node.js 24.x
- npm

## Install Dependencies

From the frontend directory:

    npm ci

The package-lock.json file provides reproducible dependency
installation.

## Development Server

    npm run dev

Open:

    http://127.0.0.1:5173/

The development server listens on the local loopback
interface only.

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

## Quality Checks

Run TypeScript validation:

    npm run typecheck

Run automated tests:

    npm test

Create a production build:

    npm run build

Preview the production build locally:

    npm run preview

The generated production files are stored in dist/.

Production hosting must support SPA route fallback to
index.html.

## Local Monitoring

Grafana:

    http://127.0.0.1:3000/d/aiops-operations/

Prometheus:

    http://127.0.0.1:9090/targets

These links require the local monitoring containers
to be running.

## Implementation Status

- [x] React and TypeScript application foundation
- [x] Responsive application layout
- [x] Client-side routing
- [x] Reusable UI components
- [x] Monitoring tool navigation
- [x] Automated frontend tests
- [ ] Backend REST API integration
- [ ] Live operational metrics
- [ ] Log exploration and filtering
- [ ] Incident lifecycle management
- [ ] Anomaly evidence visualization
- [ ] Root cause analysis visualization
- [ ] Authentication and authorization

The initial frontend does not display simulated operational
statistics. Metric values remain unavailable until backend
integration is implemented.

The monitoring URLs currently target local development.
Production deployment will require environment-specific
configuration and appropriate access controls.

Generated dependencies and build artifacts are excluded
from version control.
