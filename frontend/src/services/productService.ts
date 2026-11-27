import { apiGet, apiPost } from './apiClient'
import type { CategoriaResponse, MarcaResponse, ProductoRequest, ProductoResponse, VarianteProductoResponse } from '../types'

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

export function getCategorias(): Promise<CategoriaResponse[]> {
  return apiGet<CategoriaResponse[]>('/categorias')
}

export function getMarcas(): Promise<MarcaResponse[]> {
  return apiGet<MarcaResponse[]>('/api/marcas')
}

export function getVariantesByProducto(productoId: number): Promise<VarianteProductoResponse[]> {
  return apiGet<VarianteProductoResponse[]>(`/api/variantes/producto/${productoId}`)
}

export function createProducto(request: ProductoRequest): Promise<ProductoResponse> {
  return apiPost<ProductoResponse>('/productos', request)
}