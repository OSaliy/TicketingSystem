import { describe, expect, it, vi, beforeEach } from 'vitest'
import { renderHook, waitFor } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import type { Ticket } from '../api/types'
import { useMoveTicket } from './useMoveTicket'
import * as ticketsApi from '../api/tickets'

vi.mock('../api/tickets', () => ({
  updateTicket: vi.fn(),
}))

const updateTicketMock = vi.mocked(ticketsApi.updateTicket)

function ticket(id: string, state: Ticket['state']): Ticket {
  return {
    id,
    teamId: 'team-1',
    epicId: null,
    title: `Ticket ${id}`,
    body: 'b',
    type: 'TASK',
    state,
    assigneeId: null,
    createdById: null,
    createdAt: '2026-07-01T00:00:00Z',
    updatedAt: '2026-07-13T10:00:00Z',
  }
}

const QUERY_KEY = ['tickets', { teamId: 'team-1' }]

function setup() {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  queryClient.setQueryData<Ticket[]>(QUERY_KEY, [ticket('t1', 'BACKLOG'), ticket('t2', 'DONE')])
  const onError = vi.fn()
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
  )
  const hook = renderHook(() => useMoveTicket(QUERY_KEY, onError), { wrapper })
  return { queryClient, onError, hook }
}

beforeEach(() => {
  updateTicketMock.mockReset()
})

describe('useMoveTicket (drag-and-drop → PATCH)', () => {
  it('PATCHes the new state and applies it optimistically', async () => {
    const { queryClient, hook } = setup()
    updateTicketMock.mockResolvedValue(ticket('t1', 'IN_REVIEW'))

    hook.result.current.mutate({ ticketId: 't1', newState: 'IN_REVIEW' })

    // optimistic: the cache flips before the server answers
    await waitFor(() => {
      const cached = queryClient.getQueryData<Ticket[]>(QUERY_KEY)
      expect(cached?.find((t) => t.id === 't1')?.state).toBe('IN_REVIEW')
    })
    await waitFor(() => expect(hook.result.current.isSuccess).toBe(true))
    expect(updateTicketMock).toHaveBeenCalledWith('t1', { state: 'IN_REVIEW' })
  })

  it('rolls the card back and reports the error when the PATCH fails', async () => {
    const { queryClient, onError, hook } = setup()
    updateTicketMock.mockRejectedValue(new Error('Server exploded'))

    hook.result.current.mutate({ ticketId: 't1', newState: 'DONE' })

    await waitFor(() => expect(hook.result.current.isError).toBe(true))
    const cached = queryClient.getQueryData<Ticket[]>(QUERY_KEY)
    expect(cached?.find((t) => t.id === 't1')?.state).toBe('BACKLOG') // rolled back
    expect(onError).toHaveBeenCalledWith('Server exploded')
  })
})
