import { PageHeading } from '../components/PageHeading'
import { MonitoringLinks } from '../components/MonitoringLinks'

export function ObservabilityPage() {
  return (
    <>
      <PageHeading
        title="Observability"
        description="Inspect application metrics, monitoring targets and runtime performance."
      />

      <section className="panel observability-panel">
        <div className="panel-header">
          <h2>Monitoring tools</h2>
        </div>

        <MonitoringLinks />

        <p className="muted-note">
          These links require the local Prometheus and Grafana
          containers to be running.
        </p>
      </section>
    </>
  )
}
