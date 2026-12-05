import { apiDownload, apiGet, apiPost } from './apiClient'
import type {
  AlertasResumen,
  AnularConciliacionRequest,
  AnularExtractoRequest,
  AnularObligacionRequest,
  AsociarItemRequest,
  ComprasReporte,
  Conciliacion,
  ConciliacionDetalle,
  ConciliacionRefreshResult,
  CrearConciliacionRequest,
  CrearObligacionRequest,
  CuentaResumen,
  ExtractoImportacion,
  ExtractoImportacionDetalle,
  ExtractoPreview,
  FlujoCaja,
  GastosReporte,
  ImportacionResult,
  ImportarExtractoRequest,
  MedioPagoResumen,
  Obligacion,
  ObligacionDetalle,
  OperacionResponse,
  PageResponse,
  PagarObligacionRequest,
  PreviewExtractoRequest,
  ProveedorFinanciero,
  ProveedorObligaciones,
  ProveedorResumen,
  RefrescarConciliacionRequest,
  ReporteFinancieroTipo,
  ResumenCuentasPorPagar,
  ResumenFinanciero,
  VentasReporte,
} from '../types/finanzas'

const BASE = '/api/finanzas'

function qs(params: Record<string, string | number | boolean | undefined | null>): string {
  const sp = new URLSearchParams()
  for (const [k, v] of Object.entries(params)) {
    if (v !== undefined && v !== null && v !== '') sp.set(k, String(v))
  }
  const s = sp.toString()
  return s ? `?${s}` : ''
}

export type PeriodoParams = { periodo?: string; desde?: string; hasta?: string }

export const finanzasService = {
  /* Catalogos */
  cuentas: () => apiGet<CuentaResumen[]>(`${BASE}/catalogos/cuentas`),
  mediosPago: () => apiGet<MedioPagoResumen[]>(`${BASE}/catalogos/medios-pago`),
  proveedores: () => apiGet<ProveedorResumen[]>(`${BASE}/catalogos/proveedores`),

  /* Conciliaciones */
  listarConciliaciones: (params: { idCuenta?: number; estado?: string; page?: number; size?: number } = {}) =>
    apiGet<PageResponse<Conciliacion>>(`${BASE}/conciliaciones${qs(params)}`),
  obtenerConciliacion: (id: number) => apiGet<ConciliacionDetalle>(`${BASE}/conciliaciones/${id}`),
  crearConciliacion: (request: CrearConciliacionRequest) =>
    apiPost<OperacionResponse>(`${BASE}/conciliaciones`, request),
  confirmarConciliacion: (id: number, claveIdempotencia: string) =>
    apiPost<OperacionResponse>(`${BASE}/conciliaciones/${id}/confirmar`, { claveIdempotencia }),
  asociarItem: (id: number, idItem: number, request: AsociarItemRequest) =>
    apiPost<OperacionResponse>(`${BASE}/conciliaciones/${id}/items/${idItem}/asociar`, request),
  desasociarItem: (id: number, idItem: number, motivo: string) =>
    apiPost<OperacionResponse>(`${BASE}/conciliaciones/${id}/items/${idItem}/desasociar`, { motivo }),
  revisarItem: (id: number, idItem: number, motivo: string) =>
    apiPost<OperacionResponse>(`${BASE}/conciliaciones/${id}/items/${idItem}/revisar`, { motivo }),
  anularConciliacion: (id: number, request: AnularConciliacionRequest) =>
    apiPost<OperacionResponse>(`${BASE}/conciliaciones/${id}/anular`, request),
  refrescarConciliacion: (id: number, request: RefrescarConciliacionRequest) =>
    apiPost<ConciliacionRefreshResult>(`${BASE}/conciliaciones/${id}/refrescar`, request),

  /* Extractos */
  listarExtractos: (params: { idCuenta?: number; estado?: string; page?: number; size?: number } = {}) =>
    apiGet<PageResponse<ExtractoImportacion>>(`${BASE}/extractos${qs(params)}`),
  obtenerExtracto: (id: number) => apiGet<ExtractoImportacionDetalle>(`${BASE}/extractos/${id}`),
  previsualizarExtracto: (request: PreviewExtractoRequest) =>
    apiPost<ExtractoPreview>(`${BASE}/extractos/previsualizar`, request),
  importarExtracto: (request: ImportarExtractoRequest) =>
    apiPost<ImportacionResult>(`${BASE}/extractos/importar`, request),
  anularExtracto: (id: number, request: AnularExtractoRequest) =>
    apiPost<OperacionResponse>(`${BASE}/extractos/${id}/anular`, request),

  /* Cuentas por pagar */
  listarObligaciones: (params: {
    idProveedor?: number
    estado?: string
    idCompra?: number
    desde?: string
    hasta?: string
    page?: number
    size?: number
  } = {}) => apiGet<PageResponse<Obligacion>>(`${BASE}/cuentas-por-pagar${qs(params)}`),
  resumenCuentasPorPagar: () => apiGet<ResumenCuentasPorPagar>(`${BASE}/cuentas-por-pagar/resumen`),
  proveedoresConDeuda: () => apiGet<ProveedorFinanciero[]>(`${BASE}/cuentas-por-pagar/proveedores`),
  obligacionesProveedor: (idProveedor: number) =>
    apiGet<ProveedorObligaciones>(`${BASE}/cuentas-por-pagar/proveedores/${idProveedor}`),
  obtenerObligacion: (id: number) => apiGet<ObligacionDetalle>(`${BASE}/cuentas-por-pagar/${id}`),
  crearObligacion: (request: CrearObligacionRequest) =>
    apiPost<OperacionResponse>(`${BASE}/cuentas-por-pagar`, request),
  pagarObligacion: (id: number, request: PagarObligacionRequest) =>
    apiPost<OperacionResponse>(`${BASE}/cuentas-por-pagar/${id}/pagar`, request),
  anularObligacion: (id: number, request: AnularObligacionRequest) =>
    apiPost<OperacionResponse>(`${BASE}/cuentas-por-pagar/${id}/anular`, request),

  /* Reportes financieros */
  resumen: (p: PeriodoParams) => apiGet<ResumenFinanciero>(`${BASE}/reportes/resumen${qs(p)}`),
  flujoCaja: (p: PeriodoParams) => apiGet<FlujoCaja>(`${BASE}/reportes/flujo-caja${qs(p)}`),
  ventas: (p: PeriodoParams) => apiGet<VentasReporte>(`${BASE}/reportes/ventas${qs(p)}`),
  gastos: (p: PeriodoParams) => apiGet<GastosReporte>(`${BASE}/reportes/gastos${qs(p)}`),
  compras: (p: PeriodoParams) => apiGet<ComprasReporte>(`${BASE}/reportes/compras${qs(p)}`),
  exportarReporte: (tipo: ReporteFinancieroTipo, p: PeriodoParams, formato: 'xlsx' | 'pdf') =>
    apiDownload(`${BASE}/reportes/${tipo}/exportar${qs({ ...p, formato })}`, `finanzas_${tipo}.${formato}`),

  /* Alertas */
  listarAlertas: (params: { estado?: string; prioridad?: string; tipo?: string; page?: number; size?: number } = {}) =>
    apiGet<AlertasResumen>(`${BASE}/alertas${qs(params)}`),
  generarAlertas: () => apiPost<OperacionResponse>(`${BASE}/alertas/generar`),
  revisarAlerta: (id: number, observacion: string) =>
    apiPost<OperacionResponse>(`${BASE}/alertas/${id}/revisar`, { observacion }),
}
