import { useQuery } from '@tanstack/react-query'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { getMe } from './api/auth'
import { Layout } from './components/Layout'
import { Loading } from './components/Feedback'
import LoginPage from './pages/LoginPage'
import SignupPage from './pages/SignupPage'
import VerifyPage from './pages/VerifyPage'
import ResendPage from './pages/ResendPage'
import BoardPage from './pages/BoardPage'
import TeamsPage from './pages/TeamsPage'
import EpicsPage from './pages/EpicsPage'
import TicketPage from './pages/TicketPage'
import NewTicketPage from './pages/NewTicketPage'

/** Queries /me once; unauthenticated users land on the login screen. */
function Protected() {
  const me = useQuery({ queryKey: ['me'], queryFn: getMe, retry: false, staleTime: 60_000 })
  if (me.isLoading) return <Loading label="Checking session…" />
  if (me.isError || !me.data) return <Navigate to="/login" replace />
  return <Layout user={me.data} />
}

export default function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/signup" element={<SignupPage />} />
        <Route path="/verify" element={<VerifyPage />} />
        <Route path="/resend" element={<ResendPage />} />
        <Route element={<Protected />}>
          <Route path="/" element={<BoardPage />} />
          <Route path="/teams" element={<TeamsPage />} />
          <Route path="/epics" element={<EpicsPage />} />
          <Route path="/tickets/new" element={<NewTicketPage />} />
          <Route path="/tickets/:id" element={<TicketPage />} />
        </Route>
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </BrowserRouter>
  )
}
