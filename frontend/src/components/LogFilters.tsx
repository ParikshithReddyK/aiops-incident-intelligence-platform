import { useState } from 'react'
import type { FormEvent } from 'react'

import {
  DEFAULT_LOG_QUERY,
  LOG_LEVELS,
  type LogLevel,
  type LogQuery,
  type LogSortField,
  type SortDirection,
} from '../types/logs'

interface FilterValues {
  serviceName: string
  level: LogLevel | ''
  from: string
  to: string
  sortBy: LogSortField
  direction: SortDirection
  size: number
}

const DEFAULT_FILTERS: FilterValues = {
  serviceName: '',
  level: '',
  from: '',
  to: '',
  sortBy: 'receivedAt',
  direction: 'DESC',
  size: 20,
}

interface LogFiltersProps {
  onApply: (query: LogQuery) => void
}

function toUtc(value: string): string | undefined {
  if (!value) {
    return undefined
  }

  const date = new Date(value)

  if (!Number.isFinite(date.getTime())) {
    throw new Error('Enter a valid date and time.')
  }

  return date.toISOString()
}

export function LogFilters({ onApply }: LogFiltersProps) {
  const [filters, setFilters] = useState(DEFAULT_FILTERS)
  const [error, setError] = useState('')

  function update<K extends keyof FilterValues>(
    key: K,
    value: FilterValues[K],
  ) {
    setFilters((current) => ({
      ...current,
      [key]: value,
    }))
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError('')

    try {
      const from = toUtc(filters.from)
      const to = toUtc(filters.to)

      if (from && to && Date.parse(from) >= Date.parse(to)) {
        throw new Error('The start time must be before the end time.')
      }

      onApply({
        page: 0,
        size: filters.size,
        sortBy: filters.sortBy,
        direction: filters.direction,
        serviceName: filters.serviceName.trim() || undefined,
        level: filters.level || undefined,
        from,
        to,
      })
    } catch (exception) {
      setError(
        exception instanceof Error
          ? exception.message
          : 'Invalid filter values.',
      )
    }
  }

  function resetFilters() {
    setFilters(DEFAULT_FILTERS)
    setError('')
    onApply({ ...DEFAULT_LOG_QUERY })
  }

  return (
    <form
      className="panel log-filters"
      onSubmit={handleSubmit}
      aria-label="Log filters"
    >
      <div className="panel-header">
        <h2>Filter logs</h2>
      </div>

      <div className="filter-grid">
        <label className="filter-field">
          <span>Service name</span>

          <input
            type="text"
            value={filters.serviceName}
            maxLength={100}
            placeholder="e.g. payment-service"
            onChange={(event) =>
              update('serviceName', event.target.value)
            }
          />
        </label>

        <label className="filter-field">
          <span>Log level</span>

          <select
            value={filters.level}
            onChange={(event) =>
              update(
                'level',
                event.target.value as LogLevel | '',
              )
            }
          >
            <option value="">All levels</option>

            {LOG_LEVELS.map((level) => (
              <option key={level} value={level}>
                {level}
              </option>
            ))}
          </select>
        </label>

        <label className="filter-field">
          <span>From (local time)</span>

          <input
            type="datetime-local"
            value={filters.from}
            onChange={(event) =>
              update('from', event.target.value)
            }
          />
        </label>

        <label className="filter-field">
          <span>To (exclusive, local time)</span>

          <input
            type="datetime-local"
            value={filters.to}
            onChange={(event) =>
              update('to', event.target.value)
            }
          />
        </label>

        <label className="filter-field">
          <span>Sort by</span>

          <select
            value={filters.sortBy}
            onChange={(event) =>
              update(
                'sortBy',
                event.target.value as LogSortField,
              )
            }
          >
            <option value="receivedAt">Received time</option>
            <option value="timestamp">Event time</option>
          </select>
        </label>

        <label className="filter-field">
          <span>Sort direction</span>

          <select
            value={filters.direction}
            onChange={(event) =>
              update(
                'direction',
                event.target.value as SortDirection,
              )
            }
          >
            <option value="DESC">Newest first</option>
            <option value="ASC">Oldest first</option>
          </select>
        </label>

        <label className="filter-field">
          <span>Rows per page</span>

          <select
            value={filters.size}
            onChange={(event) =>
              update('size', Number(event.target.value))
            }
          >
            {[10, 20, 50, 100].map((size) => (
              <option key={size} value={size}>
                {size}
              </option>
            ))}
          </select>
        </label>
      </div>

      {error && (
        <p className="filter-error" role="alert">
          {error}
        </p>
      )}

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
    </form>
  )
}
