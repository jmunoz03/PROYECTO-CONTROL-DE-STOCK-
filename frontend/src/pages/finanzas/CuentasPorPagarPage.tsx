import { useCallback, useEffect, useState } from 'react'
import {
  AlertTriangle,
  Building2,
  CheckCircle2,
  CreditCard,
  Plus,
  RefreshCw,
  Trash2,
  Wallet,
} from 'lucide-react'
import { Header } from '../../components/layout/Header'
import { Panel } from '../../components/ui/Panel'
import { StatCard } from '../../components/ui/StatCard'
import { EmptyState } from '../../components/ui/EmptyState'
import { StatusBadge } from '../../components/ui/StatusBadge'
import { PaginationBar } from '../../components/reportes/PaginationBar'
import { useAuth } from '../../context/AuthContext'
import { finanzasService } from '../../services/finanzasService'
import { formatCurrency, formatDateTime } from '../../utils/format'
import type {
  CuentaResumen,
  MedioPagoResumen,
  Obligacion,
  ObligacionDetalle,
  ProveedorResumen,
  ResumenCuentasPorPagar,
} from '../../types/finanzas'
import {
  buttonPrimary,
  buttonSecondary,
  formatFecha,
  hoyISO,
  inputClass,
  labelClass,
  nuevaClave,
  tableClass,
  tdClass,
  thClass,
} from './shared'

type Notice = { type: 'success' | 'error'; text: string } | null

interface FormObligacion {
  idProveedor: string
  idCompra: string
  fechaEmision: string
  fechaVencimiento: string
  importeOriginal: string
  descripcion: string
  referencia: string
}

interface FormPago {
  idMedioPago: string
  idCuentaFinanciera: string
  importe: string
  referencia: string
  observacion: string
}

const formObligacionInicial: FormObligacion = {
  idProveedor: '',
  idCompra: '',
  fechaEmision: hoyISO(),
  fechaVencimiento: hoyISO(),
  importeOriginal: '',
  descripcion: '',
  referencia: '',
}

const formPagoInicial: FormPago = {
  idMedioPago: '',
  idCuentaFinanciera: '',
  importe: '',
  referencia: '',
  observacion: '',
}

