import { useEffect, useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { listTeams } from '../api/teams'
import { createEpic, deleteEpic, listEpics, updateEpic } from '../api/epics'
import { listTickets } from '../api/tickets'
import { EmptyState, ErrorBox, Loading } from '../components/Feedback'

export default function EpicsPage() {
  const queryClient = useQueryClient()
  const teams = useQuery({ queryKey: ['teams'], queryFn: listTeams })
  const [teamId, setTeamId] = useState('')
  const [title, setTitle] = useState('')
  const [description, setDescription] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [editingId, setEditingId] = useState<string | null>(null)
  const [editTitle, setEditTitle] = useState('')
  const [editDescription, setEditDescription] = useState('')

  useEffect(() => {
    if (teams.data?.length && !teamId) setTeamId(teams.data[0].id)
  }, [teams.data, teamId])

  const epics = useQuery({
    queryKey: ['epics', teamId],
    queryFn: () => listEpics(teamId),
    enabled: !!teamId,
  })

  // ticket counts per epic drive the disabled state of Delete buttons
  const teamTickets = useQuery({
    queryKey: ['tickets', { teamId }],
    queryFn: () => listTickets({ teamId }),
    enabled: !!teamId,
  })
  const ticketCount = new Map<string, number>()
  for (const t of teamTickets.data ?? []) {
    if (t.epicId) ticketCount.set(t.epicId, (ticketCount.get(t.epicId) ?? 0) + 1)
  }

  const invalidate = () => queryClient.invalidateQueries({ queryKey: ['epics', teamId] })
  const fail = (err: unknown) => setError(err instanceof Error ? err.message : 'Request failed')

  const create = useMutation({
    mutationFn: () => createEpic(teamId, title, description || undefined),
    onSuccess: () => { setTitle(''); setDescription(''); setError(null); invalidate() },
    onError: fail,
  })
  const update = useMutation({
    mutationFn: (id: string) => updateEpic(id, editTitle, editDescription || null),
    onSuccess: () => { setEditingId(null); setError(null); invalidate() },
    onError: fail,
  })
  const remove = useMutation({
    mutationFn: (id: string) => deleteEpic(id),
    onSuccess: () => { setError(null); invalidate() },
    onError: fail,
  })

  function onCreate(e: FormEvent) {
    e.preventDefault()
    create.mutate()
  }

  if (teams.isLoading) return <Loading label="Loading…" />
  if (teams.isError) return <ErrorBox message={(teams.error as Error).message} />
  if (!teams.data?.length) return <EmptyState>Create a team first, then add epics.</EmptyState>

  return (
    <div className="page">
      <h1>Epics</h1>
      {error && <ErrorBox message={error} />}

      <label className="team-picker">
        Team
        <select value={teamId} onChange={(e) => setTeamId(e.target.value)}>
          {teams.data.map((t) => (
            <option key={t.id} value={t.id}>{t.name}</option>
          ))}
        </select>
      </label>

      <form className="inline-form" onSubmit={onCreate}>
        <input placeholder="Epic title" value={title} onChange={(e) => setTitle(e.target.value)} required maxLength={200} />
        <input placeholder="Description (optional)" value={description} onChange={(e) => setDescription(e.target.value)} maxLength={5000} />
        <button type="submit" disabled={create.isPending || !teamId}>Create epic</button>
      </form>

      {epics.isLoading && <Loading label="Loading epics…" />}
      {epics.data && !epics.data.length && <EmptyState>No epics in this team yet.</EmptyState>}

      {!!epics.data?.length && (
        <table className="data-table">
          <thead>
            <tr><th>Title</th><th>Description</th><th>Tickets</th><th /></tr>
          </thead>
          <tbody>
            {epics.data.map((epic) => {
              const count = ticketCount.get(epic.id) ?? 0
              return (
                <tr key={epic.id}>
                  <td>
                    {editingId === epic.id ? (
                      <form className="inline-form" onSubmit={(e) => { e.preventDefault(); update.mutate(epic.id) }}>
                        <input value={editTitle} onChange={(e) => setEditTitle(e.target.value)} required maxLength={200} autoFocus />
                        <input value={editDescription} onChange={(e) => setEditDescription(e.target.value)} maxLength={5000} placeholder="Description" />
                        <button type="submit" disabled={update.isPending}>Save</button>
                        <button type="button" className="button-secondary" onClick={() => setEditingId(null)}>Cancel</button>
                      </form>
                    ) : (
                      epic.title
                    )}
                  </td>
                  <td>{epic.description ?? '—'}</td>
                  <td>{count}</td>
                  <td className="row-actions">
                    <button
                      type="button"
                      className="button-secondary"
                      onClick={() => {
                        setEditingId(epic.id)
                        setEditTitle(epic.title)
                        setEditDescription(epic.description ?? '')
                      }}
                    >
                      Edit
                    </button>
                    <button
                      type="button"
                      className="button-danger"
                      disabled={count > 0 || remove.isPending}
                      title={count > 0 ? 'Epic has tickets — move or delete them first' : undefined}
                      onClick={() => {
                        if (window.confirm(`Delete epic "${epic.title}"?`)) remove.mutate(epic.id)
                      }}
                    >
                      Delete
                    </button>
                  </td>
                </tr>
              )
            })}
          </tbody>
        </table>
      )}
    </div>
  )
}
