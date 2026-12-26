import { describe, expect, it, vi } from 'vitest'

import { buildLogQueryString, getLogs } from '../api/logs'
import { getBackendHealth } from '../api/health'

import { DEFAULT_LOG_QUERY } from '../types/logs'
import { makeLogPage } from './testUtils'

describe('AIOps REST API client', () => {
  it('encodes pagination and sorting parameters', () => {
    const params = new URLSearchParams(
      buildLogQueryString(DEFAULT_LOG_QUERY),
    )

    expect(params.get('page')).toBe('0')
    expect(params.get('size')).toBe('20')
    expect(params.get('sortBy')).toBe('receivedAt')
    expect(params.get('direction')).toBe('DESC')
    expect(params.has('level')).toBe(false)
    expect(params.has('serviceName')).toBe(false)
  })

  it('encodes optional filters correctly', () => {
    const params = new URLSearchParams(
      buildLogQueryString({
        ...DEFAULT_LOG_QUERY,
        level: 'ERROR',
        serviceName: ' payment & billing ',
        from: '2026-12-25T00:00:00Z',
        to: '2026-12-26T00:00:00Z',
        sortBy: 'timestamp',
        direction: 'ASC',
      }),
    )

    expect(params.get('level')).toBe('ERROR')
    expect(params.get('serviceName')).toBe('payment & billing')
    expect(params.get('from')).toBe('2026-12-25T00:00:00Z')
    expect(params.get('to')).toBe('2026-12-26T00:00:00Z')
    expect(params.get('sortBy')).toBe('timestamp')
    expect(params.get('direction')).toBe('ASC')
  })

  it('omits blank service name filters', () => {
    const params = new URLSearchParams(
      buildLogQueryString({
        ...DEFAULT_LOG_QUERY,
        serviceName: '   ',
      }),
    )

    expect(params.has('serviceName')).toBe(false)
  })

  it('retrieves and validates a log page', async () => {
    const page = makeLogPage(new URLSearchParams())

    const fetchMock = vi.fn<typeof fetch>()
      .mockResolvedValue(Response.json(page))

    vi.stubGlobal('fetch', fetchMock)

    const controller = new AbortController()

    await expect(
      getLogs(DEFAULT_LOG_QUERY, controller.signal),
    ).resolves.toEqual(page)

    expect(fetchMock).toHaveBeenCalledWith(
      '/api/v1/logs/page?page=0&size=20&sortBy=receivedAt&direction=DESC',
      expect.objectContaining({
        method: 'GET',
        signal: controller.signal,
      }),
    )
  })

  it('rejects malformed log pages', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn<typeof fetch>().mockResolvedValue(
        Response.json({
          content: [{ message: 'Invalid event' }],
        }),
      ),
    )

    await expect(
      getLogs(DEFAULT_LOG_QUERY),
    ).rejects.toThrow('The backend returned an invalid log page.')
  })

  it('preserves backend validation errors', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn<typeof fetch>().mockResolvedValue(
        Response.json(
          {
            code: 'INVALID_LOG_QUERY',
            message: 'Page size must be between 1 and 100',
          },
          { status: 400 },
        ),
      ),
    )

    await expect(
      getLogs(DEFAULT_LOG_QUERY),
    ).rejects.toMatchObject({
      status: 400,
      message: 'Page size must be between 1 and 100',
    })
  })

  it('handles server errors without exposing internal details', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn<typeof fetch>().mockResolvedValue(
        Response.json(
          { message: 'Internal database exception' },
          { status: 500 },
        ),
      ),
    )

    await expect(
      getLogs(DEFAULT_LOG_QUERY),
    ).rejects.toThrow('Backend request failed (HTTP 500).')
  })

  it('handles invalid JSON responses', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn<typeof fetch>().mockResolvedValue(
        new Response('not-json', { status: 200 }),
      ),
    )

    await expect(
      getLogs(DEFAULT_LOG_QUERY),
    ).rejects.toThrow('The backend returned an invalid JSON response.')
  })

  it('handles network failures', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn<typeof fetch>().mockRejectedValue(
        new TypeError('Network failure'),
      ),
    )

    await expect(
      getLogs(DEFAULT_LOG_QUERY),
    ).rejects.toThrow('Unable to connect to the backend.')
  })

  it('retrieves the backend health status', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn<typeof fetch>().mockResolvedValue(
        Response.json({ status: 'UP' }),
      ),
    )

    await expect(getBackendHealth()).resolves.toEqual({
      status: 'UP',
    })
  })

  it('rejects malformed health responses', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn<typeof fetch>().mockResolvedValue(
        Response.json({ status: null }),
      ),
    )

    await expect(getBackendHealth()).rejects.toThrow(
      'Invalid backend health response.',
    )
  })
})
