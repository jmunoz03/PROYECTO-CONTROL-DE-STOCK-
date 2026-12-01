export interface ReportePageResponse<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  first: boolean
  last: boolean
}

export interface VentaReporteResumen {
  desde: string
  hasta: string
  totalVendido: number
  cantidadVentas: number
  ticketPromedio: number
  cantidadAnuladas: number
  totalAnulado: number
  porDia: { fecha: string; cantidad: number; total: number }[]
  porMedioPago: { medioPago: string; cantidad: number; total: number }[]
  porVendedor: { usuarioId: number; vendedor: string; cantidad: number; total: number }[]
}

export interface VentaReporteDetalle {
  idVenta: number
  fecha: string
  estado: string
  clienteId?: number | null
  clienteNombre: string
  usuarioId: number
  vendedor: string
  medioPago: string
  total: number
  cantidadItems: number
}

export interface ProductoVendidoReporte {
  productoId: number
  productoNombre: string
  varianteId: number
  sku: string
  talle: string
  color: string
  segmento: string
  categoria: string
  marca: string
  unidadesVendidas: number
  importeVendido: number
}

export interface CompraReporteResumen {
  desde: string
  hasta: string
  totalRecibido: number
  cantidadRecibidas: number
  totalPendiente: number
  cantidadPendientes: number
  totalAnulado: number
  cantidadAnuladas: number
  porProveedor: { proveedorId: number; proveedor: string; cantidad: number; total: number }[]
  porDia: { fecha: string; cantidad: number; total: number }[]
}

export interface CompraReporteDetalle {
  idCompra: number
  fecha: string
  estado: string
  proveedorId: number
  proveedorNombre: string
  usuarioId: number
  usuarioNombre: string
  nroComprobante?: string | null
  total: number
  cantidadItems: number
}

export interface CompraProductoReporte {
  productoId: number
  productoNombre: string
  varianteId: number
  sku: string
  talle: string
  color: string
  segmento: string
  categoria: string
  marca: string
  unidadesCompradas: number
  costoTotal: number
  costoPromedio: number
}

export interface StockReporteResumen {
  stockTotal: number
  variantesConStock: number
  variantesSinStock: number
  variantesStockBajo: number
  variantesStockCritico: number
}

export interface StockReporteDetalle {
  varianteId: number
  productoId: number
  productoNombre: string
  sku: string
  categoria: string
  marca: string
  segmento: string
  talle: string
  color: string
  precioVenta: number
  stockActual: number
  stockMinimo: number
  estadoStock: string
}

export interface StockAlerta {
  idAlerta?: number | null
  varianteId: number
  productoNombre: string
  sku: string
  stockActual: number
  stockMinimo: number
  fecha: string
  atendida: number
  tipo: 'ACTUAL' | 'HISTORICA'
}

export interface StockCategoriaReporte { categoriaId: number; categoria: string; stockTotal: number; variantes: number; sinStock: number; stockBajo: number }
export interface StockMarcaReporte { marcaId: number; marca: string; stockTotal: number; variantes: number; sinStock: number; stockBajo: number }

export interface MovimientoReporte {
  idMovimiento: number
  fecha: string
  tipoMovimiento: string
  cantidad: number
  varianteId: number
  productoId: number
  productoNombre: string
  sku: string
  talle: string
  color: string
  segmento: string
  usuarioId: number
  usuarioNombre: string
  idCompra?: number | null
  idVenta?: number | null
  observacion?: string | null
}

export interface DashboardKpis {
  ventasHoy: number
  ventasMes: number
  cantidadOperacionesMes: number
  ticketPromedioMes: number
  comprasRecibidasMes: number
  productosActivos: number
  cantidadVariantes: number
  stockTotal: number
  variantesStockBajo: number
  variantesSinStock: number
  ventasPorDia: { fecha: string; total: number; cantidad: number }[]
  ventasPorMedioPago: { medioPago: string; cantidad: number; total: number }[]
  ventasPorVendedor: { usuarioId: number; vendedor: string; cantidad: number; total: number }[]
  productosMasVendidos: { producto: string; sku: string; unidades: number; importe: number }[]
  stockPorCategoria: { categoria: string; stockTotal: number; variantesBajoStock: number }[]
  comprasPorPeriodo: { fecha: string; total: number; cantidad: number }[]
  ventasRecientes: { id: number; fecha: string; cliente: string; vendedor: string; total: number; estado: string }[]
  movimientosRecientes: { id: number; fecha: string; producto: string; sku: string; tipo: string; cantidad: number; usuario: string }[]
  alertasStock: { varianteId: number; producto: string; sku: string; stockActual: number; stockMinimo: number; estado: string }[]
}

export interface MargenResumen {
  desde: string
  hasta: string
  ingresoNeto: number
  costoEstimado: number
  margenBrutoEstimado: number
  margenPorcentual: number
  ventasConCosto: number
  ventasSinCostoReferencia: number
  importeSinCostoReferencia: number
  advertencia: string
}

export interface MargenDetalle {
  ventaId: number
  fecha: string
  cliente: string
  vendedor: string
  ingresoNeto: number
  costoEstimado: number
  margenBrutoEstimado: number
  margenPorcentual: number
  tieneCostoReferencia: boolean
}

export interface MargenProducto {
  productoId: number
  productoNombre: string
  varianteId: number
  sku: string
  categoria: string
  marca: string
  unidadesVendidas: number
  ingresoNeto: number
  costoEstimado: number
  margenBrutoEstimado: number
  margenPorcentual: number
  tieneCostoReferencia: boolean
}
