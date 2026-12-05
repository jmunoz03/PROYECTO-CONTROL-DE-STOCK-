/* Contratos de la Etapa 10.4: conciliacion, reportes, cuentas por pagar y alertas. */

export interface PageResponse<T> {
  items: T[]
  page: number
  size: number
  total: number
  totalPages: number
}

export interface OperacionResponse {
  entidad: string
  id: number | null
  mensaje: string
  estado: string
}

/* ------------------------------------------------------------------ */
/* Catalogos                                                           */
/* ------------------------------------------------------------------ */

export interface CuentaResumen {
  id: number
  nombre: string
  tipo: string
  entidad: string | null
  moneda: string
  estado: string
  saldo: number
}

export interface MedioPagoResumen {
  id: number
  codigo: string
  nombre: string
  tipoCuenta: string
}

export interface ProveedorResumen {
  id: number
  razonSocial: string
  cuit: string | null
  telefono: string | null
  email: string | null
  activo: boolean
}

/* ------------------------------------------------------------------ */
/* 10.4.1 Conciliacion                                                 */
/* ------------------------------------------------------------------ */

export interface Conciliacion {
  id: number
  idCuentaFinanciera: number
  cuentaNombre: string
  fechaDesde: string
  fechaHasta: string
  saldoInicialInformado: number
  saldoFinalInformado: number
  saldoEsperado: number
  diferencia: number
  estado: string
  observaciones: string | null
  idUsuario: number
  fechaCreacion: string
  fechaConfirmacion: string | null
  fechaAnulacion: string | null
  idUsuarioAnulacion: number | null
  motivoAnulacion: string | null
  claveAnulacion: string | null
  totalItems: number
  conciliados: number
  pendientes: number
  revisados: number
}

export interface MovimientoInterno {
  id: number
  tipoMovimiento: string
  signo: number
  importe: number
  fecha: string
  origen: string
  observacion: string | null
}

export interface MovimientoExterno {
  id: number
  fecha: string
  importe: number
  signo: number
  tipo: string
  descripcion: string | null
  referencia: string | null
  estado: string
}

export interface ConciliacionItemEvento {
  id: number
  tipoEvento: string
  estadoAnterior: string | null
  estadoNuevo: string | null
  idMovimientoFinanciero: number | null
  idExtractoMovimiento: number | null
  idUsuario: number | null
  fecha: string
  motivo: string | null
  detalle: string | null
}

export interface ConciliacionItem {
  id: number
  estado: string
  diferencia: number | null
  motivo: string | null
  fechaActualizacion: string | null
  vigente: boolean
  fechaBaja: string | null
  idUsuarioBaja: number | null
  motivoBaja: string | null
  interno: MovimientoInterno | null
  externo: MovimientoExterno | null
  eventos: ConciliacionItemEvento[]
}

export interface ConciliacionDetalle {
  cabecera: Conciliacion
  items: ConciliacionItem[]
}

export interface CrearConciliacionRequest {
  idCuentaFinanciera: number
  fechaDesde: string
  fechaHasta: string
  saldoInicialInformado: number
  saldoFinalInformado: number
  observaciones?: string
  claveIdempotencia: string
}

export interface AsociarItemRequest {
  idMovimientoFinanciero?: number
  idExtractoMovimiento?: number
  motivo?: string
}

export interface ExtractoImportacion {
  id: number
  idCuentaFinanciera: number
  cuentaNombre: string
  nombreArchivo: string
  hashArchivo: string
  filasTotal: number
  filasValidas: number
  filasError: number
  filasOmitidas: number
  estado: string
  fechaImportacion: string
  observacion: string | null
  fechaAnulacion: string | null
  idUsuarioAnulacion: number | null
  motivoAnulacion: string | null
  claveAnulacion: string | null
}

export interface ExtractoMovimiento {
  id: number
  nroFila: number
  fecha: string
  importe: number
  signo: number
  tipo: string
  descripcion: string | null
  referencia: string | null
  idExterno: string | null
  estado: string
}

export interface ExtractoImportacionDetalle {
  cabecera: ExtractoImportacion
  movimientos: ExtractoMovimiento[]
}

export interface ExtractoFilaPreview {
  nroFila: number
  fecha: string
  importe: number
  signo: number
  tipo: string
  descripcion: string | null
  referencia: string | null
  idExterno: string | null
  claveUnica: string
}

export interface ExtractoError {
  nroFila: number
  mensaje: string
}

export interface ExtractoPreview {
  token: string
  fechaVencimiento: string
  nombreArchivo: string
  hashArchivo: string
  filasTotal: number
  filasValidas: number
  filasError: number
  duplicadas: number
  filas: ExtractoFilaPreview[]
  errores: ExtractoError[]
}

export interface PreviewExtractoRequest {
  idCuentaFinanciera: number
  nombreArchivo: string
  contenido: string
}

export interface ImportarExtractoRequest {
  token: string
  observacion?: string
  claveIdempotencia: string
}

export interface ImportacionResult {
  idImportacion: number | null
  insertadas: number
  omitidas: number
  filasError: number
  mensaje: string
}

export interface AnularConciliacionRequest {
  motivo: string
  claveIdempotencia: string
}

export interface AnularExtractoRequest {
  motivo: string
  claveIdempotencia: string
}

export interface RefrescarConciliacionRequest {
  claveIdempotencia: string
}

export interface ConciliacionRefreshResult {
  idConciliacion: number
  insertadosInternos: number
  insertadosExternos: number
  saldoEsperado: number
  diferencia: number
  mensaje: string
}

