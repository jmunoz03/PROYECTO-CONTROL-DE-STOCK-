import { apiGet, apiPatch, apiPost, apiPut } from './apiClient'
import type { CategoriaEstadoRequest, CategoriaRequest, CategoriaResponse, MarcaEstadoRequest, MarcaRequest, MarcaResponse, ProductoRequest, ProductoResponse, VarianteProductoResponse } from '../types'

export function getProductos(): Promise<ProductoResponse[]> {
  return apiGet<ProductoResponse[]>('/productos')
}

export function getProductosActivos(): Promise<ProductoResponse[]> {
  return apiGet<ProductoResponse[]>('/productos/activos')
}

export function getProductosByCategoria(categoriaId: number): Promise<ProductoResponse[]> {
  return apiGet<ProductoResponse[]>(`/productos/categoria/${categoriaId}`)
}

export function getProductosByMarca(marcaId: number): Promise<ProductoResponse[]> {
  return apiGet<ProductoResponse[]>(`/productos/marca/${marcaId}`)
}

export function getCategorias(params?: { q?: string; soloActivas?: boolean }): Promise<CategoriaResponse[]> {
  const search = new URLSearchParams()
  if (params?.q && params.q.trim()) search.set('q', params.q.trim())
  if (params?.soloActivas !== undefined) search.set('soloActivas', String(params.soloActivas))
  const qs = search.toString()
  return apiGet<CategoriaResponse[]>(`/api/categorias${qs ? `?${qs}` : ''}`)
}

export function getCategoriaById(id: number): Promise<CategoriaResponse> {
  return apiGet<CategoriaResponse>(`/api/categorias/${id}`)
}

export function createCategoria(request: CategoriaRequest): Promise<CategoriaResponse> {
  return apiPost<CategoriaResponse>('/api/categorias', request)
}

export function updateCategoria(id: number, request: CategoriaRequest): Promise<CategoriaResponse> {
  return apiPut<CategoriaResponse>(`/api/categorias/${id}`, request)
}

export function cambiarEstadoCategoria(id: number, request: CategoriaEstadoRequest): Promise<CategoriaResponse> {
  return apiPatch<CategoriaResponse>(`/api/categorias/${id}/estado`, request)
}

export function getMarcas(params?: { q?: string; soloActivas?: boolean }): Promise<MarcaResponse[]> {
  const search = new URLSearchParams()
  if (params?.q && params.q.trim()) search.set('q', params.q.trim())
  if (params?.soloActivas !== undefined) search.set('soloActivas', String(params.soloActivas))
  const qs = search.toString()
  return apiGet<MarcaResponse[]>(`/api/marcas${qs ? `?${qs}` : ''}`)
}

export function getMarcaById(id: number): Promise<MarcaResponse> {
  return apiGet<MarcaResponse>(`/api/marcas/${id}`)
}

export function createMarca(request: MarcaRequest): Promise<MarcaResponse> {
  return apiPost<MarcaResponse>('/api/marcas', request)
}

export function updateMarca(id: number, request: MarcaRequest): Promise<MarcaResponse> {
  return apiPut<MarcaResponse>(`/api/marcas/${id}`, request)
}

export function cambiarEstadoMarca(id: number, request: MarcaEstadoRequest): Promise<MarcaResponse> {
  return apiPatch<MarcaResponse>(`/api/marcas/${id}/estado`, request)
}

export function getVariantesByProducto(productoId: number): Promise<VarianteProductoResponse[]> {
  return apiGet<VarianteProductoResponse[]>(`/api/variantes/producto/${productoId}`)
}

export function createProducto(request: ProductoRequest): Promise<ProductoResponse> {
  return apiPost<ProductoResponse>('/productos', request)
}