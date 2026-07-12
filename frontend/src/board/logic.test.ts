import { describe, expect, it } from 'vitest'
import type { Ticket } from '../api/types'
import { STATES, groupByState, planDrop } from './logic'

function ticket(id: string, state: Ticket['state'], updatedAt = '2026-07-13T10:00:00Z'): Ticket {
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
    updatedAt,
  }
}

describe('groupByState', () => {
  it('creates all five workflow columns in order', () => {
    const groups = groupByState([])
    expect(Object.keys(groups)).toEqual(['BACKLOG', 'TODO', 'IN_PROGRESS', 'IN_REVIEW', 'DONE'])
    expect(STATES).toHaveLength(5)
  })

  it('distributes tickets and preserves the API order inside a column', () => {
    const newest = ticket('a', 'TODO', '2026-07-13T12:00:00Z')
    const older = ticket('b', 'TODO', '2026-07-13T11:00:00Z')
    const done = ticket('c', 'DONE')
    // API returns modified_at desc: newest first
    const groups = groupByState([newest, older, done])
    expect(groups.TODO.map((t) => t.id)).toEqual(['a', 'b'])
    expect(groups.DONE.map((t) => t.id)).toEqual(['c'])
    expect(groups.BACKLOG).toEqual([])
  })
})

describe('planDrop', () => {
  const tickets = [ticket('t1', 'BACKLOG'), ticket('t2', 'IN_PROGRESS')]

  it('produces a PATCH intent when a card is dropped on another column', () => {
    expect(planDrop('t1', 'IN_PROGRESS', tickets)).toEqual({ ticketId: 't1', newState: 'IN_PROGRESS' })
  })

  it('does nothing when dropped on the same column', () => {
    expect(planDrop('t2', 'IN_PROGRESS', tickets)).toBeNull()
  })

  it('does nothing when dropped outside any column', () => {
    expect(planDrop('t1', null, tickets)).toBeNull()
  })

  it('ignores drops onto targets that are not workflow columns', () => {
    expect(planDrop('t1', 't2', tickets)).toBeNull()
  })

  it('ignores unknown tickets', () => {
    expect(planDrop('ghost', 'DONE', tickets)).toBeNull()
  })
})
