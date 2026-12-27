import { Link, useParams } from 'react-router'
import { ArrowLeft, RefreshCw } from 'lucide-react'
import { PageHeading } from '../components/PageHeading'
import {
  IncidentSeverityBadge,
  IncidentStatusBadge,
} from '../components/IncidentBadges'
import { UtcTimestamp } from '../components/UtcTimestamp'
import { IncidentHistoryPanel } from '../components/IncidentHistoryPanel'
import { RelatedIncidentsPanel } from '../components/RelatedIncidentsPanel'
import { ApiError } from '../api/http'
import { isIncidentId } from '../api/incidentDetails'
import { useIncidentDetail } from '../hooks/useIncidentDetails'
function BackToIncidents() {
  return (
    <Link className="incident-back-link" to="/incidents">
      <ArrowLeft size={16} aria-hidden="true" />
      Back to incidents
    </Link>
  )
}
function IncidentDetailContent({
  incidentId,
}: {
  incidentId: string
}) {
  const detail = useIncidentDetail(incidentId)
  if (detail.isPending) {
    return (
      <>
        <BackToIncidents />
        <PageHeading
          title="Incident details"
          description="Retrieving incident information."
        />
        <div className="panel empty-state" role="status">
          <p>Loading incident details...</p>
        </div>
      </>
    )
  }
  if (detail.isError) {
    const notFound =
      detail.error instanceof ApiError &&
      detail.error.status === 404
    return (
      <>
        <BackToIncidents />
        <PageHeading
          title={notFound ? 'Incident not found' : 'Incident details'}
          description={
            notFound
              ? 'The requested incident is unavailable.'
              : 'The incident could not be retrieved.'
          }
        />
        <div className="query-error" role="alert">
          <p>{detail.error.message}</p>
          {!notFound && (
            <button
              type="button"
              className="action-button"
              disabled={detail.isFetching}
              onClick={() => void detail.refetch()}
            >
              Retry details
            </button>
          )}
        </div>
      </>
    )
  }
  const incident = detail.data
  return (
    <>
      <BackToIncidents />
      <div className="incident-detail-heading">
        <PageHeading
          title={incident.title}
          description={incident.description}
        />
        <button
          type="button"
          className="action-button"
          disabled={detail.isFetching}
          onClick={() => void detail.refetch()}
        >
          <RefreshCw size={15} aria-hidden="true" />
          Refresh details
        </button>
      </div>
      <section
        className="panel incident-detail-summary"
        aria-labelledby="incident-summary-title"
      >
        <div className="panel-header">
          <h2 id="incident-summary-title">
            Incident summary
          </h2>
          <div className="incident-summary-badges">
            <IncidentSeverityBadge
              severity={incident.severity}
            />
            <IncidentStatusBadge
              status={incident.status}
            />
          </div>
        </div>
        <dl className="incident-metadata">
          <div>
            <dt>Service</dt>
            <dd>{incident.serviceName}</dd>
          </div>
          <div>
            <dt>Detection rule</dt>
            <dd>{incident.ruleCode}</dd>
          </div>
          <div>
            <dt>Event count</dt>
            <dd className="incident-detail-event-count">
              {incident.eventCount.toLocaleString()}
            </dd>
          </div>
          <div>
            <dt>Window start (UTC)</dt>
            <dd>
              <UtcTimestamp value={incident.windowStart} />
            </dd>
          </div>
          <div>
            <dt>Window end (UTC)</dt>
            <dd>
              <UtcTimestamp value={incident.windowEnd} />
            </dd>
          </div>
          <div>
            <dt>Detected at (UTC)</dt>
            <dd>
              <UtcTimestamp value={incident.detectedAt} />
            </dd>
          </div>
          <div className="incident-metadata-id">
            <dt>Incident ID</dt>
            <dd>{incident.id}</dd>
          </div>
        </dl>
      </section>
      <section className="panel intel-panel" aria-labelledby="incident-intelligence-title">
        <h2 id="incident-intelligence-title">Incident intelligence</h2>
        <div className="intel-actions">
          <Link className="action-button" to={'/anomalies?incidentId=' + encodeURIComponent(incident.id)}>
            View anomaly evidence
          </Link>
          <Link className="action-button" to={'/root-cause?incidentId=' + encodeURIComponent(incident.id)}>
            Explore root cause analysis
          </Link>
        </div>
      </section>
      <IncidentHistoryPanel incidentId={incident.id} />
      <RelatedIncidentsPanel incidentId={incident.id} />
    </>
  )
}
export function IncidentDetailPage() {
  const { incidentId } = useParams()
  if (!incidentId || !isIncidentId(incidentId)) {
    return (
      <>
        <BackToIncidents />
        <PageHeading
          title="Invalid incident ID"
          description="Select a valid incident from the incident dashboard."
        />
      </>
    )
  }
  const normalizedId = incidentId.toLowerCase()
  return (
    <IncidentDetailContent
      key={normalizedId}
      incidentId={normalizedId}
    />
  )
}
