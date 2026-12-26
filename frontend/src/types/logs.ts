export const LOG_LEVELS = [
  'TRACE',
  'DEBUG',
  'INFO',
  'WARN',
  'ERROR',
] as const

export type LogLevel = (typeof LOG_LEVELS)[number]

export type LogSortField = 'timestamp' | 'receivedAt'

export type SortDirection = 'ASC' | 'DESC'

export interface LogEvent {
  id: string
  serviceName: string
  level: LogLevel
  message: string
  timestamp: string
  receivedAt: string
}

export interface LogPageResponse {
  content: LogEvent[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  first: boolean
  last: boolean
}

export interface LogQuery {
  page: number
  size: number
  sortBy: LogSortField
  direction: SortDirection
  level?: LogLevel
  serviceName?: string
  from?: string
  to?: string
}

export const DEFAULT_LOG_QUERY: LogQuery = {
  page: 0,
  size: 20,
  sortBy: 'receivedAt',
  direction: 'DESC',
}
