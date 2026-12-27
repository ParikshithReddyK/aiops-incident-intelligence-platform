import { useState } from 'react'
import type { FormEvent } from 'react'

import {
  DEFAULT_INCIDENT_QUERY,
  INCIDENT_SEVERITIES,
  INCIDENT_STATUSES,
  type IncidentQuery,
  type IncidentSeverity,
  type IncidentStatus,
} from '../types/incidents'

interface IncidentFiltersProps {
  disabled: boolean
  onApply: (query: IncidentQuery) => void
}

export function IncidentFilters({
  disabled,
  onApply,
}: IncidentFiltersProps) {
  const [serviceName, setServiceName] = useState('')
  const [status, setStatus] = useState<IncidentStatus | ''>('')
  const [severity, setSeverity] =
    useState<IncidentSeverity | ''>('')
  const [size, setSize] = useState(20)

  function applyFilters(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()

    if (disabled) {
      return
    }

    onApply({
      page: 0,
      size,
      status: status || undefined,
      severity: severity || undefined,
      serviceName: serviceName.trim() || undefined,
    })
  }

  function resetFilters() {
    setServiceName('')
    setStatus('')
    setSeverity('')
    setSize(20)

    onApply({ ...DEFAULT_INCIDENT_QUERY })
  }

  return (
    <form
      className="panel"
      aria-label="Incident filters"
      onSubmit={applyFilters}
    >
      <div className="panel-header">
        <h2>Filter incidents</h2>
      </div>

      <fieldset
        disabled={disabled}
        className="incident-filter-fieldset"
      >
        <div className="filter-grid">
          <label className="filter-field">
            <span>Service name</span>

            <input
              type="text"
              value={serviceName}
              maxLength={100}
              placeholder="e.g. payment-service"
              onChange={(event) =>
                setServiceName(event.target.value)
              }
            />
          </label>

          <label className="filter-field">
            <span>Status</span>

            <select
              value={status}
              onChange={(event) =>
                setStatus(
                  event.target.value as IncidentStatus | '',
                )
              }
            >
              <option value="">All statuses</option>

              {INCIDENT_STATUSES.map((item) => (
                <option key={item} value={item}>
                  {item}
                </option>
              ))}
            </select>
          </label>

          <label className="filter-field">
            <span>Severity</span>

            <select
              value={severity}
              onChange={(event) =>
                setSeverity(
                  event.target.value as IncidentSeverity | '',
                )
              }
            >
              <option value="">All severities</option>

              {INCIDENT_SEVERITIES.map((item) => (
                <option key={item} value={item}>
                  {item}
                </option>
              ))}
            </select>
          </label>

          <label className="filter-field">
            <span>Rows per page</span>

            <select
              value={size}
              onChange={(event) =>
                setSize(Number(event.target.value))
              }
            >
              {[10, 20, 50, 100].map((item) => (
                <option key={item} value={item}>
                  {item}
                </option>
              ))}
            </select>
          </label>
        </div>

        <div className="filter-actions">
          <button type="submit" className="primary-button">
            Apply filters
          </button>

          <button
            type="button"
            className="action-button"
            onClick={resetFilters}
          >
            Reset filters
          </button>
        </div>
      </fieldset>
    </form>
  )
}
