import { getLogs } from './logs'
import { getIncidents } from './incidents'
import { DEFAULT_LOG_QUERY, LOG_LEVELS } from '../types/logs'
import type { LogLevel } from '../types/logs'
import { INCIDENT_STATUSES } from '../types/incidents'
import type { IncidentStatus } from '../types/incidents'

export type ActivityHours = 6 | 24

export interface ActivityWindow {
  from: string
  to: string
}

export interface CountDatum<T extends string> {
  label: T
  count: number
}

export interface ActivityDatum extends ActivityWindow {
  count: number
}

const HOUR_MS = 60 * 60 * 1000
const BUCKET_COUNT = 6

export function completedMinute(now: number): number {
  return Math.floor(now / 60000) * 60000
}

/** Six contiguous UTC buckets; the current incomplete minute is excluded. */
export function buildActivityWindows(now: number, hours: ActivityHours): ActivityWindow[] {
  const end = completedMinute(now)
  const start = end - hours * HOUR_MS
  const width = hours * HOUR_MS / BUCKET_COUNT

  return Array.from({ length: BUCKET_COUNT }, (_, index) => ({
    from: new Date(start + index * width).toISOString(),
    to: new Date(start + (index + 1) * width).toISOString(),
  }))
}

export async function getLogSeverityCounts(
  from: string,
  to: string,
  signal?: AbortSignal,
): Promise<CountDatum<LogLevel>[]> {
  return Promise.all(LOG_LEVELS.map(async (level) => {
    const page = await getLogs({
      ...DEFAULT_LOG_QUERY, size: 1, level, from, to,
    }, signal)
    return { label: level, count: page.totalElements }
  }))
}

export async function getIncidentStatusCounts(
  signal?: AbortSignal,
): Promise<CountDatum<IncidentStatus>[]> {
  return Promise.all(INCIDENT_STATUSES.map(async (status) => {
    const page = await getIncidents({ page: 0, size: 1, status }, signal)
    return { label: status, count: page.totalElements }
  }))
}

export async function getLogActivity(
  windows: ActivityWindow[],
  signal?: AbortSignal,
): Promise<ActivityDatum[]> {
  return Promise.all(windows.map(async (window) => {
    const page = await getLogs({
      ...DEFAULT_LOG_QUERY, size: 1, from: window.from, to: window.to,
    }, signal)
    return { ...window, count: page.totalElements }
  }))
}
