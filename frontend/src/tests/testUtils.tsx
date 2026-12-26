import { render } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router'
import { vi } from 'vitest'

import App from '../App'

import type { LogEvent, LogPageResponse } from '../types/logs'

export const TEST_LOG: LogEvent = {
  id: '123e4567-e89b-12d3-a456-426614174000',
  serviceName: 'payment-service',
  level: 'ERROR',
  message: 'Synthetic log event',
  timestamp: '2026-12-26T04:00:00Z',
  receivedAt: '2026-12-26T04:00:01Z',
}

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

type LogHandler = (
  params: URLSearchParams,
) => Response | Promise<Response>

export function mockBackend(
  handler: LogHandler = (params) =>
    Response.json(makeLogPage(params)),
) {
  const fetchMock = vi.fn<typeof fetch>(
    async (input) => {
      const url = new URL(
        String(input),
        'http://localhost',
      )

      if (url.pathname === '/actuator/health') {
        return Response.json({
          status: 'UP',
        })
      }

      if (url.pathname === '/api/v1/logs/page') {
        return handler(url.searchParams)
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
