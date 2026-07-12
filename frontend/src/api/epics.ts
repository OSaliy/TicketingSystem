import { del, get, patch, post } from './client'
import type { Epic } from './types'

export const listEpics = (teamId: string) => get<Epic[]>(`/api/epics?teamId=${teamId}`)

export const createEpic = (teamId: string, title: string, description?: string) =>
  post<Epic>('/api/epics', { teamId, title, description })

export const updateEpic = (id: string, title: string, description?: string | null) =>
  patch<Epic>(`/api/epics/${id}`, { title, description })

export const deleteEpic = (id: string) => del(`/api/epics/${id}`)
