import type { LogEvent } from '../types/logs'

interface LogTableProps {
  logs: LogEvent[]
}

function formatUtc(timestamp: string): string {
  return timestamp.replace('T', ' ').replace(/Z$/, ' UTC')
}

export function LogTable({ logs }: LogTableProps) {
  return (
    <div
      className="log-table-scroll"
      role="region"
      aria-label="Log search results"
      tabIndex={0}
    >
      <table className="log-table">
        <caption className="sr-only">
          Application log events
        </caption>

        <thead>
          <tr>
            <th scope="col">Event time (UTC)</th>
            <th scope="col">Level</th>
            <th scope="col">Service</th>
            <th scope="col">Message</th>
            <th scope="col">Received time (UTC)</th>
          </tr>
        </thead>

        <tbody>
          {logs.map((log) => (
            <tr key={log.id}>
              <td className="log-timestamp">
                <time dateTime={log.timestamp}>
                  {formatUtc(log.timestamp)}
                </time>
              </td>

              <td>
                <span
                  className={`log-level log-level-${log.level.toLowerCase()}`}
                >
                  {log.level}
                </span>
              </td>

              <td className="log-service">
                {log.serviceName}
              </td>

              <td className="log-message">
                <p>{log.message}</p>
                <span className="log-event-id">
                  {log.id}
                </span>
              </td>

              <td className="log-timestamp">
                <time dateTime={log.receivedAt}>
                  {formatUtc(log.receivedAt)}
                </time>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
