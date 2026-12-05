import { Fragment, useCallback, useEffect, useMemo, useState } from 'react'
import {
  AlertTriangle,
  CheckCircle2,
  FileSpreadsheet,
  GitMerge,
  History,
  Landmark,
  Plus,
  RefreshCw,
  Scale,
  Search,
  Undo2,
  Upload,
  XCircle,
} from 'lucide-react'
import { Header } from '../../components/layout/Header'
import { Panel } from '../../components/ui/Panel'
import { EmptyState } from '../../components/ui/EmptyState'
import { StatusBadge } from '../../components/ui/StatusBadge'
import { PaginationBar } from '../../components/reportes/PaginationBar'
import { useAuth } from '../../context/AuthContext'
import { finanzasService } from '../../services/finanzasService'
import { formatCurrency, formatDateTime } from '../../utils/format'
import type {
  Conciliacion,
  ConciliacionDetalle,
  ConciliacionItem,
  CuentaResumen,
  ExtractoImportacion,
  ExtractoImportacionDetalle,
  ExtractoPreview,
} from '../../types/finanzas'
import {
  buttonPrimary,
  buttonSecondary,
  formatFecha,
  hoyISO,
  inicioMesISO,
  inputClass,
  labelClass,
  nuevaClave,
  tableClass,
  tdClass,
  thClass,
} from './shared'

type Tab = 'conciliaciones' | 'extractos'
type Notice = { type: 'success' | 'error'; text: string } | null

interface FormConciliacion {
  idCuentaFinanciera: string
  fechaDesde: string
  fechaHasta: string
  saldoInicialInformado: string
  saldoFinalInformado: string
  observaciones: string
}

const formInicial: FormConciliacion = {
  idCuentaFinanciera: '',
  fechaDesde: inicioMesISO(),
  fechaHasta: hoyISO(),
  saldoInicialInformado: '0',
  saldoFinalInformado: '0',
  observaciones: '',
}

function itemsAsociables(detalle: ConciliacionDetalle, item: ConciliacionItem): ConciliacionItem[] {
  if (!item.vigente) return []
  if (item.externo && !item.interno) {
    return detalle.items.filter(
      (c) => c.vigente && c.id !== item.id && c.estado === 'PENDIENTE' && c.interno && !c.externo,
    )
  }
  if (item.interno && !item.externo) {
    return detalle.items.filter(
      (c) => c.vigente && c.id !== item.id && c.estado === 'PENDIENTE' && c.externo && !c.interno,
    )
  }
  return []
}

function descripcionItem(item: ConciliacionItem): string {
  const partes: string[] = []
  if (item.interno) partes.push(`Int #${item.interno.id} ${item.interno.tipoMovimiento}`)
  if (item.externo) partes.push(`Ext #${item.externo.id} ${item.externo.tipo}`)
  if (item.externo?.descripcion) partes.push(item.externo.descripcion)
  return partes.join(' · ') || `Ítem #${item.id}`
}

