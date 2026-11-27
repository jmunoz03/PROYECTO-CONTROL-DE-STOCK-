import { apiGet, apiPost } from './apiClient'
import type { CompraResponse, MovimientoStockResponse, RecibirCompraRequest, RegistrarCompraRequest } from '../types'

export function getCompras(): Promise<CompraResponse[]> {
  return apiGet<CompraResponse[]>('/api/compras')
}

export function getCompraById(id: number): Promise<CompraResponse> {
  return apiGet<CompraResponse>(`/api/compras/${id}`)
}

export function getMovimientosCompra(id: number): Promise<MovimientoStockResponse[]> {
  return apiGet<MovimientoStockResponse[]>(`/api/compras/${id}/movimientos`)
}

export function registrarCompra(request: RegistrarCompraRequest): Promise<string> {
  return apiPost<string>('/api/compras/registrar', request)
}

export function recibirCompra(id: number, request: RecibirCompraRequest): Promise<string> {
  return apiPost<string>(`/api/compras/${id}/recibir`, request)
}
