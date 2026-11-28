import { apiGet, apiPost } from './apiClient'
import type { AuthResponse, LoginRequest } from '../types/auth'

export function login(request: LoginRequest): Promise<AuthResponse> {
  return apiPost<AuthResponse>('/api/auth/login', request)
}

export function logout(): Promise<void> {
  return apiPost<void>('/api/auth/logout')
}

export function me(): Promise<AuthResponse> {
  return apiGet<AuthResponse>('/api/auth/me')
}

export function cambiarContrasena(payload: { contrasenaActual: string; nuevaContrasena: string }): Promise<void> {
  return apiPost<void>('/api/auth/cambiar-contrasena', payload)
}
