import { describe, expect, it, vi } from 'vitest'

import {
  getIncidentDetail,
  getIncidentHistory,
  getRelatedIncidents,
  buildCorrelationQueryString,
} from '../api/incidentDetails'

import {
  DEFAULT_CORRELATION_QUERY,
} from '../types/incidentDetails'

import {
  TEST_INCIDENT,
  TEST_HISTORY,
  TEST_RELATED_INCIDENT,
  makeRelatedPage,
} from './testUtils'

function mockResponse(data: unknown) {
  const fetchMock = vi.fn<typeof fetch>()
    .mockResolvedValue(Response.json(data))

  vi.stubGlobal('fetch', fetchMock)

  return fetchMock
}

describe('Incident investigation API', () => {
  it('rejects invalid incident IDs without a network request', async () => {
    const fetchMock = vi.fn<typeof fetch>()

    vi.stubGlobal('fetch', fetchMock)

    await expect(
      getIncidentDetail('invalid-id'),
    ).rejects.toThrow('Invalid incident ID.')

    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('retrieves a validated incident detail response', async () => {
    const fetchMock = mockResponse(TEST_INCIDENT)
    const controller = new AbortController()

    await expect(
      getIncidentDetail(
        TEST_INCIDENT.id,
        controller.signal,
      ),
    ).resolves.toEqual(TEST_INCIDENT)

    expect(fetchMock).toHaveBeenCalledWith(
      `/api/v1/incidents/${TEST_INCIDENT.id}`,
      expect.objectContaining({
        method: 'GET',
        signal: controller.signal,
      }),
    )
  })

  it('rejects a mismatched incident detail ID', async () => {
    mockResponse({
      ...TEST_INCIDENT,
      id: TEST_RELATED_INCIDENT.id,
    })

    await expect(
      getIncidentDetail(TEST_INCIDENT.id),
    ).rejects.toThrow('Invalid incident detail response.')
  })

  it('accepts empty lifecycle history', async () => {
    mockResponse([])

    await expect(
      getIncidentHistory(TEST_INCIDENT.id),
    ).resolves.toEqual([])
  })

  it('retrieves persisted lifecycle events', async () => {
    const fetchMock = mockResponse(TEST_HISTORY)

    await expect(
      getIncidentHistory(TEST_INCIDENT.id),
    ).resolves.toEqual(TEST_HISTORY)

    expect(fetchMock).toHaveBeenCalledWith(
      `/api/v1/incidents/${TEST_INCIDENT.id}/history`,
      expect.objectContaining({ method: 'GET' }),
    )
  })

  it('rejects history belonging to a different incident', async () => {
    mockResponse([
      {
        ...TEST_HISTORY[0],
        incidentId: TEST_RELATED_INCIDENT.id,
      },
    ])

    await expect(
      getIncidentHistory(TEST_INCIDENT.id),
    ).rejects.toThrow('Invalid incident history response.')
  })

  it('rejects unsupported history actions', async () => {
    mockResponse([
      {
        ...TEST_HISTORY[0],
        action: 'UNKNOWN',
      },
    ])

    await expect(
      getIncidentHistory(TEST_INCIDENT.id),
    ).rejects.toThrow('Invalid incident history response.')
  })

  it('encodes correlation pagination and maximum gap', () => {
    const params = new URLSearchParams(
      buildCorrelationQueryString({
        maxGapMinutes: 10,
        page: 2,
        size: 20,
      }),
    )

    expect(params.get('maxGapMinutes')).toBe('10')
    expect(params.get('page')).toBe('2')
    expect(params.get('size')).toBe('20')
  })

  it('retrieves validated related incidents', async () => {
    const response = makeRelatedPage(
      new URLSearchParams(),
    )

    const fetchMock = mockResponse(response)

    await expect(
      getRelatedIncidents(
        TEST_INCIDENT.id,
        DEFAULT_CORRELATION_QUERY,
      ),
    ).resolves.toEqual(response)

    expect(fetchMock).toHaveBeenCalledWith(
      `/api/v1/incidents/${TEST_INCIDENT.id}/related?maxGapMinutes=10&page=0&size=20`,
      expect.objectContaining({ method: 'GET' }),
    )
  })

  it('rejects correlation responses for another anchor', async () => {
    mockResponse({
      ...makeRelatedPage(new URLSearchParams()),
      incidentId: TEST_RELATED_INCIDENT.id,
    })

    await expect(
      getRelatedIncidents(
        TEST_INCIDENT.id,
        DEFAULT_CORRELATION_QUERY,
      ),
    ).rejects.toThrow(
      'Invalid incident correlation response.',
    )
  })

  it('rejects an anchor returned as its own related incident', async () => {
    mockResponse({
      ...makeRelatedPage(new URLSearchParams()),
      content: [
        {
          ...TEST_RELATED_INCIDENT,
          id: TEST_INCIDENT.id,
        },
      ],
    })

    await expect(
      getRelatedIncidents(
        TEST_INCIDENT.id,
        DEFAULT_CORRELATION_QUERY,
      ),
    ).rejects.toThrow(
      'Invalid incident correlation response.',
    )
  })

  it('rejects malformed related incident severity values', async () => {
    mockResponse({
      ...makeRelatedPage(new URLSearchParams()),
      content: [
        {
          ...TEST_RELATED_INCIDENT,
          severity: 'UNKNOWN',
        },
      ],
    })

    await expect(
      getRelatedIncidents(
        TEST_INCIDENT.id,
        DEFAULT_CORRELATION_QUERY,
      ),
    ).rejects.toThrow(
      'Invalid incident correlation response.',
    )
  })
})
