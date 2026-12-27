import { Link } from 'react-router'

import {
  IncidentSeverityBadge,
  IncidentStatusBadge,
} from './IncidentBadges'

import { UtcTimestamp } from './UtcTimestamp'

import type {
  Incident,
  IncidentAction,
  IncidentTransition,
} from '../types/incidents'

interface IncidentTableProps {
  incidents: Incident[]
  selectedAction: IncidentTransition | null
  busy: boolean
  onRequest: (transition: IncidentTransition) => void
  onConfirm: () => void
  onCancel: () => void
}

function availableAction(
  incident: Incident,
): IncidentAction | null {
  switch (incident.status) {
    case 'OPEN':
      return 'acknowledge'

    case 'ACKNOWLEDGED':
      return 'resolve'

    case 'RESOLVED':
      return null
  }
}

export function IncidentTable({
  incidents,
  selectedAction,
  busy,
  onRequest,
  onConfirm,
  onCancel,
}: IncidentTableProps) {
  return (
    <div
      className="log-table-scroll"
      role="region"
      aria-label="Incident search results"
      tabIndex={0}
    >
      <table className="incident-table">
        <caption className="sr-only">
          Detected operational incidents
        </caption>

        <thead>
          <tr>
            <th scope="col">Incident</th>
            <th scope="col">Service</th>
            <th scope="col">Severity</th>
            <th scope="col">Status</th>
            <th scope="col">Events</th>
            <th scope="col">Detected (UTC)</th>
            <th scope="col">Actions</th>
          </tr>
        </thead>

        <tbody>
          {incidents.map((incident) => {
            const action = availableAction(incident)

            const selected =
              selectedAction?.id === incident.id
                ? selectedAction
                : null

            const statusChanged =
              selected !== null &&
              selected.action !== action

            return (
              <tr key={incident.id}>
                <td className="incident-title-cell">
                  <Link
                    className="incident-title-link"
                    to={`/incidents/${encodeURIComponent(incident.id)}`}
                  >
                    {incident.title}
                  </Link>

                  <p className="incident-description">
                    {incident.description}
                  </p>

                  <span className="incident-rule-code">
                    {incident.ruleCode}
                  </span>

                  <span className="log-event-id">
                    {incident.id}
                  </span>
                </td>

                <td className="log-service">
                  {incident.serviceName}
                </td>

                <td>
                  <IncidentSeverityBadge
                    severity={incident.severity}
                  />
                </td>

                <td>
                  <IncidentStatusBadge
                    status={incident.status}
                  />
                </td>

                <td className="incident-event-count">
                  {incident.eventCount.toLocaleString()}
                </td>

                <td className="log-timestamp">
                  <UtcTimestamp value={incident.detectedAt} />
                </td>

                <td>
                  {selected ? (
                    <div
                      className="incident-confirmation"
                      role="group"
                      aria-label={
                        statusChanged
                          ? 'Incident status changed'
                          : `Confirm action for ${incident.title}`
                      }
                    >
                      {statusChanged ? (
                        <p>
                          Incident status changed.
                          Review the new status.
                        </p>
                      ) : (
                        <>
                          <p>
                            {action === 'acknowledge'
                              ? 'Acknowledge this incident?'
                              : 'Resolve this incident?'}
                          </p>

                          <button
                            type="button"
                            className="primary-button"
                            disabled={busy}
                            onClick={onConfirm}
                          >
                            {action === 'acknowledge'
                              ? 'Confirm acknowledgment'
                              : 'Confirm resolution'}
                          </button>
                        </>
                      )}

                      <button
                        type="button"
                        className="action-button"
                        disabled={busy}
                        onClick={onCancel}
                      >
                        Cancel
                      </button>
                    </div>
                  ) : action ? (
                    <button
                      type="button"
                      className="action-button"
                      disabled={
                        busy || selectedAction !== null
                      }
                      onClick={() =>
                        onRequest({
                          id: incident.id,
                          action,
                        })
                      }
                    >
                      {action === 'acknowledge'
                        ? 'Acknowledge'
                        : 'Resolve'}
                    </button>
                  ) : (
                    <span className="incident-no-action">
                      No actions
                    </span>
                  )}
                </td>
              </tr>
            )
          })}
        </tbody>
      </table>
    </div>
  )
}
