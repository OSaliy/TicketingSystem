import { get, post } from './client'
import type { TicketComment } from './types'

export const listComments = (ticketId: string) =>
  get<TicketComment[]>(`/api/tickets/${ticketId}/comments`)

export const addComment = (ticketId: string, body: string) =>
  post<TicketComment>(`/api/tickets/${ticketId}/comments`, { body })
