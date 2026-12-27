import { useState } from 'react'
import { Link } from 'react-router'

import {
  ChevronLeft,
  ChevronRight,
  Network,
} from 'lucide-react'

import {
  IncidentSeverityBadge,
  IncidentStatusBadge,
} from './IncidentBadges'

import { UtcTimestamp } from './UtcTimestamp'
import { useRelatedIncidents } from '../hooks/useIncidentDetails'
import { DEFAULT_CORRELATION_QUERY } from '../types/incidentDetails'

export function RelatedIncidentsPanel({
  incidentId,
}: {
  incidentId: string
}) {
  const [page, setPage] = useState(0)

  const related = useRelatedIncidents(incidentId, {
    ...DEFAULT_CORRELATION_QUERY,
    page,
  })

  const data = related.data

  return (
    <section
      className="panel investigation-panel"
      aria-labelledby="correlation-title"
      aria-busy={related.isFetching}
    >
      <div className="panel-header">
        <h2 id="correlation-title">Related incidents</h2>

        <button
          type="button"
          className="action-button"
          disabled={related.isFetching}
          onClick={() => void related.refetch()}
        >
          Refresh related
        </button>
      </div>

      {related.isPending && (
        <p className="query-status" role="status">
          Loading related incidents...
        </p>
      )}

      {related.isError && (
        <div className="query-error" role="alert">
          <div>
            <strong>Unable to load related incidents</strong>
            <p>{related.error.message}</p>
          </div>

          <button
            type="button"
            className="action-button"
            disabled={related.isFetching}
            onClick={() => void related.refetch()}
          >
            Retry related
          </button>
        </div>
      )}

      {data && !related.isError && (
        <>
          <div className="correlation-summary">
            <p>
              {data.totalElements.toLocaleString()} related incidents
            </p>

            <dl>
              <div>
                <dt>Service</dt>
                <dd>{data.serviceName}</dd>
              </div>

              <div>
                <dt>Correlation type</dt>
                <dd>{data.correlationType}</dd>
              </div>

              <div>
                <dt>Maximum window gap</dt>
                <dd>{data.maxGapMinutes} minutes</dd>
              </div>
            </dl>

            <p className="correlation-note">
              Temporal and service-based correlation identifies
              related events. It does not establish causation.
            </p>
          </div>

          {data.content.length === 0 ? (
            <div className="empty-state">
              <span className="empty-state-icon">
                <Network size={28} aria-hidden="true" />
              </span>

              <h3>No related incidents on this page</h3>

              <p>
                {data.totalElements > 0
                  ? 'Return to a previous page.'
                  : 'No incidents matched the correlation criteria.'}
              </p>
            </div>
          ) : (
            <ul className="related-incident-list">
              {data.content.map((incident) => (
                <li
                  className="related-incident-item"
                  key={incident.id}
                >
                  <div className="related-incident-heading">
                    <Link
                      className="incident-title-link"
                      to={`/incidents/${encodeURIComponent(incident.id)}`}
                    >
                      {incident.title}
                    </Link>

                    <div className="related-incident-badges">
                      <IncidentSeverityBadge
                        severity={incident.severity}
                      />

                      <IncidentStatusBadge
                        status={incident.status}
                      />
                    </div>
                  </div>

                  <p className="related-incident-rule">
                    {incident.ruleCode}
                    {' · '}
                    {incident.eventCount.toLocaleString()} events
                  </p>

                  <div className="related-incident-window">
                    <span>
                      <UtcTimestamp value={incident.windowStart} />
                    </span>

                    <span aria-hidden="true">→</span>

                    <span>
                      <UtcTimestamp value={incident.windowEnd} />
                    </span>
                  </div>
                </li>
              ))}
            </ul>
          )}

          <div className="pagination">
            <p>
              {data.totalPages === 0
                ? 'No pages'
                : `Page ${data.page + 1} of ${data.totalPages}`}
            </p>

            <div className="pagination-actions">
              <button
                type="button"
                className="action-button"
                disabled={data.first || related.isFetching}
                onClick={() =>
                  setPage(Math.max(0, data.page - 1))
                }
              >
                <ChevronLeft size={16} aria-hidden="true" />
                Previous
              </button>

              <button
                type="button"
                className="action-button"
                disabled={data.last || related.isFetching}
                onClick={() => setPage(data.page + 1)}
              >
                Next
                <ChevronRight size={16} aria-hidden="true" />
              </button>
            </div>
          </div>
        </>
      )}
    </section>
  )
}
