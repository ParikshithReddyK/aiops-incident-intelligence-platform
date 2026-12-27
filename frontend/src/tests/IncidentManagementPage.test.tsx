import {
  screen,
  waitFor,
  within,
} from '@testing-library/react'

import userEvent from '@testing-library/user-event'

import { describe, expect, it } from 'vitest'

import {
  makeIncidentPage,
  mockBackend,
  renderApp,
  TEST_INCIDENT,
} from './testUtils'

import type { Incident } from '../types/incidents'

function incidentRequests(
  mock: ReturnType<typeof mockBackend>,
) {
  return mock.mock.calls
    .map(([input]) =>
      new URL(String(input), 'http://localhost'),
    )
    .filter(
      (url) => url.pathname === '/api/v1/incidents',
    )
}

function transitionRequests(
  mock: ReturnType<typeof mockBackend>,
) {
  return mock.mock.calls.filter(
    ([, init]) => init?.method === 'PATCH',
  )
}

describe('Incident management integration', () => {
  it('renders incident data and available lifecycle controls', async () => {
    mockBackend()

    renderApp('/incidents')

    const table = await screen.findByRole('table', {
      name: 'Detected operational incidents',
    })

    expect(
      within(table).getByText(TEST_INCIDENT.title),
    ).toBeInTheDocument()

    expect(
      within(table).getByText('payment-service'),
    ).toBeInTheDocument()

    expect(
      within(table).getByText('HIGH'),
    ).toBeInTheDocument()

    expect(
      within(table).getByText('OPEN'),
    ).toBeInTheDocument()

    expect(
      within(table).getByText('ERROR_FREQUENCY'),
    ).toBeInTheDocument()

    expect(
      within(table).getByRole('button', {
        name: 'Acknowledge',
      }),
    ).toBeEnabled()
  })

  it('navigates pages and applies combined incident filters', async () => {
    const user = userEvent.setup()

    const fetchMock = mockBackend(undefined, {
      list: (params) =>
        Response.json(
          makeIncidentPage(
            params,
            params.has('status') ? 0 : 40,
          ),
        ),
    })

    renderApp('/incidents')

    await screen.findByText('Page 1 of 2')

    await user.click(
      screen.getByRole('button', { name: 'Next' }),
    )

    await screen.findByText('Page 2 of 2')

    await user.type(
      screen.getByLabelText('Service name'),
      'payment-service',
    )

    await user.selectOptions(
      screen.getByLabelText('Status'),
      'ACKNOWLEDGED',
    )

    await user.selectOptions(
      screen.getByLabelText('Severity'),
      'CRITICAL',
    )

    await user.selectOptions(
      screen.getByLabelText('Rows per page'),
      '10',
    )

    await user.click(
      screen.getByRole('button', {
        name: 'Apply filters',
      }),
    )

    await screen.findByText('0 matching incidents')

    const params =
      incidentRequests(fetchMock).at(-1)?.searchParams

    expect(params?.get('page')).toBe('0')
    expect(params?.get('size')).toBe('10')
    expect(params?.get('status')).toBe('ACKNOWLEDGED')
    expect(params?.get('severity')).toBe('CRITICAL')
    expect(params?.get('serviceName')).toBe('payment-service')
  })

  it('cancels a lifecycle confirmation without sending a PATCH', async () => {
    const user = userEvent.setup()

    const fetchMock = mockBackend()

    renderApp('/incidents')

    await user.click(
      await screen.findByRole('button', {
        name: 'Acknowledge',
      }),
    )

    expect(
      screen.getByRole('button', {
        name: 'Confirm acknowledgment',
      }),
    ).toBeInTheDocument()

    expect(transitionRequests(fetchMock)).toHaveLength(0)

    await user.click(
      screen.getByRole('button', { name: 'Cancel' }),
    )

    expect(
      screen.getByRole('button', {
        name: 'Acknowledge',
      }),
    ).toBeEnabled()

    expect(transitionRequests(fetchMock)).toHaveLength(0)
  })

  it('acknowledges an incident and refreshes persisted status', async () => {
    const user = userEvent.setup()

    let incident: Incident = { ...TEST_INCIDENT }

    const fetchMock = mockBackend(undefined, {
      list: (params) =>
        Response.json(
          makeIncidentPage(params, 1, incident),
        ),

      transition: (id, action) => {
        expect(id).toBe(TEST_INCIDENT.id)
        expect(action).toBe('acknowledge')

        incident = {
          ...incident,
          status: 'ACKNOWLEDGED',
        }

        return Response.json(incident)
      },
    })

    renderApp('/incidents')

    await user.click(
      await screen.findByRole('button', {
        name: 'Acknowledge',
      }),
    )

    await user.click(
      screen.getByRole('button', {
        name: 'Confirm acknowledgment',
      }),
    )

    expect(
      await screen.findByText(
        'Incident acknowledged successfully.',
      ),
    ).toBeInTheDocument()

    const table = screen.getByRole('table')

    expect(
      within(table).getByText('ACKNOWLEDGED'),
    ).toBeInTheDocument()

    expect(
      within(table).getByRole('button', {
        name: 'Resolve',
      }),
    ).toBeEnabled()

    expect(transitionRequests(fetchMock)).toHaveLength(1)

    expect(
      incidentRequests(fetchMock).length,
    ).toBeGreaterThanOrEqual(2)
  })

  it('resolves acknowledged incidents and removes further actions', async () => {
    const user = userEvent.setup()

    let incident: Incident = {
      ...TEST_INCIDENT,
      status: 'ACKNOWLEDGED',
    }

    const fetchMock = mockBackend(undefined, {
      list: (params) =>
        Response.json(
          makeIncidentPage(params, 1, incident),
        ),

      transition: (id, action) => {
        expect(id).toBe(TEST_INCIDENT.id)
        expect(action).toBe('resolve')

        incident = {
          ...incident,
          status: 'RESOLVED',
        }

        return Response.json(incident)
      },
    })

    renderApp('/incidents')

    await user.click(
      await screen.findByRole('button', {
        name: 'Resolve',
      }),
    )

    await user.click(
      screen.getByRole('button', {
        name: 'Confirm resolution',
      }),
    )

    expect(
      await screen.findByText(
        'Incident resolved successfully.',
      ),
    ).toBeInTheDocument()

    const table = screen.getByRole('table')

    expect(
      within(table).getByText('RESOLVED'),
    ).toBeInTheDocument()

    expect(
      within(table).getByText('No actions'),
    ).toBeInTheDocument()

    expect(
      within(table).queryByRole('button', {
        name: 'Resolve',
      }),
    ).not.toBeInTheDocument()

    expect(
      transitionRequests(fetchMock),
    ).toHaveLength(1)
  })

  it('refreshes the list after a concurrent lifecycle conflict', async () => {
    const user = userEvent.setup()

    let incident: Incident = { ...TEST_INCIDENT }

    const fetchMock = mockBackend(undefined, {
      list: (params) =>
        Response.json(
          makeIncidentPage(params, 1, incident),
        ),

      transition: () => {
        incident = {
          ...incident,
          status: 'ACKNOWLEDGED',
        }

        return Response.json(
          {
            message: 'Incident was already acknowledged.',
          },
          { status: 409 },
        )
      },
    })

    renderApp('/incidents')

    await user.click(
      await screen.findByRole('button', {
        name: 'Acknowledge',
      }),
    )

    await user.click(
      screen.getByRole('button', {
        name: 'Confirm acknowledgment',
      }),
    )

    expect(
      await screen.findByRole('alert'),
    ).toHaveTextContent(
      'Incident was already acknowledged.',
    )

    const table = screen.getByRole('table')

    expect(
      within(table).getByText('ACKNOWLEDGED'),
    ).toBeInTheDocument()

    expect(
      within(table).getByRole('button', {
        name: 'Resolve',
      }),
    ).toBeEnabled()

    expect(
      transitionRequests(fetchMock),
    ).toHaveLength(1)

    expect(
      screen.queryByText(
        'Incident acknowledged successfully.',
      ),
    ).not.toBeInTheDocument()
  })

  it('removes incidents that no longer match the selected status filter', async () => {
    const user = userEvent.setup()

    let incident: Incident = { ...TEST_INCIDENT }

    mockBackend(undefined, {
      list: (params) => {
        const status = params.get('status')

        return Response.json(
          makeIncidentPage(
            params,
            !status || status === incident.status ? 1 : 0,
            incident,
          ),
        )
      },

      transition: () => {
        incident = {
          ...incident,
          status: 'ACKNOWLEDGED',
        }

        return Response.json(incident)
      },
    })

    renderApp('/incidents')

    await screen.findByText(TEST_INCIDENT.title)

    await user.selectOptions(
      screen.getByLabelText('Status'),
      'OPEN',
    )

    await user.click(
      screen.getByRole('button', {
        name: 'Apply filters',
      }),
    )

    await user.click(
      await screen.findByRole('button', {
        name: 'Acknowledge',
      }),
    )

    await user.click(
      screen.getByRole('button', {
        name: 'Confirm acknowledgment',
      }),
    )

    expect(
      await screen.findByText('0 matching incidents'),
    ).toBeInTheDocument()

    expect(
      await screen.findByText(
        'Incident acknowledged successfully.',
      ),
    ).toBeInTheDocument()

    expect(
      screen.queryByText(TEST_INCIDENT.title),
    ).not.toBeInTheDocument()
  })

  it('renders the empty incident result state', async () => {
    mockBackend(undefined, {
      list: (params) =>
        Response.json(makeIncidentPage(params, 0)),
    })

    renderApp('/incidents')

    expect(
      await screen.findByText(
        'No incidents match the selected filters.',
      ),
    ).toBeInTheDocument()
  })

  it('recovers from an incident retrieval failure', async () => {
    const user = userEvent.setup()

    let attempts = 0

    mockBackend(undefined, {
      list: (params) => {
        attempts += 1

        if (attempts === 1) {
          return Response.json(
            { message: 'Temporary error' },
            { status: 503 },
          )
        }

        return Response.json(
          makeIncidentPage(params),
        )
      },
    })

    renderApp('/incidents')

    expect(
      await screen.findByRole('alert'),
    ).toHaveTextContent('Unable to load incidents')

    await user.click(
      screen.getByRole('button', { name: 'Retry' }),
    )

    expect(
      await screen.findByText(TEST_INCIDENT.title),
    ).toBeInTheDocument()
  })

  it('refreshes the current incident query', async () => {
    const user = userEvent.setup()

    const fetchMock = mockBackend()

    renderApp('/incidents')

    await screen.findByText(TEST_INCIDENT.title)

    const initialRequests =
      incidentRequests(fetchMock).length

    await user.click(
      screen.getByRole('button', { name: 'Refresh' }),
    )

    await waitFor(() => {
      expect(
        incidentRequests(fetchMock).length,
      ).toBeGreaterThan(initialRequests)
    })
  })
})
