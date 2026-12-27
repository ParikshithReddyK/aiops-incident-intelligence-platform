import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'

import { describe, expect, it } from 'vitest'

import {
  mockBackend,
  renderApp,
  makeRelatedPage,
  TEST_INCIDENT,
  TEST_HISTORY,
  TEST_RELATED_INCIDENT,
} from './testUtils'

const DETAIL_PATH = `/incidents/${TEST_INCIDENT.id}`

function detailRequests(
  mock: ReturnType<typeof mockBackend>,
) {
  return mock.mock.calls
    .map(([input]) =>
      new URL(String(input), 'http://localhost'),
    )
    .filter((url) =>
      url.pathname.startsWith('/api/v1/incidents/'),
    )
}

describe('Incident investigation page', () => {
  it('opens incident details from the incident management table', async () => {
    const user = userEvent.setup()

    mockBackend()
    renderApp('/incidents')

    await user.click(
      await screen.findByRole('link', {
        name: TEST_INCIDENT.title,
      }),
    )

    expect(
      await screen.findByRole('heading', {
        name: TEST_INCIDENT.title,
      }),
    ).toBeInTheDocument()

    expect(
      screen.getByRole('heading', {
        name: 'Incident summary',
      }),
    ).toBeInTheDocument()
  })

  it('opens incident details directly from the overview', async () => {
    const user = userEvent.setup()

    mockBackend()
    renderApp('/')

    await user.click(
      await screen.findByRole('link', {
        name: TEST_INCIDENT.title,
      }),
    )

    expect(
      await screen.findByRole('heading', {
        name: TEST_INCIDENT.title,
      }),
    ).toBeInTheDocument()
  })

  it('renders actual incident metadata and an empty history', async () => {
    mockBackend()
    renderApp(DETAIL_PATH)

    const summary = await screen.findByRole('region', {
      name: 'Incident summary',
    })

    expect(
      within(summary).getByText('payment-service'),
    ).toBeInTheDocument()

    expect(
      within(summary).getByText('ERROR_FREQUENCY'),
    ).toBeInTheDocument()

    expect(
      within(summary).getByText('50'),
    ).toBeInTheDocument()

    expect(
      within(summary).getByText(TEST_INCIDENT.id),
    ).toBeInTheDocument()

    expect(
      await screen.findByText(
        'No lifecycle transitions recorded',
      ),
    ).toBeInTheDocument()

    expect(
      screen.queryByText('Incident acknowledged'),
    ).not.toBeInTheDocument()

    expect(
      await screen.findByRole('link', {
        name: TEST_RELATED_INCIDENT.title,
      }),
    ).toBeInTheDocument()
  })

  it('renders persisted lifecycle events in chronological order', async () => {
    mockBackend(undefined, {
      detail: () =>
        Response.json({
          ...TEST_INCIDENT,
          status: 'RESOLVED',
        }),

      history: () =>
        Response.json([...TEST_HISTORY].reverse()),
    })

    renderApp(DETAIL_PATH)

    const historyPanel = await screen.findByRole('region', {
      name: 'Lifecycle history',
    })

    await within(historyPanel).findByText(
      'Incident acknowledged',
    )

    const events = within(historyPanel)
      .getAllByRole('listitem')

    expect(events).toHaveLength(2)

    expect(events[0]).toHaveTextContent(
      'Incident acknowledged',
    )

    expect(events[0]).toHaveTextContent('OPEN')
    expect(events[0]).toHaveTextContent('ACKNOWLEDGED')

    expect(events[1]).toHaveTextContent(
      'Incident resolved',
    )

    expect(events[1]).toHaveTextContent('RESOLVED')
  })

  it('navigates related incidents and resets correlation pagination', async () => {
    const user = userEvent.setup()

    const fetchMock = mockBackend(undefined, {
      related: (id, params) =>
        Response.json(
          makeRelatedPage(
            params,
            id,
            id === TEST_INCIDENT.id ? 40 : 0,
          ),
        ),
    })

    renderApp(DETAIL_PATH)

    await screen.findByText('Page 1 of 2')

    await user.click(
      screen.getByRole('button', { name: 'Next' }),
    )

    await screen.findByText('Page 2 of 2')

    await user.click(
      screen.getByRole('link', {
        name: TEST_RELATED_INCIDENT.title,
      }),
    )

    expect(
      await screen.findByRole('heading', {
        name: TEST_RELATED_INCIDENT.title,
      }),
    ).toBeInTheDocument()

    expect(
      await screen.findByText(
        'No incidents matched the correlation criteria.',
      ),
    ).toBeInTheDocument()

    const request = detailRequests(fetchMock)
      .filter((url) =>
        url.pathname.endsWith(
          `/${TEST_RELATED_INCIDENT.id}/related`,
        ),
      )
      .at(-1)

    expect(
      request?.searchParams.get('page'),
    ).toBe('0')
  })

  it('rejects malformed incident route IDs without loading incident data', () => {
    const fetchMock = mockBackend()

    renderApp('/incidents/invalid-id')

    expect(
      screen.getByRole('heading', {
        name: 'Invalid incident ID',
      }),
    ).toBeInTheDocument()

    expect(detailRequests(fetchMock)).toHaveLength(0)
  })

  it('handles unknown incident IDs without loading evidence panels', async () => {
    const fetchMock = mockBackend()

    const missingId =
      '123e4567-e89b-12d3-a456-426614174099'

    renderApp(`/incidents/${missingId}`)

    expect(
      await screen.findByRole('heading', {
        name: 'Incident not found',
      }),
    ).toBeInTheDocument()

    expect(
      screen.queryByRole('heading', {
        name: 'Lifecycle history',
      }),
    ).not.toBeInTheDocument()

    expect(detailRequests(fetchMock)).toHaveLength(1)
  })

  it('isolates history failures and allows history retry', async () => {
    const user = userEvent.setup()

    let attempts = 0

    mockBackend(undefined, {
      history: () => {
        attempts += 1

        return attempts === 1
          ? Response.json({}, { status: 503 })
          : Response.json(TEST_HISTORY)
      },
    })

    renderApp(DETAIL_PATH)

    expect(
      await screen.findByText(
        'Unable to load lifecycle history',
      ),
    ).toBeInTheDocument()

    expect(
      await screen.findByRole('link', {
        name: TEST_RELATED_INCIDENT.title,
      }),
    ).toBeInTheDocument()

    await user.click(
      screen.getByRole('button', {
        name: 'Retry history',
      }),
    )

    expect(
      await screen.findByText('Incident acknowledged'),
    ).toBeInTheDocument()
  })

  it('isolates correlation failures and allows related incident retry', async () => {
    const user = userEvent.setup()

    let attempts = 0

    mockBackend(undefined, {
      related: (id, params) => {
        attempts += 1

        return attempts === 1
          ? Response.json({}, { status: 503 })
          : Response.json(makeRelatedPage(params, id))
      },
    })

    renderApp(DETAIL_PATH)

    expect(
      await screen.findByText(
        'Unable to load related incidents',
      ),
    ).toBeInTheDocument()

    expect(
      await screen.findByText(
        'No lifecycle transitions recorded',
      ),
    ).toBeInTheDocument()

    await user.click(
      screen.getByRole('button', {
        name: 'Retry related',
      }),
    )

    expect(
      await screen.findByRole('link', {
        name: TEST_RELATED_INCIDENT.title,
      }),
    ).toBeInTheDocument()
  })

  it('recovers from a temporary incident detail failure', async () => {
    const user = userEvent.setup()

    let attempts = 0

    mockBackend(undefined, {
      detail: () => {
        attempts += 1

        return attempts === 1
          ? Response.json({}, { status: 503 })
          : Response.json(TEST_INCIDENT)
      },
    })

    renderApp(DETAIL_PATH)

    expect(
      await screen.findByRole('alert'),
    ).toHaveTextContent(
      'Backend request failed (HTTP 503).',
    )

    await user.click(
      screen.getByRole('button', {
        name: 'Retry details',
      }),
    )

    expect(
      await screen.findByRole('heading', {
        name: TEST_INCIDENT.title,
      }),
    ).toBeInTheDocument()
  })
})
