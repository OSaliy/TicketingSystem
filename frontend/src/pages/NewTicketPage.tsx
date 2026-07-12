import { useEffect, useState, type FormEvent } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { listTeams } from '../api/teams'
import { listEpics } from '../api/epics'
import { createTicket } from '../api/tickets'
import type { TicketType } from '../api/types'
import { EmptyState, ErrorBox, Loading } from '../components/Feedback'

export default function NewTicketPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [params] = useSearchParams()

  const teams = useQuery({ queryKey: ['teams'], queryFn: listTeams })
  const [teamId, setTeamId] = useState(params.get('teamId') ?? '')
  const [type, setType] = useState<TicketType>('TASK')
  const [title, setTitle] = useState('')
  const [body, setBody] = useState('')
  const [epicId, setEpicId] = useState('')
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    if (teams.data?.length && !teams.data.some((t) => t.id === teamId)) {
      setTeamId(teams.data[0].id)
    }
  }, [teams.data, teamId])

  // epic choices always come from the selected team
  const epics = useQuery({
    queryKey: ['epics', teamId],
    queryFn: () => listEpics(teamId),
    enabled: !!teamId,
  })

  const create = useMutation({
    mutationFn: () => createTicket({ teamId, type, title, body, epicId: epicId || undefined }),
    onSuccess: (ticket) => {
      queryClient.invalidateQueries({ queryKey: ['tickets'] })
      navigate(`/tickets/${ticket.id}`)
    },
    onError: (err) => setError(err instanceof Error ? err.message : 'Failed to create the ticket'),
  })

  function onSubmit(e: FormEvent) {
    e.preventDefault()
    create.mutate()
  }

  if (teams.isLoading) return <Loading />
  if (teams.isError) return <ErrorBox message={(teams.error as Error).message} />
  if (!teams.data?.length) return <EmptyState>Create a team first.</EmptyState>

  return (
    <div className="page">
      <p className="breadcrumbs"><Link to="/">← Board</Link></p>
      <h1>New ticket</h1>
      {error && <ErrorBox message={error} />}
      <form className="ticket-form" onSubmit={onSubmit}>
        <div className="field-row">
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
            <select value={type} onChange={(e) => setType(e.target.value as TicketType)}>
              <option value="BUG">Bug</option>
              <option value="TASK">Task</option>
              <option value="STORY">Story</option>
            </select>
          </label>
          <label>
            Epic
            <select value={epicId} onChange={(e) => setEpicId(e.target.value)}>
              <option value="">No epic</option>
              {(epics.data ?? []).map((e) => (
                <option key={e.id} value={e.id}>{e.title}</option>
              ))}
            </select>
          </label>
        </div>
        <label>
          Title
          <input value={title} onChange={(e) => setTitle(e.target.value)} required maxLength={200} autoFocus />
        </label>
        <label>
          Body
          <textarea value={body} onChange={(e) => setBody(e.target.value)} required rows={6} />
        </label>
        <button type="submit" disabled={create.isPending}>
          {create.isPending ? 'Creating…' : 'Create ticket'}
        </button>
      </form>
    </div>
  )
}
