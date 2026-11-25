import { apiGet } from './apiClient'
import type { ProveedorResponse } from '../types'

export function getProveedores(): Promise<ProveedorResponse[]> {
  return apiGet<ProveedorResponse[]>('/api/proveedores')
}

export function getProveedorById(id: number): Promise<ProveedorResponse> {
  return apiGet<ProveedorResponse>(`/api/proveedores/${id}`)
}
