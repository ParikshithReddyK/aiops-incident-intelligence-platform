import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { RefreshCw } from 'lucide-react'
import {
  buildActivityWindows, completedMinute, getLogActivity,
  getLogSeverityCounts, getIncidentStatusCounts,
} from '../api/operationsCharts'
import type {
  ActivityDatum, ActivityHours, CountDatum,
} from '../api/operationsCharts'
import '../operations-charts.css'

const statusLabels: Record<string, string> = {
  OPEN: 'Open',
  ACKNOWLEDGED: 'Acknowledged',
  RESOLVED: 'Resolved',
}

const formatUtc = new Intl.DateTimeFormat('en-GB', {
  timeZone: 'UTC',
  day: '2-digit',
  month: 'short',
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
})

function utc(value: string): string {
  return formatUtc.format(new Date(value))
}

function CountChart<T extends string>({ data, ariaLabel }: {
  data: CountDatum<T>[]
  ariaLabel: string
}) {
  const total = data.reduce((sum, datum) => sum + datum.count, 0)
  if (total === 0) return <p className="ops-empty" role="status">No records in this scope.</p>

  return (
    <ul className="ops-distribution" aria-label={ariaLabel}>
      {data.map(({ label, count }) => {
        const share = count / total * 100
        return (
          <li key={label}>
            <div className="ops-distribution-label">
              <span className="ops-category">
                <span className={'ops-dot ops-tone-' + label.toLowerCase()} aria-hidden="true" />
                {statusLabels[label] ?? label}
              </span>
              <strong>{count.toLocaleString()}</strong>
            </div>
            <div className="ops-distribution-track" aria-hidden="true">
              <div className={'ops-distribution-fill ops-tone-' + label.toLowerCase()}
                style={{ width: share + '%' }} />
            </div>
            <span className="ops-percent">{share.toFixed(1)}%</span>
          </li>
        )
      })}
    </ul>
  )
}

function ActivityChart({ data }: { data: ActivityDatum[] }) {
  const max = Math.max(1, ...data.map((datum) => datum.count))
  const total = data.reduce((sum, datum) => sum + datum.count, 0)
  if (total === 0) return <p className="ops-empty" role="status">No log activity in this time range.</p>

  return (
    <>
      <div className="ops-chart-summary">
        <strong>{total.toLocaleString()}</strong>
        <span>log events in selected range</span>
      </div>
      <ol className="ops-activity-chart" aria-label="Log activity by UTC time window">
        {data.map((datum) => (
          <li key={datum.from}
            title={utc(datum.from) + ' – ' + utc(datum.to) + ' UTC: ' + datum.count + ' logs'}>
            <strong className="ops-bar-count">{datum.count.toLocaleString()}</strong>
            <div className="ops-bar-track" aria-hidden="true">
              <div className="ops-bar-fill" style={{ height: (datum.count / max * 100) + '%' }} />
            </div>
            <span className="ops-bar-label">{utc(datum.from)}</span>
          </li>
        ))}
      </ol>
      <p className="ops-chart-note">Bucket start times in UTC. Each bar shows its exact event count.</p>
    </>
  )
}

function ChartFailure({ retry, fetching }: { retry: () => void; fetching: boolean }) {
  return (
    <div className="query-error" role="alert">
      <p>Chart data is unavailable.</p>
      <button className="action-button" type="button" disabled={fetching} onClick={retry}>
        Retry chart
      </button>
    </div>
  )
}

export function OperationsCharts() {
  const [hours, setHours] = useState<ActivityHours>(6)
  const [anchor, setAnchor] = useState(() => completedMinute(Date.now()))
  const windows = buildActivityWindows(anchor, hours)
  const from = windows[0].from
  const to = windows[windows.length - 1].to

  const activity = useQuery({
    queryKey: ['logs', 'overview', 'activity', from, to],
    queryFn: ({ signal }) => getLogActivity(windows, signal),
  })
  const severity = useQuery({
    queryKey: ['logs', 'overview', 'severity', from, to],
    queryFn: ({ signal }) => getLogSeverityCounts(from, to, signal),
  })
  const status = useQuery({
    queryKey: ['incidents', 'overview', 'status'],
    queryFn: ({ signal }) => getIncidentStatusCounts(signal),
  })

  const fetching = activity.isFetching || severity.isFetching || status.isFetching

  function refresh() {
    const next = completedMinute(Date.now())
    if (anchor === next) {
      void activity.refetch()
      void severity.refetch()
    } else {
      setAnchor(next)
    }
    void status.refetch()
  }

  return (
    <section className="ops-charts" aria-label="Operational analytics">
      <div className="ops-controls">
        <div>
          <h2>Operational analytics</h2>
          <p>{utc(from)} – {utc(to)} UTC</p>
        </div>
        <div className="ops-control-actions">
          <label htmlFor="ops-time-range">Time range</label>
          <select id="ops-time-range" value={hours}
            onChange={(event) => {
              setHours(event.target.value === '24' ? 24 : 6)
              setAnchor(completedMinute(Date.now()))
            }}>
            <option value={6}>Last 6 hours</option>
            <option value={24}>Last 24 hours</option>
          </select>
          <button type="button" className="action-button" disabled={fetching}
            onClick={refresh}>
            <RefreshCw size={15} aria-hidden="true" /> Refresh charts
          </button>
        </div>
      </div>

      <div className="ops-chart-grid">
        <section className="panel ops-chart-panel ops-chart-wide"
          aria-labelledby="ops-activity-heading">
          <div className="panel-header">
            <h3 id="ops-activity-heading">Log activity</h3>
            <span className="ops-chart-note">{hours / 6}h buckets</span>
          </div>
          {activity.isPending ? <p role="status">Loading log activity...</p> :
            activity.isError ? <ChartFailure retry={() => void activity.refetch()} fetching={activity.isFetching} /> :
            <ActivityChart data={activity.data} />}
        </section>

        <section className="panel ops-chart-panel" aria-labelledby="ops-severity-heading">
          <div className="panel-header">
            <h3 id="ops-severity-heading">Log severity distribution</h3>
            <span className="ops-chart-note">Selected time range</span>
          </div>
          {severity.isPending ? <p role="status">Loading log severity...</p> :
            severity.isError ? <ChartFailure retry={() => void severity.refetch()} fetching={severity.isFetching} /> :
            <CountChart data={severity.data} ariaLabel="Log severity counts" />}
        </section>

        <section className="panel ops-chart-panel" aria-labelledby="ops-status-heading">
          <div className="panel-header">
            <h3 id="ops-status-heading">Incident status breakdown</h3>
            <span className="ops-chart-note">All persisted incidents</span>
          </div>
          {status.isPending ? <p role="status">Loading incident status...</p> :
            status.isError ? <ChartFailure retry={() => void status.refetch()} fetching={status.isFetching} /> :
            <CountChart data={status.data} ariaLabel="Incident status counts" />}
        </section>
      </div>
    </section>
  )
}
