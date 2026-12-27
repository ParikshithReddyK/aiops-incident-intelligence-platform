import { ApiError, isRecord, requestJson } from './http'

import {
  INCIDENT_SEVERITIES,
  INCIDENT_STATUSES,
  type Incident,
  type IncidentPageResponse,
  type IncidentQuery,
  type IncidentTransition,
} from '../types/incidents'

function isNonNegativeInteger(value: unknown): value is number {
  return (
    typeof value === 'number' &&
    Number.isSafeInteger(value) &&
    value >= 0
  )
}

export function isIncident(value: unknown): value is Incident {
  if (!isRecord(value)) {
    return false
  }

  return (
    typeof value.id === 'string' &&
    typeof value.serviceName === 'string' &&
    typeof value.ruleCode === 'string' &&
    typeof value.title === 'string' &&
    typeof value.description === 'string' &&
    INCIDENT_SEVERITIES.some(
      (severity) => severity === value.severity,
    ) &&
    INCIDENT_STATUSES.some(
      (status) => status === value.status,
    ) &&
    isNonNegativeInteger(value.eventCount) &&
    typeof value.windowStart === 'string' &&
    typeof value.windowEnd === 'string' &&
    typeof value.detectedAt === 'string'
  )
}

function isIncidentPage(
  value: unknown,
): value is IncidentPageResponse {
  if (!isRecord(value)) {
    return false
  }

  return (
    Array.isArray(value.content) &&
    value.content.every(isIncident) &&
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

export function buildIncidentQueryString(
  query: IncidentQuery,
): string {
  const params = new URLSearchParams()

  params.set('page', String(query.page))
  params.set('size', String(query.size))

  if (query.status) {
    params.set('status', query.status)
  }

  if (query.severity) {
    params.set('severity', query.severity)
  }

  const serviceName = query.serviceName?.trim()

  if (serviceName) {
    params.set('serviceName', serviceName)
  }

  return params.toString()
}

export async function getIncidents(
  query: IncidentQuery,
  signal?: AbortSignal,
): Promise<IncidentPageResponse> {
  const response = await requestJson(
    `/api/v1/incidents?${buildIncidentQueryString(query)}`,
    signal,
  )

  if (!isIncidentPage(response)) {
    throw new ApiError(
      'The backend returned an invalid incident page.',
    )
  }

  return response
}

export async function transitionIncident({
  id,
  action,
}: IncidentTransition): Promise<Incident> {
  const response = await requestJson(
    `/api/v1/incidents/${encodeURIComponent(id)}/${action}`,
    undefined,
    'PATCH',
  )

  const expectedStatus =
    action === 'acknowledge'
      ? 'ACKNOWLEDGED'
      : 'RESOLVED'

  if (
    !isIncident(response) ||
    response.id !== id ||
    response.status !== expectedStatus
  ) {
    throw new ApiError(
      'Unexpected incident transition response. Refresh before retrying.',
    )
  }

  return response
}
