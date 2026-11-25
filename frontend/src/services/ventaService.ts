import { apiGet, apiPost } from './apiClient'
import type { AnularVentaRequest, RegistrarVentaRequest, VentaResponse } from '../types'

export function getVentas(): Promise<VentaResponse[]> {
  return apiGet<VentaResponse[]>('/api/ventas')
}

export function getVentaById(id: number): Promise<VentaResponse> {
  return apiGet<VentaResponse>(`/api/ventas/${id}`)
}

export function registrarVenta(request: RegistrarVentaRequest): Promise<string> {
  return apiPost<string>('/api/ventas/registrar', request)
}

export function anularVenta(id: number, request: AnularVentaRequest): Promise<string> {
  return apiPost<string>(`/api/ventas/${id}/anular`, request)
}