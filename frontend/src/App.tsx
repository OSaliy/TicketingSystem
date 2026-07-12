import { useEffect, useState, type CSSProperties } from 'react'

export default function App() {
  const path = window.location.pathname
  if (path === '/verify') {
    return <VerifyPage />
  }
  return <HomePage />
}

type BackendStatus = 'checking' | 'up' | 'down'

function HomePage() {
  const [backendStatus, setBackendStatus] = useState<BackendStatus>('checking')

  useEffect(() => {
    fetch('/api/health')
      .then((res) => setBackendStatus(res.ok ? 'up' : 'down'))
      .catch(() => setBackendStatus('down'))
  }, [])

  return (
    <main style={pageStyle}>
      <h1>Ticketing System</h1>
      <p>Phase 2 placeholder page. Login UI arrives in a later phase.</p>
      <p>
        Backend:{' '}
        {backendStatus === 'checking' && <span>checking…</span>}
        {backendStatus === 'up' && <span style={{ color: 'green' }}>UP</span>}
        {backendStatus === 'down' && <span style={{ color: 'red' }}>DOWN</span>}
      </p>
    </main>
  )
}

type VerifyState =
  | { kind: 'verifying' }
  | { kind: 'success'; message: string }
  | { kind: 'error'; message: string }

function VerifyPage() {
  const [state, setState] = useState<VerifyState>({ kind: 'verifying' })

  useEffect(() => {
    const token = new URLSearchParams(window.location.search).get('token')
    if (!token) {
      setState({ kind: 'error', message: 'Missing verification token.' })
      return
    }
    fetch(`/api/auth/verify?token=${encodeURIComponent(token)}`)
      .then(async (res) => {
        const body = await res.json().catch(() => null)
        if (res.ok) {
          setState({ kind: 'success', message: body?.message ?? 'Email verified.' })
        } else {
          setState({ kind: 'error', message: body?.message ?? 'Verification failed.' })
        }
      })
      .catch(() => setState({ kind: 'error', message: 'Network error. Try again later.' }))
  }, [])

  return (
    <main style={pageStyle}>
      <h1>Email verification</h1>
      {state.kind === 'verifying' && <p>Verifying…</p>}
      {state.kind === 'success' && <p style={{ color: 'green' }}>{state.message}</p>}
      {state.kind === 'error' && <p style={{ color: 'red' }}>{state.message}</p>}
      {state.kind !== 'verifying' && <a href="/">Go to login</a>}
    </main>
  )
}

const pageStyle: CSSProperties = {
  fontFamily: 'system-ui, sans-serif',
  padding: '4rem',
  textAlign: 'center',
}
