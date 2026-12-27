import { useQuery } from '@tanstack/react-query'

import {
  getIncidentDetail,
  getIncidentHistory,
  getRelatedIncidents,
} from '../api/incidentDetails'

import type { CorrelationQuery } from '../types/incidentDetails'

export function useIncidentDetail(id: string) {
  return useQuery({
    queryKey: ['incidents', 'detail', id],
    queryFn: ({ signal }) => getIncidentDetail(id, signal),
  })
}

export function useIncidentHistory(id: string) {
  return useQuery({
    queryKey: ['incidents', 'history', id],
    queryFn: ({ signal }) => getIncidentHistory(id, signal),
  })
}

export function useRelatedIncidents(
  id: string,
  query: CorrelationQuery,
) {
  return useQuery({
    queryKey: ['incidents', 'related', id, query],
    queryFn: ({ signal }) =>
      getRelatedIncidents(id, query, signal),
  })
}
