import { screen, within, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'

import { beforeEach, describe, expect, it } from 'vitest'

import {
  makeLogPage,
  mockBackend,
  renderApp,
  TEST_INCIDENT,
} from './testUtils'

describe('AIOps frontend application', () => {
  beforeEach(() => {
    mockBackend((params) =>
      Response.json(makeLogPage(params, 34)),
    )
  })

  it('renders exact live overview totals without fabricated metrics', async () => {
    renderApp()

    expect(
      screen.getByRole('heading', {
        name: 'Operations overview',
      }),
    ).toBeInTheDocument()

    const summary = screen.getByRole('region', {
      name: 'Operational summary',
    })

    expect(
      await within(summary).findByText('34'),
    ).toBeInTheDocument()

    await waitFor(() => {
      expect(within(summary).getAllByText('1')).toHaveLength(2)
      expect(within(summary).getByText('0')).toBeInTheDocument()
      expect(within(summary).queryByText('—')).not.toBeInTheDocument()
    })
    expect(within(summary).getByText('Total incidents')).toBeInTheDocument()
    expect(
      await screen.findByText(TEST_INCIDENT.title),
    ).toBeInTheDocument()

    expect(
      await screen.findByText('Backend UP'),
    ).toBeInTheDocument()
  })

  it('marks the overview navigation item as active', () => {
    renderApp()

    const navigation = screen.getByRole('navigation', {
      name: 'Main navigation',
    })

    expect(
      within(navigation).getByRole('link', {
        name: 'Overview',
      }),
    ).toHaveAttribute('aria-current', 'page')
  })

  it('navigates from overview to log explorer', async () => {
    const user = userEvent.setup()

    renderApp()

    const navigation = screen.getByRole('navigation', {
      name: 'Main navigation',
    })

    await user.click(
      within(navigation).getByRole('link', {
        name: 'Log explorer',
      }),
    )

    expect(
      await screen.findByRole('heading', {
        name: 'Log explorer',
      }),
    ).toBeInTheDocument()

    expect(
      within(navigation).getByRole('link', {
        name: 'Log explorer',
      }),
    ).toHaveAttribute('aria-current', 'page')

    expect(
      within(navigation).getByRole('link', {
        name: 'Overview',
      }),
    ).not.toHaveAttribute('aria-current')
  })

  it('renders log events on the direct log explorer route', async () => {
    renderApp('/logs')

    expect(
      await screen.findByText('Synthetic log event'),
    ).toBeInTheDocument()
  })

  it('renders live incidents on the incident route', async () => {
    renderApp('/incidents')

    expect(
      await screen.findByText(TEST_INCIDENT.title),
    ).toBeInTheDocument()

    expect(
      screen.getByRole('heading', {
        name: 'Incidents',
      }),
    ).toBeInTheDocument()
  })

  it.each([
    ['/anomalies', 'Anomaly detection'],
    ['/root-cause', 'Root cause analysis'],
  ])('renders the intelligence route %s', (path, heading) => {
    renderApp(path)

    expect(
      screen.getByRole('heading', {
        name: heading,
      }),
    ).toBeInTheDocument()

    expect(
      screen.getByRole('heading', {
        name: 'Select an incident',
      }),
    ).toBeInTheDocument()
  })

  it('provides valid links to both monitoring services', () => {
    renderApp('/observability')

    const grafanaLink = screen.getByRole('link', {
      name: /Grafana dashboard/,
    })

    const prometheusLink = screen.getByRole('link', {
      name: /Prometheus targets/,
    })

    expect(grafanaLink).toHaveAttribute(
      'href',
      'http://127.0.0.1:3000/d/aiops-operations/',
    )

    expect(prometheusLink).toHaveAttribute(
      'href',
      'http://127.0.0.1:9090/targets',
    )

    for (const link of [grafanaLink, prometheusLink]) {
      expect(link).toHaveAttribute('target', '_blank')
      expect(link).toHaveAttribute(
        'rel',
        'noopener noreferrer',
      )
    }
  })

  it('returns to overview from an intelligence page', async () => {
    const user = userEvent.setup()

    renderApp('/anomalies')

    await user.click(
      screen.getByRole('link', {
        name: 'Overview',
      }),
    )

    expect(
      await screen.findByRole('heading', {
        name: 'Operations overview',
      }),
    ).toBeInTheDocument()
  })

  it('renders a not-found page for unknown routes', async () => {
    const user = userEvent.setup()

    renderApp('/unknown-route')

    expect(
      screen.getByRole('heading', {
        name: 'Page not found',
      }),
    ).toBeInTheDocument()

    await user.click(
      screen.getByRole('link', {
        name: 'Return to overview',
      }),
    )

    expect(
      await screen.findByRole('heading', {
        name: 'Operations overview',
      }),
    ).toBeInTheDocument()
  })
})
