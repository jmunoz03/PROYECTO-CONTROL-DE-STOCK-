import { apiGet, apiPost, apiPut } from './apiClient'
import type {
  ColorResponse,
  MovimientoStockResponse,
  SegmentoResponse,
  TalleResponse,
  VarianteProductoRequest,
  VarianteProductoResponse,
} from '../types'

export function getVariantes(): Promise<VarianteProductoResponse[]> {
  return apiGet<VarianteProductoResponse[]>('/api/variantes')
}

export function getVarianteById(id: number): Promise<VarianteProductoResponse> {
  return apiGet<VarianteProductoResponse>(`/api/variantes/${id}`)
}

export function getVariantesByProducto(productoId: number): Promise<VarianteProductoResponse[]> {
  return apiGet<VarianteProductoResponse[]>(`/api/variantes/producto/${productoId}`)
}

export function createVariante(request: VarianteProductoRequest): Promise<VarianteProductoResponse> {
  return apiPost<VarianteProductoResponse>('/api/variantes', request)
}

export function updateVariante(id: number, request: VarianteProductoRequest): Promise<VarianteProductoResponse> {
  return apiPut<VarianteProductoResponse>(`/api/variantes/${id}`, request)
}

export function getSegmentos(): Promise<SegmentoResponse[]> {
  return apiGet<SegmentoResponse[]>('/api/segmentos')
}

export function getTalles(): Promise<TalleResponse[]> {
  return apiGet<TalleResponse[]>('/api/talles')
}

export function getColores(): Promise<ColorResponse[]> {
  return apiGet<ColorResponse[]>('/api/colores')
}

export function getMovimientosStock(): Promise<MovimientoStockResponse[]> {
  return apiGet<MovimientoStockResponse[]>('/api/movimientos-stock')
}
