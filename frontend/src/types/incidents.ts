export const INCIDENT_STATUSES = [
  'OPEN',
  'ACKNOWLEDGED',
  'RESOLVED',
] as const

export const INCIDENT_SEVERITIES = [
  'LOW',
  'MEDIUM',
  'HIGH',
  'CRITICAL',
] as const

export type IncidentStatus = (typeof INCIDENT_STATUSES)[number]

export type IncidentSeverity =
  (typeof INCIDENT_SEVERITIES)[number]

export interface Incident {
  id: string
  serviceName: string
  ruleCode: string
  title: string
  description: string
  severity: IncidentSeverity
  status: IncidentStatus
  eventCount: number
  windowStart: string
  windowEnd: string
  detectedAt: string
}

export interface IncidentPageResponse {
  content: Incident[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  first: boolean
  last: boolean
}

export interface IncidentQuery {
  page: number
  size: number
  status?: IncidentStatus
  severity?: IncidentSeverity
  serviceName?: string
}

export type IncidentAction = 'acknowledge' | 'resolve'

export interface IncidentTransition {
  id: string
  action: IncidentAction
}

export const DEFAULT_INCIDENT_QUERY: IncidentQuery = {
  page: 0,
  size: 20,
}
