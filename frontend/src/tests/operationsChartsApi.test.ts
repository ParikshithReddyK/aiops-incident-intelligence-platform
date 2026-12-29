import { describe, expect, it } from 'vitest'
import {
  buildActivityWindows,
  completedMinute,
  getIncidentStatusCounts,
  getLogActivity,
  getLogSeverityCounts,
} from '../api/operationsCharts'
import { makeIncidentPage, makeLogPage, mockBackend } from './testUtils'

const NOW = Date.parse('2026-12-29T06:12:35Z')
const FROM = '2026-12-29T00:12:00.000Z'
const TO = '2026-12-29T06:12:00.000Z'

describe('Operations chart APIs', () => {
  it('rounds the end to the completed UTC minute', () => {
    expect(new Date(completedMinute(NOW)).toISOString()).toBe(TO)
  })

  it.each([6, 24] as const)('builds six contiguous buckets for %i hours', (hours) => {
    const windows = buildActivityWindows(NOW, hours)
    expect(windows).toHaveLength(6)
    expect(windows[0].from).toBe(
      new Date(Date.parse(TO) - hours * 3600000).toISOString(),
    )
    expect(windows[5].to).toBe(TO)
    windows.forEach((window, index) => {
      expect(Date.parse(window.to) - Date.parse(window.from)).toBe(hours * 600000)
      if (index > 0) expect(window.from).toBe(windows[index - 1].to)
    })
  })

  it('uses filtered pagination totals for every log severity', async () => {
    const counts: Record<string, number> = {
      TRACE: 0, DEBUG: 10, INFO: 1000, WARN: 50, ERROR: 200,
    }
    const fetchMock = mockBackend((params) =>
      Response.json(makeLogPage(params, counts[params.get('level') ?? ''])),
    )
    const signal = new AbortController().signal

    await expect(getLogSeverityCounts(FROM, TO, signal)).resolves.toEqual([
      { label: 'TRACE', count: 0 },
      { label: 'DEBUG', count: 10 },
      { label: 'INFO', count: 1000 },
      { label: 'WARN', count: 50 },
      { label: 'ERROR', count: 200 },
    ])

    expect(fetchMock).toHaveBeenCalledTimes(5)
    for (const [input, init] of fetchMock.mock.calls) {
      const params = new URL(String(input), 'http://localhost').searchParams
      expect(params.get('page')).toBe('0')
      expect(params.get('size')).toBe('1')
      expect(params.get('from')).toBe(FROM)
      expect(params.get('to')).toBe(TO)
      expect(init?.signal).toBe(signal)
    }
  })

  it('counts incident statuses independently of the log time range', async () => {
    const counts: Record<string, number> = { OPEN: 4, ACKNOWLEDGED: 2, RESOLVED: 9 }
    const fetchMock = mockBackend(undefined, {
      list: (params) => Response.json(makeIncidentPage(params, counts[params.get('status') ?? ''])),
    })
    await expect(getIncidentStatusCounts()).resolves.toEqual([
      { label: 'OPEN', count: 4 },
      { label: 'ACKNOWLEDGED', count: 2 },
      { label: 'RESOLVED', count: 9 },
    ])
    expect(fetchMock).toHaveBeenCalledTimes(3)
    for (const [input] of fetchMock.mock.calls) {
      const params = new URL(String(input), 'http://localhost').searchParams
      expect(params.get('size')).toBe('1')
      expect(params.get('page')).toBe('0')
      expect(params.has('from')).toBe(false)
    }
  })

  it('preserves bucket order and uses only one result per request', async () => {
    const windows = buildActivityWindows(NOW, 6)
    const fetchMock = mockBackend((params) => {
      const index = windows.findIndex((window) =>
        window.from === params.get('from') && window.to === params.get('to'),
      )
      return Response.json(makeLogPage(params, (index + 1) * 20))
    })
    await expect(getLogActivity(windows)).resolves.toEqual(
      windows.map((window, index) => ({ ...window, count: (index + 1) * 20 })),
    )
    expect(fetchMock).toHaveBeenCalledTimes(6)
    for (const [input] of fetchMock.mock.calls) {
      const params = new URL(String(input), 'http://localhost').searchParams
      expect(params.get('size')).toBe('1')
      expect(params.has('level')).toBe(false)
    }
  })

  it('rejects a failed severity request rather than inventing a zero count', async () => {
    mockBackend((params) => params.get('level') === 'ERROR'
      ? Response.json({ message: 'Unavailable' }, { status: 503 })
      : Response.json(makeLogPage(params, 3)))
    await expect(getLogSeverityCounts(FROM, TO)).rejects.toThrow()
  })
})
