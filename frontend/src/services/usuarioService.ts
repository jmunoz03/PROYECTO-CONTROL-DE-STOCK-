import { apiGet } from './apiClient'
import type { UsuarioResponse } from '../types'

export function getUsuarios(): Promise<UsuarioResponse[]> {
  return apiGet<UsuarioResponse[]>('/api/usuarios')
}
