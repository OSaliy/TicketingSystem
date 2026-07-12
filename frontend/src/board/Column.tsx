import { useDroppable } from '@dnd-kit/core'
import type { Ticket, TicketState } from '../api/types'
import { STATE_LABELS } from './logic'
import { Card } from './Card'

interface ColumnProps {
  state: TicketState
  tickets: Ticket[]
  epicTitles: Map<string, string>
}

export function Column({ state, tickets, epicTitles }: ColumnProps) {
  const { setNodeRef, isOver } = useDroppable({ id: state })
  return (
    <section className={`column${isOver ? ' column-over' : ''}`} aria-label={STATE_LABELS[state]}>
      <header className="column-header">
        {STATE_LABELS[state]} <span className="column-count">{tickets.length}</span>
      </header>
      <div ref={setNodeRef} className="column-body">
        {tickets.map((ticket) => (
          <Card
            key={ticket.id}
            ticket={ticket}
            epicTitle={ticket.epicId ? epicTitles.get(ticket.epicId) : undefined}
          />
        ))}
      </div>
    </section>
  )
}
