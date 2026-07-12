import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { resendVerification } from '../api/auth'

export default function ResendPage() {
  const [email, setEmail] = useState('')
  const [message, setMessage] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function onSubmit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      const res = await resendVerification(email)
      setMessage(res.message)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Request failed')
    } finally {
      setBusy(false)
    }
  }

  return (
    <main className="auth-page">
      <form className="auth-card" onSubmit={onSubmit}>
        <h2>Resend verification</h2>
        {message && <div className="feedback feedback-success">{message}</div>}
        {error && <div className="feedback feedback-error">{error}</div>}
        <label>
          Email
          <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} required autoFocus />
        </label>
        <button type="submit" disabled={busy}>{busy ? 'Sending…' : 'Send the link'}</button>
        <p className="auth-alt"><Link to="/login">Back to login</Link></p>
      </form>
    </main>
  )
}
