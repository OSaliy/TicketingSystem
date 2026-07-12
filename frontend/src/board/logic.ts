import type { Ticket, TicketState } from '../api/types'

/** Workflow order — exactly these five columns. */
export const STATES: TicketState[] = ['BACKLOG', 'TODO', 'IN_PROGRESS', 'IN_REVIEW', 'DONE']

export const STATE_LABELS: Record<TicketState, string> = {
  BACKLOG: 'Backlog',
  TODO: 'To Do',
  IN_PROGRESS: 'In Progress',
  IN_REVIEW: 'In Review',
  DONE: 'Done',
}

/**
 * Groups tickets into board columns. The API returns tickets sorted by
 * modified_at desc; the per-column order preserves it.
 */
export function groupByState(tickets: Ticket[]): Record<TicketState, Ticket[]> {
  const groups = Object.fromEntries(STATES.map((s) => [s, [] as Ticket[]])) as Record<TicketState, Ticket[]>
  for (const ticket of tickets) {
    groups[ticket.state]?.push(ticket)
  }
  return groups
}

export interface DropIntent {
  ticketId: string
  newState: TicketState
}

/**
 * Turns a dnd-kit drop (card id over column id) into a state-change intent.
 * Returns null when nothing should happen: dropped outside a column, onto
 * an unknown ticket, or onto the column it is already in.
 */
export function planDrop(
  activeId: string | null,
  overId: string | null,
  tickets: Ticket[],
): DropIntent | null {
  if (!activeId || !overId) return null
  if (!STATES.includes(overId as TicketState)) return null
  const ticket = tickets.find((t) => t.id === activeId)
  if (!ticket || ticket.state === overId) return null
  return { ticketId: activeId, newState: overId as TicketState }
}
