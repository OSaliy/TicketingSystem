import { useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { DndContext, PointerSensor, useSensor, useSensors, type DragEndEvent } from '@dnd-kit/core'
import { listTeams } from '../api/teams'
import { listEpics } from '../api/epics'
import { listTickets } from '../api/tickets'
import type { TicketType } from '../api/types'
import { EmptyState, ErrorBox, Loading } from '../components/Feedback'
import { Column } from '../board/Column'
import { STATES, groupByState, planDrop } from '../board/logic'
import { useMoveTicket } from '../board/useMoveTicket'

export default function BoardPage() {
  const [teamId, setTeamId] = useState(() => localStorage.getItem('boardTeamId') ?? '')
  const [type, setType] = useState<TicketType | ''>('')
  const [epicId, setEpicId] = useState('')
  const [search, setSearch] = useState('')
  const [q, setQ] = useState('')
  const [moveError, setMoveError] = useState<string | null>(null)

  // debounce the title search
  useEffect(() => {
    const handle = setTimeout(() => setQ(search), 300)
    return () => clearTimeout(handle)
  }, [search])

  useEffect(() => {
    if (teamId) localStorage.setItem('boardTeamId', teamId)
  }, [teamId])

  useEffect(() => {
    if (!moveError) return
    const handle = setTimeout(() => setMoveError(null), 6000)
    return () => clearTimeout(handle)
  }, [moveError])

  const teams = useQuery({ queryKey: ['teams'], queryFn: listTeams })

  // default to the first team once teams arrive
  useEffect(() => {
    if (!teams.data?.length) return
    if (!teamId || !teams.data.some((t) => t.id === teamId)) {
      setTeamId(teams.data[0].id)
    }
  }, [teams.data, teamId])

  const epics = useQuery({
    queryKey: ['epics', teamId],
    queryFn: () => listEpics(teamId),
    enabled: !!teamId,
  })

  const queryKey = useMemo(() => ['tickets', { teamId, type, epicId, q }] as const, [teamId, type, epicId, q])
  const tickets = useQuery({
    queryKey,
    queryFn: () => listTickets({ teamId, type, epicId, q }),
    enabled: !!teamId,
  })

  const moveTicket = useMoveTicket(queryKey, setMoveError)

  const sensors = useSensors(useSensor(PointerSensor, { activationConstraint: { distance: 5 } }))

  function onDragEnd(event: DragEndEvent) {
    const intent = planDrop(
      event.active.id as string,
      (event.over?.id as string) ?? null,
      tickets.data ?? [],
    )
    if (intent) {
      moveTicket.mutate(intent)
    }
  }

  const groups = useMemo(() => groupByState(tickets.data ?? []), [tickets.data])
  const epicTitles = useMemo(
    () => new Map((epics.data ?? []).map((e) => [e.id, e.title])),
    [epics.data],
  )

  if (teams.isLoading) return <Loading label="Loading teams…" />
  if (teams.isError) return <ErrorBox message={(teams.error as Error).message} />
  if (!teams.data?.length) {
    return (
      <EmptyState>
        No teams yet. <Link to="/teams">Create a team</Link> to start using the board.
      </EmptyState>
    )
  }

  return (
    <div className="board-page">
      <div className="board-toolbar">
        <label>
          Team
          <select value={teamId} onChange={(e) => { setTeamId(e.target.value); setEpicId('') }}>
            {teams.data.map((t) => (
              <option key={t.id} value={t.id}>{t.name}</option>
            ))}
          </select>
        </label>
        <label>
          Type
          <select value={type} onChange={(e) => setType(e.target.value as TicketType | '')}>
            <option value="">All types</option>
            <option value="BUG">Bug</option>
            <option value="TASK">Task</option>
            <option value="STORY">Story</option>
          </select>
        </label>
        <label>
          Epic
          <select value={epicId} onChange={(e) => setEpicId(e.target.value)}>
            <option value="">All epics</option>
            {(epics.data ?? []).map((e) => (
              <option key={e.id} value={e.id}>{e.title}</option>
            ))}
          </select>
        </label>
        <label className="board-search">
          Search
          <input
            placeholder="Search titles…"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
          />
        </label>
        <Link className="button" to={`/tickets/new?teamId=${teamId}`}>+ New ticket</Link>
      </div>

      {moveError && <ErrorBox message={moveError} />}

      {tickets.isLoading && <Loading label="Loading tickets…" />}
      {tickets.isError && <ErrorBox message={(tickets.error as Error).message} />}
      {tickets.data && tickets.data.length === 0 && (
        <EmptyState>No tickets match. Adjust the filters or create one.</EmptyState>
      )}

      {tickets.data && (
        <DndContext sensors={sensors} onDragEnd={onDragEnd}>
          <div className="board">
            {STATES.map((state) => (
              <Column key={state} state={state} tickets={groups[state]} epicTitles={epicTitles} />
            ))}
          </div>
        </DndContext>
      )}
    </div>
  )
}
