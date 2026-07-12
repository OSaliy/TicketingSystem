import { useDraggable } from '@dnd-kit/core'
import { useNavigate } from 'react-router-dom'
import type { Ticket } from '../api/types'

interface CardProps {
  ticket: Ticket
  epicTitle?: string
}

export function Card({ ticket, epicTitle }: CardProps) {
  const navigate = useNavigate()
  const { attributes, listeners, setNodeRef, transform, isDragging } = useDraggable({ id: ticket.id })

  const style = transform
    ? { transform: `translate(${transform.x}px, ${transform.y}px)`, zIndex: 10 }
    : undefined

  return (
    <div
      ref={setNodeRef}
      style={style}
      className={`card${isDragging ? ' card-dragging' : ''}`}
      onClick={() => navigate(`/tickets/${ticket.id}`)}
      {...listeners}
      {...attributes}
    >
      <div className="card-title">{ticket.title}</div>
      <div className="card-meta">
        <span className={`badge badge-${ticket.type.toLowerCase()}`}>{ticket.type}</span>
        {epicTitle && <span className="card-epic">{epicTitle}</span>}
      </div>
    </div>
  )
}
