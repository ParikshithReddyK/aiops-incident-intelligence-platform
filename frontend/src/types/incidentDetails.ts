import type {
  IncidentSeverity,
  IncidentStatus,
} from './incidents'

export type HistoryAction = 'ACKNOWLEDGE' | 'RESOLVE'

export interface IncidentHistoryEvent {
  id: number
  incidentId: string
  action: HistoryAction
  previousStatus: IncidentStatus
  newStatus: IncidentStatus
  transitionedAt: string
}

export interface RelatedIncident {
  id: string
  ruleCode: string
  title: string
  severity: IncidentSeverity
  status: IncidentStatus
  eventCount: number
  windowStart: string
  windowEnd: string
  detectedAt: string
}

export interface IncidentCorrelationResponse {
  incidentId: string
  serviceName: string
  windowStart: string
  windowEnd: string
  maxGapMinutes: number
  correlationType: string
  content: RelatedIncident[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  first: boolean
  last: boolean
}

export interface CorrelationQuery {
  maxGapMinutes: number
  page: number
  size: number
}

export const DEFAULT_CORRELATION_QUERY: CorrelationQuery = {
  maxGapMinutes: 10,
  page: 0,
  size: 20,
}
