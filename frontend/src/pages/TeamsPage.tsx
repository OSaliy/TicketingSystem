import { useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { createTeam, deleteTeam, listTeams, renameTeam } from '../api/teams'
import { EmptyState, ErrorBox, Loading } from '../components/Feedback'

export default function TeamsPage() {
  const queryClient = useQueryClient()
  const teams = useQuery({ queryKey: ['teams'], queryFn: listTeams })
  const [name, setName] = useState('')
  const [description, setDescription] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [editingId, setEditingId] = useState<string | null>(null)
  const [editName, setEditName] = useState('')

  const invalidate = () => queryClient.invalidateQueries({ queryKey: ['teams'] })
  const fail = (err: unknown) => setError(err instanceof Error ? err.message : 'Request failed')

  const create = useMutation({
    mutationFn: () => createTeam(name, description || undefined),
    onSuccess: () => { setName(''); setDescription(''); setError(null); invalidate() },
    onError: fail,
  })
  const rename = useMutation({
    mutationFn: (id: string) => renameTeam(id, editName),
    onSuccess: () => { setEditingId(null); setError(null); invalidate() },
    onError: fail,
  })
  const remove = useMutation({
    mutationFn: (id: string) => deleteTeam(id),
    onSuccess: () => { setError(null); invalidate() },
    onError: fail,
  })

  function onCreate(e: FormEvent) {
    e.preventDefault()
    create.mutate()
  }

  if (teams.isLoading) return <Loading label="Loading teams…" />
  if (teams.isError) return <ErrorBox message={(teams.error as Error).message} />

  return (
    <div className="page">
      <h1>Teams</h1>
      {error && <ErrorBox message={error} />}

      <form className="inline-form" onSubmit={onCreate}>
        <input
          placeholder="Team name"
          value={name}
          onChange={(e) => setName(e.target.value)}
          required
          maxLength={100}
        />
        <input
          placeholder="Description (optional)"
          value={description}
          onChange={(e) => setDescription(e.target.value)}
          maxLength={2000}
        />
        <button type="submit" disabled={create.isPending}>Create team</button>
      </form>

      {!teams.data?.length ? (
        <EmptyState>No teams yet — create the first one above.</EmptyState>
      ) : (
        <table className="data-table">
          <thead>
            <tr><th>Name</th><th>Description</th><th>Updated</th><th /></tr>
          </thead>
          <tbody>
            {teams.data.map((team) => (
              <tr key={team.id}>
                <td>
                  {editingId === team.id ? (
                    <form
                      className="inline-form"
                      onSubmit={(e) => { e.preventDefault(); rename.mutate(team.id) }}
                    >
                      <input value={editName} onChange={(e) => setEditName(e.target.value)} required maxLength={100} autoFocus />
                      <button type="submit" disabled={rename.isPending}>Save</button>
                      <button type="button" className="button-secondary" onClick={() => setEditingId(null)}>Cancel</button>
                    </form>
                  ) : (
                    team.name
                  )}
                </td>
                <td>{team.description ?? '—'}</td>
                <td>{new Date(team.updatedAt).toLocaleString()}</td>
                <td className="row-actions">
                  <button
                    type="button"
                    className="button-secondary"
                    onClick={() => { setEditingId(team.id); setEditName(team.name) }}
                  >
                    Rename
                  </button>
                  <button
                    type="button"
                    className="button-danger"
                    disabled={remove.isPending}
                    onClick={() => {
                      if (window.confirm(`Delete team "${team.name}"?`)) remove.mutate(team.id)
                    }}
                  >
                    Delete
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      <p className="hint">Deleting a team that still has epics or tickets is rejected with an explanation.</p>
    </div>
  )
}
