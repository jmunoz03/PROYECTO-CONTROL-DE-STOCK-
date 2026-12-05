/**
 * Contratos TypeScript de la infraestructura financiera de la Subetapa 10.2.
 * No implementan la UI definitiva de Caja; solo tipan las respuestas del
 * backend `/api/caja/financiero` para un consumo controlado y futuro.
 */

export type EstadoCaja = 'ACTIVA' | 'INACTIVA'
export type EstadoSesion = 'ABIERTA' | 'CERRADA'
export type TipoCuentaFinanciera =
  | 'EFECTIVO'
  | 'BANCO'
  | 'BILLETERA'
  | 'TARJETA_PENDIENTE'
  | 'TARJETA_ACREDITADA'
export type EstadoMovimiento = 'CONFIRMADO' | 'ANULADO'
export type TipoMovimientoManual = 'INGRESO' | 'EGRESO' | 'AJUSTE'
export type EstadoTraspaso = 'PENDIENTE' | 'CONFIRMADO' | 'RECHAZADO' | 'ANULADO'
export type TipoMovimientoCuentaCliente = 'DEUDA' | 'PAGO' | 'DEVOLUCION' | 'CANCELACION'
export type EstadoLiquidacionTarjeta = 'PENDIENTE' | 'ACREDITADA' | 'ANULADA'

export interface OperacionResponse {
  entidad: string
  id: number
  mensaje: string
}

export interface CierreSesionResponse {
  idSesionCaja: number
  importeEsperado: number
  importeContado: number
  diferencia: number
  estado: EstadoSesion
}

export interface Caja {
  id: number
  nombre: string
  descripcion: string | null
  estado: EstadoCaja
  fechaCreacion: string
}

export interface CuentaFinanciera {
  id: number
  nombre: string
  tipo: TipoCuentaFinanciera
  idCaja: number | null
  entidad: string | null
  moneda: string
  estado: string
  saldo: number
}

export interface MedioPago {
  id: number
  codigo: string
  nombre: string
  tipoCuenta: TipoCuentaFinanciera | 'CUALQUIERA'
  requiereLiquidacion: boolean
  activo: boolean
  orden: number
}

export interface CategoriaGasto {
  id: number
  nombre: string
  descripcion: string | null
  activo: boolean
}

export interface SesionCaja {
  id: number
  idCaja: number
  cajaNombre: string
  idUsuarioApertura: number
  usuarioApertura: string
  fechaApertura: string
  importeInicial: number
  estado: EstadoSesion
  fechaCierre: string | null
  idUsuarioCierre: number | null
  importeEsperado: number | null
  importeContado: number | null
  diferencia: number | null
  observaciones: string | null
  efectivoActual: number
}

export interface MovimientoFinanciero {
  id: number
  idCuentaFinanciera: number
  cuentaNombre: string
  idSesionCaja: number | null
  tipoMovimiento: string
  signo: 1 | -1
  importe: number
  fecha: string
  idUsuario: number
  origen: string
  idOrigen: number | null
  estado: EstadoMovimiento
  observacion: string | null
  claveIdempotencia: string
  idMovimientoReversado: number | null
  idCaja: number | null
  cajaNombre: string | null
  tipoCuenta: TipoCuentaFinanciera
  usuario: string | null
}

export interface PagoVenta {
  id: number
  idVenta: number
  idMedioPago: number
  medioPago: string
  idCuentaFinanciera: number
  cuentaNombre: string
  idSesionCaja: number | null
  importeAplicado: number
  importeRecibido: number
  vuelto: number
  fecha: string
  idUsuario: number
  estado: EstadoMovimiento
  observacion: string | null
  claveIdempotencia: string
}

export interface PagoCompra {
  id: number
  idCompra: number
  idMedioPago: number
  medioPago: string
  idCuentaFinanciera: number
  cuentaNombre: string
  idSesionCaja: number | null
  importe: number
  fecha: string
  idUsuario: number
  estado: EstadoMovimiento
  observacion: string | null
  claveIdempotencia: string
}

export interface Gasto {
  id: number
  idCategoriaGasto: number
  categoria: string
  concepto: string
  importe: number
  idMedioPago: number
  medioPago: string
  idCuentaFinanciera: number
  cuentaNombre: string
  idSesionCaja: number | null
  fecha: string
  idUsuario: number
  comprobante: string | null
  observaciones: string | null
  estado: EstadoMovimiento
  claveIdempotencia: string
}

export interface ArqueoDetalle {
  id: number
  nroLinea: number
  denominacion: number
  cantidad: number
  tipo: string
  subtotal: number
}

export interface ArqueoCaja {
  id: number
  idSesionCaja: number
  idUsuario: number
  fecha: string
  efectivoEsperado: number
  efectivoContado: number
  diferencia: number
  observacion: string | null
  estado: EstadoMovimiento
  claveIdempotencia: string
  detalles: ArqueoDetalle[]
}

export interface TraspasoCaja {
  id: number
  idCaja: number
  cajaNombre: string
  idSesionOrigen: number
  idSesionDestino: number | null
  idUsuarioSaliente: number
  usuarioSaliente: string
  idUsuarioEntrante: number
  usuarioEntrante: string
  importe: number
  fechaHora: string
  estado: EstadoTraspaso
  confirmacionSaliente: boolean
  confirmacionEntrante: boolean
  fechaConfirmacionSaliente: string | null
  fechaConfirmacionEntrante: string | null
  observacion: string | null
  claveIdempotencia: string
}

export interface PendienteVenta {
  idVenta: number
  total: number
  pagado: number
  pendiente: number
}

export interface PendienteCompra {
  idCompra: number
  total: number
  pagado: number
  pendiente: number
}

