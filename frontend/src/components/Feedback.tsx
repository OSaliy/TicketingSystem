import type { ReactNode } from 'react'

export function Loading({ label = 'Loading…' }: { label?: string }) {
  return <div className="feedback feedback-loading" role="status">{label}</div>
}

export function ErrorBox({ message }: { message: string }) {
  return <div className="feedback feedback-error" role="alert">{message}</div>
}

export function EmptyState({ children }: { children: ReactNode }) {
  return <div className="feedback feedback-empty">{children}</div>
}
