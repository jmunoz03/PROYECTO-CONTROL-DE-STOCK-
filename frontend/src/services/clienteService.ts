import { apiGet } from './apiClient'
import type { ClienteResponse } from '../types'

export function getClientes(): Promise<ClienteResponse[]> {
  return apiGet<ClienteResponse[]>('/api/clientes')
}
