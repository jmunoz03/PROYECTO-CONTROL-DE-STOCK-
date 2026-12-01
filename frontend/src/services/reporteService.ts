import { apiDownload, apiGet } from './apiClient'
import type {
  CompraProductoReporte, CompraReporteDetalle, CompraReporteResumen, DashboardKpis, MargenDetalle, MargenProducto, MargenResumen,
  MovimientoReporte, ProductoVendidoReporte, ReportePageResponse, StockAlerta, StockCategoriaReporte, StockMarcaReporte, StockReporteDetalle, StockReporteResumen,
  VentaReporteDetalle, VentaReporteResumen,
} from '../types/reportes'

function qs(params: Record<string, string | number | undefined | null>): string {
  const sp = new URLSearchParams()
  for (const [k, v] of Object.entries(params)) {
    if (v !== undefined && v !== null && v !== '') sp.set(k, String(v))
  }
  const s = sp.toString()
  return s ? `?${s}` : ''
}

export const reporteService = {
  ventasResumen: (p: Record<string, any>) => apiGet<VentaReporteResumen>(`/api/reportes/ventas/resumen${qs(p)}`),
  ventasDetalle: (p: Record<string, any>) => apiGet<ReportePageResponse<VentaReporteDetalle>>(`/api/reportes/ventas/detalle${qs(p)}`),
  ventasProductos: (p: Record<string, any>) => apiGet<ReportePageResponse<ProductoVendidoReporte>>(`/api/reportes/ventas/productos${qs(p)}`),
  comprasResumen: (p: Record<string, any>) => apiGet<CompraReporteResumen>(`/api/reportes/compras/resumen${qs(p)}`),
  comprasDetalle: (p: Record<string, any>) => apiGet<ReportePageResponse<CompraReporteDetalle>>(`/api/reportes/compras/detalle${qs(p)}`),
  comprasProductos: (p: Record<string, any>) => apiGet<ReportePageResponse<CompraProductoReporte>>(`/api/reportes/compras/productos${qs(p)}`),
  ranking: (p: Record<string, any>) => apiGet<ReportePageResponse<ProductoVendidoReporte>>(`/api/reportes/productos-mas-vendidos${qs(p)}`),
  stockResumen: (p: Record<string, any>) => apiGet<StockReporteResumen>(`/api/reportes/stock/resumen${qs(p)}`),
  stockDetalle: (p: Record<string, any>) => apiGet<ReportePageResponse<StockReporteDetalle>>(`/api/reportes/stock/detalle${qs(p)}`),
  stockAlertas: (p: Record<string, any>) => apiGet<StockAlerta[]>(`/api/reportes/stock/alertas${qs(p)}`),
  stockCategorias: () => apiGet<StockCategoriaReporte[]>('/api/reportes/stock/categorias'),
  stockMarcas: () => apiGet<StockMarcaReporte[]>('/api/reportes/stock/marcas'),
  movimientos: (p: Record<string, any>) => apiGet<ReportePageResponse<MovimientoReporte>>(`/api/reportes/movimientos${qs(p)}`),
  dashboard: (p: Record<string, any>) => apiGet<DashboardKpis>(`/api/reportes/dashboard${qs(p)}`),
  margenResumen: (p: Record<string, any>) => apiGet<MargenResumen>(`/api/reportes/ganancias/resumen${qs(p)}`),
  margenDetalle: (p: Record<string, any>) => apiGet<ReportePageResponse<MargenDetalle>>(`/api/reportes/ganancias/detalle${qs(p)}`),
  margenProductos: (p: Record<string, any>) => apiGet<ReportePageResponse<MargenProducto>>(`/api/reportes/ganancias/productos${qs(p)}`),
  exportar: (ruta: string, params: Record<string, any>, filename: string) => apiDownload(`${ruta}${qs(params)}`, filename),
}
