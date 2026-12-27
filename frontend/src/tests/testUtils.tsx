import { render } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router'
import { vi } from 'vitest'

import App from '../App'

import type { LogEvent, LogPageResponse } from '../types/logs'

import type {
  Incident,
  IncidentAction,
  IncidentPageResponse,
} from '../types/incidents'

import type {
  IncidentHistoryEvent,
  IncidentCorrelationResponse,
  RelatedIncident,
} from '../types/incidentDetails'

export const TEST_LOG: LogEvent = {
  id: '123e4567-e89b-12d3-a456-426614174000',
  serviceName: 'payment-service',
  level: 'ERROR',
  message: 'Synthetic log event',
  timestamp: '2026-12-26T04:00:00Z',
  receivedAt: '2026-12-26T04:00:01Z',
}

export const TEST_INCIDENT: Incident = {
  id: '123e4567-e89b-12d3-a456-426614174001',
  serviceName: 'payment-service',
  ruleCode: 'ERROR_FREQUENCY',
  title: 'Synthetic payment failure',
  description: 'Synthetic incident for frontend verification.',
  severity: 'HIGH',
  status: 'OPEN',
  eventCount: 50,
  windowStart: '2026-12-26T04:00:00Z',
  windowEnd: '2026-12-26T04:05:00Z',
  detectedAt: '2026-12-26T04:05:01Z',
}

export const TEST_RELATED_INCIDENT: RelatedIncident = {
  id: '123e4567-e89b-12d3-a456-426614174002',
  ruleCode: 'WARNING_FREQUENCY',
  title: 'Synthetic related warnings',
  severity: 'MEDIUM',
  status: 'OPEN',
  eventCount: 100,
  windowStart: '2026-12-26T04:05:00Z',
  windowEnd: '2026-12-26T04:10:00Z',
  detectedAt: '2026-12-26T04:10:01Z',
}

export const TEST_HISTORY: IncidentHistoryEvent[] = [
  {
    id: 1,
    incidentId: TEST_INCIDENT.id,
    action: 'ACKNOWLEDGE',
    previousStatus: 'OPEN',
    newStatus: 'ACKNOWLEDGED',
    transitionedAt: '2026-12-26T04:15:00Z',
  },
  {
    id: 2,
    incidentId: TEST_INCIDENT.id,
    action: 'RESOLVE',
    previousStatus: 'ACKNOWLEDGED',
    newStatus: 'RESOLVED',
    transitionedAt: '2026-12-26T04:20:00Z',
  },
]

export function makeLogPage(
  params: URLSearchParams,
  totalElements = 1,
  event: LogEvent = TEST_LOG,
): LogPageResponse {
  const page = Number(params.get('page') ?? '0')
  const size = Number(params.get('size') ?? '20')
  const totalPages = Math.ceil(totalElements / size)

  return {
    content:
      totalElements > 0 && page < totalPages
        ? [event]
        : [],
    page,
    size,
    totalElements,
    totalPages,
    first: page === 0,
    last: totalPages === 0 || page >= totalPages - 1,
  }
}

export function makeIncidentPage(
  params: URLSearchParams,
  totalElements = 1,
  incident: Incident = TEST_INCIDENT,
): IncidentPageResponse {
  const page = Number(params.get('page') ?? '0')
  const size = Number(params.get('size') ?? '20')
  const totalPages = Math.ceil(totalElements / size)

  return {
    content:
      totalElements > 0 && page < totalPages
        ? [incident]
        : [],
    page,
    size,
    totalElements,
    totalPages,
    first: page === 0,
    last: totalPages === 0 || page >= totalPages - 1,
  }
}

export function makeRelatedPage(
  params: URLSearchParams,
  incidentId = TEST_INCIDENT.id,
  totalElements = 1,
): IncidentCorrelationResponse {
  const page = Number(params.get('page') ?? '0')
  const size = Number(params.get('size') ?? '20')
  const maxGapMinutes = Number(
    params.get('maxGapMinutes') ?? '10',
  )

  const totalPages = Math.ceil(totalElements / size)

  return {
    incidentId,
    serviceName: TEST_INCIDENT.serviceName,
    windowStart: TEST_INCIDENT.windowStart,
    windowEnd: TEST_INCIDENT.windowEnd,
    maxGapMinutes,
    correlationType: 'SAME_SERVICE_TEMPORAL',
    content:
      totalElements > 0 && page < totalPages
        ? [TEST_RELATED_INCIDENT]
        : [],
    page,
    size,
    totalElements,
    totalPages,
    first: page === 0,
    last: totalPages === 0 || page >= totalPages - 1,
  }
}

