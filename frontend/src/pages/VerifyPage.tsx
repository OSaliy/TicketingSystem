import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { verifyEmail } from '../api/auth'

type VerifyState =
  | { kind: 'verifying' }
  | { kind: 'success'; message: string }
  | { kind: 'error'; message: string }

export default function VerifyPage() {
  const [params] = useSearchParams()
  const [state, setState] = useState<VerifyState>({ kind: 'verifying' })

  useEffect(() => {
    const token = params.get('token')
    if (!token) {
      setState({ kind: 'error', message: 'Missing verification token.' })
      return
    }
    verifyEmail(token)
      .then((res) => setState({ kind: 'success', message: res.message }))
      .catch((err) =>
        setState({ kind: 'error', message: err instanceof Error ? err.message : 'Verification failed.' }),
      )
  }, [params])

  return (
    <main className="auth-page">
      <div className="auth-card">
        <h2>Email verification</h2>
        {state.kind === 'verifying' && <p>Verifying…</p>}
        {state.kind === 'success' && <div className="feedback feedback-success">{state.message}</div>}
        {state.kind === 'error' && (
          <>
            <div className="feedback feedback-error">{state.message}</div>
            <p className="auth-alt"><Link to="/resend">Resend the link</Link></p>
          </>
        )}
        <p className="auth-alt"><Link to="/login">Go to login</Link></p>
      </div>
    </main>
  )
}
