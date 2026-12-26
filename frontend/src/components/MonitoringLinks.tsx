import { Activity, ChartNoAxesCombined, ExternalLink } from 'lucide-react'

const monitoringServices = [
  {
    name: 'Grafana dashboard',
    description: 'Inspect operational metrics and application performance.',
    url: 'http://127.0.0.1:3000/d/aiops-operations/',
    icon: ChartNoAxesCombined,
  },
  {
    name: 'Prometheus targets',
    description: 'Inspect scrape availability and monitoring targets.',
    url: 'http://127.0.0.1:9090/targets',
    icon: Activity,
  },
]

export function MonitoringLinks() {
  return (
    <div className="monitoring-links">
      {monitoringServices.map((service) => {
        const Icon = service.icon

        return (
          <a
            key={service.name}
            className="monitoring-link"
            href={service.url}
            target="_blank"
            rel="noopener noreferrer"
          >
            <span className="tool-icon">
              <Icon size={21} aria-hidden="true" />
            </span>

            <span className="monitoring-link-content">
              <strong>{service.name}</strong>
              <span>{service.description}</span>
            </span>

            <ExternalLink
              size={16}
              aria-hidden="true"
              className="external-link-icon"
            />
          </a>
        )
      })}
    </div>
  )
}