type LogHandler = (
  params: URLSearchParams,
) => Response | Promise<Response>

interface IncidentMockOptions {
  list?: (
    params: URLSearchParams,
  ) => Response | Promise<Response>

  transition?: (
    id: string,
    action: IncidentAction,
  ) => Response | Promise<Response>

  detail?: (
    id: string,
  ) => Response | Promise<Response>

  history?: (
    id: string,
  ) => Response | Promise<Response>

  related?: (
    id: string,
    params: URLSearchParams,
  ) => Response | Promise<Response>
}

function defaultIncidentHandler(params: URLSearchParams) {
  const status = params.get('status')
  const severity = params.get('severity')
  const serviceName = params.get('serviceName')

  const matches =
    (!status || status === TEST_INCIDENT.status) &&
    (!severity || severity === TEST_INCIDENT.severity) &&
    (!serviceName || serviceName === TEST_INCIDENT.serviceName)

  return Response.json(
    makeIncidentPage(params, matches ? 1 : 0),
  )
}

function defaultDetailHandler(id: string) {
  if (id === TEST_INCIDENT.id) {
    return Response.json(TEST_INCIDENT)
  }

  if (id === TEST_RELATED_INCIDENT.id) {
    return Response.json({
      ...TEST_INCIDENT,
      ...TEST_RELATED_INCIDENT,
      description: 'Synthetic related incident for testing.',
    })
  }

  return Response.json(
    { message: 'Incident not found' },
    { status: 404 },
  )
}

export function mockBackend(
  handler: LogHandler = (params) =>
    Response.json(makeLogPage(params)),

  incidentMocks: IncidentMockOptions = {},
) {
  const fetchMock = vi.fn<typeof fetch>(
    async (input, init) => {
      const url = new URL(
        String(input),
        'http://localhost',
      )

      if (url.pathname === '/actuator/health') {
        return Response.json({ status: 'UP' })
      }

      if (url.pathname === '/api/v1/logs/page') {
        return handler(url.searchParams)
      }

      if (url.pathname === '/api/v1/incidents') {
        const listHandler =
          incidentMocks.list ?? defaultIncidentHandler

        return listHandler(url.searchParams)
      }

      const transitionMatch =
        /^\/api\/v1\/incidents\/([^/]+)\/(acknowledge|resolve)$/
          .exec(url.pathname)

      if (
        transitionMatch &&
        init?.method === 'PATCH' &&
        incidentMocks.transition
      ) {
        return incidentMocks.transition(
          decodeURIComponent(transitionMatch[1]),
          transitionMatch[2] as IncidentAction,
        )
      }

      const historyMatch =
        /^\/api\/v1\/incidents\/([^/]+)\/history$/
          .exec(url.pathname)

      if (historyMatch) {
        const id = decodeURIComponent(historyMatch[1])

        return incidentMocks.history
          ? incidentMocks.history(id)
          : Response.json([])
      }

      const relatedMatch =
        /^\/api\/v1\/incidents\/([^/]+)\/related$/
          .exec(url.pathname)

      if (relatedMatch) {
        const id = decodeURIComponent(relatedMatch[1])

        return incidentMocks.related
          ? incidentMocks.related(id, url.searchParams)
          : Response.json(
              makeRelatedPage(
                url.searchParams,
                id,
                id === TEST_INCIDENT.id ? 1 : 0,
              ),
            )
      }

      const detailMatch =
        /^\/api\/v1\/incidents\/([^/]+)$/
          .exec(url.pathname)

      if (detailMatch) {
        const id = decodeURIComponent(detailMatch[1])

        return incidentMocks.detail
          ? incidentMocks.detail(id)
          : defaultDetailHandler(id)
      }

      return Response.json(
        { message: 'Unknown test endpoint' },
        { status: 404 },
      )
    },
  )

  vi.stubGlobal('fetch', fetchMock)

  return fetchMock
}

export function renderApp(path = '/') {
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: {
        retry: false,
        gcTime: 0,
        refetchOnWindowFocus: false,
      },
    },
  })

  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={[path]}>
        <App />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}
