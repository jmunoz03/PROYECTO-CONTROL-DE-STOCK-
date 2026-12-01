import { apiGet } from './apiClient'
import type { BusquedaGlobalResponse } from '../types/busqueda'

export async function buscarGlobal(q: string, limitePorGrupo = 5): Promise<BusquedaGlobalResponse> {
  const params = new URLSearchParams()
  params.set('q', q)
  params.set('limitePorGrupo', String(limitePorGrupo))
  return apiGet<BusquedaGlobalResponse>(`/api/busqueda/global?${params.toString()}`)
}
