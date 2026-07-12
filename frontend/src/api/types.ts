export interface UserInfo {
  email: string
  displayName: string
  role: string
}

export interface Team {
  id: string
  name: string
  description: string | null
  createdAt: string
  updatedAt: string
}

export interface Epic {
  id: string
  teamId: string
  title: string
  description: string | null
  createdById: string | null
  createdAt: string
  updatedAt: string
}

export type TicketType = 'BUG' | 'TASK' | 'STORY'

export type TicketState = 'BACKLOG' | 'TODO' | 'IN_PROGRESS' | 'IN_REVIEW' | 'DONE'

export interface Ticket {
  id: string
  teamId: string
  epicId: string | null
  title: string
  body: string
  type: TicketType
  state: TicketState
  assigneeId: string | null
  createdById: string | null
  createdAt: string
  updatedAt: string
}

export interface TicketComment {
  id: string
  ticketId: string
  authorId: string | null
  authorName: string | null
  body: string
  createdAt: string
}
