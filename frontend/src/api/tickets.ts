import { del, get, patch, post } from './client'
import type { Ticket, TicketState, TicketType } from './types'

export interface TicketFilters {
  teamId?: string
  type?: TicketType | ''
  epicId?: string
  q?: string
}

export function listTickets(filters: TicketFilters): Promise<Ticket[]> {
  const params = new URLSearchParams()
  if (filters.teamId) params.set('teamId', filters.teamId)
  if (filters.type) params.set('type', filters.type)
  if (filters.epicId) params.set('epicId', filters.epicId)
  if (filters.q?.trim()) params.set('q', filters.q.trim())
  const qs = params.toString()
  return get<Ticket[]>(`/api/tickets${qs ? `?${qs}` : ''}`)
}

export const getTicket = (id: string) => get<Ticket>(`/api/tickets/${id}`)

export interface CreateTicketInput {
  teamId: string
  type: TicketType
  title: string
  body: string
  epicId?: string | null
}

export const createTicket = (input: CreateTicketInput) => post<Ticket>('/api/tickets', input)

export interface UpdateTicketInput {
  teamId?: string
  epicId?: string | null
  title?: string
  body?: string
  type?: TicketType
  state?: TicketState
}

export const updateTicket = (id: string, input: UpdateTicketInput) =>
  patch<Ticket>(`/api/tickets/${id}`, input)

export const deleteTicket = (id: string) => del(`/api/tickets/${id}`)
