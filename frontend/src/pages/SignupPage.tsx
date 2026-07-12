import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { signup } from '../api/auth'

export default function SignupPage() {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [displayName, setDisplayName] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [done, setDone] = useState(false)
  const [busy, setBusy] = useState(false)

  async function onSubmit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await signup(email, password, displayName)
      setDone(true)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Sign-up failed')
    } finally {
      setBusy(false)
    }
  }

  if (done) {
    return (
      <main className="auth-page">
        <div className="auth-card">
          <h2>Almost there</h2>
          <p>We sent a verification link to <strong>{email}</strong>. Open it to activate your account.</p>
          <p className="auth-alt">
            <Link to="/login">Back to login</Link> · <Link to="/resend">Resend the link</Link>
          </p>
        </div>
      </main>
    )
  }

  return (
    <main className="auth-page">
      <form className="auth-card" onSubmit={onSubmit}>
        <h1>Ticketing System</h1>
        <h2>Sign up</h2>
        {error && <div className="feedback feedback-error">{error}</div>}
        <label>
          Name
          <input value={displayName} onChange={(e) => setDisplayName(e.target.value)} required maxLength={100} autoFocus />
        </label>
        <label>
          Email
          <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} required />
        </label>
        <label>
          Password (min 8 characters)
          <input type="password" value={password} onChange={(e) => setPassword(e.target.value)} required minLength={8} />
        </label>
        <button type="submit" disabled={busy}>{busy ? 'Signing up…' : 'Sign up'}</button>
        <p className="auth-alt">
          Have an account? <Link to="/login">Log in</Link>
        </p>
      </form>
    </main>
  )
}