/* ------------------------------------------------------------------ */
/* 10.4.3 Cuentas por pagar                                            */
/* ------------------------------------------------------------------ */

export interface Obligacion {
  id: number
  idProveedor: number
  proveedor: string
  cuit: string | null
  idCompra: number | null
  fechaEmision: string
  fechaVencimiento: string
  importeOriginal: number
  totalPagado: number
  saldoPendiente: number
  estado: string
  diasAtraso: number
  descripcion: string | null
  referencia: string | null
  fechaCreacion: string
}

export interface PagoObligacion {
  id: number
  idPagoCompra: number | null
  idMovimientoFinanciero: number | null
  importe: number
  fechaPago: string
  medioPago: string
  idCuentaFinanciera: number
  cuenta: string
  referencia: string | null
  observacion: string | null
  estado: string
  idUsuario: number
  usuario: string
}

export interface ObligacionDetalle {
  cabecera: Obligacion
  pagos: PagoObligacion[]
}

export interface ProveedorFinanciero {
  idProveedor: number
  razonSocial: string | null
  cuit: string | null
  deudaTotal: number
  deudaVencida: number
  obligacionesPendientes: number
  obligacionesVencidas: number
  proximosVencimientos: Obligacion[]
}

export interface ProveedorObligaciones {
  resumen: ProveedorFinanciero
  obligaciones: Obligacion[]
}

export interface ResumenCuentasPorPagar {
  deudaTotal: number
  deudaVencida: number
  deudaProximos7Dias: number
  obligacionesPendientes: number
  obligacionesVencidas: number
}

export interface CrearObligacionRequest {
  idProveedor: number
  idCompra?: number | null
  fechaEmision: string
  fechaVencimiento: string
  importeOriginal: number
  descripcion?: string
  referencia?: string
  claveIdempotencia: string
}

export interface PagarObligacionRequest {
  idMedioPago: number
  idCuentaFinanciera: number
  idSesionCaja?: number | null
  importe: number
  referencia?: string
  observacion?: string
  claveIdempotencia: string
}

export interface AnularObligacionRequest {
  motivo: string
  claveIdempotencia: string
}

/* ------------------------------------------------------------------ */
/* 10.4.2 Reportes financieros                                         */
/* ------------------------------------------------------------------ */

export interface Periodo {
  desde: string
  hasta: string
  desdeAnterior: string
  hastaAnterior: string
}

export interface SaldoCuenta {
  idCuentaFinanciera: number
  cuenta: string
  tipo: string
  saldo: number
  saldoAnterior: number
  variacion: number
}

export interface ResumenFinanciero {
  periodo: Periodo
  ingresosVentas: number
  ingresosCobros: number
  otrosIngresos: number
  egresosGastos: number
  egresosCompras: number
  egresosObligaciones: number
  otrosEgresos: number
  transferencias: number
  ajustes: number
  totalIngresos: number
  totalEgresos: number
  resultado: number
  resultadoAnterior: number
  variacionPorcentual: number | null
  saldosCuenta: SaldoCuenta[]
}

export interface FlujoCajaDia {
  fecha: string
  ingresos: number
  egresos: number
  gastos: number
  cobros: number
  pagos: number
  traspasos: number
  saldoAcumulado: number
}

export interface FlujoCaja {
  periodo: Periodo
  dias: FlujoCajaDia[]
  totalIngresos: number
  totalEgresos: number
  totalGastos: number
  totalCobros: number
  totalPagos: number
  totalTraspasos: number
  saldoFinal: number
}

export interface VentaPeriodo {
  fecha: string
  cantidad: number
  total: number
}

export interface VentaMedioPago {
  medioPago: string
  cantidad: number
  total: number
}

export interface VentasReporte {
  periodo: Periodo
  operaciones: number
  importeTotal: number
  anuladas: number
  importeAnulado: number
  evolucion: VentaPeriodo[]
  mediosPago: VentaMedioPago[]
  variacionPorcentual: number | null
}

export interface GastoCategoria {
  categoria: string
  cantidad: number
  total: number
}

export interface GastoPeriodo {
  fecha: string
  cantidad: number
  total: number
}

export interface GastoMedioPago {
  medioPago: string
  cantidad: number
  total: number
}

export interface GastosReporte {
  periodo: Periodo
  cantidad: number
  total: number
  categorias: GastoCategoria[]
  evolucion: GastoPeriodo[]
  mediosPago: GastoMedioPago[]
  variacionPorcentual: number | null
}

export interface CompraProveedor {
  idProveedor: number
  proveedor: string
  compras: number
  totalCompras: number
  totalPagado: number
  saldoPendiente: number
}

export interface ComprasReporte {
  periodo: Periodo
  comprasRegistradas: number
  comprasRecibidas: number
  comprasAnuladas: number
  importeTotal: number
  totalPagado: number
  saldoPendiente: number
  porProveedor: CompraProveedor[]
}

export type ReporteFinancieroTipo = 'resumen' | 'flujo-caja' | 'ventas' | 'gastos' | 'compras'

/* ------------------------------------------------------------------ */
/* 10.4.4 Alertas                                                      */
/* ------------------------------------------------------------------ */

export interface Alerta {
  id: number
  tipo: string
  prioridad: string
  entidad: string
  idEntidad: string
  titulo: string
  detalle: string | null
  estado: string
  claveUnica: string
  fechaCreacion: string
  idUsuarioRevision: number | null
  fechaRevision: string | null
  observacionRevision: string | null
}

export interface AlertasResumen {
  nuevas: number
  criticas: number
  advertencias: number
  informativas: number
  revisadas: number
  pagina: PageResponse<Alerta>
}
