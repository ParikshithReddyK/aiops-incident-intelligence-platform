import { useQuery } from '@tanstack/react-query'
import { getIncidents } from '../api/incidents'

import type { IncidentQuery } from '../types/incidents'

export function useIncidents(query: IncidentQuery) {
  return useQuery({
    queryKey: ['incidents', 'list', query],
    queryFn: ({ signal }) => getIncidents(query, signal),
  })
}
