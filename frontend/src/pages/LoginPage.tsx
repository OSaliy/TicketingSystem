import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useQueryClient } from '@tanstack/react-query'
import { login } from '../api/auth'
import { ApiError } from '../api/client'

export default function LoginPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [notVerified, setNotVerified] = useState(false)
  const [busy, setBusy] = useState(false)

  async function onSubmit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    setNotVerified(false)
    try {
      await login(email, password)
      await queryClient.invalidateQueries({ queryKey: ['me'] })
      navigate('/')
    } catch (err) {
      if (err instanceof ApiError && err.status === 403) {
        setNotVerified(true)
      } else {
        setError(err instanceof Error ? err.message : 'Login failed')
      }
    } finally {
      setBusy(false)
    }
  }

  return (
    <main className="auth-page">
      <form className="auth-card" onSubmit={onSubmit}>
        <h1>Ticketing System</h1>
        <h2>Log in</h2>
        {error && <div className="feedback feedback-error">{error}</div>}
        {notVerified && (
          <div className="feedback feedback-error">
            Email is not verified. Check your inbox or <Link to="/resend">resend the link</Link>.
          </div>
        )}
        <label>
          Email
          <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} required autoFocus />
        </label>
        <label>
          Password
          <input type="password" value={password} onChange={(e) => setPassword(e.target.value)} required />
        </label>
        <button type="submit" disabled={busy}>{busy ? 'Logging in…' : 'Log in'}</button>
        <p className="auth-alt">
          No account? <Link to="/signup">Sign up</Link>
        </p>
      </form>
    </main>
  )
}
