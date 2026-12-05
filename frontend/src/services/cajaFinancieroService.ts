import { apiGet, apiPost } from './apiClient'
import type {
  AbrirSesionRequest,
  ArqueoCaja,
  ArqueoRequest,
  Balance,
  Caja,
  CategoriaGasto,
  CerrarSesionRequest,
  CierreSesionResponse,
  ConfirmarTraspasoRequest,
  CuentaFinanciera,
  DetalleArqueoRequest,
  Gasto,
  GastoRequest,
  HistorialSesion,
  MedioPago,
  MovimientoFinanciero,
  MovimientoManualRequest,
  OperacionResponse,
  PagoVentaRequest,
  PendienteVenta,
  RechazarTraspasoRequest,
  RetiroRequest,
  ReversionRequest,
  SesionCaja,
  SesionDetalle,
  SesionResumen,
  TraspasoCaja,
  TraspasoRequest,
  VentaCobro,
} from '../types/cajaFinanciero'

const BASE = '/api/caja/financiero'

function qs(params: Record<string, string | number | boolean | undefined | null>): string {
  const sp = new URLSearchParams()
  for (const [k, v] of Object.entries(params)) {
    if (v !== undefined && v !== null && v !== '') sp.set(k, String(v))
  }
  const s = sp.toString()
  return s ? `?${s}` : ''
}

export type MovimientoFiltros = {
  idSesionCaja?: number
  idCuentaFinanciera?: number
  idCaja?: number
  idUsuario?: number
  tipo?: string
  estado?: string
  origen?: string
  desde?: string
  hasta?: string
} & Record<string, string | number | undefined>

export const cajaFinancieroService = {
  /* Catálogos */
  listarCajas: () => apiGet<Caja[]>(`${BASE}/cajas`),
  listarCuentas: (tipo?: string) => apiGet<CuentaFinanciera[]>(`${BASE}/cuentas${qs({ tipo })}`),
  listarMediosPago: () => apiGet<MedioPago[]>(`${BASE}/medios-pago`),
  listarCategoriasGasto: () => apiGet<CategoriaGasto[]>(`${BASE}/categorias-gasto`),

  /* Sesiones */
  listarSesiones: (params: { estado?: string; idCaja?: number } = {}) =>
    apiGet<SesionCaja[]>(`${BASE}/sesiones${qs(params)}`),
  obtenerSesion: (id: number) => apiGet<SesionCaja>(`${BASE}/sesiones/${id}`),
  resumenSesion: (id: number) => apiGet<SesionResumen>(`${BASE}/sesiones/${id}/resumen`),
  detalleSesion: (id: number) => apiGet<SesionDetalle>(`${BASE}/sesiones/${id}/detalle`),
  historialSesiones: (params: { estado?: string; idCaja?: number; desde?: string; hasta?: string } = {}) =>
    apiGet<HistorialSesion[]>(`${BASE}/sesiones/historial${qs(params)}`),
  abrirSesion: (request: AbrirSesionRequest) => apiPost<OperacionResponse>(`${BASE}/sesiones`, request),
  cerrarSesion: (id: number, request: CerrarSesionRequest) =>
    apiPost<CierreSesionResponse>(`${BASE}/sesiones/${id}/cerrar`, request),

  /* Movimientos */
  listarMovimientos: (filtros: MovimientoFiltros = {}) =>
    apiGet<MovimientoFinanciero[]>(`${BASE}/movimientos${qs(filtros)}`),
  registrarMovimiento: (request: MovimientoManualRequest) =>
    apiPost<OperacionResponse>(`${BASE}/movimientos`, request),
  registrarRetiro: (request: RetiroRequest) => apiPost<OperacionResponse>(`${BASE}/retiros`, request),
  reversarMovimiento: (id: number, request: ReversionRequest) =>
    apiPost<OperacionResponse>(`${BASE}/movimientos/${id}/reversar`, request),

  /* Gastos */
  listarGastos: (idSesionCaja?: number) => apiGet<Gasto[]>(`${BASE}/gastos${qs({ idSesionCaja })}`),
  registrarGasto: (request: GastoRequest) => apiPost<OperacionResponse>(`${BASE}/gastos`, request),

  /* Arqueos */
  listarArqueos: (idSesionCaja?: number) => apiGet<ArqueoCaja[]>(`${BASE}/arqueos${qs({ idSesionCaja })}`),
  registrarArqueo: (request: ArqueoRequest) => apiPost<OperacionResponse>(`${BASE}/arqueos`, request),

  /* Cobros de venta */
  listarVentasCobro: (params: {
    estado?: string
    idCliente?: number
    desde?: string
    hasta?: string
    soloPendientes?: boolean
  } = {}) => apiGet<VentaCobro[]>(`${BASE}/ventas-cobro${qs(params)}`),
  registrarPagoVenta: (request: PagoVentaRequest) =>
    apiPost<OperacionResponse>(`${BASE}/pagos-venta`, request),
  pendienteVenta: (idVenta: number) => apiGet<PendienteVenta>(`${BASE}/ventas/${idVenta}/pendiente`),

  /* Traspasos */
  listarTraspasos: (params: { estado?: string; idSesion?: number } = {}) =>
    apiGet<TraspasoCaja[]>(`${BASE}/traspasos${qs(params)}`),
  registrarTraspaso: (request: TraspasoRequest) =>
    apiPost<OperacionResponse>(`${BASE}/traspasos`, request),
  confirmarTraspaso: (id: number, request: ConfirmarTraspasoRequest) =>
    apiPost<OperacionResponse>(`${BASE}/traspasos/${id}/confirmar`, request),
  rechazarTraspaso: (id: number, request: RechazarTraspasoRequest) =>
    apiPost<OperacionResponse>(`${BASE}/traspasos/${id}/rechazar`, request),

  /* Balance */
  balance: (desde?: string, hasta?: string) => apiGet<Balance>(`${BASE}/balance${qs({ desde, hasta })}`),
}

export type { DetalleArqueoRequest }
