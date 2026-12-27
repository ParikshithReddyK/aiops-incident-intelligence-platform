import {
  useMutation,
  useQueryClient,
} from '@tanstack/react-query'

import { transitionIncident } from '../api/incidents'

export function useIncidentTransition() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: transitionIncident,
    retry: false,

    onSettled: async () => {
      await queryClient.invalidateQueries({
        queryKey: ['incidents'],
      })
    },
  })
}
