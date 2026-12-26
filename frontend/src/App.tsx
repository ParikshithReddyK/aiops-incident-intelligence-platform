import { Route, Routes } from 'react-router'

import { DashboardLayout } from './layouts/DashboardLayout'
import { OverviewPage } from './pages/OverviewPage'
import { FeaturePage } from './pages/FeaturePage'
import { ObservabilityPage } from './pages/ObservabilityPage'
import { NotFoundPage } from './pages/NotFoundPage'

export default function App() {
  return (
    <Routes>
      <Route element={<DashboardLayout />}>
        <Route index element={<OverviewPage />} />

        <Route
          path="logs"
          element={
            <FeaturePage
              title="Log explorer"
              description="Search, filter and inspect application log events."
            />
          }
        />

        <Route
          path="incidents"
          element={
            <FeaturePage
              title="Incidents"
              description="Investigate and manage detected operational incidents."
            />
          }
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
