import { useState } from 'react'

import {
  ChevronLeft,
  ChevronRight,
  FileText,
  RefreshCw,
} from 'lucide-react'

import { PageHeading } from '../components/PageHeading'
import { LogFilters } from '../components/LogFilters'
import { LogTable } from '../components/LogTable'

import { useLogs } from '../hooks/useLogs'

import {
  DEFAULT_LOG_QUERY,
  type LogQuery,
} from '../types/logs'

export function LogExplorerPage() {
  const [query, setQuery] = useState<LogQuery>({
    ...DEFAULT_LOG_QUERY,
  })

  const logs = useLogs(query)

  function navigatePage(page: number) {
    setQuery((current) => ({
      ...current,
      page: Math.max(0, page),
    }))
  }

  const data = logs.data

  return (
    <>
      <PageHeading
        title="Log explorer"
        description="Inspect stored application logs and investigate service-level failures."
      />

      <LogFilters onApply={setQuery} />

      <section
        className="panel log-results"
        aria-labelledby="log-results-title"
        aria-busy={logs.isFetching}
      >
        <div className="panel-header">
          <div>
            <h2 id="log-results-title">Log events</h2>

            {data && !logs.isError && (
              <p className="result-count">
                {data.totalElements.toLocaleString()} matching events
              </p>
            )}
          </div>

          <button
            type="button"
            className="action-button"
            onClick={() => void logs.refetch()}
            disabled={logs.isFetching}
          >
            <RefreshCw size={15} aria-hidden="true" />
            {logs.isFetching ? 'Refreshing...' : 'Refresh'}
          </button>
        </div>

        {logs.isPending && (
          <div className="empty-state" role="status">
            <p>Loading log events...</p>
          </div>
        )}

        {logs.isError && (
          <div className="query-error" role="alert">
            <div>
              <strong>Unable to load logs</strong>
              <p>{logs.error.message}</p>
            </div>

            <button
              className="action-button"
              onClick={() => void logs.refetch()}
              disabled={logs.isFetching}
            >
              Retry
            </button>
          </div>
        )}

        {data && !logs.isError && (
          <>
            {data.content.length > 0 ? (
              <LogTable logs={data.content} />
            ) : (
              <div className="empty-state">
                <span className="empty-state-icon">
                  <FileText size={28} aria-hidden="true" />
                </span>

                <h3>No logs on this page</h3>

                <p>
                  {data.totalElements > 0
                    ? 'Go back to a previous page to view available logs.'
                    : 'No events match the selected filters.'}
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
                  disabled={data.first || logs.isFetching}
                  onClick={() => navigatePage(data.page - 1)}
                >
                  <ChevronLeft size={16} aria-hidden="true" />
                  Previous
                </button>

                <button
                  type="button"
                  className="action-button"
                  disabled={data.last || logs.isFetching}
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
