import { get, post } from './client'
import type { UserInfo } from './types'

export const getMe = () => get<UserInfo>('/api/auth/me')

export const login = (email: string, password: string) =>
  post<UserInfo>('/api/auth/login', { email, password })

export const logout = () => post<void>('/api/auth/logout')

export const signup = (email: string, password: string, displayName: string) =>
  post<{ message: string }>('/api/auth/signup', { email, password, displayName })

export const verifyEmail = (token: string) =>
  get<{ message: string }>(`/api/auth/verify?token=${encodeURIComponent(token)}`)

export const resendVerification = (email: string) =>
  post<{ message: string }>('/api/auth/resend', { email })
