import { apiGet, apiPost } from './apiClient'
import type { AjusteStockRequest, MovimientoStockResponse } from '../types'

export function getMovimientos(): Promise<MovimientoStockResponse[]> {
  return apiGet<MovimientoStockResponse[]>('/api/movimientos-stock')
}

export function ajustarStock(request: AjusteStockRequest): Promise<string> {
  return apiPost<string>('/api/movimientos-stock/ajustar', request)
}
