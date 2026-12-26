import type { LucideIcon } from 'lucide-react'

interface MetricCardProps {
  label: string
  value: string
  icon: LucideIcon
  tone?: 'blue' | 'amber' | 'red' | 'purple'
}

export function MetricCard({
  label,
  value,
  icon: Icon,
  tone = 'blue',
}: MetricCardProps) {
  return (
    <article className="metric-card">
      <div className="metric-card-header">
        <span className="metric-label">{label}</span>
        <span className={`metric-icon metric-icon-${tone}`}>
          <Icon size={19} aria-hidden="true" />
        </span>
      </div>

      <p className="metric-value">{value}</p>
    </article>
  )
}