export function ConciliacionPage() {
  const { hasRole } = useAuth()
  const isAdmin = hasRole('Administrador')

  const [tab, setTab] = useState<Tab>('conciliaciones')
  const [cuentas, setCuentas] = useState<CuentaResumen[]>([])
  const [notice, setNotice] = useState<Notice>(null)
  const [loading, setLoading] = useState(true)

  /* Conciliaciones */
  const [filtroCuenta, setFiltroCuenta] = useState('')
  const [filtroEstado, setFiltroEstado] = useState('')
  const [conciliaciones, setConciliaciones] = useState<Conciliacion[]>([])
  const [pageConc, setPageConc] = useState(0)
  const [totalPagesConc, setTotalPagesConc] = useState(0)
  const [totalConc, setTotalConc] = useState(0)
  const [detalle, setDetalle] = useState<ConciliacionDetalle | null>(null)
  const [mostrarForm, setMostrarForm] = useState(false)
  const [form, setForm] = useState<FormConciliacion>(formInicial)
  const [guardando, setGuardando] = useState(false)
  const [seleccion, setSeleccion] = useState<Record<number, string>>({})
  const [mostrarBajas, setMostrarBajas] = useState(false)
  const [busquedaItem, setBusquedaItem] = useState('')
  const [historialItem, setHistorialItem] = useState<number | null>(null)

  /* Extractos */
  const [extractos, setExtractos] = useState<ExtractoImportacion[]>([])
  const [filtroEstadoExt, setFiltroEstadoExt] = useState('')
  const [pageExt, setPageExt] = useState(0)
  const [totalPagesExt, setTotalPagesExt] = useState(0)
  const [totalExt, setTotalExt] = useState(0)
  const [extractoDetalle, setExtractoDetalle] = useState<ExtractoImportacionDetalle | null>(null)
  const [textoExtracto, setTextoExtracto] = useState('')
  const [nombreArchivo, setNombreArchivo] = useState('extracto.csv')
  const [preview, setPreview] = useState<ExtractoPreview | null>(null)
  const [procesando, setProcesando] = useState(false)

  const cargarCuentas = useCallback(async () => {
    try {
      setCuentas(await finanzasService.cuentas())
    } catch (e) {
      setNotice({ type: 'error', text: e instanceof Error ? e.message : 'No se pudieron cargar las cuentas' })
    }
  }, [])

  const cargarConciliaciones = useCallback(
    async (page = 0) => {
      try {
        setLoading(true)
        const res = await finanzasService.listarConciliaciones({
          idCuenta: filtroCuenta ? Number(filtroCuenta) : undefined,
          estado: filtroEstado || undefined,
          page,
          size: 20,
        })
        setConciliaciones(res.items)
        setPageConc(res.page)
        setTotalPagesConc(res.totalPages)
        setTotalConc(res.total)
      } catch (e) {
        setNotice({ type: 'error', text: e instanceof Error ? e.message : 'No se pudieron cargar las conciliaciones' })
      } finally {
        setLoading(false)
      }
    },
    [filtroCuenta, filtroEstado],
  )

  const cargarExtractos = useCallback(
    async (page = 0) => {
      try {
        setLoading(true)
        const res = await finanzasService.listarExtractos({
          idCuenta: filtroCuenta ? Number(filtroCuenta) : undefined,
          estado: filtroEstadoExt || undefined,
          page,
          size: 20,
        })
        setExtractos(res.items)
        setPageExt(res.page)
        setTotalPagesExt(res.totalPages)
        setTotalExt(res.total)
      } catch (e) {
        setNotice({ type: 'error', text: e instanceof Error ? e.message : 'No se pudieron cargar los extractos' })
      } finally {
        setLoading(false)
      }
    },
    [filtroCuenta, filtroEstadoExt],
  )

  useEffect(() => {
    void cargarCuentas()
  }, [cargarCuentas])

  useEffect(() => {
    if (tab === 'conciliaciones') void cargarConciliaciones(0)
    else void cargarExtractos(0)
  }, [tab, cargarConciliaciones, cargarExtractos])

  const itemsVisibles = useMemo(() => {
    if (!detalle) return []
    const texto = busquedaItem.trim().toLowerCase()
    return detalle.items.filter((item) => {
      if (!mostrarBajas && !item.vigente) return false
      if (!texto) return true
      return descripcionItem(item).toLowerCase().includes(texto) || item.estado.toLowerCase().includes(texto)
    })
  }, [detalle, mostrarBajas, busquedaItem])

  async function abrirDetalle(id: number) {
    try {
      const res = await finanzasService.obtenerConciliacion(id)
      setDetalle(res)
      setSeleccion({})
      setHistorialItem(null)
      setBusquedaItem('')
    } catch (e) {
      setNotice({ type: 'error', text: e instanceof Error ? e.message : 'No se pudo abrir la conciliación' })
    }
  }

  async function recargarDetalle(id: number) {
    try {
      const res = await finanzasService.obtenerConciliacion(id)
      setDetalle(res)
      setSeleccion({})
      await cargarConciliaciones(pageConc)
    } catch (e) {
      setNotice({ type: 'error', text: e instanceof Error ? e.message : 'No se pudo actualizar la conciliación' })
    }
  }

  async function crearConciliacion(e: React.FormEvent) {
    e.preventDefault()
    if (!form.idCuentaFinanciera) {
      setNotice({ type: 'error', text: 'Seleccione una cuenta financiera.' })
      return
    }
    try {
      setGuardando(true)
      const res = await finanzasService.crearConciliacion({
        idCuentaFinanciera: Number(form.idCuentaFinanciera),
        fechaDesde: form.fechaDesde,
        fechaHasta: form.fechaHasta,
        saldoInicialInformado: Number(form.saldoInicialInformado || 0),
        saldoFinalInformado: Number(form.saldoFinalInformado || 0),
        observaciones: form.observaciones || undefined,
        claveIdempotencia: nuevaClave('UI-CONC'),
      })
      setNotice({ type: 'success', text: res.mensaje })
      setMostrarForm(false)
      setForm(formInicial)
      await cargarConciliaciones(0)
      if (res.id) await abrirDetalle(res.id)
    } catch (err) {
      setNotice({ type: 'error', text: err instanceof Error ? err.message : 'No se pudo crear la conciliación' })
    } finally {
      setGuardando(false)
    }
  }

  async function confirmar(conc: Conciliacion) {
    if (!window.confirm(`¿Confirmar la conciliación #${conc.id}? Una vez confirmada no se puede editar.`)) return
    try {
      const res = await finanzasService.confirmarConciliacion(conc.id, nuevaClave('UI-CONF'))
      setNotice({ type: 'success', text: res.mensaje })
      await recargarDetalle(conc.id)
    } catch (e) {
      setNotice({ type: 'error', text: e instanceof Error ? e.message : 'No se pudo confirmar la conciliación' })
    }
  }

  async function refrescarBorrador(conc: Conciliacion) {
    try {
      const res = await finanzasService.refrescarConciliacion(conc.id, {
        claveIdempotencia: nuevaClave('UI-REFR'),
      })
      setNotice({ type: 'success', text: res.mensaje })
      await recargarDetalle(conc.id)
    } catch (e) {
      setNotice({ type: 'error', text: e instanceof Error ? e.message : 'No se pudo refrescar el borrador' })
    }
  }

  async function anularConciliacion(conc: Conciliacion) {
    const motivo = window.prompt(`Motivo de anulación de la conciliación #${conc.id} (obligatorio):`)
    if (motivo === null) return
    if (!motivo.trim()) {
      setNotice({ type: 'error', text: 'El motivo de anulación es obligatorio.' })
      return
    }
    try {
      const res = await finanzasService.anularConciliacion(conc.id, {
        motivo: motivo.trim(),
        claveIdempotencia: nuevaClave('UI-ANUL-CONC'),
      })
      setNotice({ type: 'success', text: res.mensaje })
      await recargarDetalle(conc.id)
    } catch (e) {
      setNotice({ type: 'error', text: e instanceof Error ? e.message : 'No se pudo anular la conciliación' })
    }
  }

  async function asociar(item: ConciliacionItem) {
    if (!detalle) return
    const conc = detalle.cabecera
    const candidatoId = seleccion[item.id]
    if (!candidatoId) {
      setNotice({ type: 'error', text: 'Seleccione el movimiento candidato antes de asociar.' })
      return
    }
    const candidato = detalle.items.find((i) => i.id === Number(candidatoId))
    if (!candidato) {
      setNotice({ type: 'error', text: 'El candidato seleccionado ya no está disponible.' })
      return
    }
    try {
      if (item.externo && !item.interno) {
        if (!candidato.interno) throw new Error('El candidato no tiene movimiento interno.')
        await finanzasService.asociarItem(conc.id, item.id, {
          idMovimientoFinanciero: candidato.interno.id,
          motivo: 'Asociación manual desde interfaz',
        })
      } else if (item.interno && !item.externo) {
        if (!candidato.externo) throw new Error('El candidato no tiene movimiento externo.')
        await finanzasService.asociarItem(conc.id, item.id, {
          idExtractoMovimiento: candidato.externo.id,
          motivo: 'Asociación manual desde interfaz',
        })
      } else {
        setNotice({ type: 'error', text: 'El ítem ya tiene ambos movimientos asociados.' })
        return
      }
      setNotice({ type: 'success', text: 'Movimientos asociados.' })
      await recargarDetalle(conc.id)
    } catch (e) {
      setNotice({ type: 'error', text: e instanceof Error ? e.message : 'No se pudo asociar el ítem' })
    }
  }

  async function desasociar(item: ConciliacionItem) {
    if (!detalle) return
    const motivo = window.prompt('Motivo de la desasociación (obligatorio):')
    if (motivo === null) return
    if (!motivo.trim()) {
      setNotice({ type: 'error', text: 'El motivo de la desasociación es obligatorio.' })
      return
    }
    try {
      const res = await finanzasService.desasociarItem(detalle.cabecera.id, item.id, motivo.trim())
      setNotice({ type: 'success', text: res.mensaje })
      await recargarDetalle(detalle.cabecera.id)
    } catch (e) {
      setNotice({ type: 'error', text: e instanceof Error ? e.message : 'No se pudo desasociar el ítem' })
    }
  }

  async function revisar(item: ConciliacionItem) {
    if (!detalle) return
    const motivo = window.prompt('Motivo de la revisión:')
    if (motivo === null) return
    if (!motivo.trim()) {
      setNotice({ type: 'error', text: 'El motivo de la revisión es obligatorio.' })
      return
    }
    try {
      const res = await finanzasService.revisarItem(detalle.cabecera.id, item.id, motivo.trim())
      setNotice({ type: 'success', text: res.mensaje })
      await recargarDetalle(detalle.cabecera.id)
    } catch (e) {
      setNotice({ type: 'error', text: e instanceof Error ? e.message : 'No se pudo revisar el ítem' })
    }
  }

  async function abrirExtracto(id: number) {
    try {
      setExtractoDetalle(await finanzasService.obtenerExtracto(id))
    } catch (e) {
      setNotice({ type: 'error', text: e instanceof Error ? e.message : 'No se pudo abrir el extracto' })
    }
  }

  async function previsualizar() {
    if (!filtroCuenta) {
      setNotice({ type: 'error', text: 'Seleccione la cuenta financiera del extracto.' })
      return
    }
    try {
      setProcesando(true)
      const res = await finanzasService.previsualizarExtracto({
        idCuentaFinanciera: Number(filtroCuenta),
        nombreArchivo,
        contenido: textoExtracto,
      })
      setPreview(res)
      setNotice(null)
    } catch (e) {
      setNotice({ type: 'error', text: e instanceof Error ? e.message : 'No se pudo previsualizar el extracto' })
    } finally {
      setProcesando(false)
    }
  }

  async function importar() {
    if (!preview) return
    if (preview.filasValidas === 0) {
      setNotice({ type: 'error', text: 'El extracto no tiene filas válidas para importar.' })
      return
    }
    try {
      setProcesando(true)
      const res = await finanzasService.importarExtracto({
        token: preview.token,
        observacion: `Importado desde interfaz (${preview.filasValidas} filas)`,
        claveIdempotencia: nuevaClave('UI-EXT'),
      })
      setNotice({ type: 'success', text: res.mensaje })
      setPreview(null)
      setTextoExtracto('')
      await cargarExtractos(0)
    } catch (e) {
      setNotice({ type: 'error', text: e instanceof Error ? e.message : 'No se pudo importar el extracto' })
    } finally {
      setProcesando(false)
    }
  }

  async function anularImportacion(extracto: ExtractoImportacion) {
    const motivo = window.prompt(`Motivo de anulación del extracto #${extracto.id} (obligatorio):`)
    if (motivo === null) return
    if (!motivo.trim()) {
      setNotice({ type: 'error', text: 'El motivo de anulación es obligatorio.' })
      return
    }
    try {
      const res = await finanzasService.anularExtracto(extracto.id, {
        motivo: motivo.trim(),
        claveIdempotencia: nuevaClave('UI-ANUL-EXT'),
      })
      setNotice({ type: 'success', text: res.mensaje })
      await cargarExtractos(pageExt)
      if (extractoDetalle?.cabecera.id === extracto.id) await abrirExtracto(extracto.id)
    } catch (e) {
      setNotice({ type: 'error', text: e instanceof Error ? e.message : 'No se pudo anular el extracto' })
    }
  }

  return (
    <>
      <Header title="Conciliación bancaria" subtitle="Conciliaciones por cuenta, extractos y diferencias" />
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

        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            className={tab === 'conciliaciones' ? buttonPrimary : buttonSecondary}
            onClick={() => setTab('conciliaciones')}
          >
            <Scale size={16} /> Conciliaciones
          </button>
          <button type="button" className={tab === 'extractos' ? buttonPrimary : buttonSecondary} onClick={() => setTab('extractos')}>
            <FileSpreadsheet size={16} /> Extractos
          </button>
        </div>

        <Panel
          title="Filtros"
          subtitle={tab === 'conciliaciones' ? 'Cuenta y estado de conciliación' : 'Cuenta y estado de la importación'}
        >
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3">
            <label className="text-sm">
              <span className={labelClass}>Cuenta financiera</span>
              <select className={inputClass} value={filtroCuenta} onChange={(e) => setFiltroCuenta(e.target.value)}>
                <option value="">Todas</option>
                {cuentas.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.nombre} ({c.tipo})
                  </option>
                ))}
              </select>
            </label>
            {tab === 'conciliaciones' ? (
              <label className="text-sm">
                <span className={labelClass}>Estado</span>
                <select className={inputClass} value={filtroEstado} onChange={(e) => setFiltroEstado(e.target.value)}>
                  <option value="">Todos</option>
                  <option value="BORRADOR">BORRADOR</option>
                  <option value="CONFIRMADA">CONFIRMADA</option>
                  <option value="ANULADA">ANULADA</option>
                </select>
              </label>
            ) : (
              <label className="text-sm">
                <span className={labelClass}>Estado</span>
                <select className={inputClass} value={filtroEstadoExt} onChange={(e) => setFiltroEstadoExt(e.target.value)}>
                  <option value="">Todos</option>
                  <option value="IMPORTADO">IMPORTADO</option>
                  <option value="ANULADO">ANULADO</option>
                </select>
              </label>
            )}
            <div className="flex items-end gap-2">
              <button
                type="button"
                className={buttonSecondary}
                onClick={() => (tab === 'conciliaciones' ? void cargarConciliaciones(0) : void cargarExtractos(0))}
              >
                <RefreshCw size={16} /> Actualizar
              </button>
              {tab === 'conciliaciones' && isAdmin && (
                <button type="button" className={buttonPrimary} onClick={() => setMostrarForm((v) => !v)}>
                  <Plus size={16} /> Nueva
                </button>
              )}
            </div>
          </div>
        </Panel>

        {tab === 'conciliaciones' ? (
          <>
            {mostrarForm && isAdmin && (
              <Panel title="Nueva conciliación" subtitle="Se crea en BORRADOR; puede refrescarla y asociar movimientos antes de confirmar">
                <form onSubmit={crearConciliacion} className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
                  <label className="text-sm">
                    <span className={labelClass}>Cuenta financiera *</span>
                    <select
                      className={inputClass}
                      value={form.idCuentaFinanciera}
                      onChange={(e) => setForm({ ...form, idCuentaFinanciera: e.target.value })}
                      required
                    >
                      <option value="">Seleccione...</option>
                      {cuentas
                        .filter((c) => c.estado === 'ACTIVA')
                        .map((c) => (
                          <option key={c.id} value={c.id}>
                            {c.nombre} (saldo {formatCurrency(c.saldo)})
                          </option>
                        ))}
                    </select>
                  </label>
                  <label className="text-sm">
                    <span className={labelClass}>Fecha desde *</span>
                    <input type="date" className={inputClass} value={form.fechaDesde} onChange={(e) => setForm({ ...form, fechaDesde: e.target.value })} required />
                  </label>
                  <label className="text-sm">
                    <span className={labelClass}>Fecha hasta *</span>
                    <input type="date" className={inputClass} value={form.fechaHasta} onChange={(e) => setForm({ ...form, fechaHasta: e.target.value })} required />
                  </label>
                  <label className="text-sm">
                    <span className={labelClass}>Saldo inicial informado *</span>
                    <input type="number" step="0.01" className={inputClass} value={form.saldoInicialInformado} onChange={(e) => setForm({ ...form, saldoInicialInformado: e.target.value })} required />
                  </label>
                  <label className="text-sm">
                    <span className={labelClass}>Saldo final informado *</span>
                    <input type="number" step="0.01" className={inputClass} value={form.saldoFinalInformado} onChange={(e) => setForm({ ...form, saldoFinalInformado: e.target.value })} required />
                  </label>
                  <label className="text-sm">
                    <span className={labelClass}>Observaciones</span>
                    <input className={inputClass} maxLength={500} value={form.observaciones} onChange={(e) => setForm({ ...form, observaciones: e.target.value })} />
                  </label>
                  <div className="sm:col-span-2 lg:col-span-3 flex gap-2">
                    <button type="submit" className={buttonPrimary} disabled={guardando}>
                      <Landmark size={16} /> {guardando ? 'Guardando...' : 'Crear conciliación'}
                    </button>
                    <button type="button" className={buttonSecondary} onClick={() => setMostrarForm(false)}>
                      Cancelar
                    </button>
                  </div>
                </form>
              </Panel>
            )}

            <Panel title="Conciliaciones" subtitle="Seleccione una fila para ver y operar sus ítems">
              <div className="overflow-x-auto">
                <table className={tableClass}>
                  <thead>
                    <tr>
                      <th className={thClass}>#</th>
                      <th className={thClass}>Cuenta</th>
                      <th className={thClass}>Período</th>
                      <th className={thClass}>Estado</th>
                      <th className={thClass}>Esperado</th>
                      <th className={thClass}>Diferencia</th>
                      <th className={thClass}>Ítems</th>
                      <th className={thClass}>Acciones</th>
                    </tr>
                  </thead>
                  <tbody>
                    {conciliaciones.map((c) => (
                      <tr key={c.id} className="hover:bg-[var(--firme-surface-alt)]/40">
                        <td className={tdClass}>{c.id}</td>
                        <td className={tdClass}>{c.cuentaNombre}</td>
                        <td className={tdClass}>
                          {formatFecha(c.fechaDesde)} - {formatFecha(c.fechaHasta)}
                        </td>
                        <td className={tdClass}>
                          <StatusBadge value={c.estado} />
                        </td>
                        <td className={tdClass}>{formatCurrency(c.saldoEsperado)}</td>
                        <td className={tdClass}>
                          <span className={Math.abs(c.diferencia ?? 0) > 0.01 ? 'text-red-600 font-medium' : ''}>
                            {formatCurrency(c.diferencia)}
                          </span>
                        </td>
                        <td className={tdClass}>
                          {c.conciliados}/{c.totalItems} conciliados · {c.pendientes} pend.
                          {c.revisados > 0 ? ` · ${c.revisados} rev.` : ''}
                        </td>
                        <td className={tdClass}>
                          <div className="flex flex-wrap gap-2">
                            <button type="button" className={buttonSecondary} onClick={() => void abrirDetalle(c.id)}>
                              Ver
                            </button>
                            {isAdmin && c.estado === 'BORRADOR' && (
                              <>
                                <button type="button" className={buttonSecondary} onClick={() => void refrescarBorrador(c)}>
                                  <RefreshCw size={14} /> Refrescar
                                </button>
                                <button type="button" className={buttonPrimary} onClick={() => void confirmar(c)}>
                                  <CheckCircle2 size={14} /> Confirmar
                                </button>
                              </>
                            )}
                            {isAdmin && c.estado !== 'ANULADA' && (
                              <button type="button" className={buttonSecondary} onClick={() => void anularConciliacion(c)}>
                                <XCircle size={14} /> Anular
                              </button>
                            )}
                          </div>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              {!loading && conciliaciones.length === 0 && (
                <EmptyState title="Sin conciliaciones" description="Cree una conciliación o ajuste los filtros." />
              )}
              <PaginationBar page={pageConc} totalPages={totalPagesConc} totalElements={totalConc} onPage={(p) => void cargarConciliaciones(p)} />
            </Panel>

            {detalle && (
              <Panel
                title={`Detalle conciliación #${detalle.cabecera.id}`}
                subtitle={`${detalle.cabecera.cuentaNombre} · ${formatFecha(detalle.cabecera.fechaDesde)} a ${formatFecha(detalle.cabecera.fechaHasta)}`}
                action={
                  <div className="flex flex-wrap gap-2">
                    {isAdmin && detalle.cabecera.estado === 'BORRADOR' && (
                      <button type="button" className={buttonSecondary} onClick={() => void refrescarBorrador(detalle.cabecera)}>
                        <RefreshCw size={14} /> Refrescar borrador
                      </button>
                    )}
                    {isAdmin && detalle.cabecera.estado !== 'ANULADA' && (
                      <button type="button" className={buttonSecondary} onClick={() => void anularConciliacion(detalle.cabecera)}>
                        <XCircle size={14} /> Anular
                      </button>
                    )}
                    <button type="button" className={buttonSecondary} onClick={() => setDetalle(null)}>
                      Cerrar detalle
                    </button>
                  </div>
                }
              >
                <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-6 gap-3 mb-4 text-sm">
                  <div>
                    <div className="text-[var(--firme-muted)]">Saldo inicial</div>
                    <div className="font-medium">{formatCurrency(detalle.cabecera.saldoInicialInformado)}</div>
                  </div>
                  <div>
                    <div className="text-[var(--firme-muted)]">Saldo esperado</div>
                    <div className="font-medium">{formatCurrency(detalle.cabecera.saldoEsperado)}</div>
                  </div>
                  <div>
                    <div className="text-[var(--firme-muted)]">Saldo informado</div>
                    <div className="font-medium">{formatCurrency(detalle.cabecera.saldoFinalInformado)}</div>
                  </div>
                  <div>
                    <div className="text-[var(--firme-muted)]">Diferencia</div>
                    <div className={`font-medium ${Math.abs(detalle.cabecera.diferencia ?? 0) > 0.01 ? 'text-red-600' : ''}`}>
                      {formatCurrency(detalle.cabecera.diferencia)}
                    </div>
                  </div>
                  <div>
                    <div className="text-[var(--firme-muted)]">Estado</div>
                    <StatusBadge value={detalle.cabecera.estado} />
                  </div>
                  <div>
                    <div className="text-[var(--firme-muted)]">Ítems vigentes</div>
                    <div className="font-medium">
                      {detalle.items.filter((i) => i.vigente).length} · {detalle.items.filter((i) => !i.vigente).length} baja(s)
                    </div>
                  </div>
                </div>

                {detalle.cabecera.estado === 'ANULADA' && detalle.cabecera.fechaAnulacion && (
                  <div className="mb-4 rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-700">
                    Anulada el {formatDateTime(detalle.cabecera.fechaAnulacion)}. Motivo: {detalle.cabecera.motivoAnulacion ?? 'sin detalle'}.
                  </div>
                )}

                <div className="flex flex-col sm:flex-row gap-2 sm:items-end mb-3">
                  <label className="text-sm w-full sm:max-w-xs">
                    <span className={labelClass}>Buscar ítem</span>
                    <div className="relative">
                      <Search size={15} className="absolute left-3 top-2.5 text-[var(--firme-muted)]" />
                      <input
                        className={`${inputClass} pl-9`}
                        value={busquedaItem}
                        onChange={(e) => setBusquedaItem(e.target.value)}
                        placeholder="Movimiento, descripción o estado"
                      />
                    </div>
                  </label>
                  <label className="inline-flex items-center gap-2 text-sm pb-2">
                    <input type="checkbox" checked={mostrarBajas} onChange={(e) => setMostrarBajas(e.target.checked)} />
                    Mostrar ítems dados de baja
                  </label>
                </div>

                <div className="overflow-x-auto">
                  <table className={tableClass}>
                    <thead>
                      <tr>
                        <th className={thClass}>Ítem</th>
                        <th className={thClass}>Estado</th>
                        <th className={thClass}>Movimiento interno</th>
                        <th className={thClass}>Movimiento externo</th>
                        <th className={thClass}>Diferencia</th>
                        <th className={thClass}>Acciones</th>
                      </tr>
                    </thead>
                    <tbody>
                      {itemsVisibles.map((item) => {
                        const candidatos = itemsAsociables(detalle, item)
                        const puedeAsociar = candidatos.length > 0
                        return (
                          <Fragment key={item.id}>
                            <tr className={item.vigente ? '' : 'opacity-60'}>
                              <td className={tdClass}>
                                <div>#{item.id}</div>
                                {!item.vigente && (
                                  <div className="text-xs text-red-600">
                                    Baja: {item.motivoBaja ?? 'sin motivo'}
                                  </div>
                                )}
                              </td>
                              <td className={tdClass}>
                                <StatusBadge value={item.estado} />
                              </td>
                              <td className={tdClass}>
                                {item.interno ? (
                                  <div>
                                    <div>
                                      #{item.interno.id} · {item.interno.tipoMovimiento} · {formatCurrency(item.interno.importe)}
                                    </div>
                                    <div className="text-xs text-[var(--firme-muted)]">{formatDateTime(item.interno.fecha)}</div>
                                  </div>
                                ) : (
                                  <span className="text-[var(--firme-muted)]">-</span>
                                )}
                              </td>
                              <td className={tdClass}>
                                {item.externo ? (
                                  <div>
                                    <div>
                                      #{item.externo.id} · {item.externo.tipo} · {formatCurrency(item.externo.importe)}
                                    </div>
                                    <div className="text-xs text-[var(--firme-muted)]">
                                      {formatFecha(item.externo.fecha)} · {item.externo.descripcion ?? 'Sin descripción'}
                                    </div>
                                  </div>
                                ) : (
                                  <span className="text-[var(--firme-muted)]">-</span>
                                )}
                              </td>
                              <td className={tdClass}>{formatCurrency(item.diferencia)}</td>
                              <td className={tdClass}>
                                <div className="space-y-2">
                                  {isAdmin && detalle.cabecera.estado === 'BORRADOR' && item.vigente && (
                                    <>
                                      {item.estado !== 'CONCILIADO' && (item.interno || item.externo) && (
                                        <div className="flex flex-col sm:flex-row gap-2">
                                          <select
                                            className={`${inputClass} min-w-[190px]`}
                                            value={seleccion[item.id] ?? ''}
                                            onChange={(e) =>
                                              setSeleccion((prev) => ({ ...prev, [item.id]: e.target.value }))
                                            }
                                            disabled={!puedeAsociar}
                                          >
                                            <option value="">
                                              {puedeAsociar ? 'Seleccione candidato...' : 'Sin candidatos disponibles'}
                                            </option>
                                            {candidatos.map((c) => (
                                              <option key={c.id} value={c.id}>
                                                {descripcionItem(c)}
                                              </option>
                                            ))}
                                          </select>
                                          <button
                                            type="button"
                                            className={buttonSecondary}
                                            onClick={() => void asociar(item)}
                                            disabled={!seleccion[item.id]}
                                          >
                                            <GitMerge size={14} /> Asociar
                                          </button>
                                        </div>
                                      )}
                                      {item.estado === 'CONCILIADO' && (
                                        <>
                                          <button type="button" className={buttonSecondary} onClick={() => void desasociar(item)}>
                                            <Undo2 size={14} /> Desasociar
                                          </button>
                                          <button type="button" className={buttonSecondary} onClick={() => void revisar(item)}>
                                            <AlertTriangle size={14} /> Revisar
                                          </button>
                                        </>
                                      )}
                                    </>
                                  )}
                                  <button
                                    type="button"
                                    className={buttonSecondary}
                                    onClick={() => setHistorialItem((v) => (v === item.id ? null : item.id))}
                                  >
                                    <History size={14} /> Historial ({item.eventos.length})
                                  </button>
                                </div>
                              </td>
                            </tr>
                            {historialItem === item.id && (
                              <tr key={`ev-${item.id}`}>
                                <td className={tdClass} colSpan={6}>
                                  <div className="rounded-lg border border-[var(--firme-border)] bg-[var(--firme-surface-alt)]/40 p-3">
                                    {item.eventos.length === 0 ? (
                                      <div className="text-sm text-[var(--firme-muted)]">Sin eventos registrados.</div>
                                    ) : (
                                      <ul className="space-y-2 text-sm">
                                        {item.eventos.map((ev) => (
                                          <li key={ev.id} className="flex flex-col sm:flex-row sm:items-baseline gap-1 sm:gap-3">
                                            <span className="font-medium">{ev.tipoEvento}</span>
                                            <span className="text-xs text-[var(--firme-muted)]">{formatDateTime(ev.fecha)}</span>
                                            <span>
                                              {ev.estadoAnterior ?? '-'} → {ev.estadoNuevo ?? '-'}
                                            </span>
                                            {ev.motivo && <span className="text-[var(--firme-muted)]">· {ev.motivo}</span>}
                                          </li>
                                        ))}
                                      </ul>
                                    )}
                                  </div>
                                </td>
                              </tr>
                            )}
                          </Fragment>
                        )
                      })}
                    </tbody>
                  </table>
                </div>
                {itemsVisibles.length === 0 && (
                  <EmptyState
                    title="Sin ítems"
                    description={
                      detalle.items.length === 0
                        ? 'La conciliación no tiene movimientos internos ni externos en el período.'
                        : 'No hay ítems que coincidan con el filtro.'
                    }
                  />
                )}
              </Panel>
            )}
          </>
        ) : (
          <>
            {isAdmin && (
              <Panel title="Importar extracto" subtitle="Pegue el contenido CSV/TSV, previsualice y confirme la importación">
                <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
                  <div className="space-y-3">
                    <label className="text-sm block">
                      <span className={labelClass}>Nombre del archivo</span>
                      <input className={inputClass} value={nombreArchivo} maxLength={200} onChange={(e) => setNombreArchivo(e.target.value)} />
                    </label>
                    <label className="text-sm block">
                      <span className={labelClass}>Contenido</span>
                      <textarea
                        className={`${inputClass} min-h-[180px] font-mono text-xs`}
                        value={textoExtracto}
                        onChange={(e) => setTextoExtracto(e.target.value)}
                        placeholder={'fecha;descripcion;debito;credito\n15/01/2026;Pago proveedor;100,00;'}
                      />
                    </label>
                    <button type="button" className={buttonPrimary} onClick={() => void previsualizar()} disabled={procesando || !textoExtracto.trim()}>
                      <Upload size={16} /> {procesando ? 'Procesando...' : 'Previsualizar'}
                    </button>
                  </div>
                  <div className="space-y-3">
                    {preview ? (
                      <>
                        <div className="text-sm space-y-1">
                          <div>
                            Archivo: <span className="font-medium">{preview.nombreArchivo}</span>
                          </div>
                          <div>
                            Filas: {preview.filasTotal} · Válidas: {preview.filasValidas} · Errores: {preview.filasError} · Duplicadas:{' '}
                            {preview.duplicadas}
                          </div>
                          <div className="text-xs text-[var(--firme-muted)]">
                            Token válido hasta {formatDateTime(preview.fechaVencimiento)}
                          </div>
                        </div>
                        {preview.errores.length > 0 && (
                          <div className="max-h-32 overflow-auto rounded border border-red-200 bg-red-50 p-2 text-xs text-red-700 space-y-1">
                            {preview.errores.map((e) => (
                              <div key={`${e.nroFila}-${e.mensaje}`}>
                                Fila {e.nroFila}: {e.mensaje}
                              </div>
                            ))}
                          </div>
                        )}
                        <div className="max-h-56 overflow-auto">
                          <table className="w-full text-xs">
                            <thead>
                              <tr>
                                <th className={thClass}>Fila</th>
                                <th className={thClass}>Fecha</th>
                                <th className={thClass}>Importe</th>
                                <th className={thClass}>Tipo</th>
                                <th className={thClass}>Descripción</th>
                              </tr>
                            </thead>
                            <tbody>
                              {preview.filas.slice(0, 100).map((f) => (
                                <tr key={f.claveUnica}>
                                  <td className={tdClass}>{f.nroFila}</td>
                                  <td className={tdClass}>{formatFecha(f.fecha)}</td>
                                  <td className={tdClass}>
                                    {f.signo < 0 ? '-' : '+'}
                                    {formatCurrency(f.importe)}
                                  </td>
                                  <td className={tdClass}>{f.tipo}</td>
                                  <td className={tdClass}>{f.descripcion ?? '-'}</td>
                                </tr>
                              ))}
                            </tbody>
                          </table>
                        </div>
                        <button type="button" className={buttonPrimary} onClick={() => void importar()} disabled={procesando || preview.filasValidas === 0}>
                          <CheckCircle2 size={16} /> Importar {preview.filasValidas} fila(s)
                        </button>
                      </>
                    ) : (
                      <EmptyState title="Sin previsualización" description="Pegue un extracto y presione Previsualizar para validarlo." />
                    )}
                  </div>
                </div>
              </Panel>
            )}

            <Panel title="Extractos importados" subtitle="Historial de importaciones por cuenta">
              <div className="overflow-x-auto">
                <table className={tableClass}>
                  <thead>
                    <tr>
                      <th className={thClass}>#</th>
                      <th className={thClass}>Cuenta</th>
                      <th className={thClass}>Archivo</th>
                      <th className={thClass}>Fecha</th>
                      <th className={thClass}>Filas</th>
                      <th className={thClass}>Estado</th>
                      <th className={thClass}>Acciones</th>
                    </tr>
                  </thead>
                  <tbody>
                    {extractos.map((e) => (
                      <tr key={e.id}>
                        <td className={tdClass}>{e.id}</td>
                        <td className={tdClass}>{e.cuentaNombre}</td>
                        <td className={tdClass}>{e.nombreArchivo}</td>
                        <td className={tdClass}>{formatDateTime(e.fechaImportacion)}</td>
                        <td className={tdClass}>
                          {e.filasValidas}/{e.filasTotal} válidas · {e.filasError} err. · {e.filasOmitidas} omit.
                        </td>
                        <td className={tdClass}>
                          <StatusBadge value={e.estado} />
                          {e.estado === 'ANULADO' && (
                            <div className="text-xs text-[var(--firme-muted)] mt-1">{e.motivoAnulacion ?? 'Sin motivo'}</div>
                          )}
                        </td>
                        <td className={tdClass}>
                          <div className="flex flex-wrap gap-2">
                            <button type="button" className={buttonSecondary} onClick={() => void abrirExtracto(e.id)}>
                              Ver
                            </button>
                            {isAdmin && e.estado === 'IMPORTADO' && (
                              <button type="button" className={buttonSecondary} onClick={() => void anularImportacion(e)}>
                                <XCircle size={14} /> Anular
                              </button>
                            )}
                          </div>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              {!loading && extractos.length === 0 && <EmptyState title="Sin extractos" description="Importe un extracto para comenzar." />}
              <PaginationBar page={pageExt} totalPages={totalPagesExt} totalElements={totalExt} onPage={(p) => void cargarExtractos(p)} />
            </Panel>

            {extractoDetalle && (
              <Panel
                title={`Extracto #${extractoDetalle.cabecera.id}`}
                subtitle={extractoDetalle.cabecera.nombreArchivo}
                action={
                  <button type="button" className={buttonSecondary} onClick={() => setExtractoDetalle(null)}>
                    Cerrar
                  </button>
                }
              >
                {extractoDetalle.cabecera.estado === 'ANULADO' && extractoDetalle.cabecera.fechaAnulacion && (
                  <div className="mb-4 rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-700">
                    Anulada el {formatDateTime(extractoDetalle.cabecera.fechaAnulacion)}. Motivo:{' '}
                    {extractoDetalle.cabecera.motivoAnulacion ?? 'sin detalle'}.
                  </div>
                )}
                <div className="overflow-x-auto">
                  <table className={tableClass}>
                    <thead>
                      <tr>
                        <th className={thClass}>Fila</th>
                        <th className={thClass}>Fecha</th>
                        <th className={thClass}>Importe</th>
                        <th className={thClass}>Tipo</th>
                        <th className={thClass}>Descripción</th>
                        <th className={thClass}>Referencia</th>
                        <th className={thClass}>Estado</th>
                      </tr>
                    </thead>
                    <tbody>
                      {extractoDetalle.movimientos.map((m) => (
                        <tr key={m.id}>
                          <td className={tdClass}>{m.nroFila}</td>
                          <td className={tdClass}>{formatFecha(m.fecha)}</td>
                          <td className={tdClass}>
                            {m.signo < 0 ? '-' : '+'}
                            {formatCurrency(m.importe)}
                          </td>
                          <td className={tdClass}>{m.tipo}</td>
                          <td className={tdClass}>{m.descripcion ?? '-'}</td>
                          <td className={tdClass}>{m.referencia ?? '-'}</td>
                          <td className={tdClass}>
                            <StatusBadge value={m.estado} />
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </Panel>
            )}
          </>
        )}
      </main>
    </>
  )
}
