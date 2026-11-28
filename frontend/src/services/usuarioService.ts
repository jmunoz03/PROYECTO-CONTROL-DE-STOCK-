import { apiGet, apiPatch, apiPost, apiPut } from './apiClient'
import type { ResetContrasenaRequest, RolResponse, UsuarioEstadoRequest, UsuarioRequest, UsuarioResponse } from '../types'

export function getUsuarios(q?: string, soloActivos?: boolean): Promise<UsuarioResponse[]> {
  const params = new URLSearchParams()
  if (q && q.trim()) params.set('q', q.trim())
  if (soloActivos !== undefined) params.set('soloActivos', String(soloActivos))
  const qs = params.toString()
  return apiGet<UsuarioResponse[]>(`/api/usuarios${qs ? `?${qs}` : ''}`)
}

export function getRoles(): Promise<RolResponse[]> {
  return apiGet<RolResponse[]>('/api/usuarios/roles')
}

export function createUsuario(request: UsuarioRequest): Promise<UsuarioResponse> {
  return apiPost<UsuarioResponse>('/api/usuarios', request)
}

export function updateUsuario(id: number, request: UsuarioRequest): Promise<UsuarioResponse> {
  return apiPut<UsuarioResponse>(`/api/usuarios/${id}`, request)
}

export function cambiarEstadoUsuario(id: number, request: UsuarioEstadoRequest): Promise<UsuarioResponse> {
  return apiPatch<UsuarioResponse>(`/api/usuarios/${id}/estado`, request)
}

export function resetContrasenaUsuario(id: number, request: ResetContrasenaRequest): Promise<void> {
  return apiPatch<void>(`/api/usuarios/${id}/contrasena`, request)
}
