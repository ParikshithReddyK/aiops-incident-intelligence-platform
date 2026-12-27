import { useState } from 'react'

import {
  ChevronLeft,
  ChevronRight,
  RefreshCw,
  TriangleAlert,
} from 'lucide-react'

import { PageHeading } from '../components/PageHeading'
import { IncidentFilters } from '../components/IncidentFilters'
import { IncidentTable } from '../components/IncidentTable'

import { useIncidents } from '../hooks/useIncidents'
import { useIncidentTransition } from '../hooks/useIncidentTransition'

import {
  DEFAULT_INCIDENT_QUERY,
  type IncidentQuery,
  type IncidentTransition,
} from '../types/incidents'

export function IncidentManagementPage() {
  const [query, setQuery] = useState<IncidentQuery>({
    ...DEFAULT_INCIDENT_QUERY,
  })

  const [selectedAction, setSelectedAction] =
    useState<IncidentTransition | null>(null)

  const incidents = useIncidents(query)
  const transition = useIncidentTransition()

  const data = incidents.data

  function applyFilters(nextQuery: IncidentQuery) {
    setSelectedAction(null)
    transition.reset()
    setQuery(nextQuery)
  }

  function navigatePage(page: number) {
    setSelectedAction(null)
    transition.reset()

    setQuery((current) => ({
      ...current,
      page: Math.max(0, page),
    }))
  }

  function requestAction(action: IncidentTransition) {
    transition.reset()
    setSelectedAction(action)
  }

  function confirmAction() {
    if (!selectedAction || transition.isPending) {
      return
    }

    transition.mutate(selectedAction)
    setSelectedAction(null)
  }

  return (
    <>
      <PageHeading
        title="Incidents"
        description="Investigate detected incidents and manage their operational lifecycle."
      />

      <IncidentFilters
        disabled={transition.isPending}
        onApply={applyFilters}
      />

      <section
        className="panel log-results"
        aria-labelledby="incident-results-title"
        aria-busy={
          incidents.isFetching || transition.isPending
        }
      >
        <div className="panel-header">
          <div>
            <h2 id="incident-results-title">
              Detected incidents
            </h2>

            {data && !incidents.isError && (
              <p className="result-count">
                {data.totalElements.toLocaleString()} matching incidents
              </p>
            )}
          </div>

          <button
            type="button"
            className="action-button"
            disabled={
              incidents.isFetching || transition.isPending
            }
            onClick={() => {
              setSelectedAction(null)
              void incidents.refetch()
            }}
          >
            <RefreshCw size={15} aria-hidden="true" />

            {incidents.isFetching
              ? 'Refreshing...'
              : 'Refresh'}
          </button>
        </div>

        {transition.isPending && (
          <p role="status" className="query-status">
            Updating incident status...
          </p>
        )}

        {transition.isSuccess && (
          <div className="incident-success" role="status">
            Incident {transition.data.status.toLowerCase()} successfully.
          </div>
        )}

        {transition.isError && (
          <div className="query-error" role="alert">
            <div>
              <strong>Unable to change incident status</strong>
              <p>{transition.error.message}</p>
              <p>Review the refreshed incident before retrying.</p>
            </div>
          </div>
        )}

        {incidents.isPending && (
          <div className="empty-state" role="status">
            <p>Loading incidents...</p>
          </div>
        )}

        {incidents.isError && (
          <div className="query-error" role="alert">
            <div>
              <strong>Unable to load incidents</strong>
              <p>{incidents.error.message}</p>
            </div>

            <button
              type="button"
              className="action-button"
              disabled={incidents.isFetching}
              onClick={() => void incidents.refetch()}
            >
              Retry
            </button>
          </div>
        )}

        {data && !incidents.isError && (
          <>
            {data.content.length > 0 ? (
              <IncidentTable
                incidents={data.content}
                selectedAction={
                  data.content.some(
                    (incident) => incident.id === selectedAction?.id,
                  )
                    ? selectedAction
                    : null
                }
                busy={transition.isPending || incidents.isFetching}
                onRequest={requestAction}
                onConfirm={confirmAction}
                onCancel={() => setSelectedAction(null)}
              />
            ) : (
              <div className="empty-state">
                <span className="empty-state-icon">
                  <TriangleAlert
                    size={28}
                    aria-hidden="true"
                  />
                </span>

                <h3>No incidents on this page</h3>

                <p>
                  {data.totalElements > 0
                    ? 'Go back to a previous page to view available incidents.'
                    : 'No incidents match the selected filters.'}
                </p>
              </div>
            )}

            <div className="pagination">
              <p>
                {data.totalPages === 0
                  ? 'No pages'
                  : `Page ${data.page + 1} of ${data.totalPages}`}
              </p>

              <div className="pagination-actions">
                <button
                  type="button"
                  className="action-button"
                  disabled={
                    data.first ||
                    incidents.isFetching ||
                    transition.isPending
                  }
                  onClick={() => navigatePage(data.page - 1)}
                >
                  <ChevronLeft size={16} aria-hidden="true" />
                  Previous
                </button>

                <button
                  type="button"
                  className="action-button"
                  disabled={
                    data.last ||
                    incidents.isFetching ||
                    transition.isPending
                  }
                  onClick={() => navigatePage(data.page + 1)}
                >
                  Next
                  <ChevronRight size={16} aria-hidden="true" />
                </button>
              </div>
            </div>
          </>
        )}
      </section>
    </>
  )
}