export interface MovimientoCuentaCliente {
  id: number
  idCliente: number
  idVenta: number | null
  tipo: TipoMovimientoCuentaCliente
  signo: 1 | -1
  importe: number
  fecha: string
  idUsuario: number
  idPagoVenta: number | null
  estado: EstadoMovimiento
  observacion: string | null
  claveIdempotencia: string
}

export interface CuentaCliente {
  idCliente: number
  saldo: number
  movimientos: MovimientoCuentaCliente[]
}

export interface ResumenFinanciero {
  totalEfectivo: number
  totalBancos: number
  totalBilleteras: number
  totalTarjetasPendientes: number
  totalTarjetasAcreditadas: number
  cuentas: CuentaFinanciera[]
  desde: string
  hasta: string
  generado: string
}

export interface LiquidacionTarjeta {
  id: number
  idPagoVenta: number | null
  idCuentaOrigen: number
  idCuentaDestino: number
  fechaCobro: string
  fechaEstimadaAcreditacion: string | null
  fechaAcreditacion: string | null
  importeBruto: number
  comision: number
  retenciones: number
  importeNeto: number
  estado: EstadoLiquidacionTarjeta
  idUsuario: number
  observacion: string | null
  claveIdempotencia: string
}

/* ------------------------------------------------------------------ */
/* Operativa de Caja (Etapa 10.3)                                      */
/* ------------------------------------------------------------------ */

export interface SesionResumen {
  idSesionCaja: number
  idCaja: number
  cajaNombre: string
  estado: EstadoSesion
  usuarioApertura: string
  fechaApertura: string
  fechaCierre: string | null
  importeInicial: number
  ingresos: number
  egresos: number
  efectivoEsperado: number
  importeContado: number | null
  diferencia: number | null
  ventasCobradas: number
  cantidadCobros: number
  gastos: number
  cantidadGastos: number
  retiros: number
  cantidadRetiros: number
  traspasosRecibidos: number
  traspasosEnviados: number
  cantidadMovimientos: number
  cantidadArqueos: number
  ultimoArqueo: string | null
}

export interface HistorialSesion {
  idSesionCaja: number
  idCaja: number
  cajaNombre: string
  usuarioApertura: string
  fechaApertura: string
  fechaCierre: string | null
  importeInicial: number
  estado: EstadoSesion
  importeEsperado: number | null
  importeContado: number | null
  diferencia: number | null
  cantidadMovimientos: number
  ingresos: number
  egresos: number
  cantidadCobros: number
  ventasCobradas: number
  cantidadGastos: number
  gastos: number
  cantidadArqueos: number
}

export interface SesionDetalle {
  sesion: SesionCaja
  resumen: SesionResumen
  movimientos: MovimientoFinanciero[]
  gastos: Gasto[]
  arqueos: ArqueoCaja[]
  cobros: PagoVenta[]
  traspasos: TraspasoCaja[]
}

export interface BalanceItem {
  clave: string
  descripcion: string
  ingresos: number
  egresos: number
  neto: number
  cantidad: number
}

export interface Balance {
  desde: string
  hasta: string
  generado: string
  apertura: number
  ingresos: number
  egresos: number
  neto: number
  ventasCobradas: number
  pagosCompra: number
  gastos: number
  retiros: number
  traspasosRecibidos: number
  traspasosEnviados: number
  porTipoMovimiento: BalanceItem[]
  porCuenta: BalanceItem[]
  porMedioPago: BalanceItem[]
  porDia: BalanceItem[]
}

export interface VentaCobro {
  idVenta: number
  fecha: string
  idCliente: number | null
  cliente: string
  medioPago: string
  estado: string
  total: number
  pagado: number
  pendiente: number
}

export interface AbrirSesionRequest {
  idCaja: number
  importeInicial: number
  observaciones?: string | null
  claveIdempotencia: string
}

export interface CerrarSesionRequest {
  importeContado: number
  observaciones?: string | null
  claveIdempotencia: string
}

export interface MovimientoManualRequest {
  idCuentaFinanciera: number
  idSesionCaja?: number | null
  tipoMovimiento: string
  signo: number
  importe: number
  observacion?: string | null
  claveIdempotencia: string
}

export interface RetiroRequest {
  idSesionCaja: number
  importe: number
  observacion?: string | null
  claveIdempotencia: string
}

export interface GastoRequest {
  idCategoriaGasto: number
  concepto: string
  importe: number
  idMedioPago: number
  idCuentaFinanciera: number
  idSesionCaja?: number | null
  comprobante?: string | null
  observaciones?: string | null
  claveIdempotencia: string
}

export interface DetalleArqueoRequest {
  denominacion: number
  cantidad: number
  tipo: string
}

export interface ArqueoRequest {
  idSesionCaja: number
  efectivoContado: number
  observacion?: string | null
  detalles?: DetalleArqueoRequest[]
  claveIdempotencia: string
}

export interface PagoVentaRequest {
  idVenta: number
  idMedioPago: number
  idCuentaFinanciera: number
  idSesionCaja?: number | null
  importeAplicado: number
  importeRecibido: number
  observacion?: string | null
  claveIdempotencia: string
}

export interface TraspasoRequest {
  idCaja: number
  idSesionOrigen: number
  idUsuarioEntrante: number
  importe: number
  observacion?: string | null
  claveIdempotencia: string
}

export interface ConfirmarTraspasoRequest {
  idSesionDestino: number
  claveIdempotencia: string
}

export interface RechazarTraspasoRequest {
  motivo?: string | null
  claveIdempotencia: string
}

export interface ReversionRequest {
  motivo: string
  claveIdempotencia: string
  idSesionCajaReversion?: number | null
}
