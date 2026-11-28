import type { AuthUser } from '../types/auth'

const KEY = 'firme38_auth'

export function getStoredAuth(): AuthUser | null {
  try {
    const raw = localStorage.getItem(KEY)
    if (!raw) return null
    const parsed = JSON.parse(raw) as AuthUser
    if (!parsed?.token || !parsed?.id) return null
    return parsed
  } catch {
    return null
  }
}

export function setStoredAuth(user: AuthUser): void {
  localStorage.setItem(KEY, JSON.stringify(user))
}

export function clearStoredAuth(): void {
  localStorage.removeItem(KEY)
}

export function getToken(): string | null {
  return getStoredAuth()?.token ?? null
}
