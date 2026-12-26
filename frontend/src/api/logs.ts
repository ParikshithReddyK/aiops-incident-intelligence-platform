import { ApiError, isRecord, requestJson } from './http'

import {
  LOG_LEVELS,
  type LogEvent,
  type LogPageResponse,
  type LogQuery,
} from '../types/logs'

function isLogEvent(value: unknown): value is LogEvent {
  if (!isRecord(value)) {
    return false
  }

  return (
    typeof value.id === 'string' &&
    typeof value.serviceName === 'string' &&
    LOG_LEVELS.some((level) => level === value.level) &&
    typeof value.message === 'string' &&
    typeof value.timestamp === 'string' &&
    typeof value.receivedAt === 'string'
  )
}

function isNonNegativeInteger(value: unknown): value is number {
  return (
    typeof value === 'number' &&
    Number.isSafeInteger(value) &&
    value >= 0
  )
}

function isLogPageResponse(
  value: unknown,
): value is LogPageResponse {
  if (!isRecord(value)) {
    return false
  }

  return (
    Array.isArray(value.content) &&
    value.content.every(isLogEvent) &&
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

export function buildLogQueryString(query: LogQuery): string {
  const params = new URLSearchParams()

  params.set('page', String(query.page))
  params.set('size', String(query.size))
  params.set('sortBy', query.sortBy)
  params.set('direction', query.direction)

  if (query.level) {
    params.set('level', query.level)
  }

  const serviceName = query.serviceName?.trim()

  if (serviceName) {
    params.set('serviceName', serviceName)
  }

  if (query.from) {
    params.set('from', query.from)
  }

  if (query.to) {
    params.set('to', query.to)
  }

  return params.toString()
}

export async function getLogs(
  query: LogQuery,
  signal?: AbortSignal,
): Promise<LogPageResponse> {
  const queryString = buildLogQueryString(query)

  const response = await requestJson(
    `/api/v1/logs/page?${queryString}`,
    signal,
  )

  if (!isLogPageResponse(response)) {
    throw new ApiError('The backend returned an invalid log page.')
  }

  return response
}
