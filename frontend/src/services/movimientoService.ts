import { apiGet } from './apiClient'
import type { MovimientoStockResponse } from '../types'

export function getMovimientos(): Promise<MovimientoStockResponse[]> {
  return apiGet<MovimientoStockResponse[]>('/api/movimientos-stock')
}
