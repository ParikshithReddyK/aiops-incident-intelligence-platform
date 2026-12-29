import {
  Activity,
  ArrowRight,
  BrainCircuit,
  FileText,
  ListChecks,
  TriangleAlert,
} from 'lucide-react'

import { Link } from 'react-router'

import { PageHeading } from '../components/PageHeading'
import { MetricCard } from '../components/MetricCard'
import { MonitoringLinks } from '../components/MonitoringLinks'
import { OperationsCharts } from '../components/OperationsCharts'

import {
  IncidentSeverityBadge,
  IncidentStatusBadge,
} from '../components/IncidentBadges'

import { useLogs } from '../hooks/useLogs'
import { useIncidents } from '../hooks/useIncidents'
import { DEFAULT_LOG_QUERY } from '../types/logs'

function countValue(query: {
  data?: { totalElements: number }
  isError: boolean
}): string {
  return query.data && !query.isError
    ? query.data.totalElements.toLocaleString()
    : '—'
}

export function OverviewPage() {
  const logs = useLogs({
    ...DEFAULT_LOG_QUERY,
    size: 1,
  })

  const openIncidents = useIncidents({
    page: 0,
    size: 1,
    status: 'OPEN',
  })

  const criticalIncidents = useIncidents({
    page: 0,
    size: 1,
    status: 'OPEN',
    severity: 'CRITICAL',
  })

  const incidentActivity = useIncidents({
    page: 0,
    size: 5,
  })

  const loadingTotals =
    logs.isPending ||
    openIncidents.isPending ||
    criticalIncidents.isPending || incidentActivity.isPending

  const totalsError =
    logs.isError ||
    openIncidents.isError ||
    criticalIncidents.isError || incidentActivity.isError

  function refreshTotals() {
    void Promise.all([
      logs.refetch(),
      openIncidents.refetch(),
      criticalIncidents.refetch(),
      incidentActivity.refetch(),
    ])
  }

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
          value={countValue(logs)}
          icon={FileText}
        />

        <MetricCard
          label="Open incidents"
          value={countValue(openIncidents)}
          icon={TriangleAlert}
          tone="amber"
        />

        <MetricCard
          label="Critical open incidents"
          value={countValue(criticalIncidents)}
          icon={Activity}
          tone="red"
        />

        <MetricCard
          label="Total incidents"
          value={countValue(incidentActivity)}
          icon={ListChecks}
          tone="purple"
        />
      </section>

      {loadingTotals && (
        <p className="query-status" role="status">
          Loading overview totals...
        </p>
      )}

      {totalsError && (
        <div className="query-error" role="alert">
          <p>Some operational totals are unavailable.</p>

          <button
            type="button"
            className="action-button"
            disabled={
              logs.isFetching ||
              openIncidents.isFetching ||
              criticalIncidents.isFetching || incidentActivity.isFetching
            }
            onClick={refreshTotals}
          >
            Retry totals
          </button>
        </div>
      )}

      <OperationsCharts />

      <div className="overview-grid">
        <section
          className="panel"
          aria-labelledby="incident-panel-title"
        >
          <div className="panel-header">
            <h2 id="incident-panel-title">
              Incident activity
            </h2>

            <Link className="text-link" to="/incidents">
              View incidents
              <ArrowRight size={16} aria-hidden="true" />
            </Link>
          </div>

          {incidentActivity.isPending && (
            <div className="empty-state" role="status">
              <p>Loading incident activity...</p>
            </div>
          )}

          {incidentActivity.isError && (
            <div className="query-error" role="alert">
              <p>Incident activity is unavailable.</p>

              <button
                type="button"
                className="action-button"
                disabled={incidentActivity.isFetching}
                onClick={() => void incidentActivity.refetch()}
              >
                Retry incidents
              </button>
            </div>
          )}

          {incidentActivity.data && !incidentActivity.isError && (
            incidentActivity.data.content.length > 0 ? (
              <ul className="overview-incident-list">
                {incidentActivity.data.content.map((incident) => (
                  <li
                    key={incident.id}
                    className="overview-incident-item"
                  >
                    <div className="overview-incident-text">
                      <Link
                        className="incident-title-link"
                        to={`/incidents/${encodeURIComponent(incident.id)}`}
                      >
                        {incident.title}
                      </Link>

                      <span>{incident.serviceName}</span>
                    </div>

                    <div className="overview-incident-badges">
                      <IncidentSeverityBadge
                        severity={incident.severity}
                      />

                      <IncidentStatusBadge
                        status={incident.status}
                      />
                    </div>
                  </li>
                ))}
              </ul>
            ) : (
              <div className="empty-state">
                <span className="empty-state-icon">
                  <Activity size={30} aria-hidden="true" />
                </span>

                <h3>No detected incidents</h3>

                <p>
                  Detected incidents will appear here
                  when they are recorded by the backend.
                </p>
              </div>
            )
          )}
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