export function CuentasPorPagarPage() {
  const { hasRole } = useAuth()
  const isAdmin = hasRole('Administrador')
  const puedeCrear = hasRole('Administrador', 'EncargadoStock')

  const [notice, setNotice] = useState<Notice>(null)
  const [loading, setLoading] = useState(true)
  const [resumen, setResumen] = useState<ResumenCuentasPorPagar | null>(null)
  const [proveedores, setProveedores] = useState<ProveedorResumen[]>([])
  const [medios, setMedios] = useState<MedioPagoResumen[]>([])
  const [cuentas, setCuentas] = useState<CuentaResumen[]>([])

  const [filtroProveedor, setFiltroProveedor] = useState('')
  const [filtroEstado, setFiltroEstado] = useState('')
  const [desde, setDesde] = useState('')
  const [hasta, setHasta] = useState('')

  const [obligaciones, setObligaciones] = useState<Obligacion[]>([])
  const [page, setPage] = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [total, setTotal] = useState(0)

  const [detalle, setDetalle] = useState<ObligacionDetalle | null>(null)
  const [mostrarCrear, setMostrarCrear] = useState(false)
  const [formObligacion, setFormObligacion] = useState<FormObligacion>(formObligacionInicial)
  const [formPago, setFormPago] = useState<FormPago>(formPagoInicial)
  const [guardando, setGuardando] = useState(false)

  const cargarCatalogos = useCallback(async () => {
    try {
      const [r, p, m, c] = await Promise.all([
        finanzasService.resumenCuentasPorPagar(),
        finanzasService.proveedores(),
        finanzasService.mediosPago(),
        finanzasService.cuentas(),
      ])
      setResumen(r)
      setProveedores(p)
      setMedios(m)
      setCuentas(c)
    } catch (e) {
      setNotice({ type: 'error', text: e instanceof Error ? e.message : 'No se pudieron cargar los catálogos' })
    }
  }, [])

  const cargarObligaciones = useCallback(
    async (p = 0) => {
      try {
        setLoading(true)
        const res = await finanzasService.listarObligaciones({
          idProveedor: filtroProveedor ? Number(filtroProveedor) : undefined,
          estado: filtroEstado || undefined,
          desde: desde || undefined,
          hasta: hasta || undefined,
          page: p,
          size: 20,
        })
        setObligaciones(res.items)
        setPage(res.page)
        setTotalPages(res.totalPages)
        setTotal(res.total)
      } catch (e) {
        setNotice({ type: 'error', text: e instanceof Error ? e.message : 'No se pudieron cargar las obligaciones' })
      } finally {
        setLoading(false)
      }
    },
    [filtroProveedor, filtroEstado, desde, hasta],
  )

  useEffect(() => {
    void cargarCatalogos()
  }, [cargarCatalogos])

  useEffect(() => {
    void cargarObligaciones(0)
  }, [cargarObligaciones])

  async function refrescar(idDetalle?: number) {
    await Promise.all([cargarCatalogos(), cargarObligaciones(page)])
    if (idDetalle) {
      try {
        setDetalle(await finanzasService.obtenerObligacion(idDetalle))
      } catch {
        setDetalle(null)
      }
    }
  }

  async function abrirDetalle(id: number) {
    try {
      const d = await finanzasService.obtenerObligacion(id)
      setDetalle(d)
      setFormPago({ ...formPagoInicial, importe: String(d.cabecera.saldoPendiente) })
    } catch (e) {
      setNotice({ type: 'error', text: e instanceof Error ? e.message : 'No se pudo abrir la obligación' })
    }
  }

  async function crearObligacion(e: React.FormEvent) {
    e.preventDefault()
    if (!formObligacion.idProveedor) {
      setNotice({ type: 'error', text: 'Seleccione un proveedor.' })
      return
    }
    try {
      setGuardando(true)
      const res = await finanzasService.crearObligacion({
        idProveedor: Number(formObligacion.idProveedor),
        idCompra: formObligacion.idCompra ? Number(formObligacion.idCompra) : null,
        fechaEmision: formObligacion.fechaEmision,
        fechaVencimiento: formObligacion.fechaVencimiento,
        importeOriginal: Number(formObligacion.importeOriginal),
        descripcion: formObligacion.descripcion || undefined,
        referencia: formObligacion.referencia || undefined,
        claveIdempotencia: nuevaClave('UI-OBL'),
      })
      setNotice({ type: 'success', text: res.mensaje })
      setMostrarCrear(false)
      setFormObligacion(formObligacionInicial)
      await refrescar(res.id ?? undefined)
    } catch (err) {
      setNotice({ type: 'error', text: err instanceof Error ? err.message : 'No se pudo crear la obligación' })
    } finally {
      setGuardando(false)
    }
  }

  async function pagar(e: React.FormEvent) {
    e.preventDefault()
    if (!detalle) return
    if (!formPago.idMedioPago || !formPago.idCuentaFinanciera) {
      setNotice({ type: 'error', text: 'Seleccione medio de pago y cuenta financiera.' })
      return
    }
    try {
      setGuardando(true)
      const res = await finanzasService.pagarObligacion(detalle.cabecera.id, {
        idMedioPago: Number(formPago.idMedioPago),
        idCuentaFinanciera: Number(formPago.idCuentaFinanciera),
        importe: Number(formPago.importe),
        referencia: formPago.referencia || undefined,
        observacion: formPago.observacion || undefined,
        claveIdempotencia: nuevaClave('UI-PAG'),
      })
      setNotice({ type: 'success', text: res.mensaje })
      setFormPago({ ...formPagoInicial })
      await refrescar(detalle.cabecera.id)
    } catch (err) {
      setNotice({ type: 'error', text: err instanceof Error ? err.message : 'No se pudo registrar el pago' })
    } finally {
      setGuardando(false)
    }
  }

  async function anular(obligacion: Obligacion) {
    const motivo = window.prompt('Motivo de anulación de la obligación:')
    if (!motivo) return
    try {
      setGuardando(true)
      const res = await finanzasService.anularObligacion(obligacion.id, {
        motivo,
        claveIdempotencia: nuevaClave('UI-ANUL'),
      })
      setNotice({ type: 'success', text: res.mensaje })
      await refrescar(detalle?.cabecera.id === obligacion.id ? obligacion.id : undefined)
    } catch (err) {
      setNotice({ type: 'error', text: err instanceof Error ? err.message : 'No se pudo anular la obligación' })
    } finally {
      setGuardando(false)
    }
  }

  return (
    <>
      <Header title="Cuentas por pagar" subtitle="Obligaciones y pagos a proveedores" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
        {notice && (
          <div
            className={`rounded-xl border px-4 py-3 text-sm ${
              notice.type === 'success'
                ? 'border-emerald-200 bg-emerald-50 text-emerald-700'
                : 'border-red-200 bg-red-50 text-red-700'
            }`}
          >
            {notice.text}
          </div>
        )}

        <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
          <StatCard title="Deuda total" value={formatCurrency(resumen?.deudaTotal ?? 0)} detail={`${resumen?.obligacionesPendientes ?? 0} obligaciones pendientes`} icon={Building2} />
          <StatCard title="Deuda vencida" value={formatCurrency(resumen?.deudaVencida ?? 0)} detail={`${resumen?.obligacionesVencidas ?? 0} obligaciones vencidas`} icon={AlertTriangle} tone={(resumen?.obligacionesVencidas ?? 0) > 0 ? 'danger' : 'default'} />
          <StatCard title="Próximos 7 días" value={formatCurrency(resumen?.deudaProximos7Dias ?? 0)} detail="Vencimientos cercanos" icon={Wallet} tone="warning" />
          <StatCard title="Obligaciones" value={resumen?.obligacionesPendientes ?? 0} detail="Pendientes o parciales" icon={CreditCard} />
        </div>

        <Panel title="Filtros" subtitle="Proveedor, estado y vencimiento">
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3">
            <label className="text-sm">
              <span className={labelClass}>Proveedor</span>
              <select className={inputClass} value={filtroProveedor} onChange={(e) => setFiltroProveedor(e.target.value)}>
                <option value="">Todos</option>
                {proveedores.map((p) => (
                  <option key={p.id} value={p.id}>
                    {p.razonSocial}
                  </option>
                ))}
              </select>
            </label>
            <label className="text-sm">
              <span className={labelClass}>Estado</span>
              <select className={inputClass} value={filtroEstado} onChange={(e) => setFiltroEstado(e.target.value)}>
                <option value="">Todos</option>
                <option value="PENDIENTE">PENDIENTE</option>
                <option value="PARCIAL">PARCIAL</option>
                <option value="VENCIDA">VENCIDA</option>
                <option value="PAGADA">PAGADA</option>
                <option value="ANULADA">ANULADA</option>
              </select>
            </label>
            <label className="text-sm">
              <span className={labelClass}>Vence desde</span>
              <input type="date" className={inputClass} value={desde} onChange={(e) => setDesde(e.target.value)} />
            </label>
            <label className="text-sm">
              <span className={labelClass}>Vence hasta</span>
              <input type="date" className={inputClass} value={hasta} onChange={(e) => setHasta(e.target.value)} />
            </label>
            <div className="flex items-end gap-2">
              <button type="button" className={buttonSecondary} onClick={() => void cargarObligaciones(0)}>
                <RefreshCw size={16} /> Actualizar
              </button>
              {puedeCrear && (
                <button type="button" className={buttonPrimary} onClick={() => setMostrarCrear((v) => !v)}>
                  <Plus size={16} /> Nueva
                </button>
              )}
            </div>
          </div>
        </Panel>

        {mostrarCrear && puedeCrear && (
          <Panel title="Nueva obligación" subtitle="Puede vincularse a una compra o registrarse en forma independiente">
            <form onSubmit={crearObligacion} className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
              <label className="text-sm">
                <span className={labelClass}>Proveedor *</span>
                <select className={inputClass} value={formObligacion.idProveedor} onChange={(e) => setFormObligacion({ ...formObligacion, idProveedor: e.target.value })} required>
                  <option value="">Seleccione...</option>
                  {proveedores.filter((p) => p.activo).map((p) => (
                    <option key={p.id} value={p.id}>
                      {p.razonSocial}
                    </option>
                  ))}
                </select>
              </label>
              <label className="text-sm">
                <span className={labelClass}>ID de compra (opcional)</span>
                <input type="number" min="1" className={inputClass} value={formObligacion.idCompra} onChange={(e) => setFormObligacion({ ...formObligacion, idCompra: e.target.value })} />
              </label>
              <label className="text-sm">
                <span className={labelClass}>Importe original *</span>
                <input type="number" step="0.01" min="0.01" className={inputClass} value={formObligacion.importeOriginal} onChange={(e) => setFormObligacion({ ...formObligacion, importeOriginal: e.target.value })} required />
              </label>
              <label className="text-sm">
                <span className={labelClass}>Emisión *</span>
                <input type="date" className={inputClass} value={formObligacion.fechaEmision} onChange={(e) => setFormObligacion({ ...formObligacion, fechaEmision: e.target.value })} required />
              </label>
              <label className="text-sm">
                <span className={labelClass}>Vencimiento *</span>
                <input type="date" className={inputClass} value={formObligacion.fechaVencimiento} onChange={(e) => setFormObligacion({ ...formObligacion, fechaVencimiento: e.target.value })} required />
              </label>
              <label className="text-sm">
                <span className={labelClass}>Referencia</span>
                <input className={inputClass} maxLength={100} value={formObligacion.referencia} onChange={(e) => setFormObligacion({ ...formObligacion, referencia: e.target.value })} />
              </label>
              <label className="text-sm sm:col-span-2">
                <span className={labelClass}>Descripción</span>
                <input className={inputClass} maxLength={300} value={formObligacion.descripcion} onChange={(e) => setFormObligacion({ ...formObligacion, descripcion: e.target.value })} />
              </label>
              <div className="sm:col-span-2 lg:col-span-3 flex gap-2">
                <button type="submit" className={buttonPrimary} disabled={guardando}>
                  <Plus size={16} /> {guardando ? 'Guardando...' : 'Crear obligación'}
                </button>
                <button type="button" className={buttonSecondary} onClick={() => setMostrarCrear(false)}>
                  Cancelar
                </button>
              </div>
            </form>
          </Panel>
        )}

        <Panel title="Obligaciones" subtitle="Seleccione una fila para ver pagos y operar">
          <div className="overflow-x-auto">
            <table className={tableClass}>
              <thead>
                <tr>
                  <th className={thClass}>#</th>
                  <th className={thClass}>Proveedor</th>
                  <th className={thClass}>Compra</th>
                  <th className={thClass}>Vencimiento</th>
                  <th className={thClass}>Estado</th>
                  <th className={thClass}>Original</th>
                  <th className={thClass}>Pagado</th>
                  <th className={thClass}>Saldo</th>
                  <th className={thClass}>Atraso</th>
                  <th className={thClass}>Acciones</th>
                </tr>
              </thead>
              <tbody>
                {obligaciones.map((o) => (
                  <tr key={o.id}>
                    <td className={tdClass}>{o.id}</td>
                    <td className={tdClass}>
                      <div>{o.proveedor}</div>
                      <div className="text-xs text-[var(--firme-muted)]">{o.cuit ?? '-'}</div>
                    </td>
                    <td className={tdClass}>{o.idCompra ?? '-'}</td>
                    <td className={tdClass}>{formatFecha(o.fechaVencimiento)}</td>
                    <td className={tdClass}>
                      <StatusBadge value={o.estado} />
                    </td>
                    <td className={tdClass}>{formatCurrency(o.importeOriginal)}</td>
                    <td className={tdClass}>{formatCurrency(o.totalPagado)}</td>
                    <td className={tdClass}>{formatCurrency(o.saldoPendiente)}</td>
                    <td className={tdClass}>{o.diasAtraso > 0 ? `${o.diasAtraso} días` : '-'}</td>
                    <td className={tdClass}>
                      <div className="flex flex-wrap gap-2">
                        <button type="button" className={buttonSecondary} onClick={() => void abrirDetalle(o.id)}>
                          Ver
                        </button>
                        {isAdmin && o.estado !== 'ANULADA' && o.estado !== 'PAGADA' && (
                          <button type="button" className={buttonSecondary} onClick={() => void anular(o)}>
                            <Trash2 size={14} /> Anular
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {!loading && obligaciones.length === 0 && <EmptyState title="Sin obligaciones" description="Cree una obligación o ajuste los filtros." />}
          <PaginationBar page={page} totalPages={totalPages} totalElements={total} onPage={(p) => void cargarObligaciones(p)} />
        </Panel>

        {detalle && (
          <Panel
            title={`Obligación #${detalle.cabecera.id}`}
            subtitle={`${detalle.cabecera.proveedor} · vence ${formatFecha(detalle.cabecera.fechaVencimiento)}`}
            action={
              <button type="button" className={buttonSecondary} onClick={() => setDetalle(null)}>
                Cerrar
              </button>
            }
          >
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 mb-4 text-sm">
              <div>
                <div className="text-[var(--firme-muted)]">Estado</div>
                <StatusBadge value={detalle.cabecera.estado} />
              </div>
              <div>
                <div className="text-[var(--firme-muted)]">Importe original</div>
                <div className="font-medium">{formatCurrency(detalle.cabecera.importeOriginal)}</div>
              </div>
              <div>
                <div className="text-[var(--firme-muted)]">Pagado</div>
                <div className="font-medium">{formatCurrency(detalle.cabecera.totalPagado)}</div>
              </div>
              <div>
                <div className="text-[var(--firme-muted)]">Saldo pendiente</div>
                <div className="font-medium">{formatCurrency(detalle.cabecera.saldoPendiente)}</div>
              </div>
            </div>

            {isAdmin && detalle.cabecera.estado !== 'ANULADA' && detalle.cabecera.estado !== 'PAGADA' && (
              <form onSubmit={pagar} className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3 mb-5 rounded-xl border border-[var(--firme-border)] p-3">
                <label className="text-sm">
                  <span className={labelClass}>Medio de pago *</span>
                  <select className={inputClass} value={formPago.idMedioPago} onChange={(e) => setFormPago({ ...formPago, idMedioPago: e.target.value })} required>
                    <option value="">Seleccione...</option>
                    {medios.map((m) => (
                      <option key={m.id} value={m.id}>
                        {m.nombre}
                      </option>
                    ))}
                  </select>
                </label>
                <label className="text-sm">
                  <span className={labelClass}>Cuenta financiera *</span>
                  <select className={inputClass} value={formPago.idCuentaFinanciera} onChange={(e) => setFormPago({ ...formPago, idCuentaFinanciera: e.target.value })} required>
                    <option value="">Seleccione...</option>
                    {cuentas.filter((c) => c.estado === 'ACTIVA').map((c) => (
                      <option key={c.id} value={c.id}>
                        {c.nombre}
                      </option>
                    ))}
                  </select>
                </label>
                <label className="text-sm">
                  <span className={labelClass}>Importe *</span>
                  <input type="number" step="0.01" min="0.01" className={inputClass} value={formPago.importe} onChange={(e) => setFormPago({ ...formPago, importe: e.target.value })} required />
                </label>
                <label className="text-sm">
                  <span className={labelClass}>Referencia</span>
                  <input className={inputClass} maxLength={100} value={formPago.referencia} onChange={(e) => setFormPago({ ...formPago, referencia: e.target.value })} />
                </label>
                <div className="flex items-end">
                  <button type="submit" className={buttonPrimary} disabled={guardando}>
                    <CheckCircle2 size={16} /> Pagar
                  </button>
                </div>
              </form>
            )}

            <div className="overflow-x-auto">
              <table className={tableClass}>
                <thead>
                  <tr>
                    <th className={thClass}>#</th>
                    <th className={thClass}>Fecha</th>
                    <th className={thClass}>Importe</th>
                    <th className={thClass}>Medio</th>
                    <th className={thClass}>Cuenta</th>
                    <th className={thClass}>Movimiento</th>
                    <th className={thClass}>Usuario</th>
                    <th className={thClass}>Estado</th>
                  </tr>
                </thead>
                <tbody>
                  {detalle.pagos.map((p) => (
                    <tr key={p.id}>
                      <td className={tdClass}>{p.id}</td>
                      <td className={tdClass}>{formatDateTime(p.fechaPago)}</td>
                      <td className={tdClass}>{formatCurrency(p.importe)}</td>
                      <td className={tdClass}>{p.medioPago}</td>
                      <td className={tdClass}>{p.cuenta}</td>
                      <td className={tdClass}>{p.idMovimientoFinanciero ?? '-'}</td>
                      <td className={tdClass}>{p.usuario}</td>
                      <td className={tdClass}>
                        <StatusBadge value={p.estado} />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            {detalle.pagos.length === 0 && <EmptyState title="Sin pagos" description="La obligación todavía no registra pagos." />}
          </Panel>
        )}
      </main>
    </>
  )
}
