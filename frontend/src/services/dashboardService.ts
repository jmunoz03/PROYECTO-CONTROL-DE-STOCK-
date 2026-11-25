import { apiGet } from './apiClient'
import type { CompraResponse, MovimientoStockResponse, ProductoResponse, VarianteProductoResponse, VentaResponse } from '../types'

export interface DashboardData {
  productos: ProductoResponse[]
  variantes: VarianteProductoResponse[]
  movimientos: MovimientoStockResponse[]
  compras: CompraResponse[]
  ventas: VentaResponse[]
}

export async function getDashboardData(): Promise<DashboardData> {
  const [productos, variantes, movimientos, compras, ventas] = await Promise.all([
    apiGet<ProductoResponse[]>('/productos'),
    apiGet<VarianteProductoResponse[]>('/api/variantes'),
    apiGet<MovimientoStockResponse[]>('/api/movimientos-stock'),
    apiGet<CompraResponse[]>('/api/compras'),
    apiGet<VentaResponse[]>('/api/ventas'),
  ])

  return { productos, variantes, movimientos, compras, ventas }
}