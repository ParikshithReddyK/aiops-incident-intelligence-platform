import { useBackendHealth } from '../hooks/useBackendHealth'

export function BackendHealthIndicator() {
  const health = useBackendHealth()

  let label = 'Checking backend'
  let tone = 'pending'

  if (health.isError) {
    label = 'Backend unavailable'
    tone = 'down'
  } else if (health.data?.status === 'UP') {
    label = 'Backend UP'
    tone = 'up'
  } else if (health.data) {
    label = 'Backend not UP'
    tone = 'down'
  }

  return (
    <span
      className={`backend-health backend-health-${tone}`}
      role="status"
    >
      <span className="backend-health-dot" aria-hidden="true" />
      {label}
    </span>
  )
}
