import {
  Activity,
  ArrowRight,
  BrainCircuit,
  FileText,
  Info,
  TriangleAlert,
} from 'lucide-react'

import { Link } from 'react-router'

import { PageHeading } from '../components/PageHeading'
import { MetricCard } from '../components/MetricCard'
import { MonitoringLinks } from '../components/MonitoringLinks'
import { useLogs } from '../hooks/useLogs'
import { DEFAULT_LOG_QUERY } from '../types/logs'

export function OverviewPage() {
  const logs = useLogs({
    ...DEFAULT_LOG_QUERY,
    size: 1,
  })

  const totalLogs =
    logs.data && !logs.isError
      ? logs.data.totalElements.toLocaleString()
      : '—'

  return (
    <>
      <PageHeading
        title="Operations overview"
        description="Monitor application logs, investigate incidents and analyze operational anomalies."
      />

      <section
        className="metric-grid"
        aria-label="Operational summary"
      >
        <MetricCard
          label="Total log events"
          value={totalLogs}
          icon={FileText}
        />

        <MetricCard
          label="Open incidents"
          value="—"
          icon={TriangleAlert}
          tone="amber"
        />

        <MetricCard
          label="Critical incidents"
          value="—"
          icon={Activity}
          tone="red"
        />

        <MetricCard
          label="ML anomalies"
          value="—"
          icon={BrainCircuit}
          tone="purple"
        />
      </section>

      {logs.isPending && (
        <p className="query-status" role="status">
          Loading log totals...
        </p>
      )}

      {logs.isError && (
        <div className="query-error" role="alert">
          <p>Log totals are temporarily unavailable.</p>

          <button
            className="action-button"
            onClick={() => void logs.refetch()}
            disabled={logs.isFetching}
          >
            Retry
          </button>
        </div>
      )}

      <div className="information-banner">
        <Info size={19} aria-hidden="true" />

        <p>
          Incident and anomaly metrics will become available
          after their frontend API integration.
        </p>
      </div>

      <div className="overview-grid">
        <section
          className="panel"
          aria-labelledby="incident-panel-title"
        >
          <div className="panel-header">
            <h2 id="incident-panel-title">Incident activity</h2>

            <Link className="text-link" to="/incidents">
              View incidents
              <ArrowRight size={16} aria-hidden="true" />
            </Link>
          </div>

          <div className="empty-state">
            <span className="empty-state-icon">
              <Activity size={30} aria-hidden="true" />
            </span>

            <h3>Incident data unavailable</h3>

            <p>
              Detected incidents and lifecycle updates will
              appear here after incident API integration.
            </p>
          </div>
        </section>

        <section
          className="panel"
          aria-labelledby="monitoring-panel-title"
        >
          <div className="panel-header">
            <h2 id="monitoring-panel-title">
              Operational monitoring
            </h2>
          </div>

          <MonitoringLinks />
        </section>
      </div>

      <section
        className="panel quick-actions"
        aria-labelledby="investigation-title"
      >
        <div className="panel-header">
          <h2 id="investigation-title">Investigate</h2>
        </div>

        <div className="investigation-grid">
          <Link className="investigation-link" to="/logs">
            <FileText size={22} aria-hidden="true" />

            <div>
              <strong>Explore application logs</strong>
              <span>Search and filter service events.</span>
            </div>

            <ArrowRight size={17} aria-hidden="true" />
          </Link>

          <Link className="investigation-link" to="/anomalies">
            <BrainCircuit size={22} aria-hidden="true" />

            <div>
              <strong>Investigate anomalies</strong>
              <span>Inspect anomaly detection evidence.</span>
            </div>

            <ArrowRight size={17} aria-hidden="true" />
          </Link>
        </div>
      </section>
    </>
  )
}
