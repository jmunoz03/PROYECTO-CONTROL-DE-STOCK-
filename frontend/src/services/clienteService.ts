import { apiGet, apiPatch, apiPost, apiPut } from './apiClient'
import type { ClienteEstadoRequest, ClienteRequest, ClienteResponse } from '../types'

export function getClientes(params?: { q?: string; soloActivos?: boolean }): Promise<ClienteResponse[]> {
  const search = new URLSearchParams()
  if (params?.q && params.q.trim()) search.set('q', params.q.trim())
  if (params?.soloActivos !== undefined) search.set('soloActivos', String(params.soloActivos))
  const qs = search.toString()
  return apiGet<ClienteResponse[]>(`/api/clientes${qs ? `?${qs}` : ''}`)
}

export function getClienteById(id: number): Promise<ClienteResponse> {
  return apiGet<ClienteResponse>(`/api/clientes/${id}`)
}

export function createCliente(request: ClienteRequest): Promise<ClienteResponse> {
  return apiPost<ClienteResponse>('/api/clientes', request)
}

export function updateCliente(id: number, request: ClienteRequest): Promise<ClienteResponse> {
  return apiPut<ClienteResponse>(`/api/clientes/${id}`, request)
}

export function cambiarEstadoCliente(id: number, request: ClienteEstadoRequest): Promise<ClienteResponse> {
  return apiPatch<ClienteResponse>(`/api/clientes/${id}/estado`, request)
}