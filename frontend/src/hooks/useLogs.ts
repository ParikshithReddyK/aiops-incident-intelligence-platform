import { useQuery } from '@tanstack/react-query'
import { getLogs } from '../api/logs'

import type { LogQuery } from '../types/logs'

export function useLogs(query: LogQuery) {
  return useQuery({
    queryKey: ['logs', query],
    queryFn: ({ signal }) => getLogs(query, signal),
  })
}
