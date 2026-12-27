import { describe, expect, it, vi } from 'vitest'

import {
  buildIncidentQueryString,
  getIncidents,
  transitionIncident,
} from '../api/incidents'

import {
  DEFAULT_INCIDENT_QUERY,
} from '../types/incidents'

import {
  makeIncidentPage,
  TEST_INCIDENT,
} from './testUtils'

describe('Incident REST API client', () => {
  it('encodes default pagination parameters', () => {
    const params = new URLSearchParams(
      buildIncidentQueryString(DEFAULT_INCIDENT_QUERY),
    )

    expect(params.get('page')).toBe('0')
    expect(params.get('size')).toBe('20')
    expect(params.has('status')).toBe(false)
    expect(params.has('severity')).toBe(false)
    expect(params.has('serviceName')).toBe(false)
  })

  it('encodes combined incident filters', () => {
    const params = new URLSearchParams(
      buildIncidentQueryString({
        page: 2,
        size: 10,
        status: 'OPEN',
        severity: 'HIGH',
        serviceName: ' payment & billing ',
      }),
    )

    expect(params.get('page')).toBe('2')
    expect(params.get('size')).toBe('10')
    expect(params.get('status')).toBe('OPEN')
    expect(params.get('severity')).toBe('HIGH')
    expect(params.get('serviceName')).toBe('payment & billing')
  })

  it('omits blank service filters', () => {
    const params = new URLSearchParams(
      buildIncidentQueryString({
        ...DEFAULT_INCIDENT_QUERY,
        serviceName: '   ',
      }),
    )

    expect(params.has('serviceName')).toBe(false)
  })

  it('retrieves and validates an incident page', async () => {
    const page = makeIncidentPage(new URLSearchParams())

    const fetchMock = vi.fn<typeof fetch>()
      .mockResolvedValue(Response.json(page))

    vi.stubGlobal('fetch', fetchMock)

    const controller = new AbortController()

    await expect(
      getIncidents(
        DEFAULT_INCIDENT_QUERY,
        controller.signal,
      ),
    ).resolves.toEqual(page)

    expect(fetchMock).toHaveBeenCalledWith(
      '/api/v1/incidents?page=0&size=20',
      expect.objectContaining({
        method: 'GET',
        signal: controller.signal,
      }),
    )
  })

  it('rejects invalid incident response fields', async () => {
    const page = makeIncidentPage(new URLSearchParams())

    vi.stubGlobal(
      'fetch',
      vi.fn<typeof fetch>().mockResolvedValue(
        Response.json({
          ...page,
          content: [
            {
              ...TEST_INCIDENT,
              status: 'UNKNOWN',
            },
          ],
        }),
      ),
    )

    await expect(
      getIncidents(DEFAULT_INCIDENT_QUERY),
    ).rejects.toThrow(
      'The backend returned an invalid incident page.',
    )
  })

  it.each([
    ['acknowledge', 'ACKNOWLEDGED'],
    ['resolve', 'RESOLVED'],
  ] as const)(
    'executes the %s lifecycle action without a request body',
    async (action, status) => {
      const updatedIncident = {
        ...TEST_INCIDENT,
        status,
      }

      const fetchMock = vi.fn<typeof fetch>()
        .mockResolvedValue(
          Response.json(updatedIncident),
        )

      vi.stubGlobal('fetch', fetchMock)

      await expect(
        transitionIncident({
          id: TEST_INCIDENT.id,
          action,
        }),
      ).resolves.toEqual(updatedIncident)

      expect(fetchMock).toHaveBeenCalledWith(
        `/api/v1/incidents/${TEST_INCIDENT.id}/${action}`,
        expect.objectContaining({
          method: 'PATCH',
        }),
      )

      expect(
        fetchMock.mock.calls[0]?.[1]?.body,
      ).toBeUndefined()
    },
  )

  it('preserves incident transition conflicts', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn<typeof fetch>().mockResolvedValue(
        Response.json(
          {
            code: 'INVALID_INCIDENT_TRANSITION',
            message: 'Incident status has changed.',
          },
          { status: 409 },
        ),
      ),
    )

    await expect(
      transitionIncident({
        id: TEST_INCIDENT.id,
        action: 'acknowledge',
      }),
    ).rejects.toMatchObject({
      status: 409,
      message: 'Incident status has changed.',
    })
  })

  it('rejects a transition response with the wrong incident ID', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn<typeof fetch>().mockResolvedValue(
        Response.json({
          ...TEST_INCIDENT,
          id: '123e4567-e89b-12d3-a456-426614174009',
          status: 'ACKNOWLEDGED',
        }),
      ),
    )

    await expect(
      transitionIncident({
        id: TEST_INCIDENT.id,
        action: 'acknowledge',
      }),
    ).rejects.toThrow(
      'Unexpected incident transition response.',
    )
  })

  it('rejects a transition that returns the original status', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn<typeof fetch>().mockResolvedValue(
        Response.json(TEST_INCIDENT),
      ),
    )

    await expect(
      transitionIncident({
        id: TEST_INCIDENT.id,
        action: 'acknowledge',
      }),
    ).rejects.toThrow(
      'Unexpected incident transition response.',
    )
  })
})
