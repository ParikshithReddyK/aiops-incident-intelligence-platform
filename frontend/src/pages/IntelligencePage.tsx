import { useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { PageHeading } from '../components/PageHeading'
import { IncidentSeverityBadge, IncidentStatusBadge } from '../components/IncidentBadges'
import { UtcTimestamp } from '../components/UtcTimestamp'
import { AnomalyEvidencePanel, RootCausePanel } from '../components/IntelligencePanels'
import { useIncidents } from '../hooks/useIncidents'
import { useIncidentDetail } from '../hooks/useIncidentDetails'
import { isIncidentId } from '../api/incidentDetails'

type Mode = 'anomaly' | 'rca'

function IncidentChooser({ mode }: { mode: Mode }) {
  const [page, setPage] = useState(0)
  const query = useIncidents({ page, size: 20 })
  return (
    <section className="panel intel-panel" aria-labelledby="select-incident-heading">
      <h2 id="select-incident-heading">Select an incident</h2>
      {mode === 'anomaly' && (
        <p className="intel-muted">
          All incident types are listed. Anomaly evidence is shown only when a stored record exists.
        </p>
      )}
      {query.isPending ? (
        <p role="status">Loading incidents...</p>
      ) : query.isError ? (
        <div className="query-error" role="alert">
          <p>{query.error.message}</p>
          <button type="button" className="action-button" disabled={query.isFetching}
            onClick={() => void query.refetch()}>Retry incidents</button>
        </div>
      ) : (
        <>
          {query.data.content.length === 0 ? (
            <p role="status">No incidents found on this page.</p>
          ) : (
            <ul className="intel-incident-list">
              {query.data.content.map((incident) => (
                <li key={incident.id}>
                  <div className="intel-section-title">
                    <Link to={'?incidentId=' + encodeURIComponent(incident.id)}>
                      {incident.title}
                    </Link>
                    <div className="incident-summary-badges">
                      <IncidentSeverityBadge severity={incident.severity} />
                      <IncidentStatusBadge status={incident.status} />
                    </div>
                  </div>
                  <p>{incident.serviceName} · {incident.ruleCode}</p>
                  <span className="intel-muted"><UtcTimestamp value={incident.detectedAt} /></span>
                </li>
              ))}
            </ul>
          )}
          <div className="intel-section-title">
            <span>
              {query.data.totalPages === 0 ? 'No result pages' :
                'Page ' + (page + 1) + ' of ' + query.data.totalPages}
            </span>
            <div className="intel-actions">
              <button type="button" className="action-button"
                disabled={page === 0 || query.isFetching}
                onClick={() => setPage((current) => Math.max(0, current - 1))}>
                Previous
              </button>
              <button type="button" className="action-button"
                disabled={query.data.last || query.isFetching}
                onClick={() => setPage((current) => current + 1)}>
                Next
              </button>
            </div>
          </div>
        </>
      )}
    </section>
  )
}

function SelectedIncident({ id, mode }: { id: string; mode: Mode }) {
  const detail = useIncidentDetail(id)
  return (
    <>
      <Link className="incident-back-link" to={mode === 'anomaly' ? '/anomalies' : '/root-cause'}>
        Choose another incident
      </Link>
      {detail.isPending ? (
        <div className="panel intel-panel" role="status">Loading selected incident...</div>
      ) : detail.isError ? (
        <div className="query-error" role="alert">
          <p>{detail.error.message}</p>
          <button type="button" className="action-button" disabled={detail.isFetching}
            onClick={() => void detail.refetch()}>Retry incident</button>
        </div>
      ) : (
        <>
          <section className="panel intel-panel" aria-label="Selected incident">
            <div className="intel-section-title">
              <h2>{detail.data.title}</h2>
              <Link className="action-button"
                to={'/incidents/' + encodeURIComponent(detail.data.id)}>
                Incident details
              </Link>
            </div>
            <dl className="intel-metrics">
              <div><dt>Service</dt><dd>{detail.data.serviceName}</dd></div>
              <div><dt>Detection rule</dt><dd>{detail.data.ruleCode}</dd></div>
              <div><dt>Window start</dt><dd><UtcTimestamp value={detail.data.windowStart} /></dd></div>
              <div><dt>Window end</dt><dd><UtcTimestamp value={detail.data.windowEnd} /></dd></div>
            </dl>
          </section>
          {mode === 'anomaly' ? <AnomalyEvidencePanel incident={detail.data} /> :
            <RootCausePanel incident={detail.data} />}
        </>
      )}
    </>
  )
}

export function IntelligencePage({ mode }: { mode: Mode }) {
  const [params] = useSearchParams()
  const id = params.get('incidentId')
  const title = mode === 'anomaly' ? 'Anomaly detection' : 'Root cause analysis'
  const description = mode === 'anomaly'
    ? 'Inspect statistical and Isolation Forest anomaly evidence.'
    : 'Explore evidence-based explanations for detected incidents.'
  return (
    <>
      <PageHeading title={title} description={description} />
      {id == null ? <IncidentChooser key={mode} mode={mode} /> :
        !isIncidentId(id) ? (
          <div className="panel intel-panel" role="alert">
            <p>Invalid incident ID. Select an incident to continue.</p>
            <Link to={mode === 'anomaly' ? '/anomalies' : '/root-cause'}>
              Browse incidents
            </Link>
          </div>
        ) : <SelectedIncident key={mode + ':' + id.toLowerCase()} id={id.toLowerCase()} mode={mode} />}
    </>
  )
}
