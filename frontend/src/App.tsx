import { Route, Routes } from 'react-router'

import { DashboardLayout } from './layouts/DashboardLayout'
import { OverviewPage } from './pages/OverviewPage'
import { LogExplorerPage } from './pages/LogExplorerPage'
import { IncidentManagementPage } from './pages/IncidentManagementPage'
import { IncidentDetailPage } from './pages/IncidentDetailPage'
import { FeaturePage } from './pages/FeaturePage'
import { ObservabilityPage } from './pages/ObservabilityPage'
import { NotFoundPage } from './pages/NotFoundPage'

import './incidents.css'
import './incident-details.css'

export default function App() {
  return (
    <Routes>
      <Route element={<DashboardLayout />}>
        <Route index element={<OverviewPage />} />

        <Route
          path="logs"
          element={<LogExplorerPage />}
        />

        <Route
          path="incidents"
          element={<IncidentManagementPage />}
        />

        <Route
          path="incidents/:incidentId"
          element={<IncidentDetailPage />}
        />

        <Route
          path="anomalies"
          element={
            <FeaturePage
              title="Anomaly detection"
              description="Inspect statistical and Isolation Forest anomaly evidence."
            />
          }
        />

        <Route
          path="root-cause"
          element={
            <FeaturePage
              title="Root cause analysis"
              description="Explore evidence-based explanations for detected incidents."
            />
          }
        />

        <Route
          path="observability"
          element={<ObservabilityPage />}
        />

        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  )
}
