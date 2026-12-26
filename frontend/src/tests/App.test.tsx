import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'

import { MemoryRouter } from 'react-router'
import { describe, expect, it } from 'vitest'

import App from '../App'

function renderApp(path = '/') {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <App />
    </MemoryRouter>,
  )
}

describe('AIOps frontend application', () => {
  it('renders the operations overview without fabricated metrics', () => {
    renderApp()

    expect(
      screen.getByRole('heading', {
        name: 'Operations overview',
      }),
    ).toBeInTheDocument()

    expect(screen.getAllByText('—')).toHaveLength(4)

    expect(
      screen.getByRole('status'),
    ).toHaveTextContent('Live data is not connected yet')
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

  it.each([
    ['/logs', 'Log explorer'],
    ['/incidents', 'Incidents'],
    ['/anomalies', 'Anomaly detection'],
    ['/root-cause', 'Root cause analysis'],
  ])('renders the feature route %s', (path, heading) => {
    renderApp(path)

    expect(
      screen.getByRole('heading', {
        name: heading,
      }),
    ).toBeInTheDocument()

    expect(
      screen.getByRole('heading', {
        name: 'API integration pending',
      }),
    ).toBeInTheDocument()
  })

  it('provides valid links to the monitoring services', () => {
    renderApp('/observability')

    expect(
      screen.getByRole('heading', {
        name: 'Observability',
      }),
    ).toBeInTheDocument()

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

  it('returns to overview from a feature page', async () => {
    const user = userEvent.setup()

    renderApp('/incidents')

    await user.click(
      screen.getByRole('link', {
        name: 'Back to overview',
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
