import { apiGet, apiPatch, apiPost, apiPut } from './apiClient'
import type { ProveedorEstadoRequest, ProveedorRequest, ProveedorResponse } from '../types'

export function getProveedores(params?: { q?: string; soloActivos?: boolean }): Promise<ProveedorResponse[]> {
  const search = new URLSearchParams()
  if (params?.q && params.q.trim()) search.set('q', params.q.trim())
  if (params?.soloActivos !== undefined) search.set('soloActivos', String(params.soloActivos))
  const qs = search.toString()
  return apiGet<ProveedorResponse[]>(`/api/proveedores${qs ? `?${qs}` : ''}`)
}

export function getProveedorById(id: number): Promise<ProveedorResponse> {
  return apiGet<ProveedorResponse>(`/api/proveedores/${id}`)
}

export function createProveedor(request: ProveedorRequest): Promise<ProveedorResponse> {
  return apiPost<ProveedorResponse>('/api/proveedores', request)
}

export function updateProveedor(id: number, request: ProveedorRequest): Promise<ProveedorResponse> {
  return apiPut<ProveedorResponse>(`/api/proveedores/${id}`, request)
}

export function cambiarEstadoProveedor(id: number, request: ProveedorEstadoRequest): Promise<ProveedorResponse> {
  return apiPatch<ProveedorResponse>(`/api/proveedores/${id}/estado`, request)
}