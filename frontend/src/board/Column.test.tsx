import { describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { DndContext } from '@dnd-kit/core'
import type { Ticket } from '../api/types'
import { Column } from './Column'

function ticket(id: string, title: string, epicId: string | null = null): Ticket {
  return {
    id,
    teamId: 'team-1',
    epicId,
    title,
    body: 'b',
    type: 'BUG',
    state: 'IN_PROGRESS',
    assigneeId: null,
    createdById: null,
    createdAt: '2026-07-01T00:00:00Z',
    updatedAt: '2026-07-13T10:00:00Z',
  }
}

describe('Column', () => {
  it('renders the human-readable label, count, and cards with type and epic', () => {
    render(
      <MemoryRouter>
        <DndContext>
          <Column
            state="IN_PROGRESS"
            tickets={[ticket('1', 'Fix login'), ticket('2', 'Crash on save', 'epic-1')]}
            epicTitles={new Map([['epic-1', 'Payments Revamp']])}
          />
        </DndContext>
      </MemoryRouter>,
    )
    expect(screen.getByText('In Progress')).toBeDefined()
    expect(screen.getByText('2')).toBeDefined()
    expect(screen.getByText('Fix login')).toBeDefined()
    expect(screen.getByText('Crash on save')).toBeDefined()
    expect(screen.getAllByText('BUG')).toHaveLength(2)
    expect(screen.getByText('Payments Revamp')).toBeDefined()
  })
})
