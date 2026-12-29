import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { makeIncidentPage, makeLogPage, mockBackend, renderApp } from './testUtils'

const severityCounts: Record<string, number> = {
  TRACE: 0, DEBUG: 0, INFO: 151, WARN: 24, ERROR: 65,
}
const statusCounts: Record<string, number> = {
  OPEN: 4, ACKNOWLEDGED: 2, RESOLVED: 3,
}

function logCount(params: URLSearchParams) {
  const level = params.get('level')
  return level ? severityCounts[level] : params.has('from') ? 40 : 240
}

function incidentCount(params: URLSearchParams) {
  if (params.get('severity') === 'CRITICAL') return 1
  const status = params.get('status')
  return status ? statusCounts[status] : 9
}

function setup() {
  return mockBackend(
    (params) => Response.json(makeLogPage(params, logCount(params))),
    { list: (params) => Response.json(makeIncidentPage(params, incidentCount(params))) },
  )
}

describe('Operations analytics dashboard', () => {
  it('displays log activity totals, exact severity counts and incident statuses', async () => {
    setup()
    renderApp()
    const activity = screen.getByRole('region', { name: 'Log activity' })
    const severity = screen.getByRole('region', { name: 'Log severity distribution' })
    const statuses = screen.getByRole('region', { name: 'Incident status breakdown' })
    expect(await within(activity).findByText('240')).toBeInTheDocument()
    expect(within(activity).getByRole('list').children).toHaveLength(6)
    expect(await within(severity).findByText('65')).toBeInTheDocument()
    expect(within(severity).getByText('ERROR')).toBeInTheDocument()
    expect(within(severity).getByText('27.1%')).toBeInTheDocument()
    expect(await within(statuses).findByText('Acknowledged')).toBeInTheDocument()
    expect(within(statuses).getByText('4')).toBeInTheDocument()
    expect(within(statuses).getByText('2')).toBeInTheDocument()
    expect(within(statuses).getByText('3')).toBeInTheDocument()
  })

  it('changes the selected range to six four-hour buckets', async () => {
    const fetchMock = setup()
    renderApp()
    const activity = screen.getByRole('region', { name: 'Log activity' })
    await within(activity).findByText('240')
    fetchMock.mockClear()
    fireEvent.change(screen.getByLabelText('Time range'), { target: { value: '24' } })
    expect(within(activity).getByText('4h buckets')).toBeInTheDocument()
    await waitFor(() => {
      const buckets = fetchMock.mock.calls
        .map(([input]) => new URL(String(input), 'http://localhost').searchParams)
        .filter((params) => params.has('from') && params.has('to') && !params.has('level'))
      expect(buckets).toHaveLength(6)
      for (const params of buckets) {
        expect(Date.parse(params.get('to')!) - Date.parse(params.get('from')!))
          .toBe(4 * 3600000)
      }
    })
    expect(await within(activity).findByText('240')).toBeInTheDocument()
  })

  it('refreshes the analytics through the live APIs', async () => {
    const fetchMock = setup()
    renderApp()
    const button = screen.getByRole('button', { name: 'Refresh charts' })
    await waitFor(() => expect(button).toBeEnabled())
    fetchMock.mockClear()
    fireEvent.click(button)
    await waitFor(() => {
      const countRequests = fetchMock.mock.calls
        .map(([input]) => new URL(String(input), 'http://localhost'))
        .filter((url) =>
          url.searchParams.has('from') ||
          (url.pathname === '/api/v1/incidents' && url.searchParams.has('status')),
        )
      expect(countRequests.length).toBeGreaterThanOrEqual(14)
    })
    await waitFor(() => expect(button).toBeEnabled())
  })

  it('renders empty states for real zero totals', async () => {
    mockBackend((params) => Response.json(makeLogPage(params, 0)), {
      list: (params) => Response.json(makeIncidentPage(params, 0)),
    })
    renderApp()
    expect(await screen.findByText('No log activity in this time range.')).toBeInTheDocument()
    const severity = screen.getByRole('region', { name: 'Log severity distribution' })
    const statuses = screen.getByRole('region', { name: 'Incident status breakdown' })
    expect(await within(severity).findByText('No records in this scope.')).toBeInTheDocument()
    expect(await within(statuses).findByText('No records in this scope.')).toBeInTheDocument()
    expect(screen.queryByText('NaN%')).not.toBeInTheDocument()
  })

  it('isolates a severity failure and retries just that chart', async () => {
    let fail = true
    mockBackend((params) => fail && params.get('level') === 'ERROR'
      ? Response.json({ message: 'Unavailable' }, { status: 503 })
      : Response.json(makeLogPage(params, logCount(params))), {
      list: (params) => Response.json(makeIncidentPage(params, incidentCount(params))),
    })
    renderApp()
    const severity = screen.getByRole('region', { name: 'Log severity distribution' })
    expect(await within(severity).findByRole('alert')).toHaveTextContent('Chart data is unavailable.')
    expect(await within(screen.getByRole('region', { name: 'Log activity' })).findByText('240')).toBeInTheDocument()
    expect(await within(screen.getByRole('region', { name: 'Incident status breakdown' })).findByText('Acknowledged')).toBeInTheDocument()
    fail = false
    fireEvent.click(within(severity).getByRole('button', { name: 'Retry chart' }))
    expect(await within(severity).findByText('65')).toBeInTheDocument()
    expect(within(severity).queryByRole('alert')).not.toBeInTheDocument()
  })
})
