import { useEffect, useState, type FormEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { listTeams } from '../api/teams'
import { listEpics } from '../api/epics'
import { deleteTicket, getTicket, updateTicket, type UpdateTicketInput } from '../api/tickets'
import { addComment, listComments } from '../api/comments'
import type { Ticket, TicketState, TicketType } from '../api/types'
import { EmptyState, ErrorBox, Loading } from '../components/Feedback'
import { STATES, STATE_LABELS } from '../board/logic'

export default function TicketPage() {
  const { id } = useParams<{ id: string }>()
  const ticket = useQuery({ queryKey: ['ticket', id], queryFn: () => getTicket(id!), enabled: !!id })

  if (ticket.isLoading) return <Loading label="Loading ticket…" />
  if (ticket.isError) return <ErrorBox message={(ticket.error as Error).message} />
  if (!ticket.data) return null
  return <TicketEditor ticket={ticket.data} />
}

function TicketEditor({ ticket }: { ticket: Ticket }) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()

  const [title, setTitle] = useState(ticket.title)
  const [body, setBody] = useState(ticket.body)
  const [type, setType] = useState<TicketType>(ticket.type)
  const [state, setState] = useState<TicketState>(ticket.state)
  const [teamId, setTeamId] = useState(ticket.teamId)
  const [epicId, setEpicId] = useState(ticket.epicId ?? '')
  const [error, setError] = useState<string | null>(null)
  const [saved, setSaved] = useState(false)

  const teams = useQuery({ queryKey: ['teams'], queryFn: listTeams })
  // the epic dropdown only ever shows epics of the currently selected team
  const epics = useQuery({ queryKey: ['epics', teamId], queryFn: () => listEpics(teamId) })

  // moving the ticket to another team resets the epic selection (rule)
  useEffect(() => {
    if (teamId !== ticket.teamId) {
      setEpicId('')
    } else {
      setEpicId(ticket.epicId ?? '')
    }
  }, [teamId, ticket.teamId, ticket.epicId])

  const save = useMutation({
    mutationFn: (patch: UpdateTicketInput) => updateTicket(ticket.id, patch),
    onSuccess: () => {
      setError(null)
      setSaved(true)
      setTimeout(() => setSaved(false), 3000)
      queryClient.invalidateQueries({ queryKey: ['ticket', ticket.id] })
      queryClient.invalidateQueries({ queryKey: ['tickets'] })
    },
    onError: (err) => setError(err instanceof Error ? err.message : 'Save failed'),
  })

  const remove = useMutation({
    mutationFn: () => deleteTicket(ticket.id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['tickets'] })
      navigate('/')
    },
    onError: (err) => setError(err instanceof Error ? err.message : 'Delete failed'),
  })

  function onSave(e: FormEvent) {
    e.preventDefault()
    const patch: UpdateTicketInput = {}
    if (title !== ticket.title) patch.title = title
    if (body !== ticket.body) patch.body = body
    if (type !== ticket.type) patch.type = type
    if (state !== ticket.state) patch.state = state
    if (teamId !== ticket.teamId) patch.teamId = teamId
    if ((epicId || null) !== ticket.epicId) patch.epicId = epicId || null
    save.mutate(patch)
  }

  return (
    <div className="page ticket-page">
      <p className="breadcrumbs"><Link to="/">← Board</Link></p>
      <h1>{ticket.title}</h1>
      <p className="ticket-meta">
        Created {new Date(ticket.createdAt).toLocaleString()} · Last modified{' '}
        {new Date(ticket.updatedAt).toLocaleString()}
      </p>

      {error && <ErrorBox message={error} />}
      {saved && <div className="feedback feedback-success">Saved.</div>}

      <form className="ticket-form" onSubmit={onSave}>
        <label>
          Title
          <input value={title} onChange={(e) => setTitle(e.target.value)} required maxLength={200} />
        </label>
        <label>
          Body
          <textarea value={body} onChange={(e) => setBody(e.target.value)} required rows={6} />
        </label>
        <div className="field-row">
          <label>
            Type
            <select value={type} onChange={(e) => setType(e.target.value as TicketType)}>
              <option value="BUG">Bug</option>
              <option value="TASK">Task</option>
              <option value="STORY">Story</option>
            </select>
          </label>
          <label>
            State
            <select value={state} onChange={(e) => setState(e.target.value as TicketState)}>
              {STATES.map((s) => (
                <option key={s} value={s}>{STATE_LABELS[s]}</option>
              ))}
            </select>
          </label>
          <label>
            Team
            <select value={teamId} onChange={(e) => setTeamId(e.target.value)}>
              {(teams.data ?? []).map((t) => (
                <option key={t.id} value={t.id}>{t.name}</option>
              ))}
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
        <div className="row-actions">
          <button type="submit" disabled={save.isPending}>{save.isPending ? 'Saving…' : 'Save'}</button>
          <button
            type="button"
            className="button-danger"
            disabled={remove.isPending}
            onClick={() => {
              if (window.confirm('Delete this ticket and its comments?')) remove.mutate()
            }}
          >
            Delete ticket
          </button>
        </div>
      </form>

      <Comments ticketId={ticket.id} />
    </div>
  )
}

function Comments({ ticketId }: { ticketId: string }) {
  const queryClient = useQueryClient()
  const comments = useQuery({ queryKey: ['comments', ticketId], queryFn: () => listComments(ticketId) })
  const [body, setBody] = useState('')
  const [error, setError] = useState<string | null>(null)

  const add = useMutation({
    mutationFn: () => addComment(ticketId, body),
    onSuccess: () => {
      setBody('')
      setError(null)
      queryClient.invalidateQueries({ queryKey: ['comments', ticketId] })
    },
    onError: (err) => setError(err instanceof Error ? err.message : 'Failed to add the comment'),
  })

  return (
    <section className="comments">
      <h2>Comments</h2>
      {comments.isLoading && <Loading label="Loading comments…" />}
      {comments.isError && <ErrorBox message={(comments.error as Error).message} />}
      {comments.data && !comments.data.length && <EmptyState>No comments yet.</EmptyState>}
      <ul className="comment-list">
        {(comments.data ?? []).map((comment) => (
          <li key={comment.id} className="comment">
            <div className="comment-head">
              <strong>{comment.authorName ?? 'Unknown user'}</strong>
              <time>{new Date(comment.createdAt).toLocaleString()}</time>
            </div>
            <p>{comment.body}</p>
          </li>
        ))}
      </ul>
      {error && <ErrorBox message={error} />}
      <form
        className="comment-form"
        onSubmit={(e) => { e.preventDefault(); add.mutate() }}
      >
        <textarea
          placeholder="Write a comment…"
          value={body}
          onChange={(e) => setBody(e.target.value)}
          required
          rows={3}
          maxLength={10000}
        />
        <button type="submit" disabled={add.isPending}>Add comment</button>
      </form>
    </section>
  )
}
