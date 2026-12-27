import type {
  IncidentSeverity,
  IncidentStatus,
} from '../types/incidents'

export function IncidentSeverityBadge({
  severity,
}: {
  severity: IncidentSeverity
}) {
  return (
    <span
      className={`incident-badge incident-severity-${severity.toLowerCase()}`}
    >
      {severity}
    </span>
  )
}

export function IncidentStatusBadge({
  status,
}: {
  status: IncidentStatus
}) {
  return (
    <span
      className={`incident-badge incident-status-${status.toLowerCase()}`}
    >
      {status}
    </span>
  )
}
