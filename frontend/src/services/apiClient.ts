import { env } from '../config/env'
import { clearStoredAuth, getToken } from './authStorage'

export class ApiError extends Error {
  status: number
  body: unknown

  constructor(message: string, status: number, body: unknown) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.body = body
  }
}

async function parseBody(response: Response): Promise<unknown> {
  const contentType = response.headers.get('content-type') ?? ''
  if (contentType.includes('application/json')) {
    return response.json()
  }
  const text = await response.text()
  return text || null
}

function authHeaders(): Record<string, string> {
  const token = getToken()
  return token ? { Authorization: `Bearer ${token}` } : {}
}

function handleUnauthorized(path: string) {
  if (path.includes('/api/auth/login')) return
  clearStoredAuth()
  window.dispatchEvent(new Event('firme38:unauthorized'))
  if (window.location.pathname !== '/login') {
    window.location.assign('/login')
  }
}

async function request<T>(path: string, init: RequestInit): Promise<T> {
  const url = `${env.apiBaseUrl}${path}`
  const response = await fetch(url, {
    ...init,
    headers: {
      Accept: 'application/json',
      ...authHeaders(),
      ...(init.headers ?? {}),
    },
  })

  const body = await parseBody(response)
  if (!response.ok) {
    if (response.status === 401) handleUnauthorized(path)
    const message =
      typeof body === 'string' && body.trim()
        ? body
        : `Error HTTP ${response.status} al consultar ${path}`
    throw new ApiError(message, response.status, body)
  }

  return body as T
}

export async function apiGet<T>(path: string, init?: RequestInit): Promise<T> {
  return request<T>(path, { ...init, method: 'GET' })
}

export async function apiPost<T>(path: string, payload?: unknown, init?: RequestInit): Promise<T> {
  return request<T>(path, {
    ...init,
    method: 'POST',
    headers: { 'Content-Type': 'application/json', ...(init?.headers ?? {}) },
    body: payload === undefined ? undefined : JSON.stringify(payload),
  })
}

export async function apiPut<T>(path: string, payload?: unknown, init?: RequestInit): Promise<T> {
  return request<T>(path, {
    ...init,
    method: 'PUT',
    headers: { 'Content-Type': 'application/json', ...(init?.headers ?? {}) },
    body: payload === undefined ? undefined : JSON.stringify(payload),
  })
}

export async function apiPatch<T>(path: string, payload?: unknown, init?: RequestInit): Promise<T> {
  return request<T>(path, {
    ...init,
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json', ...(init?.headers ?? {}) },
    body: payload === undefined ? undefined : JSON.stringify(payload),
  })
}

export async function apiDownload(path: string, filename: string): Promise<void> {
  const url = `${env.apiBaseUrl}${path}`
  const response = await fetch(url, {
    method: 'GET',
    headers: { Accept: '*/*', ...authHeaders() },
  })
  if (!response.ok) {
    const body = await parseBody(response)
    if (response.status === 401) handleUnauthorized(path)
    const message = typeof body === 'string' && body.trim() ? body : `Error HTTP ${response.status} al descargar ${path}`
    throw new ApiError(message, response.status, body)
  }
  const blob = await response.blob()
  const link = document.createElement('a')
  link.href = URL.createObjectURL(blob)
  link.download = filename
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(link.href)
}
