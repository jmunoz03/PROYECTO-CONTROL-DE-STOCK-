import { apiGet } from './apiClient'
import type { CompraResponse } from '../types'

export function getCompras(): Promise<CompraResponse[]> {
  return apiGet<CompraResponse[]>('/api/compras')
}
