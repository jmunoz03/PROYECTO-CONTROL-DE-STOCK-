import { apiGet } from './apiClient'
import type { MovimientoStockResponse, VarianteProductoResponse } from '../types'

export function getVariantes(): Promise<VarianteProductoResponse[]> {
  return apiGet<VarianteProductoResponse[]>('/api/variantes')
}

export function getVarianteById(id: number): Promise<VarianteProductoResponse> {
  return apiGet<VarianteProductoResponse>(`/api/variantes/${id}`)
}

export function getMovimientosStock(): Promise<MovimientoStockResponse[]> {
  return apiGet<MovimientoStockResponse[]>('/api/movimientos-stock')
}