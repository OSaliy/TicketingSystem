import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useQueryClient } from '@tanstack/react-query'
import { logout } from '../api/auth'
import type { UserInfo } from '../api/types'

export function Layout({ user }: { user: UserInfo }) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()

  async function onLogout() {
    try {
      await logout()
    } finally {
      queryClient.clear()
      navigate('/login')
    }
  }

  return (
    <>
      <header className="app-header">
        <span className="brand">Ticketing</span>
        <nav>
          <NavLink to="/" end>Board</NavLink>
          <NavLink to="/teams">Teams</NavLink>
          <NavLink to="/epics">Epics</NavLink>
        </nav>
        <details className="user-menu">
          <summary>{user.displayName}</summary>
          <div className="user-menu-body">
            <div className="user-email">{user.email}</div>
            <button type="button" onClick={onLogout}>Log out</button>
          </div>
        </details>
      </header>
      <main className="app-main">
        <Outlet />
      </main>
    </>
  )
}
