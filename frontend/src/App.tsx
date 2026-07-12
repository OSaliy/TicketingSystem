import { useEffect, useState } from 'react'

type BackendStatus = 'checking' | 'up' | 'down'

export default function App() {
  const [backendStatus, setBackendStatus] = useState<BackendStatus>('checking')

  useEffect(() => {
    fetch('/api/health')
      .then((res) => setBackendStatus(res.ok ? 'up' : 'down'))
      .catch(() => setBackendStatus('down'))
  }, [])

  return (
    <main style={{ fontFamily: 'system-ui, sans-serif', padding: '4rem', textAlign: 'center' }}>
      <h1>Ticketing System</h1>
      <p>Phase 0 placeholder page.</p>
      <p>
        Backend:{' '}
        {backendStatus === 'checking' && <span>checking…</span>}
        {backendStatus === 'up' && <span style={{ color: 'green' }}>UP</span>}
        {backendStatus === 'down' && <span style={{ color: 'red' }}>DOWN</span>}
      </p>
    </main>
  )
}
