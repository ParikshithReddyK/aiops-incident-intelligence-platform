import { fireEvent, screen, waitFor } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { mockBackend, renderApp, TEST_INCIDENT } from './testUtils'
import {
  INTELLIGENCE_ID, HYBRID_RESPONSE, LEGACY_RESPONSE,
  RCA_RESPONSE, RCA_EMPTY, RCA_LIMITED,
} from './intelligenceFixtures'

type Handler = () => Response
const missing = () => new Response(null, { status: 404 })
function mockIntelligence(options: {
  hybrid?: Handler
  legacy?: Handler
  rca?: Handler
} = {}) {
  const base = mockBackend()
  const fetchMock = vi.fn<typeof fetch>(async (input, init) => {
    const path = new URL(String(input), 'http://localhost').pathname
    const prefix = '/api/v1/incidents/' + INTELLIGENCE_ID
    if (path === prefix + '/hybrid-evidence') return (options.hybrid ?? missing)()
    if (path === prefix + '/anomaly-evidence') return (options.legacy ?? missing)()
    if (path === prefix + '/root-cause-analysis') return (options.rca ?? (() => Response.json(RCA_EMPTY)))()
    return base(input, init)
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

const anomalyPath = '/anomalies?incidentId=' + INTELLIGENCE_ID
const rcaPath = '/root-cause?incidentId=' + INTELLIGENCE_ID

describe('Explainable incident investigation pages', () => {
  it('lists real incident choices and opens selected evidence', async () => {
    mockIntelligence({ hybrid: () => Response.json(HYBRID_RESPONSE) })
    renderApp('/anomalies')
    fireEvent.click(await screen.findByRole('link', { name: TEST_INCIDENT.title }))
    expect(await screen.findByRole('heading', { name: 'Hybrid decision' })).toBeInTheDocument()
  })

  it('renders statistical baseline and model score from hybrid evidence', async () => {
    mockIntelligence({ hybrid: () => Response.json(HYBRID_RESPONSE) })
    renderApp(anomalyPath)
    expect(await screen.findByRole('heading', { name: 'Isolation Forest' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Statistical baseline' })).toBeInTheDocument()
    expect(screen.getByText('0.72')).toBeInTheDocument()
    expect(screen.getByText('0.55')).toBeInTheDocument()
    expect(screen.getByText(/score is not a probability/i)).toBeInTheDocument()
  })

  it('renders legacy evidence without inventing a model prediction', async () => {
    mockIntelligence({ legacy: () => Response.json(LEGACY_RESPONSE) })
    renderApp(anomalyPath)
    expect(await screen.findByRole('heading', { name: 'Statistical baseline' })).toBeInTheDocument()
    expect(screen.getByText(/does not contain a model assessment/i)).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Isolation Forest' })).not.toBeInTheDocument()
  })

  it('shows missing records as unavailable evidence, not normality', async () => {
    mockIntelligence()
    renderApp(anomalyPath)
    expect(await screen.findByText(/No persisted anomaly evidence is available/i)).toBeInTheDocument()
    expect(screen.queryByText('0.72')).not.toBeInTheDocument()
  })

  it('shows errors and allows a successful retry', async () => {
    let attempts = 0
    mockIntelligence({
      hybrid: () => ++attempts === 1 ? new Response(null, { status: 503 }) : Response.json(HYBRID_RESPONSE),
    })
    renderApp(anomalyPath)
    expect(await screen.findByText(/HTTP 503/)).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Retry analysis' }))
    expect(await screen.findByRole('heading', { name: 'Hybrid decision' })).toBeInTheDocument()
  })

  it('renders backend-ranked candidates, evidence and investigation steps', async () => {
    mockIntelligence({ rca: () => Response.json(RCA_RESPONSE) })
    renderApp(rcaPath)
    expect(await screen.findByRole('heading', { name: 'Ranked root cause candidates' })).toBeInTheDocument()
    expect(screen.getByText('85/100')).toBeInTheDocument()
    expect(screen.getByText('ERROR: Connection refused')).toBeInTheDocument()
    expect(screen.getByText('Verify database connectivity from the application.')).toBeInTheDocument()
    expect(screen.getByText(/not probabilities or confirmed root causes/i)).toBeInTheDocument()
  })

  it('shows insufficient evidence without candidate scores', async () => {
    mockIntelligence({ rca: () => Response.json(RCA_EMPTY) })
    renderApp(rcaPath)
    expect(await screen.findByText(/Insufficient evidence to rank/i)).toBeInTheDocument()
    expect(screen.queryByText('85/100')).not.toBeInTheDocument()
  })

  it('does not rank when evidence collection exceeds the limit', async () => {
    mockIntelligence({ rca: () => Response.json(RCA_LIMITED) })
    renderApp(rcaPath)
    expect(await screen.findByText(/exceeded its configured limit/i)).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Ranked root cause candidates' })).not.toBeInTheDocument()
  })

  it('rejects invalid URL IDs without calling evidence endpoints', async () => {
    const fetchMock = mockIntelligence()
    renderApp('/anomalies?incidentId=bad-id')
    expect(await screen.findByText(/Invalid incident ID/i)).toBeInTheDocument()
    expect(fetchMock.mock.calls.some(([input]) => String(input).includes('/hybrid-evidence'))).toBe(false)
  })

  it('navigates to RCA from incident detail without changing incident state', async () => {
    const fetchMock = mockIntelligence()
    renderApp('/incidents/' + INTELLIGENCE_ID)
    fireEvent.click(await screen.findByRole('link', { name: 'Explore root cause analysis' }))
    expect(await screen.findByText(/Insufficient evidence to rank/i)).toBeInTheDocument()
    await waitFor(() => {
      expect(fetchMock.mock.calls.some(([input]) => String(input).endsWith('/root-cause-analysis'))).toBe(true)
    })
    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'PATCH')).toBe(false)
  })
})
