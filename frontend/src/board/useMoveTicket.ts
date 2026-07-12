import { useMutation, useQueryClient, type QueryKey } from '@tanstack/react-query'
import { updateTicket } from '../api/tickets'
import type { Ticket } from '../api/types'
import type { DropIntent } from './logic'

/**
 * PATCHes the ticket state with an optimistic cache update; on failure the
 * previous cache snapshot is restored (the card visually returns) and the
 * caller's onError shows the message.
 */
export function useMoveTicket(queryKey: QueryKey, onError: (message: string) => void) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (intent: DropIntent) => updateTicket(intent.ticketId, { state: intent.newState }),
    onMutate: async (intent) => {
      await queryClient.cancelQueries({ queryKey })
      const previous = queryClient.getQueryData<Ticket[]>(queryKey)
      queryClient.setQueryData<Ticket[]>(queryKey, (tickets) =>
        tickets?.map((t) => (t.id === intent.ticketId ? { ...t, state: intent.newState } : t)),
      )
      return { previous }
    },
    onError: (error, _intent, context) => {
      if (context?.previous) {
        queryClient.setQueryData(queryKey, context.previous)
      }
      onError(error instanceof Error ? error.message : 'Failed to move the ticket')
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: ['tickets'] }),
  })
}
