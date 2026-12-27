import { ApiError, isRecord, requestJson } from './http'
import { isIncident } from './incidents'

import {
  INCIDENT_SEVERITIES,
  INCIDENT_STATUSES,
  type Incident,
} from '../types/incidents'

import type {
  IncidentHistoryEvent,
  IncidentCorrelationResponse,
  RelatedIncident,
  CorrelationQuery,
} from '../types/incidentDetails'

export function isIncidentId(value: string): boolean {
  return /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
    .test(value)
}

function isNonNegativeInteger(value: unknown): value is number {
  return (
    typeof value === 'number' &&
    Number.isSafeInteger(value) &&
    value >= 0
  )
}

function isTimestamp(value: unknown): value is string {
  return (
    typeof value === 'string' &&
    Number.isFinite(Date.parse(value))
  )
}

function incidentPath(id: string): string {
  if (!isIncidentId(id)) {
    throw new ApiError('Invalid incident ID.')
  }

  return `/api/v1/incidents/${encodeURIComponent(id)}`
}

function isHistoryEvent(
  value: unknown,
): value is IncidentHistoryEvent {
  if (!isRecord(value)) {
    return false
  }

  return (
    isNonNegativeInteger(value.id) &&
    typeof value.incidentId === 'string' &&
    (value.action === 'ACKNOWLEDGE' || value.action === 'RESOLVE') &&
    INCIDENT_STATUSES.some(
      (status) => status === value.previousStatus,
    ) &&
    INCIDENT_STATUSES.some(
      (status) => status === value.newStatus,
    ) &&
    isTimestamp(value.transitionedAt)
  )
}

function isRelatedIncident(
  value: unknown,
): value is RelatedIncident {
  if (!isRecord(value)) {
    return false
  }

  return (
    typeof value.id === 'string' &&
    isIncidentId(value.id) &&
    typeof value.ruleCode === 'string' &&
    typeof value.title === 'string' &&
    INCIDENT_SEVERITIES.some(
      (severity) => severity === value.severity,
    ) &&
    INCIDENT_STATUSES.some(
      (status) => status === value.status,
    ) &&
    isNonNegativeInteger(value.eventCount) &&
    isTimestamp(value.windowStart) &&
    isTimestamp(value.windowEnd) &&
    isTimestamp(value.detectedAt)
  )
}

function isCorrelationResponse(
  value: unknown,
): value is IncidentCorrelationResponse {
  if (!isRecord(value)) {
    return false
  }

  return (
    typeof value.incidentId === 'string' &&
    typeof value.serviceName === 'string' &&
    isTimestamp(value.windowStart) &&
    isTimestamp(value.windowEnd) &&
    isNonNegativeInteger(value.maxGapMinutes) &&
    typeof value.correlationType === 'string' &&
    Array.isArray(value.content) &&
    value.content.every(isRelatedIncident) &&
    isNonNegativeInteger(value.page) &&
    isNonNegativeInteger(value.size) &&
    value.size > 0 &&
    value.content.length <= value.size &&
    isNonNegativeInteger(value.totalElements) &&
    isNonNegativeInteger(value.totalPages) &&
    typeof value.first === 'boolean' &&
    typeof value.last === 'boolean'
  )
}

export async function getIncidentDetail(
  id: string,
  signal?: AbortSignal,
): Promise<Incident> {
  const response = await requestJson(
    incidentPath(id),
    signal,
  )

  if (
    !isIncident(response) ||
    response.id !== id.toLowerCase() ||
    !isTimestamp(response.windowStart) ||
    !isTimestamp(response.windowEnd) ||
    !isTimestamp(response.detectedAt)
  ) {
    throw new ApiError('Invalid incident detail response.')
  }

  return response
}

export async function getIncidentHistory(
  id: string,
  signal?: AbortSignal,
): Promise<IncidentHistoryEvent[]> {
  const response = await requestJson(
    `${incidentPath(id)}/history`,
    signal,
  )

  if (
    !Array.isArray(response) ||
    !response.every(isHistoryEvent) ||
    response.some(
      (event) => event.incidentId !== id.toLowerCase(),
    )
  ) {
    throw new ApiError('Invalid incident history response.')
  }

  return response
}

export function buildCorrelationQueryString(
  query: CorrelationQuery,
): string {
  const params = new URLSearchParams()

  params.set('maxGapMinutes', String(query.maxGapMinutes))
  params.set('page', String(query.page))
  params.set('size', String(query.size))

  return params.toString()
}

export async function getRelatedIncidents(
  id: string,
  query: CorrelationQuery,
  signal?: AbortSignal,
): Promise<IncidentCorrelationResponse> {
  const response = await requestJson(
    `${incidentPath(id)}/related?${buildCorrelationQueryString(query)}`,
    signal,
  )

  if (
    !isCorrelationResponse(response) ||
    response.incidentId !== id.toLowerCase() ||
    response.content.some(
      (incident) => incident.id === id.toLowerCase(),
    )
  ) {
    throw new ApiError('Invalid incident correlation response.')
  }

  return response
}
