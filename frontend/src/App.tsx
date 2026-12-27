import { Route, Routes } from 'react-router'
import { DashboardLayout } from './layouts/DashboardLayout'
import { OverviewPage } from './pages/OverviewPage'
import { LogExplorerPage } from './pages/LogExplorerPage'
import { IncidentManagementPage } from './pages/IncidentManagementPage'
import { IncidentDetailPage } from './pages/IncidentDetailPage'
import { IntelligencePage } from './pages/IntelligencePage'
import { ObservabilityPage } from './pages/ObservabilityPage'
import { NotFoundPage } from './pages/NotFoundPage'
import './incidents.css'
import './incident-details.css'
import './intelligence.css'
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
        <Route path="anomalies" element={<IntelligencePage mode="anomaly" />} />
        <Route path="root-cause" element={<IntelligencePage mode="rca" />} />
        <Route
          path="observability"
          element={<ObservabilityPage />}
        />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  )
}
