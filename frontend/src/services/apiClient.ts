import { env } from '../config/env'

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

export async function apiGet<T>(path: string, init?: RequestInit): Promise<T> {
  const url = `${env.apiBaseUrl}${path}`
  const response = await fetch(url, {
    ...init,
    method: 'GET',
    headers: {
      Accept: 'application/json',
      ...(init?.headers ?? {}),
    },
  })

  const body = await parseBody(response)
  if (!response.ok) {
    const message =
      typeof body === 'string' && body.trim()
        ? body
        : `Error HTTP ${response.status} al consultar ${path}`
    throw new ApiError(message, response.status, body)
  }

  return body as T
}

export async function apiPost<T>(path: string, payload?: unknown, init?: RequestInit): Promise<T> {
  const url = `${env.apiBaseUrl}${path}`
  const response = await fetch(url, {
    ...init,
    method: 'POST',
    headers: {
      Accept: 'application/json',
      'Content-Type': 'application/json',
      ...(init?.headers ?? {}),
    },
    body: payload === undefined ? undefined : JSON.stringify(payload),
  })

  const body = await parseBody(response)
  if (!response.ok) {
    const message =
      typeof body === 'string' && body.trim()
        ? body
        : `Error HTTP ${response.status} al enviar ${path}`
    throw new ApiError(message, response.status, body)
  }

  return body as T
}

export async function apiPut<T>(path: string, payload?: unknown, init?: RequestInit): Promise<T> {
  const url = `${env.apiBaseUrl}${path}`
  const response = await fetch(url, {
    ...init,
    method: 'PUT',
    headers: {
      Accept: 'application/json',
      'Content-Type': 'application/json',
      ...(init?.headers ?? {}),
    },
    body: payload === undefined ? undefined : JSON.stringify(payload),
  })

  const body = await parseBody(response)
  if (!response.ok) {
    const message =
      typeof body === 'string' && body.trim()
        ? body
        : `Error HTTP ${response.status} al actualizar ${path}`
    throw new ApiError(message, response.status, body)
  }

  return body as T
}