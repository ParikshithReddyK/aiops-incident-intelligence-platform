import {
  fireEvent,
  screen,
  waitFor,
  within,
} from '@testing-library/react'

import userEvent from '@testing-library/user-event'

import { describe, expect, it } from 'vitest'

import {
  makeLogPage,
  mockBackend,
  renderApp,
  TEST_LOG,
} from './testUtils'

function logRequests(mock: ReturnType<typeof mockBackend>) {
  return mock.mock.calls
    .map(([input]) =>
      new URL(String(input), 'http://localhost'),
    )
    .filter((url) => url.pathname === '/api/v1/logs/page')
}

describe('Log explorer integration', () => {
  it('renders backend log events and event metadata', async () => {
    mockBackend()

    renderApp('/logs')

    const table = await screen.findByRole('table', {
      name: 'Application log events',
    })

    expect(
      within(table).getByText('payment-service'),
    ).toBeInTheDocument()

    expect(
      within(table).getByText('Synthetic log event'),
    ).toBeInTheDocument()

    expect(
      within(table).getByText('ERROR'),
    ).toBeInTheDocument()

    expect(
      within(table).getByText(TEST_LOG.id),
    ).toBeInTheDocument()
  })

  it('navigates between server-side pages', async () => {
    const user = userEvent.setup()

    const fetchMock = mockBackend((params) =>
      Response.json(
        makeLogPage(params, 40, {
          ...TEST_LOG,
          message: `Log page ${params.get('page')}`,
        }),
      ),
    )

    renderApp('/logs')

    expect(
      await screen.findByText('Log page 0'),
    ).toBeInTheDocument()

    expect(
      screen.getByRole('button', { name: 'Previous' }),
    ).toBeDisabled()

    await user.click(
      screen.getByRole('button', { name: 'Next' }),
    )

    expect(
      await screen.findByText('Log page 1'),
    ).toBeInTheDocument()

    expect(screen.getByText('Page 2 of 2')).toBeInTheDocument()

    expect(
      screen.getByRole('button', { name: 'Next' }),
    ).toBeDisabled()

    expect(
      logRequests(fetchMock).at(-1)?.searchParams.get('page'),
    ).toBe('1')

    await user.click(
      screen.getByRole('button', { name: 'Previous' }),
    )

    expect(
      await screen.findByText('Log page 0'),
    ).toBeInTheDocument()
  })

  it('applies combined filters and resets pagination', async () => {
    const user = userEvent.setup()

    const fetchMock = mockBackend((params) =>
      Response.json(makeLogPage(params, 40)),
    )

    renderApp('/logs')

    await screen.findByText('Synthetic log event')

    await user.click(
      screen.getByRole('button', { name: 'Next' }),
    )

    await screen.findByText('Page 2 of 2')

    await user.type(
      screen.getByLabelText('Service name'),
      'payment-service',
    )

    await user.selectOptions(
      screen.getByLabelText('Log level'),
      'ERROR',
    )

    await user.selectOptions(
      screen.getByLabelText('Sort by'),
      'timestamp',
    )

    await user.selectOptions(
      screen.getByLabelText('Sort direction'),
      'ASC',
    )

    await user.selectOptions(
      screen.getByLabelText('Rows per page'),
      '10',
    )

    fireEvent.change(
      screen.getByLabelText('From (local time)'),
      {
        target: {
          value: '2026-12-25T10:00',
        },
      },
    )

    fireEvent.change(
      screen.getByLabelText('To (exclusive, local time)'),
      {
        target: {
          value: '2026-12-26T10:00',
        },
      },
    )

    await user.click(
      screen.getByRole('button', {
        name: 'Apply filters',
      }),
    )

    await waitFor(() => {
      const params = logRequests(fetchMock).at(-1)?.searchParams

      expect(params?.get('serviceName')).toBe('payment-service')
      expect(params?.get('level')).toBe('ERROR')
      expect(params?.get('page')).toBe('0')
      expect(params?.get('size')).toBe('10')
      expect(params?.get('sortBy')).toBe('timestamp')
      expect(params?.get('direction')).toBe('ASC')

      expect(params?.get('from')).toBe(
        new Date('2026-12-25T10:00').toISOString(),
      )

      expect(params?.get('to')).toBe(
        new Date('2026-12-26T10:00').toISOString(),
      )
    })
  })

  it('rejects an invalid time range before making a request', async () => {
    const user = userEvent.setup()
    const fetchMock = mockBackend()

    renderApp('/logs')

    await screen.findByText('Synthetic log event')

    const originalCount = logRequests(fetchMock).length

    fireEvent.change(
      screen.getByLabelText('From (local time)'),
      {
        target: {
          value: '2026-12-26T10:00',
        },
      },
    )

    fireEvent.change(
      screen.getByLabelText('To (exclusive, local time)'),
      {
        target: {
          value: '2026-12-25T10:00',
        },
      },
    )

    await user.click(
      screen.getByRole('button', {
        name: 'Apply filters',
      }),
    )

    expect(screen.getByRole('alert')).toHaveTextContent(
      'The start time must be before the end time.',
    )

    expect(logRequests(fetchMock)).toHaveLength(originalCount)
  })

  it('renders an empty state when no events match', async () => {
    mockBackend((params) =>
      Response.json(makeLogPage(params, 0)),
    )

    renderApp('/logs')

    expect(
      await screen.findByText('No events match the selected filters.'),
    ).toBeInTheDocument()

    expect(
      screen.getByText('0 matching events'),
    ).toBeInTheDocument()

    expect(
      screen.getByRole('button', { name: 'Next' }),
    ).toBeDisabled()
  })

  it('resets filter controls and restores unfiltered results', async () => {
    const user = userEvent.setup()

    mockBackend((params) =>
      Response.json(
        makeLogPage(
          params,
          params.has('level') ? 0 : 1,
        ),
      ),
    )

    renderApp('/logs')

    await screen.findByText('Synthetic log event')

    await user.selectOptions(
      screen.getByLabelText('Log level'),
      'DEBUG',
    )

    await user.click(
      screen.getByRole('button', { name: 'Apply filters' }),
    )

    await screen.findByText('0 matching events')

    await user.click(
      screen.getByRole('button', { name: 'Reset filters' }),
    )

    expect(
      screen.getByLabelText('Log level'),
    ).toHaveValue('')

    expect(
      await screen.findByText('Synthetic log event'),
    ).toBeInTheDocument()
  })

  it('recovers from a failed request using retry', async () => {
    const user = userEvent.setup()

    let requestCount = 0

    mockBackend((params) => {
      requestCount += 1

      if (requestCount === 1) {
        return Response.json(
          { message: 'Temporary failure' },
          { status: 503 },
        )
      }

      return Response.json(makeLogPage(params))
    })

    renderApp('/logs')

    expect(
      await screen.findByRole('alert'),
    ).toHaveTextContent('Unable to load logs')

    await user.click(
      screen.getByRole('button', { name: 'Retry' }),
    )

    expect(
      await screen.findByText('Synthetic log event'),
    ).toBeInTheDocument()
  })

  it('refreshes the current query', async () => {
    const user = userEvent.setup()

    let requestCount = 0

    mockBackend((params) => {
      requestCount += 1

      return Response.json(
        makeLogPage(params, 1, {
          ...TEST_LOG,
          message: `Refresh result ${requestCount}`,
        }),
      )
    })

    renderApp('/logs')

    await screen.findByText('Refresh result 1')

    await user.click(
      screen.getByRole('button', { name: 'Refresh' }),
    )

    expect(
      await screen.findByText('Refresh result 2'),
    ).toBeInTheDocument()
  })
})
