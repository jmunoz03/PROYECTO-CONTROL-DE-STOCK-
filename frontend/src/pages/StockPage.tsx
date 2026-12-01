import { useEffect, useMemo, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { AlertCircle, AlertTriangle, ArrowLeftRight, Boxes, CheckCircle2, Search, SlidersHorizontal, X, XCircle } from 'lucide-react'
import { Header } from '../components/layout/Header'
import { EmptyState } from '../components/ui/EmptyState'
import { Panel } from '../components/ui/Panel'
import { StatusBadge } from '../components/ui/StatusBadge'
import { ajustarStock, getMovimientos } from '../services/movimientoService'
import { getUsuarios } from '../services/usuarioService'
import { getVariantes } from '../services/variantService'
import { formatDateTime } from '../utils/format'
import type { MovimientoStockResponse, UsuarioResponse, VarianteProductoResponse } from '../types'

type StockFilter = 'todos' | 'normal' | 'bajo'
type Notice = { type: 'success' | 'error' | 'warning'; text: string } | null

function isStockBajo(v: VarianteProductoResponse) {
  return Number(v.stockActual) <= Number(v.stockMinimo)
}

function sortMovimientos(movs: MovimientoStockResponse[]) {
  return [...movs].sort((a, b) => {
    const da = new Date(a.fecha).getTime(); const db = new Date(b.fecha).getTime()
    if (!Number.isNaN(da) && !Number.isNaN(db) && da !== db) return db - da
    return b.id - a.id
  })
}

export function StockPage() {
  const [searchParams] = useSearchParams()
  const [variantes, setVariantes] = useState<VarianteProductoResponse[]>([])
  const [movimientos, setMovimientos] = useState<MovimientoStockResponse[]>([])
  const [usuarios, setUsuarios] = useState<UsuarioResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [search, setSearch] = useState(() => searchParams.get('q') ?? '')
  const [stockFilter, setStockFilter] = useState<StockFilter>('todos')
  const highlightedVarianteId = Number(searchParams.get('varianteId') || '')

  useEffect(() => {
    const q = searchParams.get('q')
    if (q !== null) setSearch(q)
  }, [searchParams])

  useEffect(() => {
    if (!highlightedVarianteId || !variantes.length) return
    const v = variantes.find((x) => x.id === highlightedVarianteId)
    if (v) setSearch(v.sku)
  }, [highlightedVarianteId, variantes])

  const [ajusteOpen, setAjusteOpen] = useState(false)
  const [ajusteVarianteSearch, setAjusteVarianteSearch] = useState('')
  const [ajusteVarianteId, setAjusteVarianteId] = useState('')
  const [nuevaCantidad, setNuevaCantidad] = useState('')
  const [ajusteUsuarioId, setAjusteUsuarioId] = useState('')
  const [observacion, setObservacion] = useState('')
  const [ajustando, setAjustando] = useState(false)
  const [ajusteNotice, setAjusteNotice] = useState<Notice>(null)

  const admins = useMemo(
    () => usuarios.filter(u => String(u.rol).toUpperCase() === 'ADMINISTRADOR' && Number(u.activo) === 1),
    [usuarios],
  )

  const loadAll = async () => {
    try {
      setLoading(true)
      const [vars, movs, usrs] = await Promise.all([
        getVariantes(),
        getMovimientos(),
        getUsuarios().catch(() => [] as UsuarioResponse[]),
      ])
      setVariantes(vars)
      setMovimientos(sortMovimientos(movs))
      setUsuarios(usrs)
      setError(null)
    } catch (e) {
      setError(e instanceof Error ? e.message : 'No se pudo cargar el stock')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { void loadAll() }, [])

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase()
    return variantes.filter(v => {
      const matchQ = !q || v.productoNombre.toLowerCase().includes(q) || v.sku.toLowerCase().includes(q)
      const bajo = isStockBajo(v)
      const matchStock = stockFilter === 'todos' || (stockFilter === 'bajo' && bajo) || (stockFilter === 'normal' && !bajo)
      return matchQ && matchStock
    })
  }, [variantes, search, stockFilter])

  const varianteOptions = useMemo(() => {
    const q = ajusteVarianteSearch.trim().toLowerCase()
    return variantes.filter(v => {
      if (!q) return true
      return [v.productoNombre, v.sku, v.talleDescripcion, v.colorNombre, String(v.id)]
        .some(x => String(x).toLowerCase().includes(q))
    })
  }, [variantes, ajusteVarianteSearch])

  const selectedVariante = useMemo(
    () => variantes.find(v => String(v.id) === ajusteVarianteId) ?? null,
    [variantes, ajusteVarianteId],
  )

  const nuevaCantidadNum = useMemo(() => {
    if (nuevaCantidad.trim() === '') return null
    if (!/^\d+$/.test(nuevaCantidad.trim())) return NaN
    return Number(nuevaCantidad.trim())
  }, [nuevaCantidad])

  const diferencia = useMemo(() => {
    if (!selectedVariante || nuevaCantidadNum == null || !Number.isInteger(nuevaCantidadNum)) return null
    return nuevaCantidadNum - Number(selectedVariante.stockActual)
  }, [selectedVariante, nuevaCantidadNum])

  const bajos = useMemo(() => variantes.filter(isStockBajo).length, [variantes])
  const hasFilters = search.trim() !== '' || stockFilter !== 'todos'

  const resetAjusteForm = () => {
    setAjusteVarianteSearch('')
    setAjusteVarianteId('')
    setNuevaCantidad('')
    setAjusteUsuarioId('')
    setObservacion('')
    setAjusteNotice(null)
  }

  const closeAjuste = () => {
    if (ajustando) return
    setAjusteOpen(false)
    resetAjusteForm()
  }

  const onAjustar = async (e: React.FormEvent) => {
    e.preventDefault()
    setAjusteNotice(null)

    const vId = Number(ajusteVarianteId)
    if (!Number.isInteger(vId) || vId <= 0 || !selectedVariante) {
      setAjusteNotice({ type: 'error', text: 'Seleccioná una variante válida.' })
      return
    }

    const raw = nuevaCantidad.trim()
    if (!/^\d+$/.test(raw)) {
      setAjusteNotice({ type: 'error', text: 'La nueva cantidad debe ser un entero mayor o igual a 0 (sin decimales ni negativos).' })
      return
    }
    const nueva = Number(raw)
    if (!Number.isInteger(nueva) || nueva < 0) {
      setAjusteNotice({ type: 'error', text: 'La nueva cantidad debe ser un entero mayor o igual a 0.' })
      return
    }

    const uId = Number(ajusteUsuarioId)
    if (!Number.isInteger(uId) || uId <= 0) {
      setAjusteNotice({ type: 'error', text: 'Seleccioná un usuario Administrador activo.' })
      return
    }
    if (!admins.some(u => u.id === uId)) {
      setAjusteNotice({ type: 'error', text: 'El usuario seleccionado debe ser Administrador activo.' })
      return
    }

    const obs = observacion.trim()
    if (!obs) {
      setAjusteNotice({ type: 'error', text: 'La observación es obligatoria e debe explicar el motivo del ajuste.' })
      return
    }

    const stockActual = Number(selectedVariante.stockActual)
    const diff = nueva - stockActual
    if (diff === 0) {
      setAjusteNotice({ type: 'warning', text: 'La nueva cantidad coincide con el stock actual. No se generará un movimiento de ajuste.' })
      return
    }

    const diffLabel = diff > 0 ? `+${diff}` : `${diff}`
    const confirmMsg = `Vas a modificar el stock de esta variante. El sistema registrará un movimiento AJUSTE y actualizará el stock mediante el procedimiento y trigger SQL.\n\nVariante: #${selectedVariante.id} - ${selectedVariante.productoNombre} (${selectedVariante.sku})\nStock actual: ${stockActual}\nNueva cantidad (stock final): ${nueva}\nDiferencia: ${diffLabel}\n\n¿Confirmás el ajuste?`
    if (!window.confirm(confirmMsg)) return

    try {
      setAjustando(true)
      const msg = await ajustarStock({
        varianteId: vId,
        nuevaCantidad: nueva,
        usuarioId: uId,
        observacion: obs,
      })
      setAjusteNotice({ type: 'success', text: typeof msg === 'string' && msg.trim() ? msg : 'Ajuste de stock realizado correctamente.' })
      await loadAll()
      setAjusteOpen(false)
      resetAjusteForm()
      setAjusteNotice({ type: 'success', text: typeof msg === 'string' && msg.trim() ? msg : 'Ajuste de stock realizado correctamente.' })
    } catch (err) {
      const message = err instanceof Error ? err.message : 'Error al ajustar el stock.'
      const lower = message.toLowerCase()
      const ambiguous = lower.includes('timeout') || lower.includes('network') || lower.includes('failed to fetch') || lower.includes('aborted') || lower.includes('conexión')
      if (ambiguous) {
        setAjusteNotice({ type: 'warning', text: `La solicitud pudo ser ambigua o fallar por timeout/conexión. NO se reintentó automáticamente. Verificá stock e historial antes de intentar nuevamente. Detalle: ${message}` })
      } else {
        setAjusteNotice({ type: 'error', text: message })
      }
    } finally {
      setAjustando(false)
    }
  }

  const NoticeBox = ({ notice }: { notice: Notice }) => {
    if (!notice) return null
    const isSuccess = notice.type === 'success'
    const isWarning = notice.type === 'warning'
    const cls = isSuccess
      ? 'border-emerald-200 bg-emerald-50 text-emerald-700'
      : isWarning
        ? 'border-amber-200 bg-amber-50 text-amber-800'
        : 'border-red-200 bg-red-50 text-red-700'
    const Icon = isSuccess ? CheckCircle2 : isWarning ? AlertCircle : XCircle
    return (
      <div className={`rounded-xl border px-4 py-3 text-sm flex gap-2 ${cls}`}>
        <Icon size={16} className="mt-0.5 shrink-0" />
        <span>{notice.text}</span>
      </div>
    )
  }

  return (
    <>
      <Header title="Stock" subtitle="Consulta de stock actual por variante y ajustes manuales" />
      <main className="p-4 sm:p-6 lg:p-8 space-y-4 sm:space-y-6">
        {error && (
          <div className="rounded-xl border border-red-200 bg-red-50 text-red-700 px-4 py-3 text-sm">
            No se pudo cargar stock: {error}. Verificá el backend de pruebas en puerto 8081 (SIAM_TEST).
          </div>
        )}
        <NoticeBox notice={!ajusteOpen ? ajusteNotice : null} />

        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          <div className="bg-white border border-[var(--firme-border)] rounded-2xl p-5">
            <p className="text-sm text-[var(--firme-muted)]">Variantes monitoreadas</p>
            <p className="mt-2 text-3xl font-semibold">{loading ? '...' : variantes.length}</p>
          </div>
          <div className="bg-white border border-[var(--firme-border)] rounded-2xl p-5">
            <p className="text-sm text-[var(--firme-muted)]">Stock bajo</p>
            <p className={`mt-2 text-3xl font-semibold ${bajos > 0 ? 'text-amber-700' : ''}`}>{loading ? '...' : bajos}</p>
            <p className="text-xs text-[var(--firme-muted)] mt-1">stockActual &lt;= stockMinimo</p>
          </div>
          <div className="bg-white border border-[var(--firme-border)] rounded-2xl p-5 flex items-center justify-between gap-3">
            <div>
              <p className="text-sm text-[var(--firme-muted)]">Ajuste de stock</p>
              <p className="text-xs text-[var(--firme-muted)] mt-1">Registra movimiento AJUSTE vía SP/trigger SQL</p>
            </div>
            <button type="button" onClick={() => { setAjusteOpen(true); setAjusteNotice(null) }} className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-[var(--firme-primary)] text-white text-sm">
              <SlidersHorizontal size={16} /> Ajustar
            </button>
          </div>
        </div>

        {ajusteOpen && (
          <Panel title="Ajustar stock" subtitle="Ingresá el STOCK FINAL deseado. El sistema calcula la diferencia y registra un movimiento AJUSTE.">
            <form className="space-y-4" onSubmit={onAjustar}>
              <div className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-800 flex gap-2">
                <AlertCircle size={16} className="mt-0.5 shrink-0" />
                <span><strong>Importante:</strong> ingresás la <strong>nueva cantidad absoluta (stock final)</strong>, no la cantidad a sumar o restar. El stock se actualiza mediante procedimiento/trigger SQL.</span>
              </div>

              <NoticeBox notice={ajusteNotice} />

              <div className="grid grid-cols-1 lg:grid-cols-2 gap-3">
                <label className="text-sm">
                  <span className="text-[var(--firme-muted)]">Buscar variante</span>
                  <input value={ajusteVarianteSearch} onChange={e => setAjusteVarianteSearch(e.target.value)} placeholder="Producto, SKU, talle, color o ID..." className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white" />
                </label>
                <label className="text-sm">
                  <span className="text-[var(--firme-muted)]">Variante *</span>
                  <select value={ajusteVarianteId} onChange={e => setAjusteVarianteId(e.target.value)} className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white" disabled={ajustando}>
                    <option value="">Seleccionar variante</option>
                    {varianteOptions.map(v => (
                      <option key={v.id} value={String(v.id)}>#{v.id} · {v.productoNombre} · {v.sku} · {v.talleDescripcion} · {v.colorNombre} · Stock {v.stockActual}</option>
                    ))}
                  </select>
                </label>
              </div>

              {selectedVariante && (
                <div className="rounded-xl border border-[var(--firme-border)] bg-[var(--firme-surface-alt)]/30 p-4 text-sm grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-2">
                  <div><span className="text-[var(--firme-muted)]">Producto:</span> <span className="font-medium">{selectedVariante.productoNombre}</span></div>
                  <div><span className="text-[var(--firme-muted)]">SKU:</span> <span className="font-medium">{selectedVariante.sku}</span></div>
                  <div><span className="text-[var(--firme-muted)]">Talle / Color:</span> <span className="font-medium">{selectedVariante.talleDescripcion} / {selectedVariante.colorNombre}</span></div>
                  <div><span className="text-[var(--firme-muted)]">Stock actual:</span> <span className="font-semibold">{selectedVariante.stockActual}</span></div>
                  <div><span className="text-[var(--firme-muted)]">Stock mínimo:</span> <span className="font-medium">{selectedVariante.stockMinimo}</span></div>
                </div>
              )}

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <label className="text-sm">
                  <span className="text-[var(--firme-muted)]">Nueva cantidad / stock final *</span>
                  <input value={nuevaCantidad} onChange={e => setNuevaCantidad(e.target.value)} inputMode="numeric" placeholder="Ej: 10" className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white" disabled={ajustando} />
                </label>
                <label className="text-sm">
                  <span className="text-[var(--firme-muted)]">Usuario Administrador activo *</span>
                  <select value={ajusteUsuarioId} onChange={e => setAjusteUsuarioId(e.target.value)} className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white" disabled={ajustando}>
                    <option value="">Seleccionar usuario</option>
                    {admins.map(u => <option key={u.id} value={String(u.id)}>{u.nombreUsuario} ({u.nombre} {u.apellido})</option>)}
                  </select>
                </label>
              </div>

              <label className="text-sm block">
                <span className="text-[var(--firme-muted)]">Observación / motivo *</span>
                <textarea value={observacion} onChange={e => setObservacion(e.target.value)} rows={3} placeholder="Explicá el motivo del ajuste (recuento físico, rotura, corrección, etc.)" className="mt-1 w-full px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white" disabled={ajustando} />
              </label>

              <div className="rounded-xl border border-[var(--firme-border)] bg-white px-4 py-3 text-sm grid grid-cols-1 sm:grid-cols-3 gap-2">
                <div><span className="text-[var(--firme-muted)]">Stock actual:</span> <span className="font-medium">{selectedVariante ? selectedVariante.stockActual : '—'}</span></div>
                <div><span className="text-[var(--firme-muted)]">Stock final esperado:</span> <span className="font-medium">{nuevaCantidadNum != null && Number.isInteger(nuevaCantidadNum) && nuevaCantidadNum >= 0 ? nuevaCantidadNum : '—'}</span></div>
                <div>
                  <span className="text-[var(--firme-muted)]">Diferencia:</span>{' '}
                  <span className={`font-semibold ${diferencia == null ? '' : diferencia > 0 ? 'text-emerald-700' : diferencia < 0 ? 'text-red-700' : 'text-[var(--firme-muted)]'}`}>
                    {diferencia == null ? '—' : diferencia > 0 ? `+${diferencia}` : `${diferencia}`}
                  </span>
                </div>
              </div>

              {diferencia === 0 && <div className="text-sm text-amber-700">La nueva cantidad coincide con el stock actual. No se generará un movimiento de ajuste.</div>}

              <div className="text-xs text-amber-700 flex gap-2"><AlertCircle size={14} className="mt-0.5 shrink-0" /><span>Operación de escritura: usar solo contra backend localhost:8081/SIAM_TEST. Ante timeout o respuesta ambigua, no se reintenta automáticamente; consultá stock e historial antes de intentar nuevamente.</span></div>

              <div className="flex flex-col sm:flex-row gap-3 sm:justify-end">
                <button type="button" onClick={closeAjuste} disabled={ajustando} className="px-4 py-2.5 rounded-lg border border-[var(--firme-border)] text-sm font-medium disabled:opacity-60">Cancelar</button>
                <button type="submit" disabled={ajustando} className="inline-flex items-center justify-center px-4 py-2.5 rounded-lg bg-[var(--firme-primary)] text-white text-sm font-medium disabled:opacity-60">
                  {ajustando ? 'Ajustando...' : 'Confirmar ajuste'}
                </button>
              </div>
            </form>
          </Panel>
        )}

        <Panel title="Stock por variante" subtitle="Datos reales desde /api/variantes">
          <div className="space-y-4">
            <div className="grid grid-cols-1 md:grid-cols-4 gap-3">
              <label className="relative md:col-span-2">
                <Search size={16} className="absolute left-3 top-1/2 -translate-y-1/2 text-[var(--firme-muted)]" />
                <input value={search} onChange={e => setSearch(e.target.value)} placeholder="Buscar por producto o SKU..."
                  className="w-full pl-9 pr-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm focus:outline-none focus:ring-2 focus:ring-[var(--firme-primary)]/20" />
              </label>
              <select value={stockFilter} onChange={e => setStockFilter(e.target.value as StockFilter)} className="px-3 py-2.5 rounded-lg border border-[var(--firme-border)] bg-white text-sm focus:outline-none focus:ring-2 focus:ring-[var(--firme-primary)]/20">
                <option value="todos">Todos los estados</option>
                <option value="normal">Stock normal</option>
                <option value="bajo">Stock bajo</option>
              </select>
              <div className="flex items-center">
                {hasFilters && (
                  <button type="button" onClick={() => { setSearch(''); setStockFilter('todos') }} className="inline-flex items-center gap-2 px-3 py-2.5 rounded-lg border border-[var(--firme-border)] text-sm text-[var(--firme-muted)] hover:text-[var(--firme-text)]">
                    <X size={16} /> Limpiar filtros
                  </button>
                )}
              </div>
            </div>

            <div className="text-xs text-[var(--firme-muted)]">{loading ? 'Cargando stock...' : `${filtered.length} variante(s)`}</div>

            {loading ? (
              <div className="py-10 text-sm text-[var(--firme-muted)]">Cargando stock...</div>
            ) : filtered.length === 0 ? (
              <EmptyState icon={Boxes} title={hasFilters ? 'Sin resultados' : 'Sin variantes'} description={hasFilters ? 'No hay variantes para los filtros seleccionados.' : 'No hay variantes registradas.'} />
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead>
                    <tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]">
                      <th className="py-2 pr-3 font-medium">Producto / SKU</th>
                      <th className="py-2 pr-3 font-medium">Talle / Color</th>
                      <th className="py-2 pr-3 font-medium">Stock actual</th>
                      <th className="py-2 pr-3 font-medium">Stock mínimo</th>
                      <th className="py-2 font-medium">Estado</th>
                    </tr>
                  </thead>
                  <tbody>
                    {filtered.map(v => {
                      const bajo = isStockBajo(v)
                      return (
                        <tr key={v.id} className={`border-b border-[var(--firme-border)] last:border-0 ${bajo ? 'bg-amber-50/40' : ''}`}>
                          <td className="py-3 pr-3">
                            <div className="font-medium text-[var(--firme-text)]">{v.productoNombre}</div>
                            <div className="text-xs text-[var(--firme-muted)]">{v.sku}</div>
                          </td>
                          <td className="py-3 pr-3 text-[var(--firme-muted)]">{v.talleDescripcion} · {v.colorNombre}</td>
                          <td className="py-3 pr-3">
                            <span className={`text-base font-semibold ${bajo ? 'text-amber-700' : 'text-[var(--firme-text)]'}`}>{v.stockActual}</span>
                            <span className="text-xs text-[var(--firme-muted)] ml-1">unid.</span>
                          </td>
                          <td className="py-3 pr-3 text-[var(--firme-muted)]">{v.stockMinimo} unid.</td>
                          <td className="py-3">
                            {bajo ? (
                              <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-medium bg-amber-50 text-amber-700 border border-amber-200">
                                <AlertTriangle size={13} /> Stock bajo
                              </span>
                            ) : (
                              <span className="inline-flex items-center px-2.5 py-1 rounded-full text-xs font-medium bg-emerald-50 text-emerald-700 border border-emerald-200">Normal</span>
                            )}
                          </td>
                        </tr>
                      )
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </Panel>

        <Panel title="Historial de movimientos de stock" subtitle="Datos reales desde /api/movimientos-stock (color no disponible en DTO de movimiento)">
          {loading ? (
            <div className="text-sm text-[var(--firme-muted)]">Cargando movimientos...</div>
          ) : movimientos.length === 0 ? (
            <EmptyState icon={ArrowLeftRight} title="Sin movimientos" description="No hay movimientos de stock registrados." />
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead>
                  <tr className="text-left text-[var(--firme-muted)] border-b border-[var(--firme-border)]">
                    <th className="py-2 pr-3 font-medium">Fecha</th>
                    <th className="py-2 pr-3 font-medium">Producto</th>
                    <th className="py-2 pr-3 font-medium">Talle</th>
                    <th className="py-2 pr-3 font-medium">Color</th>
                    <th className="py-2 pr-3 font-medium">Tipo</th>
                    <th className="py-2 pr-3 font-medium">Cantidad</th>
                    <th className="py-2 font-medium">Observación</th>
                  </tr>
                </thead>
                <tbody>
                  {movimientos.slice(0, 20).map(m => (
                    <tr key={m.id} className="border-b border-[var(--firme-border)] last:border-0">
                      <td className="py-3 pr-3 whitespace-nowrap text-[var(--firme-muted)]">{formatDateTime(m.fecha)}</td>
                      <td className="py-3 pr-3 font-medium text-[var(--firme-text)]">{m.productoNombre}</td>
                      <td className="py-3 pr-3">{m.talle}</td>
                      <td className="py-3 pr-3 text-[var(--firme-muted)]">—</td>
                      <td className="py-3 pr-3"><StatusBadge value={m.tipo} /></td>
                      <td className="py-3 pr-3 font-medium">{m.cantidad}</td>
                      <td className="py-3 text-[var(--firme-muted)] max-w-[260px] truncate" title={m.observacion ?? ''}>{m.observacion || '-'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
              {movimientos.length > 20 && <p className="text-xs text-[var(--firme-muted)] mt-3">Mostrando 20 de {movimientos.length} movimientos.</p>}
            </div>
          )}
        </Panel>
      </main>
    </>
  )
}