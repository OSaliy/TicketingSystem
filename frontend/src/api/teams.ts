import { del, get, patch, post } from './client'
import type { Team } from './types'

export const listTeams = () => get<Team[]>('/api/teams')

export const createTeam = (name: string, description?: string) =>
  post<Team>('/api/teams', { name, description })

export const renameTeam = (id: string, name: string) =>
  patch<Team>(`/api/teams/${id}`, { name })

export const deleteTeam = (id: string) => del(`/api/teams/${id}`)
