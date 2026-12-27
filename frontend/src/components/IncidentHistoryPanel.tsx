import { ArrowRight, History } from 'lucide-react'

import { IncidentStatusBadge } from './IncidentBadges'
import { UtcTimestamp } from './UtcTimestamp'

import { useIncidentHistory } from '../hooks/useIncidentDetails'

export function IncidentHistoryPanel({
  incidentId,
}: {
  incidentId: string
}) {
  const history = useIncidentHistory(incidentId)

  const events = [...(history.data ?? [])].sort(
    (first, second) =>
      Date.parse(first.transitionedAt) -
        Date.parse(second.transitionedAt) ||
      first.id - second.id,
  )

  return (
    <section
      className="panel investigation-panel"
      aria-labelledby="history-title"
      aria-busy={history.isFetching}
    >
      <div className="panel-header">
        <h2 id="history-title">Lifecycle history</h2>

        <button
          type="button"
          className="action-button"
          disabled={history.isFetching}
          onClick={() => void history.refetch()}
        >
          Refresh history
        </button>
      </div>

      {history.isPending && (
        <p className="query-status" role="status">
          Loading lifecycle history...
        </p>
      )}

      {history.isError && (
        <div className="query-error" role="alert">
          <div>
            <strong>Unable to load lifecycle history</strong>
            <p>{history.error.message}</p>
          </div>

          <button
            type="button"
            className="action-button"
            disabled={history.isFetching}
            onClick={() => void history.refetch()}
          >
            Retry history
          </button>
        </div>
      )}

      {history.data && !history.isError && (
        events.length === 0 ? (
          <div className="empty-state">
            <span className="empty-state-icon">
              <History size={28} aria-hidden="true" />
            </span>

            <h3>No lifecycle transitions recorded</h3>

            <p>
              Persisted acknowledgment and resolution events
              will appear here.
            </p>
          </div>
        ) : (
          <ol className="incident-timeline">
            {events.map((event) => (
              <li
                key={event.id}
                className="incident-timeline-item"
              >
                <span
                  className="timeline-marker"
                  aria-hidden="true"
                />

                <div className="timeline-event">
                  <div className="timeline-event-header">
                    <h3>
                      {event.action === 'ACKNOWLEDGE'
                        ? 'Incident acknowledged'
                        : 'Incident resolved'}
                    </h3>

                    <span className="timeline-date">
                      <UtcTimestamp value={event.transitionedAt} />
                    </span>
                  </div>

                  <div className="timeline-status-transition">
                    <IncidentStatusBadge
                      status={event.previousStatus}
                    />

                    <ArrowRight
                      size={15}
                      aria-hidden="true"
                    />

                    <IncidentStatusBadge
                      status={event.newStatus}
                    />
                  </div>
                </div>
              </li>
            ))}
          </ol>
        )
      )}
    </section>
  )
}
